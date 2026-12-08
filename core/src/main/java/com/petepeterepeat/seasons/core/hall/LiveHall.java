// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.hall;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.petepeterepeat.seasons.core.config.ConfigHolder;
import com.petepeterepeat.seasons.core.config.SeasonsConfig;
import com.petepeterepeat.seasons.core.log.SeasonsLog;
import com.petepeterepeat.seasons.core.message.Message;
import com.petepeterepeat.seasons.core.message.Messages;
import com.petepeterepeat.seasons.core.player.PlayerRecord;
import com.petepeterepeat.seasons.core.player.PlayerStore;
import com.petepeterepeat.seasons.core.port.InventorySnapshot;
import com.petepeterepeat.seasons.core.port.NeutralItem;
import com.petepeterepeat.seasons.core.port.PagedView;
import com.petepeterepeat.seasons.core.port.Platform;
import com.petepeterepeat.seasons.core.port.PlayerId;
import com.petepeterepeat.seasons.core.port.PlayerRef;
import com.petepeterepeat.seasons.core.port.Position;
import com.petepeterepeat.seasons.core.port.ScheduledTask;
import com.petepeterepeat.seasons.core.season.HumanTime;
import com.petepeterepeat.seasons.core.season.SeasonFirst;
import com.petepeterepeat.seasons.core.season.SeasonState;
import com.petepeterepeat.seasons.core.store.AtomicFiles;
import com.petepeterepeat.seasons.core.store.SerialWriter;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.slf4j.Logger;

/**
 * Live cells (M14): while its season is played, an owned cell with {@code cells.inProgressFigure:
 * live} shows its owner as they are now. Their figure wears their current armour and holds what
 * they hold (tagged copies, never real items), its plaque says whether they are online and what
 * they have done this season, and its archive anchor and figure open a view-only copy of their
 * inventory. An offline owner's cell shows them as they left, from a snapshot taken as they leave
 * ({@code data/live/}), deleted once they are archived. A cell redraws only while someone is near,
 * at most every {@code hof.live.every}, and only when what it shows changed.
 *
 * <p>Privacy: {@code hof.live.figure}, {@code inventory} and {@code online} say who sees what, and
 * each player turns their own down with {@code /hof privacy}. Someone in a blocked zone, vanished,
 * or holding {@value #HIDE} shows as away, with no gear and no inventory. Nothing shows where
 * anyone is.
 */
public final class LiveHall {
  private static final Logger LOG = SeasonsLog.get();

  /** Shows its holder as away in live cells and on displays. */
  public static final String HIDE = "seasons.hof.live.hide";

  /** What a live cell can show, each of which a player can turn off for themselves. */
  public enum Part {
    FIGURE,
    INVENTORY,
    ONLINE;

    public String id() {
      return name().toLowerCase(Locale.ROOT);
    }

    public static Optional<Part> of(String word) {
      for (Part part : values()) {
        if (part.id().equals(word.toLowerCase(Locale.ROOT))) {
          return Optional.of(part);
        }
      }
      return Optional.empty();
    }
  }

  /**
   * What a live cell shows now.
   *
   * @param equipment head, chest, legs, feet, main hand, off hand; empty slots when hidden
   * @param plaque the plaque's text
   * @param key what it shows, to tell whether it changed
   */
  public record Look(List<Optional<NeutralItem>> equipment, Message plaque, String key) {
    public Look {
      equipment = List.copyOf(equipment);
    }
  }

  /** A player as they were when last seen. */
  record Snapshot(
      Instant at,
      List<Optional<NeutralItem>> gear,
      List<Optional<NeutralItem>> storage,
      List<Optional<NeutralItem>> armour,
      Optional<NeutralItem> offHand) {}

  private final Platform platform;
  private final ConfigHolder config;
  private final HallService hall;
  private final PlayerStore players;
  private final SerialWriter writer;
  private final Path dir;
  private final Clock clock;
  private HallRenderer renderer;
  private Predicate<Position> blocked = at -> false;
  private Optional<ScheduledTask> timer = Optional.empty();
  private Instant nextTick = Instant.MIN;
  private Instant nextSave = Instant.MIN;

