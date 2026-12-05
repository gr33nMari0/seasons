// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.zone;

import com.petepeterepeat.seasons.core.command.ArgumentType;
import com.petepeterepeat.seasons.core.command.Arguments;
import com.petepeterepeat.seasons.core.command.CommandNode;
import com.petepeterepeat.seasons.core.command.CommandSource;
import com.petepeterepeat.seasons.core.command.Positions;
import com.petepeterepeat.seasons.core.command.Words;
import com.petepeterepeat.seasons.core.config.ConfigEdits;
import com.petepeterepeat.seasons.core.config.ConfigHolder;
import com.petepeterepeat.seasons.core.config.ConfigLoader;
import com.petepeterepeat.seasons.core.config.Durations;
import com.petepeterepeat.seasons.core.config.SeasonFile;
import com.petepeterepeat.seasons.core.config.SeasonFiles;
import com.petepeterepeat.seasons.core.config.ZonedTimes;
import com.petepeterepeat.seasons.core.hall.Bounds;
import com.petepeterepeat.seasons.core.message.Messages;
import com.petepeterepeat.seasons.core.port.Platform;
import com.petepeterepeat.seasons.core.port.PlayerId;
import com.petepeterepeat.seasons.core.port.Position;
import com.petepeterepeat.seasons.core.season.HumanTime;
import com.petepeterepeat.seasons.core.season.SeasonService;
import com.petepeterepeat.seasons.core.season.Transition;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.Function;

/**
 * {@code /season zone}, {@code /season unlock} and {@code /season lock}. Zone edits go to the
 * season file zone commands edit (see {@link Zones#editingSeason}) through {@link ConfigEdits}, so
 * the edit is in force at once and audited as a config change: the path, the old value, the new one
 * and who.
 */
public final class ZoneCommands {
  /** Permission for the zone commands, with the other config commands. */
  public static final String PERMISSION_CONFIG = "seasons.admin.config";

  /** Permission for unlocking and locking, with the other season commands. */
  public static final String PERMISSION_SEASON = "seasons.admin.season";

  private static final String OVERWORLD = "minecraft:overworld";
  private static final String REPLACE = "--replace";
  private static final String NOW = "--now";
  private static final String COUNTDOWN = "--countdown";
  private static final String CANCEL = "--cancel";
  private static final String IN = "--in";
  private static final String MIN_Y = "--min-y";
  private static final String MAX_Y = "--max-y";

  private final Platform platform;
  private final ConfigHolder config;
  private final ConfigLoader loader;
  private final ConfigEdits edits;
  private final SeasonService seasons;
  private final Zones zones;
  private final Path backups;
  private final Function<PlayerId, Optional<Bounds>> selection;
  private final ZoneDrafts drafts;

  /**
   * @param drafts zones drawn and not confirmed yet
   * @param backups {@code <world>/seasons/backups}
   * @param selection a player's complete wand selection, which {@code box} and {@code outside box}
   *     take when given no corners (questions 229)
   */
  public ZoneCommands(
      Platform platform,
      ConfigHolder config,
      ConfigLoader loader,
      ConfigEdits edits,
      SeasonService seasons,
      Zones zones,
      Path backups,
      Function<PlayerId, Optional<Bounds>> selection,
      ZoneDrafts drafts) {
    this.drafts = drafts;
    this.platform = platform;
    this.selection = selection;
    this.config = config;
    this.loader = loader;
    this.edits = edits;
    this.seasons = seasons;
    this.zones = zones;
    this.backups = backups;
  }

  /** The nodes under {@code /season}: zone, unlock and lock. */
  public List<CommandNode> nodes() {
    return List.of(
        CommandNode.literal("zone")
            .permission(PERMISSION_CONFIG)
            .then(
                CommandNode.literal("add")
                    .then(
                        CommandNode.argument("id", ArgumentType.word())
                            .then(
                                CommandNode.argument("shape", ArgumentType.greedy())
                                    .executes(this::add))))
            .then(
                CommandNode.literal("draw")
                    .then(
                        CommandNode.argument("id", ArgumentType.word())
                            .executes(this::draw)
                            .then(
                                CommandNode.argument("options", ArgumentType.greedy())
                                    .suggests((s, t) -> List.of(MIN_Y, MAX_Y, REPLACE))
                                    .executes(this::draw))))
            .then(
                CommandNode.literal("corner")
                    .executes(this::corner)
                    .then(CommandNode.argument("at", ArgumentType.greedy()).executes(this::corner)))
            .then(CommandNode.literal("back").executes(this::back))
            .then(CommandNode.literal("done").executes(this::done))
            .then(
                CommandNode.literal("confirm")
                    .executes(this::confirm)
                    .then(
                        CommandNode.argument("draft", ArgumentType.word()).executes(this::confirm)))
            .then(
                CommandNode.literal("discard")
                    .executes(this::discard)
                    .then(
                        CommandNode.argument("draft", ArgumentType.word()).executes(this::discard)))
            .then(
                CommandNode.literal("suggest")
                    .then(
                        CommandNode.argument("id", ArgumentType.word())
                            .executes(this::suggest)
                            .then(
                                CommandNode.argument("options", ArgumentType.greedy())
                                    .suggests(
                                        (s, t) -> List.of("--polygon", "--margin", "--inhabited"))
                                    .executes(this::suggest))))
            .then(
                CommandNode.literal("code")
                    .then(CommandNode.argument("id", ArgumentType.word()).executes(this::code)))
            .then(
                CommandNode.literal("paste")
                    .then(
                        CommandNode.argument("id", ArgumentType.word())
                            .then(
                                CommandNode.argument("code", ArgumentType.greedy())
                                    .executes(this::paste))))
            .then(
                CommandNode.literal("group")
                    .then(
                        CommandNode.argument("id", ArgumentType.word())
                            .then(
                                CommandNode.argument("group", ArgumentType.word())
                                    .executes(this::group))))
            .then(
                CommandNode.literal("mode")
                    .then(
                        CommandNode.argument("id", ArgumentType.word())
                            .then(
                                CommandNode.argument("mode", ArgumentType.word())
                                    .executes(this::mode))))
            .then(
                CommandNode.literal("after")
                    .then(
                        CommandNode.argument("id", ArgumentType.word())
                            .then(
                                CommandNode.argument("mode", ArgumentType.word())
                                    .executes(this::after))))
            .then(
                CommandNode.literal("until")
                    .then(
                        CommandNode.argument("id", ArgumentType.word())
                            .then(
                                CommandNode.argument("condition", ArgumentType.greedy())
                                    .suggests((s, t) ->
                                        List.of(
                                            "manual",
                                            "homecoming",
                                            "dragon",
                                            "dragon 15m",
                                            "date",
                                            "after",
                                            "players-in-end"))
                                    .executes(this::until))))
            .then(
                CommandNode.literal("message")
                    .then(
                        CommandNode.argument("id", ArgumentType.word())
                            .then(
                                CommandNode.argument("text", ArgumentType.greedy())
                                    .executes(this::message))))
            .then(
                CommandNode.literal("remove")
                    .then(CommandNode.argument("id", ArgumentType.word()).executes(this::remove)))
            .then(CommandNode.literal("list").executes(this::list))
            .then(
                CommandNode.literal("info")
                    .then(CommandNode.argument("id", ArgumentType.word()).executes(this::info)))
            .build(),
        CommandNode.literal("unlock")
            .permission(PERMISSION_SEASON)
            .then(
                CommandNode.argument("target", ArgumentType.word())
                    .executes(this::unlock)
                    .then(
                        CommandNode.argument("options", ArgumentType.greedy())
                            .suggests((s, t) -> List.of(COUNTDOWN + " 10s", NOW, CANCEL))
                            .executes(this::unlock)))
            .build(),
        CommandNode.literal("lock")
            .permission(PERMISSION_SEASON)
            .then(CommandNode.argument("zone", ArgumentType.word()).executes(this::lock))
            .build());
  }