  /** Each player's parts turned off; read anywhere, changed on the server thread. */
  private final Map<UUID, Set<Part>> off = new ConcurrentHashMap<>();

  /** The last snapshot of each player who owns a live cell. */
  private final Map<UUID, Snapshot> snapshots = new ConcurrentHashMap<>();

  /** What each live cell last drew, by cell key; server thread only. */
  private final Map<String, String> drawn = new HashMap<>();

  public LiveHall(
      Platform platform,
      ConfigHolder config,
      HallService hall,
      PlayerStore players,
      HallRenderer renderer,
      SerialWriter writer,
      Path dir,
      Clock clock) {
    this.platform = platform;
    this.config = config;
    this.hall = hall;
    this.players = players;
    this.renderer = renderer;
    this.writer = writer;
    this.dir = dir;
    this.clock = clock;
    load();
  }

  /** Where locked land is, so someone standing in it shows as away. */
  public void bindBlocked(Predicate<Position> next) {
    blocked = next;
  }

  /** Starts the redraws, checked each second. */
  public void start() {
    timer = Optional.of(platform.scheduler().runGlobalRepeating(Duration.ofSeconds(1), this::tick));
  }

  public void stop() {
    timer.ifPresent(ScheduledTask::cancel);
    timer = Optional.empty();
  }

  /** Whether a cell is live now: owned, of the season being played, its owner not archived. */
  public boolean live(HallService.CellRef ref) {
    return hall.inProgressShown(ref)
        && ref.gallery().inProgressFigure(config.get().config())
            == SeasonsConfig.InProgressFigure.LIVE;
  }

  // What a live cell shows

  /** What a live cell shows now; empty if it isn't live. Server thread. */
  public Optional<Look> look(HallService.CellRef ref) {
    if (!live(ref)) {
      return Optional.empty();
    }
    int season = ref.gallery().season();
    PlayerId owner = ref.cell().owner(season).orElseThrow();
    SeasonsConfig.Hof.Live settings = config.get().config().hof().live();
    Messages messages = config.get().messages();
    boolean online = platform.players().find(owner).isPresent();
    boolean away = online && away(owner);
    Optional<Snapshot> seen =
        online ? Optional.empty() : Optional.ofNullable(snapshots.get(owner.uuid()));
    List<Optional<NeutralItem>> gear;
    if (away || !shows(owner, Part.FIGURE, settings.figure())) {
      gear = List.of();
    } else if (online) {
      gear = gear(owner);
    } else {
      gear = seen.map(Snapshot::gear).orElse(List.of());
    }
    String name = hall.nameOf(owner);
    String seasonText = Integer.toString(season);
    List<Message> lines = new ArrayList<>();
    lines.add(messages.get("hof.figure-name", "name", name, "season", seasonText));
    String status = "";
    if (shows(owner, Part.ONLINE, settings.online())) {
      if (away) {
        status = "away";
        lines.add(messages.get("hof.live.away"));
      } else if (online) {
        status = "online";
        lines.add(messages.get("hof.live.online"));
      } else {
        Optional<Instant> last =
            seen.map(Snapshot::at)
                .or(() ->
                    players
                        .find(owner)
                        .map(PlayerRecord::seasons)
                        .map(s -> s.get(season))
                        .map(PlayerRecord.SeasonPlay::lastSeen));
        if (last.isPresent()) {
          String ago = HumanTime.roughly(messages, Duration.between(last.get(), clock.instant()));
          status = "seen " + ago;
          lines.add(messages.get("hof.live.last-seen", "ago", ago));
        }
      }
    }
    Duration played =
        players
            .find(owner)
            .map(PlayerRecord::seasons)
            .map(s -> s.get(season))
            .map(PlayerRecord.SeasonPlay::playTime)
            .orElse(Duration.ZERO);
    long firsts =
        hall.seasonState().map(s -> s.firsts(season)).orElse(List.of()).stream()
            .map(SeasonFirst::player)
            .filter(owner::equals)
            .count();
    String time = HumanTime.roughly(messages, played);
    lines.add(messages.get("hof.live.so-far", "time", time, "firsts", Long.toString(firsts)));
    String key = hash(gear) + "|" + status + "|" + time + "|" + firsts + "|" + name;
    return Optional.of(new Look(gear, Message.lines(lines), key));
  }

  /**
   * What a live cell's plaque says of its owner, for the dashboard (M15): {@code online}, {@code
   * away}, {@code seen} with when, or {@code none} where it says nothing. Empty if the cell isn't
   * live. Server thread.
   */
  public Optional<Status> status(HallService.CellRef ref) {
    if (!live(ref)) {
      return Optional.empty();
    }
    int season = ref.gallery().season();
    PlayerId owner = ref.cell().owner(season).orElseThrow();
    if (!shows(owner, Part.ONLINE, config.get().config().hof().live().online())) {
      return Optional.of(new Status("none", Optional.empty()));
    }
    if (platform.players().find(owner).isPresent()) {
      return Optional.of(new Status(away(owner) ? "away" : "online", Optional.empty()));
    }
    Optional<Instant> last =
        Optional.ofNullable(snapshots.get(owner.uuid()))
            .map(Snapshot::at)
            .or(() ->
                players
                    .find(owner)
                    .map(PlayerRecord::seasons)
                    .map(s -> s.get(season))
                    .map(PlayerRecord.SeasonPlay::lastSeen));
    return Optional.of(
        last.isPresent()
            ? new Status("seen", last)
            : new Status("none", Optional.<Instant>empty()));
  }

  /** What a live cell's plaque says of its owner: {@link #status}. */
  public record Status(String status, Optional<Instant> lastSeen) {}

  /** A player's own choices and what the server allows (M15, for the dashboard's My season). */
  public com.petepeterepeat.seasons.api.LivePrivacy privacy(PlayerId player) {
    SeasonsConfig.Hof.Live settings = config.get().config().hof().live();
    Set<Part> turnedOff = off(player);
    return new com.petepeterepeat.seasons.api.LivePrivacy(
        !turnedOff.contains(Part.FIGURE),
        !turnedOff.contains(Part.INVENTORY),
        !turnedOff.contains(Part.ONLINE),
        settings.figure() == SeasonsConfig.Hof.Audience.EVERYONE,
        settings.inventory() != SeasonsConfig.Hof.Audience.NOBODY,
        settings.online() == SeasonsConfig.Hof.Audience.EVERYONE);
  }

  /**
   * What a player's figure wears on a podium or in a showcase (M14): their live gear, or as they
   * left, where their figure's gear shows; nothing while away or hidden.
   */
  public List<Optional<NeutralItem>> gearShown(PlayerId player) {
    if (!shows(player, Part.FIGURE, config.get().config().hof().live().figure())) {
      return List.of();
    }
    if (platform.players().find(player).isPresent()) {
      return away(player) ? List.of() : gear(player);
    }
    Snapshot seen = snapshots.get(player.uuid());
    return seen == null ? List.of() : seen.gear();
  }

  /** Whether a player's part shows, by the setting and their own choice. */
  boolean shows(PlayerId owner, Part part, SeasonsConfig.Hof.Audience audience) {
    if (off.getOrDefault(owner.uuid(), Set.of()).contains(part)) {
      return false;
    }
    return switch (part) {
      // A figure and a plaque are seen by whoever walks by: only everyone shows them.
      case FIGURE, ONLINE -> audience == SeasonsConfig.Hof.Audience.EVERYONE;
      case INVENTORY -> audience != SeasonsConfig.Hof.Audience.NOBODY;
    };
  }