  // Adding

  void add(CommandSource source, Arguments arguments) {
    Messages messages = messages();
    OptionalInt season = zones.editingSeason();
    if (season.isEmpty()) {
      source.reply(messages.get("zone.no-season"));
      return;
    }
    String id = arguments.string("id");
    if (!Zone.validId(id)) {
      source.reply(messages.get("zone.bad-id"));
      return;
    }
    if (file(season.getAsInt())
        .map(f -> f.zones().values().stream().anyMatch(z -> z.group().equals(Optional.of(id))))
        .orElse(false)) {
      source.reply(messages.get("zone.group-name", "id", id));
      return;
    }
    List<String> typed = new java.util.ArrayList<>(Words.of(arguments.string("shape")));
    // --replace redraws a zone's shape, keeping its modes (questions 269).
    boolean replace = typed.remove(REPLACE);
    // --now writes it at once, as before drafts (M11 plan, Z2).
    boolean now = typed.remove(NOW);
    // --in names the dimension, for a zone drawn from somewhere else, such as the End's (1.7.0).
    Optional<String> in = Optional.empty();
    int inAt = typed.indexOf(IN);
    if (inAt >= 0) {
      if (inAt + 1 >= typed.size()) {
        source.reply(messages.get("zone.bad-in"));
        return;
      }
      String named = typed.get(inAt + 1);
      String dimensionId = named.contains(":") ? named : "minecraft:" + named;
      if (!platform.world().dimensionExists(dimensionId)) {
        source.reply(messages.get("zone.no-dimension", "dimension", dimensionId));
        return;
      }
      in = Optional.of(dimensionId);
      typed.remove(inAt + 1);
      typed.remove(inAt);
    }
    Optional<Zone> before = file(season.getAsInt()).map(f -> f.zones().get(id));
    if (before.isPresent() && !replace) {
      source.reply(messages.get("zone.exists", "id", id));
      return;
    }
    if (typed.isEmpty()) {
      source.reply(messages.get("zone.bad-shape"));
      return;
    }
    List<String> words = List.copyOf(typed);
    String dimension =
        source.player().map(p -> platform.players().position(p).dimension()).orElse(OVERWORLD);
    Optional<Bounds> selected = source.player().flatMap(selection);
    Optional<ZoneShape> shape;
    switch (words.getFirst()) {
      case "cylinder" -> {
        if (source.player().isEmpty()) {
          source.reply(messages.get("zone.player-only"));
          return;
        }
        shape = cylinder(platform.players().position(source.player().get()), words);
      }
      case "box" -> {
        if (words.size() == 1 || (words.size() == 2 && words.get(1).equals(Positions.SELECTION))) {
          if (selected.isEmpty()) {
            source.reply(messages.get("zone.box-corners", "id", id));
            return;
          }
          Bounds b = selected.get();
          dimension = b.dimension();
          shape =
              Optional.of(
                  ZoneShape.Box.between(
                      b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ()));
        } else {
          shape = box(words, source.player().map(p -> platform.players().position(p)), dimension);
        }
      }
      case "outside" -> {
        if (words.size() >= 2 && words.get(1).equals("circle")) {
          if (source.player().isEmpty()) {
            source.reply(messages.get("zone.player-only"));
            return;
          }
          shape = outsideCircle(platform.players().position(source.player().get()), words);
        } else if ((words.size() == 2 && words.get(1).equals("box"))
            || (words.size() == 3
                && words.get(1).equals("box")
                && words.get(2).equals(Positions.SELECTION))) {
          if (selected.isEmpty()) {
            source.reply(messages.get("zone.outside-corners", "id", id));
            return;
          }
          Bounds b = selected.get();
          dimension = b.dimension();
          shape = Optional.of(ZoneShape.OutsideBox.between(b.minX(), b.minZ(), b.maxX(), b.maxZ()));
        } else {
          shape = outsideBox(words, source.player().map(p -> platform.players().position(p)));
        }
      }
      case "y-above", "y-below" -> shape = height(words);
      case "polygon" -> {
        Optional<Corners> corners = polygon(source, words, dimension);
        if (corners.isEmpty()) {
          return;
        }
        shape = Optional.of(corners.get().shape());
        dimension = corners.get().dimension();
      }
      case "union", "difference" -> {
        Optional<Made> made = made(source, words);
        if (made.isEmpty()) {
          return;
        }
        shape = Optional.of(made.get().shape());
        dimension = made.get().dimension();
      }
      default -> shape = Optional.empty();
    }
    if (shape.isEmpty()) {
      source.reply(messages.get("zone.bad-shape"));
      return;
    }
    offer(source, id, in.orElse(dimension), shape.get(), now);
  }

  /**
   * A shape for a zone: drafted, or with {@code now} written at once, keeping an old one's modes.
   */
  private void offer(
      CommandSource source, String id, String dimension, ZoneShape shape, boolean now) {
    int season = zones.editingSeason().orElseThrow();
    Optional<Zone> before = file(season).map(f -> f.zones().get(id));
    Zone zone =
        before
            .map(old ->
                new Zone(
                    id,
                    dimension,
                    shape,
                    old.mode(),
                    old.lockedUntil(),
                    old.afterUnlock(),
                    old.exempt(),
                    old.message(),
                    old.group()))
            .orElseGet(() -> Zone.drawn(id, dimension, shape));
    if (now) {
      if (clear(source, zone, season)) {
        write(source, zone, before, season);
      }
      return;
    }
    drafts.put(source.player(), zone);
    source.reply(
        messages()
            .get(
                before.isPresent() ? "zone.draft.changed" : "zone.draft.made",
                "id",
                id,
                "shape",
                describe(shape),
                "dimension",
                dimension));
    covers(source, zone, season);
    source.reply(messages().get("zone.draft.next", "id", id));
  }

  /** What a zone's shape covers: how much ground, and anything in it that matters. */
  private void covers(CommandSource source, Zone zone, int season) {
    Messages messages = messages();
    zone.shape()
        .area()
        .ifPresent(area ->
            source.reply(
                messages.get(
                    "zone.draft.area", "area", String.format(java.util.Locale.ROOT, "%,d", area))));
    List<String> inside = new java.util.ArrayList<>();
    Optional<SeasonFile> file = file(season);
    file.flatMap(SeasonFile::spawn)
        .filter(zone::contains)
        .ifPresent(at ->
            inside.add(messages.text("zone.draft.spawn", "season", Integer.toString(season))));
    file.map(SeasonFile::spawnCandidates)
        .orElse(Map.of())
        .forEach((name, at) -> {
          if (zone.contains(at)) {
            inside.add(messages.text("zone.draft.candidate", "name", name));
          }
        });
    boolean hall =
        java.util.stream.Stream.concat(
                config.get().hall().hub().stream(),
                config.get().allGalleries().stream().flatMap(g -> g.bounds().stream()))
            .anyMatch(b ->
                b.dimension().equals(zone.dimension())
                    && zone.shape().reaches(b.minX(), b.minZ(), b.maxX(), b.maxZ()));
    if (hall) {
      inside.add(messages.text("zone.draft.hall"));
    }
    source.reply(
        inside.isEmpty()
            ? messages.get("zone.draft.covers-none")
            : messages.get("zone.draft.covers", "what", String.join(", ", inside)));
  }