  /** Whether an online player shows as away: vanished, in locked land, or holding the node. */
  boolean away(PlayerId player) {
    if (platform.permissions().has(player, HIDE)) {
      return true;
    }
    if (platform.players().presence(player).map(p -> p.vanished()).orElse(false)) {
      return true;
    }
    return blocked.test(platform.players().position(player));
  }

  /** What an online player wears and holds: head, chest, legs, feet, main hand, off hand. */
  private List<Optional<NeutralItem>> gear(PlayerId player) {
    // Six slots, not the whole inventory: this is read every few seconds while watched (N5).
    return platform.inventories().equipment(player);
  }

  private static List<Optional<NeutralItem>> gear(InventorySnapshot inventory, int held) {
    List<Optional<NeutralItem>> armour = inventory.armour();
    return List.of(
        slot(armour, 3),
        slot(armour, 2),
        slot(armour, 1),
        slot(armour, 0),
        slot(inventory.storage(), held),
        inventory.offHand());
  }

  private static Optional<NeutralItem> slot(List<Optional<NeutralItem>> slots, int index) {
    return index >= 0 && index < slots.size() ? slots.get(index) : Optional.empty();
  }

  // Redraws

  /** Each second: live cells whose look changed are drawn again, at most every {@code every}. */
  void tick() {
    Instant now = clock.instant();
    SeasonsConfig.Hof.Live settings = config.get().config().hof().live();
    if (!now.isBefore(nextSave)) {
      nextSave = now.plus(settings.saveEvery());
      saveOnline();
    }
    if (now.isBefore(nextTick)) {
      return;
    }
    nextTick = now.plus(settings.every());
    Optional<SeasonState> state = hall.seasonState();
    if (state.isEmpty()) {
      return;
    }
    List<Position> watchers = new ArrayList<>();
    for (PlayerRef online : platform.players().online()) {
      watchers.add(platform.players().position(online.id()));
    }
    for (Gallery gallery : hall.seasonGalleries(state.get().season())) {
      for (Cell cell : gallery.cells()) {
        HallService.CellRef ref = new HallService.CellRef(gallery, cell);
        if (cell.bounds().isEmpty()
            || !live(ref)
            || !near(cell.bounds().get(), watchers, settings)) {
          continue;
        }
        Optional<Look> look = look(ref);
        if (look.isEmpty() || look.get().key().equals(drawn.get(ref.key()))) {
          continue;
        }
        drawn.put(ref.key(), look.get().key());
        var _ = renderer.render(cell.owner(gallery.season()).orElseThrow(), gallery.season());
      }
    }
  }

  private static boolean near(Bounds b, List<Position> watchers, SeasonsConfig.Hof.Live settings) {
    double cx = (b.minX() + b.maxX() + 1) / 2.0;
    double cy = (b.minY() + b.maxY() + 1) / 2.0;
    double cz = (b.minZ() + b.maxZ() + 1) / 2.0;
    double r = settings.radius();
    for (Position at : watchers) {
      if (at.dimension().equals(b.dimension())
          && Math.hypot(Math.hypot(at.x() - cx, at.z() - cz), at.y() - cy) <= r) {
        return true;
      }
    }
    return false;
  }

  /**
   * The season has ended: every owned cell of its galleries not yet archived into is drawn again,
   * so an absent owner's live figure, in the gear they left in, becomes the bare placeholder.
   */
  public void ended(int season) {
    drawn.clear();
    for (Gallery gallery : hall.seasonGalleries(season)) {
      for (Cell cell : gallery.cells()) {
        Optional<PlayerId> owner = cell.owner(season);
        if (owner.isPresent()
            && players.find(owner.get()).map(r -> r.archivedThrough() < season).orElse(true)) {
          var _ = renderer.render(owner.get(), season);
        }
      }
    }
  }

  /** Forgets what a cell drew, so the next tick draws it again. */
  public void forget(HallService.CellRef ref) {
    drawn.remove(ref.key());
  }