  /** Whether a zone holds neither the season's spawn nor a candidate; if it does, says so. */
  private boolean clear(CommandSource source, Zone zone, int season) {
    Messages messages = messages();
    Optional<Position> spawn = file(season).flatMap(SeasonFile::spawn);
    if (spawn.isPresent() && zone.contains(spawn.get())) {
      Position at = spawn.get();
      source.reply(
          messages.get(
              "zone.around-spawn",
              "season",
              Integer.toString(season),
              "x",
              Integer.toString(at.blockX()),
              "y",
              Integer.toString(at.blockY()),
              "z",
              Integer.toString(at.blockZ())));
      return false;
    }
    Optional<Map.Entry<String, Position>> candidate =
        file(season).flatMap(f -> f.candidateIn(zone));
    if (candidate.isPresent()) {
      Position at = candidate.get().getValue();
      source.reply(
          messages.get(
              "zone.around-candidate",
              "season",
              Integer.toString(season),
              "name",
              candidate.get().getKey(),
              "x",
              Integer.toString(at.blockX()),
              "y",
              Integer.toString(at.blockY()),
              "z",
              Integer.toString(at.blockZ())));
      return false;
    }
    return true;
  }

  private void write(CommandSource source, Zone zone, Optional<Zone> before, int number) {
    edit(
        source,
        number,
        new Change("zones." + zone.id(), before.map(this::summary).orElse(NONE), summary(zone)),
        file -> SeasonFiles.writeZone(file, backups, number, zone),
        () -> {
          drafts.remove(zone.id());
          source.reply(
              messages()
                  .get(
                      before.isPresent() ? "zone.replaced" : "zone.added",
                      "id",
                      zone.id(),
                      "shape",
                      describe(zone.shape()),
                      "dimension",
                      zone.dimension(),
                      "mode",
                      zone.mode().id(),
                      "after",
                      zone.afterUnlock().id()));
        });
  }

  // Drafts (M11 plan, Z2)

  /** Whether a zone may be drawn under this id now; if not, says why. */
  private boolean drawable(CommandSource source, String id, boolean replace) {
    Messages messages = messages();
    OptionalInt season = zones.editingSeason();
    if (season.isEmpty()) {
      source.reply(messages.get("zone.no-season"));
      return false;
    }
    if (!Zone.validId(id)) {
      source.reply(messages.get("zone.bad-id"));
      return false;
    }
    Map<String, Zone> there = file(season.getAsInt()).map(SeasonFile::zones).orElse(Map.of());
    if (there.containsKey(id) && !replace) {
      source.reply(messages.get("zone.exists", "id", id));
      return false;
    }
    if (there.values().stream().anyMatch(z -> z.group().equals(Optional.of(id)))) {
      source.reply(messages.get("zone.group-name", "id", id));
      return false;
    }
    return true;
  }

  /** {@code zone draw <id> [--min-y y] [--max-y y] [--replace]}: starts walking an outline. */
  void draw(CommandSource source, Arguments arguments) {
    if (source.player().isEmpty()) {
      source.reply(messages().get("zone.player-only"));
      return;
    }
    String id = arguments.string("id");
    List<String> words =
        new java.util.ArrayList<>(Words.of(arguments.optionalString("options").orElse("")));
    boolean replace = words.remove(REPLACE);
    Optional<OptionalInt[]> heights = heights(words);
    if (heights.isEmpty() || !words.isEmpty()) {
      source.reply(messages().get("zone.bad-shape"));
      return;
    }
    if (!drawable(source, id, replace)) {
      return;
    }
    PlayerId player = source.player().get();
    drafts.begin(
        player,
        new ZoneDrafts.Walk(
            id,
            platform.players().position(player).dimension(),
            List.of(),
            heights.get()[0],
            heights.get()[1],
            replace));
    source.reply(messages().get("zone.draw.begun", "id", id));
  }

  /** Takes {@code --min-y} and {@code --max-y} out of some words; empty if one is no number. */
  private static Optional<OptionalInt[]> heights(List<String> words) {
    OptionalInt[] heights = {OptionalInt.empty(), OptionalInt.empty()};
    for (int i = 0; i < 2; i++) {
      int at = words.indexOf(i == 0 ? MIN_Y : MAX_Y);
      if (at < 0) {
        continue;
      }
      if (at + 1 >= words.size()) {
        return Optional.empty();
      }
      try {
        heights[i] = OptionalInt.of(Integer.parseInt(words.get(at + 1)));
      } catch (NumberFormatException e) {
        return Optional.empty();
      }
      words.remove(at + 1);
      words.remove(at);
    }
    return Optional.of(heights);
  }

  /** {@code zone corner [x z]}: the next corner of the outline being walked. */
  void corner(CommandSource source, Arguments arguments) {
    if (source.player().isEmpty()) {
      source.reply(messages().get("zone.player-only"));
      return;
    }
    PlayerId player = source.player().get();
    Optional<ZoneDrafts.Walk> walk = drafts.walk(player);
    if (walk.isEmpty()) {
      source.reply(messages().get("zone.draw.none"));
      return;
    }
    Position at = platform.players().position(player);
    Optional<String> typed = arguments.optionalString("at").filter(t -> !t.isBlank());
    if (typed.isPresent()) {
      List<String> words = Words.of(typed.get());
      try {
        if (words.size() != 2) {
          throw new IllegalArgumentException("x and z");
        }
        at =
            Position.of(
                at.dimension(),
                flat(words.get(0), Optional.of(at), true),
                at.y(),
                flat(words.get(1), Optional.of(at), false));
      } catch (IllegalArgumentException e) {
        source.reply(messages().get("zone.draw.bad-corner"));
        return;
      }
    }
    addCorner(source, player, at);
  }

  /** Adds a corner, from the command or the wand, and says so. */
  public void addCorner(CommandSource source, PlayerId player, Position at) {
    Optional<ZoneDrafts.Walk> next = drafts.corner(player, at);
    if (next.isEmpty()) {
      source.reply(
          messages()
              .get(
                  drafts.walk(player).isEmpty() ? "zone.draw.none" : "zone.draw.no-more",
                  "max",
                  Integer.toString(ZoneShape.MAX_CORNERS)));
      return;
    }
    source.reply(
        messages()
            .get(
                "zone.draw.corner",
                "n",
                Integer.toString(next.get().corners().size()),
                "x",
                Integer.toString(at.blockX()),
                "z",
                Integer.toString(at.blockZ())));
  }

  /** {@code zone back}: takes the last corner away. */
  void back(CommandSource source, Arguments arguments) {
    Optional<ZoneDrafts.Walk> walk = source.player().flatMap(drafts::back);
    source.reply(
        walk.isEmpty()
            ? messages().get("zone.draw.none")
            : messages().get("zone.draw.back", "n", Integer.toString(walk.get().corners().size())));
  }

  /** {@code zone done}: closes the outline being walked into a draft. */
  void done(CommandSource source, Arguments arguments) {
    Optional<ZoneDrafts.Walk> walk = source.player().flatMap(drafts::walk);
    if (walk.isEmpty()) {
      source.reply(messages().get("zone.draw.none"));
      return;
    }
    if (walk.get().corners().size() < 3) {
      source.reply(messages().get("zone.draw.few"));
      return;
    }
    if (!drawable(source, walk.get().id(), walk.get().replace())) {
      return;
    }
    ZoneShape shape;
    try {
      shape = new ZoneShape.Polygon(walk.get().corners(), walk.get().minY(), walk.get().maxY());
    } catch (IllegalArgumentException e) {
      source.reply(messages().get("zone.bad-shape"));
      return;
    }
    var _ = drafts.finish(source.player().orElseThrow());
    offer(source, walk.get().id(), walk.get().dimension(), shape, false);
  }

  private Optional<Zone> draft(CommandSource source, Arguments arguments) {
    Optional<String> id =
        arguments.optionalString("draft").or(() -> drafts.latest(source.player()));
    Optional<Zone> draft = id.flatMap(drafts::find);
    if (draft.isEmpty()) {
      source.reply(
          id.isEmpty()
              ? messages().get("zone.draft.none")
              : messages().get("zone.draft.unknown", "id", id.get()));
    }
    return draft;
  }

  /** {@code zone confirm [id]}: writes a draft into the season file. */
  void confirm(CommandSource source, Arguments arguments) {
    Optional<Zone> draft = draft(source, arguments);
    OptionalInt season = zones.editingSeason();
    if (draft.isEmpty()) {
      return;
    }
    if (season.isEmpty()) {
      source.reply(messages().get("zone.no-season"));
      return;
    }
    Zone zone = draft.get();
    Optional<Zone> before = file(season.getAsInt()).map(f -> f.zones().get(zone.id()));
    if (clear(source, zone, season.getAsInt())) {
      write(source, zone, before, season.getAsInt());
    }
  }

  /** {@code zone discard [id]}: drops a draft, or the outline being walked. */
  void discard(CommandSource source, Arguments arguments) {
    if (arguments.optionalString("draft").isEmpty()
        && source.player().flatMap(drafts::finish).isPresent()) {
      source.reply(messages().get("zone.draw.dropped"));
      return;
    }
    draft(source, arguments)
        .ifPresent(zone -> {
          drafts.remove(zone.id());
          source.reply(messages().get("zone.draft.discarded", "id", zone.id()));
        });
  }

  /** A shape made of other zones' or drafts'. */
  private record Made(String dimension, ZoneShape shape) {}

  /** {@code union <zone> <zone>…} or {@code difference <zone>… minus <zone>…}. */
  private Optional<Made> made(CommandSource source, List<String> words) {
    boolean union = words.getFirst().equals("union");
    List<ZoneShape> of = new java.util.ArrayList<>();
    List<ZoneShape> minus = new java.util.ArrayList<>();
    Optional<String> dimension = Optional.empty();
    boolean after = false;
    for (String word : words.subList(1, words.size())) {
      if (!union && word.equals("minus")) {
        after = true;
        continue;
      }
      Optional<Zone> zone = drafts.find(word).or(() -> zones.editingZone(word));
      if (zone.isEmpty()) {
        source.reply(messages().get("zone.unknown", "id", word));
        return Optional.empty();
      }
      if (dimension.isPresent() && !dimension.get().equals(zone.get().dimension())) {
        source.reply(messages().get("zone.other-dimension", "id", word));
        return Optional.empty();
      }
      dimension = Optional.of(zone.get().dimension());
      (after ? minus : of).add(zone.get().shape());
    }
    try {
      if (dimension.isEmpty()) {
        throw new IllegalArgumentException("no zones");
      }
      return Optional.of(
          new Made(
              dimension.get(),
              union ? new ZoneShape.Union(of) : new ZoneShape.Difference(of, minus)));
    } catch (IllegalArgumentException e) {
      source.reply(messages().get("zone.bad-made"));
      return Optional.empty();
    }
  }

  private record Corners(String dimension, ZoneShape shape) {}

  /**
   * {@code polygon <x> <z> <x> <z>…} or {@code polygon from <point|set/marker>…}, each with {@code
   * --min-y} and {@code --max-y}.
   */
  private Optional<Corners> polygon(CommandSource source, List<String> typed, String here) {
    List<String> words = new java.util.ArrayList<>(typed.subList(1, typed.size()));
    Optional<OptionalInt[]> heights = heights(words);
    if (heights.isEmpty()) {
      source.reply(messages().get("zone.bad-shape"));
      return Optional.empty();
    }
    List<ZoneShape.Corner> corners = new java.util.ArrayList<>();
    String dimension = here;
    try {
      if (!words.isEmpty() && words.getFirst().equals("from")) {
        for (int i = 1; i < words.size(); i++) {
          Optional<Position> at = named(words.get(i));
          if (at.isEmpty()) {
            source.reply(messages().get("zone.no-point", "point", words.get(i)));
            return Optional.empty();
          }
          if (i > 1 && !at.get().dimension().equals(dimension)) {
            source.reply(messages().get("zone.other-dimension", "id", words.get(i)));
            return Optional.empty();
          }
          dimension = at.get().dimension();
          corners.add(new ZoneShape.Corner(at.get().blockX() + 0.5, at.get().blockZ() + 0.5));
        }
      } else {
        Optional<Position> origin = source.player().map(p -> platform.players().position(p));
        if (words.size() % 2 != 0) {
          throw new IllegalArgumentException("x and z for each corner");
        }
        for (int i = 0; i < words.size(); i += 2) {
          corners.add(
              new ZoneShape.Corner(
                  flat(words.get(i), origin, true), flat(words.get(i + 1), origin, false)));
        }
      }
      return Optional.of(
          new Corners(
              dimension, new ZoneShape.Polygon(corners, heights.get()[0], heights.get()[1])));
    } catch (IllegalArgumentException e) {
      source.reply(
          messages().get("zone.bad-polygon", "max", Integer.toString(ZoneShape.MAX_CORNERS)));
      return Optional.empty();
    }
  }

  /** A named point, or a waypoint as {@code set/name}. */
  private Optional<Position> named(String word) {
    Optional<Position> point = config.get().hall().point(word).map(p -> p.at());
    if (point.isPresent()) {
      return point;
    }
    int slash = word.indexOf('/');
    if (slash < 0) {
      return Optional.empty();
    }
    return config
        .get()
        .waypoints()
        .sets()
        .getOrDefault(word.substring(0, slash), List.of())
        .stream()
        .filter(w ->
            com.petepeterepeat.seasons.core.map.Waypoints.key(w.name())
                .equals(
                    com.petepeterepeat.seasons.core.map.Waypoints.key(word.substring(slash + 1))))
        .findFirst()
        .map(w -> w.at());
  }

  // Codes (M11 plan, Z3)

  /** {@code zone code <id>}: a zone's shape as a code to paste elsewhere. */
  void code(CommandSource source, Arguments arguments) {
    String id = arguments.string("id");
    Optional<Zone> zone = drafts.find(id).or(() -> zones.editingZone(id));
    if (zone.isEmpty()) {
      source.reply(messages().get("zone.unknown", "id", id));
      return;
    }
    source.reply(
        messages()
            .get(
                "zone.code",
                "id",
                id,
                "code",
                ZoneCode.write(zone.get().dimension(), zone.get().shape())));
  }

  /** {@code zone paste <id> <code>}: a draft from a code. */
  void paste(CommandSource source, Arguments arguments) {
    String id = arguments.string("id");
    List<String> words = new java.util.ArrayList<>(Words.of(arguments.string("code")));
    boolean replace = words.remove(REPLACE);
    Optional<ZoneCode.Contents> read = ZoneCode.read(String.join("", words));
    if (read.isEmpty()) {
      source.reply(messages().get("zone.bad-code"));
      return;
    }
    if (!platform.world().dimensionExists(read.get().dimension())) {
      source.reply(messages().get("zone.no-dimension", "dimension", read.get().dimension()));
      return;
    }
    if (drawable(source, id, replace)) {
      offer(source, id, read.get().dimension(), read.get().shape(), false);
    }
  }