  // Snapshots

  /** A player leaves: they are kept as they are now, for their cell while they're away. */
  public void left(PlayerId player) {
    if (owns(player)) {
      take(player);
      drawn.clear();
    }
  }

  /** A player is archived into their cell: their live snapshot goes. */
  public void archived(PlayerId player) {
    if (snapshots.remove(player.uuid()) != null) {
      var _ =
          writer.submit(() -> {
            Files.deleteIfExists(dir.resolve(player.uuid() + ".json"));
            return Boolean.TRUE;
          });
    }
  }

  private boolean owns(PlayerId player) {
    return hall.seasonState()
        .flatMap(s -> hall.cellOf(player, s.season()))
        .map(this::live)
        .orElse(false);
  }

  private void saveOnline() {
    for (PlayerRef online : platform.players().online()) {
      if (owns(online.id())) {
        take(online.id());
      }
    }
  }

  private void take(PlayerId player) {
    InventorySnapshot inventory = platform.inventories().snapshot(player);
    Snapshot snapshot =
        new Snapshot(
            clock.instant(),
            gear(inventory, platform.players().heldSlot(player)),
            inventory.storage(),
            inventory.armour(),
            inventory.offHand());
    snapshots.put(player.uuid(), snapshot);
    String json = toJson(snapshot);
    var _ =
        writer.submit(() -> {
          Files.createDirectories(dir);
          AtomicFiles.write(
              dir.resolve(player.uuid() + ".json"), json.getBytes(StandardCharsets.UTF_8));
          return Boolean.TRUE;
        });
  }

  // The live view

  /** Opens a live cell's view of its owner's inventory, if the viewer may see it. Server thread. */
  public void openView(PlayerId viewer, HallService.CellRef ref) {
    int season = ref.gallery().season();
    PlayerId owner = ref.cell().owner(season).orElseThrow();
    Messages messages = config.get().messages();
    if (!mayView(viewer, owner, season)) {
      platform
          .players()
          .sendMessage(viewer, messages.get("hof.live.no-view", "name", hall.nameOf(owner)));
      return;
    }
    boolean online = platform.players().find(owner).isPresent();
    List<Optional<NeutralItem>> items = new ArrayList<>();
    Message label;
    if (online) {
      InventorySnapshot inventory = platform.inventories().snapshot(owner);
      items.addAll(inventory.storage());
      items.addAll(inventory.armour());
      items.add(inventory.offHand());
      label = messages.get("hof.live.view-now");
    } else {
      Snapshot seen = snapshots.get(owner.uuid());
      if (seen == null) {
        platform
            .players()
            .sendMessage(viewer, messages.get("hof.live.nothing-seen", "name", hall.nameOf(owner)));
        return;
      }
      items.addAll(seen.storage());
      items.addAll(seen.armour());
      items.add(seen.offHand());
      label =
          messages.get(
              "hof.live.view-left",
              "ago",
              HumanTime.roughly(messages, Duration.between(seen.at(), clock.instant())));
    }
    List<Optional<NeutralItem>> page =
        items.subList(0, Math.min(items.size(), PagedView.PAGE_SIZE));
    PagedView view =
        new PagedView(
            messages.get("hof.live.view-title", "name", hall.nameOf(owner)),
            List.of(page),
            messages.get("view.previous"),
            messages.get("view.next"),
            List.of(label));
    platform.menus().openPaged(viewer, view, 0);
  }

  /** Whether a viewer may open an owner's live view. */
  boolean mayView(PlayerId viewer, PlayerId owner, int season) {
    boolean admin = platform.permissions().has(viewer, HallCommands.PERMISSION_ADMIN);
    boolean self = viewer.equals(owner);
    if (platform.players().find(owner).isPresent() && away(owner) && !self && !admin) {
      return false;
    }
    if (off.getOrDefault(owner.uuid(), Set.of()).contains(Part.INVENTORY)) {
      return self || admin;
    }
    return switch (config.get().config().hof().live().inventory()) {
      case EVERYONE -> true;
      case PLAYERS ->
          self || admin || players.find(viewer).map(r -> r.played(season)).orElse(false);
      case OWNER -> self || admin;
      case NOBODY -> false;
    };
  }