  /** {@code zone group <id> <group|none>}: zones of one group unlock, lock and announce as one. */
  void group(CommandSource source, Arguments arguments) {
    String id = arguments.string("id");
    String name = arguments.string("group");
    Optional<Zone> zone = zones.editingZone(id);
    if (zone.isEmpty()) {
      source.reply(messages().get("zone.unknown", "id", id));
      return;
    }
    int season = zones.editingSeason().orElseThrow();
    Optional<String> group = name.equals("none") ? Optional.empty() : Optional.of(name);
    if (group.isPresent()
        && (!Zone.validId(name)
            || file(season).map(f -> f.zones().containsKey(name)).orElse(false))) {
      source.reply(messages().get("zone.bad-group", "group", name));
      return;
    }
    Zone changed = zone.get().withGroup(group);
    edit(
        source,
        season,
        new Change("zones." + id + ".group", zone.get().group().orElse(NONE), group.orElse(NONE)),
        file -> SeasonFiles.writeZone(file, backups, season, changed),
        () ->
            source.reply(
                messages()
                    .get(
                        group.isPresent() ? "zone.grouped" : "zone.ungrouped",
                        "id",
                        id,
                        "group",
                        name)));
  }

  // Suggesting (M11 plan, Z4)

  /** How far beyond the explored land a suggestion reaches, by default. */
  private static final int MARGIN = 256;

  /** The most land sampled for {@code --inhabited}, and how many chunks are asked for at once. */
  private static final int MAX_SAMPLED = 4096;

  private static final int AT_ONCE = 4;

  private boolean suggesting;

  /** {@code zone suggest <id> [--polygon] [--margin n] [--inhabited]}: a draft of the old world. */
  public void suggest(CommandSource source, Arguments arguments) {
    String id = arguments.string("id");
    List<String> words =
        new java.util.ArrayList<>(Words.of(arguments.optionalString("options").orElse("")));
    boolean replace = words.remove(REPLACE);
    boolean polygon = words.remove("--polygon");
    boolean inhabited = words.remove("--inhabited");
    Optional<ZoneMode> mode = Optional.empty();
    int modeAt = words.indexOf("--mode");
    if (modeAt >= 0 && modeAt + 1 < words.size()) {
      mode = ZoneMode.of(words.get(modeAt + 1));
      if (mode.isEmpty()) {
        source.reply(messages().get("zone.bad-mode"));
        return;
      }
      words.remove(modeAt + 1);
      words.remove(modeAt);
    }
    Optional<ZoneMode> wanted = mode;
    int margin = MARGIN;
    int at = words.indexOf("--margin");
    if (at >= 0 && at + 1 < words.size()) {
      try {
        margin = Math.clamp(Integer.parseInt(words.get(at + 1)), 0, 10_000);
      } catch (NumberFormatException e) {
        source.reply(messages().get("zone.suggest.usage"));
        return;
      }
      words.remove(at + 1);
      words.remove(at);
    }
    if (!words.isEmpty()) {
      source.reply(messages().get("zone.suggest.usage"));
      return;
    }
    if (!drawable(source, id, replace)) {
      return;
    }
    String dimension =
        source.player().map(p -> platform.players().position(p).dimension()).orElse(OVERWORLD);
    Optional<Path> folder = platform.storage().regionFolder(dimension);
    if (folder.isEmpty() || suggesting) {
      source.reply(messages().get(suggesting ? "zone.suggest.busy" : "zone.suggest.none"));
      return;
    }
    suggesting = true;
    int reach = margin;
    source.reply(messages().get("zone.suggest.looking", "dimension", dimension));
    platform
        .scheduler()
        .runAsync(() -> {
          java.util.Set<ExploredArea.Region> found;
          try {
            found = ExploredArea.joined(ExploredArea.regions(folder.get()));
          } catch (java.io.IOException | RuntimeException e) {
            platform
                .scheduler()
                .runGlobal(() -> {
                  suggesting = false;
                  source.reply(
                      messages()
                          .get("zone.suggest.failed", "error", String.valueOf(e.getMessage())));
                });
            return;
          }
          platform
              .scheduler()
              .runGlobal(() -> {
                if (!inhabited || found.isEmpty() || found.size() > MAX_SAMPLED) {
                  if (inhabited && found.size() > MAX_SAMPLED) {
                    source.reply(messages().get("zone.suggest.too-many"));
                  }
                  suggested(source, id, dimension, found, polygon, reach, wanted);
                  return;
                }
                sample(source, id, dimension, List.copyOf(found), polygon, reach, wanted);
              });
        });
  }

  /** Keeps the regions players have spent time in, asking about a few chunks of each in turn. */
  private void sample(
      CommandSource source,
      String id,
      String dimension,
      List<ExploredArea.Region> regions,
      boolean polygon,
      int margin,
      Optional<ZoneMode> mode) {
    java.util.Set<ExploredArea.Region> kept = new java.util.HashSet<>();
    new Object() {
      int next;

      void run() {
        if (next >= regions.size()) {
          suggested(
              source,
              id,
              dimension,
              kept.isEmpty() ? new java.util.HashSet<>(regions) : ExploredArea.joined(kept),
              polygon,
              margin,
              mode);
          return;
        }
        List<java.util.concurrent.CompletableFuture<Void>> asked = new java.util.ArrayList<>();
        ExploredArea.Region region = regions.get(next++);
        source
            .player()
            .filter(p -> platform.players().find(p).isPresent())
            .ifPresent(p ->
                platform
                    .players()
                    .actionBar(
                        p,
                        messages()
                            .get(
                                "zone.suggest.progress",
                                "done",
                                Integer.toString(next),
                                "all",
                                Integer.toString(regions.size()))));
        int step = ExploredArea.REGION / AT_ONCE;
        for (int i = 0; i < AT_ONCE; i++) {
          Position spot =
              Position.of(
                  dimension,
                  region.x() * ExploredArea.REGION + step / 2 + i * step,
                  64,
                  region.z() * ExploredArea.REGION + step / 2 + ((i * 3) % AT_ONCE) * step);
          asked.add(
              platform
                  .world()
                  .inhabited(spot)
                  .thenAccept(ticks -> {
                    if (ticks > 0) {
                      kept.add(region);
                    }
                  }));
        }
        var _ =
            java.util.concurrent.CompletableFuture.allOf(
                    asked.toArray(java.util.concurrent.CompletableFuture[]::new))
                .whenCompleteAsync((done, failure) -> run(), platform.scheduler()::runGlobal);
      }
    }.run();
  }

  private void suggested(
      CommandSource source,
      String id,
      String dimension,
      java.util.Set<ExploredArea.Region> regions,
      boolean polygon,
      int margin,
      Optional<ZoneMode> mode) {
    suggesting = false;
    Optional<ZoneShape> shape =
        polygon ? ExploredArea.outline(regions, margin) : ExploredArea.circle(regions, margin);
    if (shape.isEmpty()) {
      source.reply(messages().get("zone.suggest.none"));
      return;
    }
    source.reply(messages().get("zone.suggest.found", "count", Integer.toString(regions.size())));
    offer(source, id, dimension, shape.get(), false);
    mode.flatMap(m -> drafts.find(id).map(z -> z.withMode(m)))
        .ifPresent(z -> drafts.put(source.player(), z));
  }

  /** {@code cylinder <radius> [--max-y <y>] [--min-y <y>]}, centred on the block at {@code at}. */
  private static Optional<ZoneShape> cylinder(Position at, List<String> words) {
    if (words.size() < 2 || words.size() % 2 != 0) {
      return Optional.empty();
    }
    try {
      int radius = Integer.parseInt(words.get(1));
      OptionalInt minY = OptionalInt.empty();
      OptionalInt maxY = OptionalInt.empty();
      for (int i = 2; i < words.size(); i += 2) {
        int y = Integer.parseInt(words.get(i + 1));
        switch (words.get(i)) {
          case "--max-y" -> maxY = OptionalInt.of(y);
          case "--min-y" -> minY = OptionalInt.of(y);
          default -> {
            return Optional.empty();
          }
        }
      }
      return Optional.of(new ZoneShape.Cylinder(at.blockX(), at.blockZ(), radius, minY, maxY));
    } catch (IllegalArgumentException e) {
      return Optional.empty();
    }
  }

  /** {@code box <position> <position>}, each typed as questions 264 allows. */
  private static Optional<ZoneShape> box(
      List<String> words, Optional<Position> origin, String dimension) {
    Positions.Read first = Positions.block(words, 1, origin, dimension);
    if (!(first instanceof Positions.Read.Block a)) {
      return Optional.empty();
    }
    Positions.Read second = Positions.block(words, 1 + a.used(), origin, dimension);
    if (!(second instanceof Positions.Read.Block b) || 1 + a.used() + b.used() != words.size()) {
      return Optional.empty();
    }
    Position p = a.block();
    Position q = b.block();
    return Optional.of(
        ZoneShape.Box.between(
            p.blockX(), p.blockY(), p.blockZ(), q.blockX(), q.blockY(), q.blockZ()));
  }

  /** One x or z typed as a number or {@code ~n} relative to the sender. */
  private static int flat(String word, Optional<Position> origin, boolean x) {
    if (word.startsWith("~")) {
      double base = origin.map(o -> x ? o.x() : o.z()).orElseThrow(IllegalArgumentException::new);
      String rest = word.substring(1);
      return (int) Math.floor(base + (rest.isEmpty() ? 0 : Double.parseDouble(rest)));
    }
    return Integer.parseInt(word);
  }

  /** {@code outside circle <radius>}, centred on the block at {@code at}, as a cylinder is. */
  private static Optional<ZoneShape> outsideCircle(Position at, List<String> words) {
    if (words.size() != 3) {
      return Optional.empty();
    }
    try {
      return Optional.of(
          new ZoneShape.OutsideCircle(at.blockX(), at.blockZ(), Integer.parseInt(words.get(2))));
    } catch (IllegalArgumentException e) {
      return Optional.empty();
    }
  }

  /** {@code outside box <x1> <z1> <x2> <z2>}. */
  private static Optional<ZoneShape> outsideBox(List<String> words, Optional<Position> origin) {
    if (words.size() != 6 || !words.get(1).equals("box")) {
      return Optional.empty();
    }
    try {
      int[] c = new int[4];
      for (int i = 0; i < 4; i++) {
        c[i] = flat(words.get(i + 2), origin, i % 2 == 0);
      }
      return Optional.of(ZoneShape.OutsideBox.between(c[0], c[1], c[2], c[3]));
    } catch (IllegalArgumentException e) {
      return Optional.empty();
    }
  }

  /** {@code y-above <y>} or {@code y-below <y>}. */
  private static Optional<ZoneShape> height(List<String> words) {
    if (words.size() != 2) {
      return Optional.empty();
    }
    try {
      int y = Integer.parseInt(words.get(1));
      return Optional.of(
          words.getFirst().equals("y-above") ? new ZoneShape.YAbove(y) : new ZoneShape.YBelow(y));
    } catch (NumberFormatException e) {
      return Optional.empty();
    }
  }

  // Changing

  void mode(CommandSource source, Arguments arguments) {
    Optional<ZoneMode> mode = ZoneMode.of(arguments.string("mode"));
    if (mode.isEmpty()) {
      source.reply(messages().get("zone.bad-mode"));
      return;
    }
    change(
        source,
        arguments.string("id"),
        "mode",
        zone -> zone.mode().id(),
        zone -> zone.withMode(mode.get()),
        "zone.mode",
        mode.get());
  }

  void after(CommandSource source, Arguments arguments) {
    Optional<ZoneMode> mode = ZoneMode.of(arguments.string("mode"));
    if (mode.isEmpty() || (mode.get() != ZoneMode.OFF && mode.get() != ZoneMode.NO_BUILD)) {
      source.reply(messages().get("zone.bad-after"));
      return;
    }
    change(
        source,
        arguments.string("id"),
        "afterUnlock",
        zone -> zone.afterUnlock().id(),
        zone -> zone.withAfterUnlock(mode.get()),
        "zone.after",
        mode.get());
  }

  private void change(
      CommandSource source,
      String id,
      String key,
      java.util.function.Function<Zone, String> value,
      java.util.function.UnaryOperator<Zone> how,
      String doneKey,
      ZoneMode mode) {
    Optional<Zone> zone = zones.editingZone(id);
    if (zone.isEmpty()) {
      source.reply(messages().get("zone.unknown", "id", id));
      return;
    }
    int season = zones.editingSeason().orElseThrow();
    Zone changed = how.apply(zone.get());
    edit(
        source,
        season,
        new Change("zones." + id + "." + key, value.apply(zone.get()), value.apply(changed)),
        file -> SeasonFiles.writeZone(file, backups, season, changed),
        () -> source.reply(messages().get(doneKey, "id", id, "mode", mode.id())));
  }

  void remove(CommandSource source, Arguments arguments) {
    String id = arguments.string("id");
    Optional<Zone> zone = zones.editingZone(id);
    if (zone.isEmpty()) {
      source.reply(messages().get("zone.unknown", "id", id));
      return;
    }
    int season = zones.editingSeason().orElseThrow();
    edit(
        source,
        season,
        new Change("zones." + id, summary(zone.get()), NONE),
        file -> SeasonFiles.removeZone(file, backups, season, id),
        () -> source.reply(messages().get("zone.removed", "id", id)));
  }

  /**
   * The zones of the season being played, if they are in force, and of the season zone commands
   * edit, if that is another.
   */
  void list(CommandSource source, Arguments arguments) {
    Messages messages = messages();
    OptionalInt editing = zones.editingSeason();
    if (editing.isEmpty()) {
      source.reply(messages.get("zone.no-season"));
      return;
    }
    int played = seasons.state().map(s -> s.season()).orElse(editing.getAsInt());
    if (played != editing.getAsInt() && zones.live(played)) {
      list(source, played);
    }
    list(source, editing.getAsInt());
    for (Zone draft : drafts.all()) {
      source.reply(
          messages.get("zone.draft.line", "id", draft.id(), "shape", describe(draft.shape())));
    }
  }

  private void list(CommandSource source, int season) {
    Messages messages = messages();
    String number = Integer.toString(season);
    Map<String, Zone> all = file(season).map(SeasonFile::zones).orElse(Map.of());
    if (all.isEmpty()) {
      source.reply(messages.get("zone.none", "season", number));
      return;
    }
    source.reply(messages.get("zone.header", "season", number));
    for (Zone zone : all.values()) {
      source.reply(
          messages.get(
              "zone.line",
              "id",
              zone.id(),
              "shape",
              describe(zone.shape()),
              "dimension",
              zone.dimension(),
              "mode",
              zone.mode().id(),
              "until",
              zones.until(zone),
              "after",
              zone.afterUnlock().id(),
              "now",
              zones.live(season) ? zones.now(zone.id()).id() : ZoneMode.OFF.id()));
    }
  }