  // Privacy

  /** {@code /hof privacy [figure|inventory|online] [on|off]}, for every player. */
  public com.petepeterepeat.seasons.core.command.CommandNode root() {
    return com.petepeterepeat.seasons.core.command.CommandNode.literal("hof")
        .then(
            com.petepeterepeat.seasons.core.command.CommandNode.literal("privacy")
                .executes(this::privacy)
                .then(
                    com.petepeterepeat.seasons.core.command.CommandNode.argument(
                            "part", com.petepeterepeat.seasons.core.command.ArgumentType.word())
                        .suggests((source, typed) -> List.of("figure", "inventory", "online"))
                        .then(
                            com.petepeterepeat.seasons.core.command.CommandNode.argument(
                                    "shown",
                                    com.petepeterepeat.seasons.core.command.ArgumentType.word())
                                .suggests((source, typed) -> List.of("on", "off"))
                                .executes(this::privacy))))
        .build();
  }

  void privacy(
      com.petepeterepeat.seasons.core.command.CommandSource source,
      com.petepeterepeat.seasons.core.command.Arguments arguments) {
    Messages messages = config.get().messages();
    if (source.player().isEmpty()) {
      source.reply(messages.get("hof.player-only"));
      return;
    }
    PlayerId player = source.player().get();
    Optional<String> part = arguments.optionalString("part");
    if (part.isPresent()) {
      Optional<Part> which = Part.of(part.get());
      String word = arguments.optionalString("shown").orElse("").toLowerCase(Locale.ROOT);
      if (which.isEmpty() || !(word.equals("on") || word.equals("off"))) {
        source.reply(messages.get("hof.live.privacy-usage"));
        return;
      }
      set(player, which.get(), word.equals("on"));
    }
    Set<Part> hidden = off(player);
    SeasonsConfig.Hof.Live settings = config.get().config().hof().live();
    source.reply(
        messages.get(
            "hof.live.privacy",
            "figure",
            state(
                messages,
                hidden.contains(Part.FIGURE),
                settings.figure() == SeasonsConfig.Hof.Audience.EVERYONE),
            "inventory",
            state(
                messages,
                hidden.contains(Part.INVENTORY),
                settings.inventory() != SeasonsConfig.Hof.Audience.NOBODY),
            "online",
            state(
                messages,
                hidden.contains(Part.ONLINE),
                settings.online() == SeasonsConfig.Hof.Audience.EVERYONE)));
  }

  private static String state(Messages messages, boolean turnedOff, boolean allowed) {
    return messages.text(
        turnedOff ? "hof.live.hidden" : allowed ? "hof.live.shown" : "hof.live.server-hidden");
  }

  /** The parts a player has turned off. */
  public Set<Part> off(PlayerId player) {
    Set<Part> parts = off.get(player.uuid());
    return parts == null ? Set.of() : Set.copyOf(parts);
  }

  /** Turns a part of a player's live cell off, or back on (as the setting has it). */
  public void set(PlayerId player, Part part, boolean shown) {
    Set<Part> parts = EnumSet.noneOf(Part.class);
    parts.addAll(off(player));
    if (shown) {
      parts.remove(part);
    } else {
      parts.add(part);
    }
    if (parts.isEmpty()) {
      off.remove(player.uuid());
    } else {
      off.put(player.uuid(), parts);
    }
    drawn.clear();
    savePrivacy();
  }