  /** {@code zone info <id>}: one zone, from the file being edited or the season being played. */
  void info(CommandSource source, Arguments arguments) {
    String id = arguments.string("id");
    OptionalInt editing = zones.editingSeason();
    int played = seasons.state().map(s -> s.season()).orElse(editing.orElse(0));
    for (int season : new int[] {editing.orElse(played), played}) {
      Optional<Zone> zone = file(season).map(f -> f.zones().get(id));
      if (zone.isPresent()) {
        source.reply(line(zone.get(), season));
        zone.get()
            .group()
            .ifPresent(group -> source.reply(messages().get("zone.in-group", "group", group)));
        covers(source, zone.get(), season);
        return;
      }
    }
    Optional<Zone> draft = drafts.find(id);
    if (draft.isPresent()) {
      source.reply(
          messages()
              .get(
                  "zone.draft.made",
                  "id",
                  id,
                  "shape",
                  describe(draft.get().shape()),
                  "dimension",
                  draft.get().dimension()));
      covers(source, draft.get(), editing.orElse(played));
      source.reply(messages().get("zone.draft.next", "id", id));
      return;
    }
    source.reply(messages().get("zone.unknown", "id", id));
  }

  private com.petepeterepeat.seasons.core.message.Message line(Zone zone, int season) {
    return messages()
        .get(
            "zone.line",
            "id",
            zone.id(),
            "shape",
            describe(zone.shape()),
            "dimension",
            zone.dimension(),
            "mode",
            zone.mode().id(),
            "until",
            zones.until(zone),
            "after",
            zone.afterUnlock().id(),
            "now",
            zones.live(season) ? zones.now(zone.id()).id() : ZoneMode.OFF.id());
  }

  // Unlocking

  /**
   * {@code /season unlock <target> [--countdown <time> | --now | --cancel]}: at once, after a
   * countdown everyone sees, or the countdown stopped. A plain unlock, or {@code --now}, also ends
   * any countdown to it, such as Homecoming waiting after the dragon.
   */
  void unlock(CommandSource source, Arguments arguments) {
    String target = arguments.string("target");
    List<String> options =
        new java.util.ArrayList<>(Words.of(arguments.optionalString("options").orElse("")));
    boolean cancel = options.remove(CANCEL);
    options.remove(NOW);
    Optional<java.time.Duration> countdown = Optional.empty();
    int at = options.indexOf(COUNTDOWN);
    if (at >= 0) {
      try {
        countdown = Optional.of(Durations.parse(options.get(at + 1)));
        options.remove(at + 1);
        options.remove(at);
      } catch (IndexOutOfBoundsException | IllegalArgumentException e) {
        source.reply(messages().get("zone.countdown.usage"));
        return;
      }
    }
    if (!options.isEmpty() || (cancel && countdown.isPresent())) {
      source.reply(messages().get("zone.countdown.usage"));
      return;
    }
    if (cancel) {
      source.reply(
          zones.cancelCountdown(target, actor(source))
              ? messages().get("zone.countdown.cancelled", "id", target)
              : messages().get("zone.countdown.none", "id", target));
      return;
    }
    if (countdown.isPresent() && !countdown.get().isZero()) {
      String when = HumanTime.duration(messages(), countdown.get());
      switch (zones.startCountdown(target, countdown.get(), actor(source))) {
        case STARTED ->
            source.reply(messages().get("zone.countdown.set", "id", target, "when", when));
        case RUNNING ->
            source.reply(
                messages()
                    .get(
                        "zone.countdown.running",
                        "id",
                        target,
                        "time",
                        HumanTime.clock(
                            zones.countdowns().getOrDefault(target, java.time.Duration.ZERO))));
        case ALREADY -> source.reply(messages().get("zone.already-unlocked", "id", target));
        case NOT_LIVE ->
            source.reply(
                messages()
                    .get(
                        "zone.not-live",
                        "id",
                        target,
                        "season",
                        Integer.toString(zones.editingSeason().orElse(0))));
        case UNKNOWN -> source.reply(messages().get("zone.unknown", "id", target));
        case REFUSED ->
            source.reply(
                messages()
                    .get(
                        target.equals(Zone.HOMECOMING) ? "homecoming.refused" : "zone.unknown",
                        "id",
                        target,
                        "season",
                        season()));
      }
      return;
    }
    if (target.equals(Zone.HOMECOMING)) {
      Transition transition = zones.homecoming(actor(source));
      source.reply(
          transition instanceof Transition.Refused refused
              ? messages().get(refused.messageKey(), "season", season())
              : messages().get("homecoming.done"));
      return;
    }
    toggle(source, target, true);
  }

  void lock(CommandSource source, Arguments arguments) {
    String id = arguments.string("zone");
    // Locking a zone that is counting down to opening stops the countdown, whatever else happens.
    boolean stopped = zones.cancelCountdown(id, actor(source));
    if (stopped && zones.nowIn(id) != ZoneMode.OFF) {
      source.reply(messages().get("zone.countdown.cancelled", "id", id));
      return;
    }
    toggle(source, id, false);
  }

  /**
   * {@code /season zone until <id|homecoming> <condition>}: when a zone of the season being set up
   * or played unlocks by itself, or when Homecoming happens.
   */
  void until(CommandSource source, Arguments arguments) {
    String id = arguments.string("id");
    OptionalInt season = zones.editingSeason();
    if (season.isEmpty()) {
      source.reply(messages().get("zone.no-season"));
      return;
    }
    boolean homecoming = id.equals(Zone.HOMECOMING);
    Optional<UnlockCondition> condition =
        condition(Words.of(arguments.string("condition")), !homecoming);
    if (condition.isEmpty()) {
      source.reply(messages().get(homecoming ? "zone.until-usage-homecoming" : "zone.until-usage"));
      return;
    }
    int number = season.getAsInt();
    String said = zones.describe(condition.get());
    if (homecoming) {
      String was = file(number).map(f -> zones.describe(f.homecoming())).orElse(NONE);
      edit(
          source,
          number,
          new Change("homecoming.unlock", was, said),
          file -> SeasonFiles.writeHomecoming(file, backups, number, condition.get()),
          () -> source.reply(messages().get("zone.until-homecoming", "when", said)));
      return;
    }
    Optional<Zone> zone = zones.editingZone(id);
    if (zone.isEmpty()) {
      source.reply(messages().get("zone.unknown", "id", id));
      return;
    }
    Zone changed = zone.get().withLockedUntil(condition.get());
    edit(
        source,
        number,
        new Change("zones." + id + ".lockedUntil", zones.describe(zone.get().lockedUntil()), said),
        file -> SeasonFiles.writeZone(file, backups, number, changed),
        () -> source.reply(messages().get("zone.until-set", "id", id, "when", said)));
  }

  /**
   * An unlock condition typed as words: {@code manual}, {@code homecoming} (for a zone), {@code
   * date <time>}, {@code after <time>} (since launch), {@code dragon [time]} and {@code
   * players-in-end <n>}.
   */
  static Optional<UnlockCondition> condition(List<String> words, boolean zone) {
    if (words.isEmpty()) {
      return Optional.empty();
    }
    try {
      return switch (words.getFirst()) {
        case "manual" ->
            words.size() == 1 ? Optional.of(new UnlockCondition.Manual()) : Optional.empty();
        case "homecoming" ->
            zone && words.size() == 1
                ? Optional.of(new UnlockCondition.Homecoming())
                : Optional.empty();
        case "date" ->
            words.size() == 2
                ? Optional.of(new UnlockCondition.At(ZonedTimes.parse(words.get(1))))
                : Optional.empty();
        case "after" ->
            words.size() == 2
                ? Optional.of(new UnlockCondition.After(Durations.parse(words.get(1))))
                : Optional.empty();
        case "dragon" ->
            switch (words.size()) {
              case 1 -> Optional.of(new UnlockCondition.DragonKilled());
              case 2 ->
                  Optional.of(new UnlockCondition.DragonKilled(Durations.parse(words.get(1))));
              default -> Optional.empty();
            };
        case "players-in-end" -> {
          if (words.size() != 2) {
            yield Optional.empty();
          }
          int players = Integer.parseInt(words.get(1));
          yield players < 1
              ? Optional.empty()
              : Optional.of(new UnlockCondition.PlayersReachedEnd(players));
        }
        default -> Optional.empty();
      };
    } catch (IllegalArgumentException | java.time.DateTimeException e) {
      return Optional.empty();
    }
  }

  /** {@code /season zone message <id> <text|none>}: what a player kept out reads. */
  void message(CommandSource source, Arguments arguments) {
    String id = arguments.string("id");
    Optional<Zone> zone = zones.editingZone(id);
    if (zone.isEmpty()) {
      source.reply(messages().get("zone.unknown", "id", id));
      return;
    }
    String text = arguments.string("text").strip();
    Optional<String> next =
        text.equals(NONE) || text.isEmpty() ? Optional.empty() : Optional.of(text);
    int season = zones.editingSeason().orElseThrow();
    Zone changed = zone.get().withMessage(next);
    edit(
        source,
        season,
        new Change(
            "zones." + id + ".message", zone.get().message().orElse(NONE), next.orElse(NONE)),
        file -> SeasonFiles.writeZone(file, backups, season, changed),
        () ->
            source.reply(
                next.isPresent()
                    ? messages().get("zone.message-set", "id", id)
                    : messages().get("zone.message-removed", "id", id)));
  }

  private void toggle(CommandSource source, String id, boolean open) {
    Messages messages = messages();
    switch (zones.set(id, open, actor(source))) {
      case DONE ->
          source.reply(
              messages.get(
                  open ? "zone.unlocked" : "zone.locked", "id", id, "mode", zones.nowIn(id).id()));
      case ALREADY ->
          source.reply(
              messages.get(open ? "zone.already-unlocked" : "zone.already-locked", "id", id));
      case NOT_LIVE ->
          source.reply(
              messages.get(
                  "zone.not-live",
                  "id",
                  id,
                  "season",
                  Integer.toString(zones.editingSeason().orElse(0))));
      case UNKNOWN -> source.reply(messages.get("zone.unknown", "id", id));
    }
  }

  // Helpers

  private interface FileEdit {
    void apply(Path file) throws java.io.IOException;
  }

  /** What an edit changes, for the audit log: a key path in the season file, and its values. */
  private record Change(String path, String before, String after) {}

  /** The value of a key that isn't there, before an add or after a remove. */
  private static final String NONE = ConfigEdits.NONE;

  /** Writes a season file, then loads every file again and swaps them in, and audits the change. */
  private void edit(CommandSource source, int season, Change change, FileEdit edit, Runnable done) {
    Path file = loader.seasonFile(season);
    edits.edit(
        source,
        new ConfigEdits.Change(
            "seasons/" + season + ".yml " + change.path(), change.before(), change.after()),
        file,
        () -> edit.apply(file),
        "zone.failed",
        done);
  }

  /** Who ran a command, as the audit log names them. */
  private String actor(CommandSource source) {
    return edits.actor(source);
  }

  /** A zone in one line, for the audit log. */
  private String summary(Zone zone) {
    return describe(zone.shape())
        + " in "
        + zone.dimension()
        + ", "
        + zone.mode().id()
        + " until unlocked, then "
        + zone.afterUnlock().id();
  }

  private Optional<SeasonFile> file(int season) {
    return config.get().season(season);
  }

  /**
   * A shape as admins read it: "a cylinder of radius 12 around 200, 200 up to y 80", "everywhere
   * beyond a circle of radius 6000 around 18450, -9120" or "everything from y 200 up".
   */
  private String describe(ZoneShape shape) {
    Messages messages = messages();
    return switch (shape) {
      case ZoneShape.Cylinder c -> {
        StringBuilder out =
            new StringBuilder(
                messages.text(
                    "zone.shape.cylinder",
                    "radius",
                    number(c.radius()),
                    "x",
                    number(c.centerX()),
                    "z",
                    number(c.centerZ())));
        c.minY()
            .ifPresent(
                y -> out.append(messages.text("zone.shape.min-y", "y", Integer.toString(y))));
        c.maxY()
            .ifPresent(
                y -> out.append(messages.text("zone.shape.max-y", "y", Integer.toString(y))));
        yield out.toString();
      }
      case ZoneShape.Box b ->
          messages.text(
              "zone.shape.box",
              "x1",
              Integer.toString(b.minX()),
              "y1",
              Integer.toString(b.minY()),
              "z1",
              Integer.toString(b.minZ()),
              "x2",
              Integer.toString(b.maxX()),
              "y2",
              Integer.toString(b.maxY()),
              "z2",
              Integer.toString(b.maxZ()));
      case ZoneShape.OutsideCircle c ->
          messages.text(
              "zone.shape.outside-circle",
              "radius",
              number(c.radius()),
              "x",
              number(c.centerX()),
              "z",
              number(c.centerZ()));
      case ZoneShape.OutsideBox b ->
          messages.text(
              "zone.shape.outside-box",
              "x1",
              Integer.toString(b.minX()),
              "z1",
              Integer.toString(b.minZ()),
              "x2",
              Integer.toString(b.maxX()),
              "z2",
              Integer.toString(b.maxZ()));
      case ZoneShape.Polygon p -> {
        StringBuilder out =
            new StringBuilder(
                messages.text(
                    "zone.shape.polygon", "corners", Integer.toString(p.corners().size())));
        p.minY()
            .ifPresent(
                y -> out.append(messages.text("zone.shape.min-y", "y", Integer.toString(y))));
        p.maxY()
            .ifPresent(
                y -> out.append(messages.text("zone.shape.max-y", "y", Integer.toString(y))));
        yield out.toString();
      }
      case ZoneShape.Union u -> messages.text("zone.shape.union", "of", describe(u.of()));
      case ZoneShape.Difference d ->
          messages.text(
              "zone.shape.difference", "of", describe(d.of()), "minus", describe(d.minus()));
      case ZoneShape.YAbove above ->
          messages.text("zone.shape.y-above", "y", Integer.toString(above.y()));
      case ZoneShape.YBelow below ->
          messages.text("zone.shape.y-below", "y", Integer.toString(below.y()));
    };
  }

  private String describe(List<ZoneShape> shapes) {
    return String.join(
        messages().text("zone.shape.and"), shapes.stream().map(this::describe).toList());
  }

  private static String number(double value) {
    return value == Math.rint(value) ? Long.toString((long) value) : Double.toString(value);
  }

  private String season() {
    return seasons.state().map(s -> Integer.toString(s.season())).orElse("?");
  }

  private Messages messages() {
    return config.get().messages();
  }
}