  private void savePrivacy() {
    Properties p = new Properties();
    off.forEach((uuid, parts) ->
        p.setProperty(
            uuid.toString(),
            parts.stream().map(Part::id).sorted().collect(Collectors.joining(","))));
    var _ =
        writer.submit(() -> {
          Files.createDirectories(dir);
          java.io.StringWriter out = new java.io.StringWriter();
          p.store(out, "Parts of their live cell each player turned off (/hof privacy)");
          AtomicFiles.write(
              dir.resolve("privacy.properties"), out.toString().getBytes(StandardCharsets.UTF_8));
          return Boolean.TRUE;
        });
  }

  private void load() {
    Path privacy = dir.resolve("privacy.properties");
    if (Files.exists(privacy)) {
      try {
        Properties p = new Properties();
        p.load(new StringReader(Files.readString(privacy, StandardCharsets.UTF_8)));
        for (String key : p.stringPropertyNames()) {
          Set<Part> parts = EnumSet.noneOf(Part.class);
          for (String word : p.getProperty(key).split(",", -1)) {
            Part.of(word.strip()).ifPresent(parts::add);
          }
          if (!parts.isEmpty()) {
            off.put(UUID.fromString(key), parts);
          }
        }
      } catch (IOException | IllegalArgumentException e) {
        LOG.warn("Can't read {}; live cells show what the settings allow", privacy, e);
      }
    }
    if (!Files.isDirectory(dir)) {
      return;
    }
    try (var files = Files.list(dir)) {
      for (Path file : files.filter(f -> f.toString().endsWith(".json")).toList()) {
        try {
          String name = file.getFileName().toString();
          UUID uuid = UUID.fromString(name.substring(0, name.length() - ".json".length()));
          snapshots.put(uuid, fromJson(Files.readString(file, StandardCharsets.UTF_8)));
        } catch (IOException | RuntimeException e) {
          LOG.warn("Can't read the live snapshot {}", file, e);
        }
      }
    } catch (IOException e) {
      LOG.warn("Can't list {}", dir, e);
    }
  }

  private static final Gson GSON = new Gson();

  static String toJson(Snapshot s) {
    JsonObject o = new JsonObject();
    o.addProperty("at", s.at().toString());
    o.add("gear", items(s.gear()));
    o.add("storage", items(s.storage()));
    o.add("armour", items(s.armour()));
    o.add("offHand", item(s.offHand()));
    return GSON.toJson(o);
  }

  static Snapshot fromJson(String text) {
    JsonObject o = JsonParser.parseString(text).getAsJsonObject();
    return new Snapshot(
        Instant.parse(o.get("at").getAsString()),
        items(o.getAsJsonArray("gear")),
        items(o.getAsJsonArray("storage")),
        items(o.getAsJsonArray("armour")),
        item(o.get("offHand")));
  }

  private static JsonArray items(List<Optional<NeutralItem>> items) {
    JsonArray a = new JsonArray();
    items.forEach(i -> a.add(item(i)));
    return a;
  }

  private static JsonElement item(Optional<NeutralItem> item) {
    return item.<JsonElement>map(
            i -> new com.google.gson.JsonPrimitive(Base64.getEncoder().encodeToString(i.nbt())))
        .orElse(JsonNull.INSTANCE);
  }

  private static List<Optional<NeutralItem>> items(JsonArray a) {
    List<Optional<NeutralItem>> out = new ArrayList<>();
    a.forEach(e -> out.add(item(e)));
    return out;
  }

  private static Optional<NeutralItem> item(JsonElement e) {
    return e == null || e.isJsonNull()
        ? Optional.empty()
        : Optional.of(new NeutralItem(Base64.getDecoder().decode(e.getAsString())));
  }

  private static String hash(List<Optional<NeutralItem>> items) {
    MessageDigest digest;
    try {
      digest = MessageDigest.getInstance("SHA-256");
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
    for (Optional<NeutralItem> item : items) {
      item.ifPresentOrElse(i -> digest.update(i.nbt()), () -> digest.update((byte) 0));
      digest.update((byte) '|');
    }
    return HexFormat.of().formatHex(digest.digest()).substring(0, 16);
  }
}
