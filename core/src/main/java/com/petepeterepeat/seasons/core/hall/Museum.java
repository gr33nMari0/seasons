// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.hall;

import com.petepeterepeat.seasons.core.archive.ArchiveHash;
import com.petepeterepeat.seasons.core.audit.AuditLog;
import com.petepeterepeat.seasons.core.command.ArgumentType;
import com.petepeterepeat.seasons.core.command.Arguments;
import com.petepeterepeat.seasons.core.command.CommandNode;
import com.petepeterepeat.seasons.core.command.CommandSource;
import com.petepeterepeat.seasons.core.config.ConfigSnapshot;
import com.petepeterepeat.seasons.core.event.Decision;
import com.petepeterepeat.seasons.core.event.Intent;
import com.petepeterepeat.seasons.core.guard.ArchiveHold;
import com.petepeterepeat.seasons.core.log.SeasonsLog;
import com.petepeterepeat.seasons.core.message.Message;
import com.petepeterepeat.seasons.core.message.Messages;
import com.petepeterepeat.seasons.core.port.InventorySnapshot;
import com.petepeterepeat.seasons.core.port.NeutralItem;
import com.petepeterepeat.seasons.core.port.Platform;
import com.petepeterepeat.seasons.core.port.PlayerId;
import com.petepeterepeat.seasons.core.port.PlayerRef;
import com.petepeterepeat.seasons.core.port.Position;
import com.petepeterepeat.seasons.core.scenario.CrashPoint;
import com.petepeterepeat.seasons.core.scenario.CrashPoints;
import com.petepeterepeat.seasons.core.season.Awards;
import com.petepeterepeat.seasons.core.season.FirstsTracker;
import com.petepeterepeat.seasons.core.season.SeasonAwards;
import com.petepeterepeat.seasons.core.season.SeasonFirst;
import com.petepeterepeat.seasons.core.season.SeasonState;
import com.petepeterepeat.seasons.core.store.Journal;
import com.petepeterepeat.seasons.core.store.JournalKind;
import com.petepeterepeat.seasons.core.store.JournalRecovery;
import com.petepeterepeat.seasons.core.store.OpenOperation;
import com.petepeterepeat.seasons.core.store.Operation;
import com.petepeterepeat.seasons.core.store.RecoveryHandler;
import com.petepeterepeat.seasons.core.store.RecoveryOutcome;
import com.petepeterepeat.seasons.core.store.SerialWriter;
import com.petepeterepeat.seasons.core.store.nbt.Nbt;
import java.io.IOException;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/**
 * The museum (see Ender vault, museum and dragon egg in the spec): galleries of kind {@code museum}
 * whose cells are plinths with one or more trophy anchors, no owners and display-only forever.
 * {@code /museum add <anchor> [label]} takes the op's held item into the store and shows a copy of
 * it with a plaque line; {@code /museum remove <anchor>} gives it back. A trophy anchor tagged
 * {@code egg: <season>} is that season's egg plinth: once the season has ended, it shows a dragon
 * egg with the slayer's name, unless something was put there by hand (questions 187 to 192). In a
 * cell with several trophy anchors, such as an egg wall, what is put in by hand shows at the first,
 * and each egg plinth shows its own egg (question 198).
 *
 * <p>Both commands are one transaction each, journalled as the vault's withdrawals are: save the
 * op's file and journal {@code MUSEUM_STARTED} with their inventory's hash, change the store, move
 * the item, save the op's file, then journal {@code MUSEUM_DONE}. After a crash, the op's saved
 * inventory tells whether the item moved, and the store is set to match. Until then, and while one
 * runs, nothing else moves in or out of that plinth (question 197).
 */
public final class Museum {
  private static final Logger LOG = SeasonsLog.get();

  /** How high above its block a trophy floats, and a plaque without a plaque anchor. */
  private static final double TROPHY_HEIGHT = 0.5;

  private static final double PLAQUE_OVER_TROPHY = 1.3;
  private static final double PLAQUE_HEIGHT = 1.2;

  private static final String ADD = "add";
  private static final String REMOVE = "remove";

  private final Platform platform;
  private final Supplier<ConfigSnapshot> config;
  private final HallService hall;
  private final MuseumFiles files;
  private final SerialWriter writer;
  private final Optional<Journal> journal;
  private final ArchiveHold hold;
  private final AuditLog audit;
  private final CrashPoints crash;
  private final Clock clock;
  private final Executor serverThread;
  private final AtomicLong counter = new AtomicLong();

  /** Plinths with an add or remove running in this session. */
  private final Set<String> moving = ConcurrentHashMap.newKeySet();

  private Supplier<Optional<SeasonState>> state = Optional::empty;
  private @Nullable Reconciler reconciler;

  public Museum(
      Platform platform,
      Supplier<ConfigSnapshot> config,
      HallService hall,
      MuseumFiles files,
      SerialWriter writer,
      Optional<Journal> journal,
      ArchiveHold hold,
      AuditLog audit,
      CrashPoints crash,
      Clock clock) {
    this.platform = platform;
    this.config = config;
    this.hall = hall;
    this.files = files;
    this.writer = writer;
    this.journal = journal;
    this.hold = hold;
    this.audit = audit;
    this.crash = crash;
    this.clock = clock;
    this.serverThread = platform.scheduler()::runGlobal;
  }

  /** The season state, and what draws the plinths; before anything is drawn. */
  public void bind(Supplier<Optional<SeasonState>> seasonState, Reconciler drawing) {
    this.state = seasonState;
    this.reconciler = drawing;
  }

  /** Takes a visitor to a museum, or back out of the Hall. */
  public interface Visits {
    void visit(PlayerId player, Gallery museum);

    void leave(PlayerId player);
  }

  private @Nullable Visits visits;

  /** Connects {@code /museum}'s visits (M11 plan, M2). */
  public void bindVisits(Visits next) {
    this.visits = next;
  }

  /**
   * {@code /museum [id]}, {@code list} and {@code leave} for everyone; {@code add}, {@code remove}
   * and {@code story} for admins.
   */
  public CommandNode command() {
    return CommandNode.literal("museum")
        .executes(this::visit)
        .then(
            CommandNode.literal("list")
                .permission(HallVisits.PERMISSION_VISIT)
                .executes(this::list))
        .then(
            CommandNode.literal("leave")
                .permission(HallVisits.PERMISSION_VISIT)
                .executes(this::leave))
        .then(
            CommandNode.literal("add")
                .permission(HallCommands.PERMISSION_ADMIN)
                .then(
                    CommandNode.argument("anchor", ArgumentType.id())
                        .executes(this::add)
                        .then(
                            CommandNode.argument("label", ArgumentType.greedy())
                                .executes(this::add))))
        .then(
            CommandNode.literal("remove")
                .permission(HallCommands.PERMISSION_ADMIN)
                .then(CommandNode.argument("anchor", ArgumentType.id()).executes(this::remove)))
        .then(
            CommandNode.literal("story")
                .permission(HallCommands.PERMISSION_ADMIN)
                .then(
                    CommandNode.argument("anchor", ArgumentType.id())
                        .executes(this::story)
                        .then(
                            CommandNode.argument("text", ArgumentType.greedy())
                                .executes(this::story))))
        .then(
            CommandNode.argument("museum", ArgumentType.word())
                .permission(HallVisits.PERMISSION_VISIT)
                .executes(this::visit))
        .build();
  }

  private List<Gallery> museums() {
    return hall.galleries().stream()
        .filter(g -> g.kind() == Gallery.Kind.MUSEUM)
        .sorted(java.util.Comparator.comparing(Gallery::id))
        .toList();
  }

  /** {@code /museum [id]}: to the museum's entry, with {@code /hof}'s checks. */
  void visit(CommandSource source, Arguments arguments) {
    Visits to = visits;
    if (source.player().isEmpty() || to == null) {
      source.reply(messages().get("hof.player-only"));
      return;
    }
    PlayerId player = source.player().get();
    if (!platform.permissions().has(player, HallVisits.PERMISSION_VISIT)) {
      source.reply(messages().get("hof.no-permission"));
      return;
    }
    List<Gallery> museums = museums();
    Optional<String> id = arguments.optionalString("museum");
    if (museums.isEmpty()) {
      source.reply(messages().get("museum.none"));
      return;
    }
    if (id.isEmpty() && museums.size() > 1) {
      list(source, arguments);
      return;
    }
    Optional<Gallery> found =
        id.isEmpty()
            ? Optional.of(museums.getFirst())
            : museums.stream().filter(g -> g.id().equals(id.get())).findFirst();
    if (found.isEmpty()) {
      source.reply(messages().get("museum.no-museum", "museum", id.orElse("")));
      return;
    }
    if (found.get().entry().isEmpty()) {
      source.reply(messages().get("museum.no-entry", "museum", found.get().id()));
      return;
    }
    to.visit(player, found.get());
  }

  void list(CommandSource source, Arguments arguments) {
    List<Gallery> museums = museums();
    if (museums.isEmpty()) {
      source.reply(messages().get("museum.none"));
      return;
    }
    source.reply(messages().get("museum.list"));
    for (Gallery museum : museums) {
      long plinths =
          museum.cells().stream().filter(c -> c.anchor(AnchorType.TROPHY).isPresent()).count();
      source.reply(
          messages()
              .get(
                  plinths == 1 ? "museum.list-line-one" : "museum.list-line",
                  "museum",
                  museum.id(),
                  "count",
                  Long.toString(plinths)));
    }
  }

  void leave(CommandSource source, Arguments arguments) {
    Visits from = visits;
    if (source.player().isEmpty() || from == null) {
      source.reply(messages().get("hof.player-only"));
      return;
    }
    from.leave(source.player().get());
  }

  /** {@code /museum story <anchor> [text]}: what its card tells; with no text, takes it away. */
  void story(CommandSource source, Arguments arguments) {
    String name = arguments.string("anchor");
    Optional<HallService.CellRef> found = plinth(name);
    if (found.isEmpty()) {
      source.reply(messages().get("museum.unknown", "anchor", name));
      return;
    }
    String key = found.get().key();
    Optional<String> text =
        arguments.optionalString("text").map(String::strip).filter(t -> !t.isEmpty());
    if (text.filter(t -> t.length() > MAX_STORY).isPresent()) {
      source.reply(messages().get("museum.story-long", "length", Integer.toString(MAX_STORY)));
      return;
    }
    var _ =
        writer
            .submit(() -> {
              files.story(key, text);
              return Boolean.TRUE;
            })
            .whenCompleteAsync(
                (done, failure) -> {
                  if (failure != null) {
                    failed(source, "The story of " + key, failure);
                    return;
                  }
                  audit.record(
                      source.player().map(this::name).orElse("console"),
                      "museum story",
                      key,
                      "ok",
                      text.orElse("removed"));
                  source.reply(
                      messages()
                          .get(
                              text.isPresent() ? "museum.story-set" : "museum.story-removed",
                              "anchor",
                              key));
                },
                serverThread);
  }

  /** The longest a plinth's story may be. */
  static final int MAX_STORY = 800;

  /** How much of a story fits a book's page. */
  private static final int STORY_PAGE = 180;

  /** The slot in the middle of the three rows a plinth's item is shown in. */
  private static final int MIDDLE = 13;

  private static final int ROWS = 27;

  /**
   * A click on a plinth (M11 plan, M3): on its block, the block under its trophy or its plaque, it
   * shows the item with its whole tooltip, view-only, or, sneaking, its card. Nothing can be taken
   * from either.
   */
  public Optional<Decision> decide(Intent intent) {
    if (!(intent instanceof Intent.UseBlock use)) {
      return Optional.empty();
    }
    for (Gallery gallery : hall.galleries()) {
      if (gallery.kind() != Gallery.Kind.MUSEUM || !gallery.contains(use.block())) {
        continue;
      }
      for (Cell cell : gallery.cells()) {
        Optional<Anchor> clicked =
            cell.anchors().stream()
                .filter(a ->
                    a.type() == AnchorType.TROPHY
                        && (a.isAt(use.block()) || a.isAt(up(use.block()))))
                .findFirst();
        boolean plaque =
            cell.anchor(AnchorType.PLAQUE).filter(a -> a.isAt(use.block())).isPresent()
                && cell.anchor(AnchorType.TROPHY).isPresent();
        if (clicked.isEmpty() && !plaque) {
          continue;
        }
        if (use.mainHand()) {
          show(
              use.player(),
              new HallService.CellRef(gallery, cell),
              clicked.or(() -> cell.anchor(AnchorType.TROPHY)).orElseThrow(),
              plaque || use.sneaking());
        }
        return Optional.of(new Decision.Deny(Optional.empty()));
      }
    }
    return Optional.empty();
  }

  private static Position up(Position block) {
    return Position.of(block.dimension(), block.blockX(), block.blockY() + 1, block.blockZ());
  }

  private void show(PlayerId viewer, HallService.CellRef ref, Anchor trophy, boolean card) {
    String key = ref.key();
    boolean first = ref.cell().anchors(AnchorType.TROPHY).getFirst().equals(trophy);
    var _ =
        writer
            .submit(() ->
                new Held(
                    first ? files.trophy(key) : Optional.empty(),
                    first ? files.item(key) : Optional.empty(),
                    Optional.ofNullable(files.stories().get(key))))
            .whenCompleteAsync(
                (held, failure) -> {
                  if (failure != null) {
                    LOG.error("Can't read what is on plinth {}", key, failure);
                    return;
                  }
                  if (platform.players().find(viewer).isPresent()) {
                    show(viewer, trophy, held, card);
                  }
                },
                serverThread);
  }

  /** What a plinth holds and tells. */
  private record Held(
      Optional<MuseumFiles.Trophy> trophy, Optional<NeutralItem> item, Optional<String> story) {}

  private void show(PlayerId viewer, Anchor trophy, Held held, boolean card) {
    Optional<NeutralItem> item = held.item();
    Message title;
    List<Message> lines = new ArrayList<>();
    if (item.isPresent() && held.trophy().isPresent()) {
      MuseumFiles.Trophy t = held.trophy().get();
      title =
          messages().get("museum.view", "label", t.label().orElseGet(() -> itemName(item.get())));
      lines.add(title);
      lines.add(
          messages()
              .get(
                  "museum.card-from",
                  "season",
                  Integer.toString(t.season()),
                  "credit",
                  t.credit()));
    } else {
      Optional<SeasonFirst> slain =
          trophy.egg().isPresent() ? slayer(trophy.egg().getAsInt()) : Optional.empty();
      if (slain.isEmpty()) {
        platform.players().sendMessage(viewer, messages().get("museum.bare"));
        return;
      }
      String season = Integer.toString(slain.get().season());
      title = messages().get("museum.egg-plaque", "season", season, "name", slain.get().name());
      lines.add(title);
      lines.addAll(awardLines(messages(), slain.get().season()));
    }
    if (card) {
      List<List<Message>> pages = new ArrayList<>();
      pages.add(lines);
      held.story()
          .ifPresent(text ->
              paragraphs(text)
                  .forEach(part ->
                      pages.add(List.of(messages().get("museum.card-story", "text", part)))));
      platform.players().openBook(viewer, title, messages().get("card.author"), pages);
      return;
    }
    List<Optional<NeutralItem>> slots =
        new ArrayList<>(java.util.Collections.nCopies(ROWS, Optional.<NeutralItem>empty()));
    slots.set(
        MIDDLE,
        Optional.of(
            item.orElseGet(() ->
                slain(trophy).map(this::egg).orElseGet(() -> platform.dragonFight().eggItem()))));
    platform.menus().openViewOnly(viewer, title, slots);
    if (held.story().isPresent()) {
      platform.players().actionBar(viewer, messages().get("museum.has-story"));
    }
  }

  private static String itemName(NeutralItem item) {
    String id = itemId(item);
    String path = id.substring(id.indexOf(':') + 1).replace('_', ' ');
    return path.isEmpty() ? id : Character.toUpperCase(path.charAt(0)) + path.substring(1);
  }

  /** A story in parts a book's page holds, broken between words. */
  static List<String> paragraphs(String text) {
    List<String> parts = new ArrayList<>();
    StringBuilder part = new StringBuilder();
    for (String word : com.petepeterepeat.seasons.core.command.Words.of(text)) {
      if (!part.isEmpty() && part.length() + 1 + word.length() > STORY_PAGE) {
        parts.add(part.toString());
        part.setLength(0);
      }
      if (!part.isEmpty()) {
        part.append(' ');
      }
      part.append(word);
    }
    if (!part.isEmpty()) {
      parts.add(part.toString());
    }
    return parts;
  }

  /** A season's boards drawn again: a first was claimed, or its awards worked out. */
  public void redrawBoards(int season) {
    for (Gallery gallery : museums()) {
      for (Cell cell : gallery.cells()) {
        if (cell.board().equals(OptionalInt.of(season))) {
          redrawFresh(new HallService.CellRef(gallery, cell));
        }
      }
    }
  }

  /** Draws a cell whose text may have changed: what stands there now goes first. */
  private void redrawFresh(HallService.CellRef ref) {
    if (reconciler != null) {
      reconciler.redraw(ref);
    }
  }

  /** A board's text: its season, then its firsts and awards. */
  private Message boardText(int season) {
    Messages messages = messages();
    List<Message> lines = new ArrayList<>();
    lines.add(messages.get("museum.board-title", "season", Integer.toString(season)));
    List<SeasonFirst> firsts = state.get().map(s -> s.firsts(season)).orElse(List.of());
    for (SeasonFirst first : firsts) {
      lines.add(
          messages.get(
              "museum.board-first",
              "what",
              Messages.plain(FirstsTracker.what(messages, first)),
              "name",
              first.name()));
    }
    List<Message> awards = awardLines(messages, season);
    lines.addAll(awards);
    if (firsts.isEmpty() && awards.isEmpty()) {
      lines.add(messages.get("museum.board-empty"));
    }
    return Message.lines(lines);
  }

  /**
   * The plinths a curator may put an archived item on (questions 214): museum cells with a trophy
   * anchor whose first trophy anchor isn't an egg plinth, holding nothing, and with no change
   * running or left open by a crash. By anchor key, sorted. Completes on the server thread.
   */
  public CompletableFuture<List<String>> freePlinths() {
    List<HallService.CellRef> candidates = new ArrayList<>();
    for (Gallery gallery : hall.galleries()) {
      if (gallery.kind() != Gallery.Kind.MUSEUM) {
        continue;
      }
      for (Cell cell : gallery.cells()) {
        List<Anchor> trophies = cell.anchors(AnchorType.TROPHY);
        if (!trophies.isEmpty() && trophies.getFirst().egg().isEmpty()) {
          candidates.add(new HallService.CellRef(gallery, cell));
        }
      }
    }
    return writer
        .submit(() -> {
          List<String> free = new ArrayList<>();
          for (HallService.CellRef ref : candidates) {
            if (files.item(ref.key()).isEmpty()) {
              free.add(ref.key());
            }
          }
          return free;
        })
        .thenApplyAsync(
            free ->
                free.stream()
                    .filter(key -> !moving.contains(key) && !unsettled(key))
                    .sorted()
                    .toList(),
            serverThread);
  }

  /**
   * Puts a curator's item straight onto a free plinth, never through anyone's inventory, with a
   * plaque crediting its owner. The curation's own journal entries cover it: this only claims the
   * plinth, stores the item under the curation's id and draws it. Completes on the server thread
   * with whether it went on, false if the plinth is gone, busy or no longer free.
   *
   * @param id the curation's id, which {@link #holds} looks for after a crash
   */
  public CompletableFuture<Boolean> placeCurated(
      String anchor, NeutralItem item, int season, String credit, String id) {
    Optional<HallService.CellRef> found = plinth(anchor);
    if (found.isEmpty() || unsettled(anchor) || !moving.add(anchor)) {
      return CompletableFuture.completedFuture(false);
    }
    HallService.CellRef ref = found.get();
    MuseumFiles.Trophy trophy =
        new MuseumFiles.Trophy(ref.key(), Optional.empty(), season, credit, clock.instant(), id);
    return writer
        .submit(() -> {
          if (files.item(ref.key()).isPresent()) {
            return Boolean.FALSE;
          }
          files.put(trophy, item);
          return Boolean.TRUE;
        })
        .whenCompleteAsync(
            (placed, failure) -> {
              moving.remove(anchor);
              if (Boolean.TRUE.equals(placed)) {
                redraw(ref);
              }
            },
            serverThread);
  }

  /** Whether a plinth holds what the curation with this id put there. Writer thread only. */
  public boolean holds(String anchor, String id) throws IOException {
    return files.trophy(anchor).map(t -> t.id().equals(id)).orElse(false)
        && files.item(anchor).isPresent();
  }

  /** Whether a museum has an egg plinth for a season, as the end's dry run asks. */
  public static boolean hasEggPlinth(java.util.Collection<Gallery> galleries, int season) {
    return galleries.stream()
        .filter(g -> g.kind() == Gallery.Kind.MUSEUM)
        .flatMap(g -> g.cells().stream())
        .flatMap(c -> c.anchors(AnchorType.TROPHY).stream())
        .anyMatch(a -> a.egg().equals(OptionalInt.of(season)));
  }

  /** At season end: draws the egg on the season's plinth, with the slayer's name. */
  public void seasonEnded(int season) {
    dragonSlain(season);
    redrawBoards(season);
  }

  /** When the season's dragon falls (1.8.4): its egg plinth shows a copy of the egg at once. */
  public void dragonSlain(int season) {
    for (Gallery gallery : hall.galleries()) {
      if (gallery.kind() != Gallery.Kind.MUSEUM) {
        continue;
      }
      for (Cell cell : gallery.cells()) {
        if (cell.anchors(AnchorType.TROPHY).stream()
            .anyMatch(a -> a.egg().equals(OptionalInt.of(season)))) {
          redrawFresh(new HallService.CellRef(gallery, cell));
        }
      }
    }
  }

  /** The egg a plinth shows: named for its season and slayer, as the slayer's own (1.8.4). */
  private NeutralItem egg(SeasonFirst slain) {
    Messages messages = messages();
    String number = Integer.toString(slain.season());
    return platform
        .dragonFight()
        .eggItem(
            messages.get("dragon.egg-name", "season", number),
            messages.get("dragon.egg-lore", "season", number, "name", slain.name()));
  }

  void add(CommandSource source, Arguments arguments) {
    Messages messages = messages();
    if (source.player().isEmpty()) {
      source.reply(messages.get("museum.player-only"));
      return;
    }
    PlayerId op = source.player().get();
    String name = arguments.string("anchor");
    Optional<HallService.CellRef> found = plinth(name);
    if (found.isEmpty()) {
      source.reply(messages.get("museum.unknown", "anchor", name));
      return;
    }
    if (journal.isEmpty()) {
      source.reply(messages.get("museum.unavailable"));
      return;
    }
    HallService.CellRef ref = found.get();
    String key = ref.key();
    InventorySnapshot inventory = platform.inventories().snapshot(op);
    int slot = platform.players().heldSlot(op);
    Optional<NeutralItem> held =
        slot < inventory.storage().size() ? inventory.storage().get(slot) : Optional.empty();
    if (held.isEmpty()) {
      source.reply(messages.get("museum.no-item"));
      return;
    }
    if (platform.inventories().isArchived(held.get())) {
      source.reply(messages.get("museum.archived"));
      return;
    }
    NeutralItem item = held.get();
    // --season and --credit say which season the item belongs to and whom it came from, for an
    // item from a season before Seasons, such as its dragon egg (1.7.0).
    List<String> words =
        new ArrayList<>(
            java.util.Arrays.asList(
                arguments.optionalString("label").orElse("").strip().split("\\s+")));
    words.removeIf(String::isEmpty);
    OptionalInt season = OptionalInt.empty();
    Optional<String> credit = Optional.empty();
    int seasonAt = words.indexOf("--season");
    if (seasonAt >= 0) {
      try {
        int number = Integer.parseInt(words.get(seasonAt + 1));
        if (number < 1) {
          throw new NumberFormatException();
        }
        season = OptionalInt.of(number);
        words.remove(seasonAt + 1);
        words.remove(seasonAt);
      } catch (IndexOutOfBoundsException | NumberFormatException e) {
        source.reply(messages.get("museum.add-usage"));
        return;
      }
    }
    int creditAt = words.indexOf("--credit");
    if (creditAt >= 0) {
      if (creditAt + 1 >= words.size()) {
        source.reply(messages.get("museum.add-usage"));
        return;
      }
      credit = Optional.of(words.get(creditAt + 1));
      words.remove(creditAt + 1);
      words.remove(creditAt);
    }
    Optional<String> label =
        words.isEmpty() ? Optional.empty() : Optional.of(String.join(" ", words));
    OptionalInt trophySeason = season;
    Optional<String> trophyCredit = credit;
    var _ =
        writer
            .submit(() -> files.item(key))
            .thenComposeAsync(
                there -> {
                  if (there.isPresent()) {
                    source.reply(
                        messages()
                            .get("museum.occupied", "anchor", key, "item", itemId(there.get())));
                    return CompletableFuture.completedFuture(null);
                  }
                  return putIn(source, op, ref, slot, item, label, trophySeason, trophyCredit);
                },
                serverThread)
            .exceptionally(failure -> failed(source, "Adding to " + key, failure));
  }

  /** The add transaction, on the server thread with the op held throughout. */
  private CompletableFuture<Void> putIn(
      CommandSource source,
      PlayerId op,
      HallService.CellRef ref,
      int slot,
      NeutralItem item,
      Optional<String> label,
      OptionalInt trophySeason,
      Optional<String> credit) {
    String key = ref.key();
    if (!claim(source, key)) {
      return CompletableFuture.completedFuture(null);
    }
    if (!hold.hold(op)) {
      moving.remove(key);
      source.reply(messages().get("museum.busy"));
      return CompletableFuture.completedFuture(null);
    }
    String name = name(op);
    int season = state.get().map(SeasonState::season).orElse(0);
    platform.players().saveData(op);
    String before = ArchiveHash.of(platform.inventories().snapshot(op), false);
    String id = clock.millis() + "-" + counter.incrementAndGet();
    MuseumFiles.Trophy trophy =
        new MuseumFiles.Trophy(
            key, label, trophySeason.orElse(season), credit.orElse(name), clock.instant(), id);
    return journal
        .orElseThrow()
        .append(JournalKind.MUSEUM_STARTED, op, season, payload(id, ADD, key, before))
        .thenCompose(entry ->
            writer.submit(() -> {
              files.put(trophy, item);
              return Boolean.TRUE;
            }))
        .thenApplyAsync(stored -> take(op, slot, item), serverThread)
        .thenCompose(taken ->
            (taken
                    ? CompletableFuture.completedFuture(Boolean.TRUE)
                    : writer.submit(() -> {
                      files.delete(key);
                      return Boolean.FALSE;
                    }))
                .thenCompose(kept -> done(op, season, id).thenApply(d -> kept)))
        .whenCompleteAsync(
            (kept, failure) -> {
              hold.release(op);
              moving.remove(key);
              if (failure != null) {
                failed(source, "Adding to " + key, failure);
                return;
              }
              if (kept) {
                audit.record(name, "museum add", key, "ok", label.orElse("") + ": " + itemId(item));
                source.reply(messages().get("museum.added", "item", itemId(item), "anchor", key));
              } else {
                source.reply(messages().get("museum.changed"));
              }
              redraw(ref);
            },
            serverThread)
        .thenApply(kept -> null);
  }

  /** Takes the held stack, if it is still the one put in the store, and saves the op's file. */
  private boolean take(PlayerId op, int slot, NeutralItem item) {
    crash.reached(CrashPoint.MUSEUM_STORED, op);
    if (platform.players().find(op).isEmpty()) {
      return false;
    }
    InventorySnapshot now = platform.inventories().snapshot(op);
    if (slot >= now.storage().size() || !now.storage().get(slot).equals(Optional.of(item))) {
      return false;
    }
    List<Optional<NeutralItem>> storage = new ArrayList<>(now.storage());
    storage.set(slot, Optional.empty());
    platform
        .inventories()
        .restore(op, new InventorySnapshot(storage, now.armour(), now.offHand(), now.enderChest()));
    platform.players().saveData(op);
    crash.reached(CrashPoint.MUSEUM_TAKEN, op);
    return true;
  }

  void remove(CommandSource source, Arguments arguments) {
    Messages messages = messages();
    if (source.player().isEmpty()) {
      source.reply(messages.get("museum.player-only"));
      return;
    }
    PlayerId op = source.player().get();
    String name = arguments.string("anchor");
    Optional<HallService.CellRef> found = plinth(name);
    if (found.isEmpty()) {
      source.reply(messages.get("museum.unknown", "anchor", name));
      return;
    }
    if (journal.isEmpty()) {
      source.reply(messages.get("museum.unavailable"));
      return;
    }
    HallService.CellRef ref = found.get();
    String key = ref.key();
    var _ =
        writer
            .submit(() -> files.item(key))
            .thenComposeAsync(
                there -> {
                  if (there.isEmpty()) {
                    source.reply(messages().get("museum.empty", "anchor", key));
                    return CompletableFuture.completedFuture(null);
                  }
                  return takeOut(source, op, ref);
                },
                serverThread)
            .exceptionally(failure -> failed(source, "Removing from " + key, failure));
  }

  /** The remove transaction, on the server thread with the op held throughout. */
  private CompletableFuture<Void> takeOut(
      CommandSource source, PlayerId op, HallService.CellRef ref) {
    String key = ref.key();
    if (!claim(source, key)) {
      return CompletableFuture.completedFuture(null);
    }
    if (!hold.hold(op)) {
      moving.remove(key);
      source.reply(messages().get("museum.busy"));
      return CompletableFuture.completedFuture(null);
    }
    String name = name(op);
    int season = state.get().map(SeasonState::season).orElse(0);
    platform.players().saveData(op);
    String before = ArchiveHash.of(platform.inventories().snapshot(op), false);
    String id = clock.millis() + "-" + counter.incrementAndGet();
    return journal
        .orElseThrow()
        .append(JournalKind.MUSEUM_STARTED, op, season, payload(id, REMOVE, key, before))
        .thenCompose(entry -> writer.submit(() -> files.takeOut(key, id)))
        .thenComposeAsync(
            taken -> {
              boolean given =
                  taken.isPresent()
                      && platform.players().find(op).isPresent()
                      && platform.inventories().give(op, taken.get());
              if (given) {
                platform.players().saveData(op);
              }
              return writer
                  .submit(() -> {
                    if (given) {
                      files.forget(id);
                    } else {
                      files.putBack(id);
                    }
                    return new Removal(given, taken);
                  })
                  .thenCompose(removal -> done(op, season, id).thenApply(d -> removal));
            },
            serverThread)
        .whenCompleteAsync(
            (removal, failure) -> {
              hold.release(op);
              moving.remove(key);
              if (failure != null) {
                failed(source, "Removing from " + key, failure);
                return;
              }
              String what = removal.item().map(Museum::itemId).orElse("?");
              if (removal.given()) {
                audit.record(name, "museum remove", key, "ok", what);
                source.reply(messages().get("museum.removed", "item", what, "anchor", key));
              } else {
                audit.record(name, "museum remove", key, "refused", "no room for " + what);
                source.reply(messages().get("museum.full", "item", what, "anchor", key));
              }
              redraw(ref);
            },
            serverThread)
        .thenApply(removal -> null);
  }

  /**
   * Claims a plinth for one add or remove, on the server thread. Refused while another runs on it,
   * or while the journal shows one a crash left open: until recovery settles that one, the store
   * may hold an item the op still has, or none while the op hasn't got it back.
   */
  private boolean claim(CommandSource source, String key) {
    if (unsettled(key) || !moving.add(key)) {
      source.reply(messages().get("museum.unsettled", "anchor", key));
      return false;
    }
    return true;
  }

  /** Whether the journal shows an add or remove on a plinth that hasn't finished. */
  private boolean unsettled(String key) {
    return journal.isPresent()
        && JournalRecovery.openOperations(journal.get().entries()).stream()
            .filter(open -> open.operation() == Operation.MUSEUM)
            .map(open -> open.steps().getFirst().payloadHash().split("/", 4))
            .anyMatch(payload -> payload.length == 4 && payload[2].equals(key));
  }

  /** What a removal did: whether the item was given, and the item. */
  private record Removal(boolean given, Optional<NeutralItem> item) {}

  private CompletableFuture<Void> done(PlayerId op, int season, String id) {
    return journal
        .orElseThrow()
        .append(JournalKind.MUSEUM_DONE, op, season, id)
        .thenApply(entry -> null);
  }

  /** The handler that settles an add or remove a crash left open. */
  public RecoveryHandler recovery() {
    return this::recover;
  }

  /**
   * An add or remove left open: the op's saved inventory, compared with its hash from before, says
   * whether the item moved, and the store is set to match.
   */
  private CompletableFuture<RecoveryOutcome> recover(OpenOperation operation) {
    if (operation.player().isEmpty()) {
      return CompletableFuture.completedFuture(
          RecoveryOutcome.failed("the journal names no player"));
    }
    PlayerId op = operation.player().get();
    if (platform.players().find(op).isEmpty()) {
      return CompletableFuture.completedFuture(RecoveryOutcome.waitForPlayer());
    }
    String[] payload = operation.steps().getFirst().payloadHash().split("/", 4);
    if (payload.length < 4) {
      return CompletableFuture.completedFuture(
          RecoveryOutcome.failed("a museum entry with a damaged payload"));
    }
    String id = payload[0];
    String kind = payload[1];
    String key = payload[2];
    String before = payload[3];
    boolean unmoved = ArchiveHash.of(platform.inventories().snapshot(op), false).equals(before);
    return writer
        .submit(() -> {
          if (kind.equals(ADD)) {
            Optional<MuseumFiles.Trophy> trophy = files.trophy(key);
            if (trophy.isPresent() && trophy.get().id().equals(id) && unmoved) {
              files.delete(key);
              return "the item stayed with the op, so it is out of the store";
            }
            return "settled";
          }
          if (files.takenOut(id)) {
            if (unmoved) {
              files.putBack(id);
              return "the item wasn't given, so it is back on its plinth";
            }
            files.forget(id);
          }
          return "settled";
        })
        .thenCompose(what -> {
          LOG.info("Recovered a museum {} at {}: {}", kind, key, what);
          audit.record(AuditLog.SEASONS, "museum " + kind, key, "recovered", what);
          return done(op, operation.season(), id);
        })
        .thenApplyAsync(
            done -> {
              if (hall.resolve(key) instanceof HallService.Resolved.Found found) {
                redraw(found.ref());
              }
              return RecoveryOutcome.finished();
            },
            serverThread);
  }

  /**
   * What a museum plinth shows: what was put in by hand, with its plaque, over its first trophy
   * anchor; and on each egg plinth whose season has ended, a dragon egg with the slayer's name,
   * unless the hand-placed item stands there. Completes on the server thread.
   */
  CompletableFuture<List<HallRenderer.Planned>> plan(HallService.CellRef ref) {
    if (ref.cell().board().isPresent() && ref.cell().anchor(AnchorType.PLAQUE).isPresent()) {
      Anchor plaque = ref.cell().anchor(AnchorType.PLAQUE).get();
      return CompletableFuture.completedFuture(
          List.of(
              new HallRenderer.Planned.Text(
                  above(plaque.at(), 0.1),
                  boardText(ref.cell().board().getAsInt()),
                  new DisplayTag(ref.gallery().id(), ref.cell().id(), 0, DisplayTag.PLAQUE)
                      .toString(),
                  ref.gallery().plaqueScale(plaque))));
    }
    if (ref.cell().anchors(AnchorType.TROPHY).isEmpty()) {
      return CompletableFuture.completedFuture(List.of());
    }
    String key = ref.key();
    return writer
        .submit(() -> new Stored(files.trophy(key), files.item(key)))
        .thenApplyAsync(stored -> plan(ref, stored), serverThread);
  }

  private record Stored(Optional<MuseumFiles.Trophy> trophy, Optional<NeutralItem> item) {}

  private List<HallRenderer.Planned> plan(HallService.CellRef ref, Stored stored) {
    Messages messages = messages();
    List<Anchor> trophies = ref.cell().anchors(AnchorType.TROPHY);
    boolean byHand = stored.item().isPresent() && stored.trophy().isPresent();
    List<HallRenderer.Planned> planned = new ArrayList<>();
    for (int i = 0; i < trophies.size(); i++) {
      Anchor trophy = trophies.get(i);
      if (i == 0 && byHand) {
        MuseumFiles.Trophy t = stored.trophy().get();
        String season = Integer.toString(t.season());
        Message plaque =
            t.label().isPresent()
                ? messages.get(
                    "museum.plaque",
                    "label",
                    t.label().get(),
                    "season",
                    season,
                    "credit",
                    t.credit())
                : messages.get("museum.plaque-unlabelled", "season", season, "credit", t.credit());
        show(ref, trophy, true, stored.item().get(), plaque, planned);
      } else if (trophy.egg().isPresent()) {
        int season = trophy.egg().getAsInt();
        Optional<SeasonFirst> slain = slayer(season);
        List<Message> awards = awardLines(messages, season);
        Message head =
            slain
                .map(s ->
                    messages.get(
                        "museum.egg-plaque",
                        "season",
                        Integer.toString(s.season()),
                        "name",
                        s.name()))
                .orElseGet(
                    () -> messages.get("museum.season-plaque", "season", Integer.toString(season)));
        List<Message> lines = new ArrayList<>(List.of(head));
        lines.addAll(awards);
        Message plaque = lines.size() == 1 ? head : Message.lines(lines);
        if (slain.isPresent()) {
          show(ref, trophy, i == 0, egg(slain.get()), plaque, planned);
        } else if (!awards.isEmpty()) {
          // No slayer, so no egg, but the season's plaque still lists its winners (questions 201).
          plaque(ref, trophy, i == 0, plaque, planned);
        }
      }
    }
    return planned;
  }

  /**
   * One trophy and its plaque: over the cell's plaque anchor for the first trophy anchor, if the
   * cell has one, and otherwise over the trophy itself.
   */
  private static void show(
      HallService.CellRef ref,
      Anchor trophy,
      boolean first,
      NeutralItem item,
      Message plaque,
      List<HallRenderer.Planned> planned) {
    String gallery = ref.gallery().id();
    String cell = ref.cell().id();
    planned.add(
        new HallRenderer.Planned.Item(
            above(trophy.at(), TROPHY_HEIGHT),
            item,
            new DisplayTag(gallery, cell, 0, DisplayTag.TROPHY).toString()));
    plaque(ref, trophy, first, plaque, planned);
  }

  /** A trophy anchor's plaque alone, placed as {@link #show} places it. */
  private static void plaque(
      HallService.CellRef ref,
      Anchor trophy,
      boolean first,
      Message plaque,
      List<HallRenderer.Planned> planned) {
    String gallery = ref.gallery().id();
    String cell = ref.cell().id();
    Optional<Anchor> plaqueAnchor = first ? ref.cell().anchor(AnchorType.PLAQUE) : Optional.empty();
    Position at =
        plaqueAnchor
            .map(p -> above(p.at(), PLAQUE_HEIGHT))
            .orElseGet(() -> above(trophy.at(), PLAQUE_OVER_TROPHY));
    planned.add(
        new HallRenderer.Planned.Text(
            at, plaque, new DisplayTag(gallery, cell, 0, DisplayTag.PLAQUE).toString()));
  }

  /** A line for each award a season gave, once its Intermission has worked them out. */
  private List<Message> awardLines(Messages messages, int season) {
    return state
        .get()
        .flatMap(s -> s.awards(season))
        .map(SeasonAwards::given)
        .orElse(List.of())
        .stream()
        .map(award ->
            messages.get(
                "museum.award-line",
                "award",
                Awards.name(messages, award.id()),
                "winners",
                Awards.names(
                    messages, award.winners().stream().map(SeasonAwards.Winner::name).toList())))
        .toList();
  }

  /** The slayer of an egg plinth's season, if it is one and they are on record. */
  private Optional<SeasonFirst> slain(Anchor trophy) {
    return trophy.egg().isPresent() ? slayer(trophy.egg().getAsInt()) : Optional.empty();
  }

  /** The slayer of a season up to the one played now, once its dragon has fallen (1.8.4). */
  private Optional<SeasonFirst> slayer(int season) {
    Optional<SeasonState> current = state.get();
    if (current.isEmpty()) {
      return Optional.empty();
    }
    SeasonState s = current.get();
    // From the kill (1.8.4): the slayer holds the real egg, and the museum shows a copy at once.
    if (season > s.season()) {
      return Optional.empty();
    }
    return s.firsts(season).stream().filter(f -> f.key().equals(FirstsTracker.DRAGON)).findFirst();
  }

  /** A museum cell with a trophy anchor, by {@code gallery:cell}. */
  private Optional<HallService.CellRef> plinth(String name) {
    if (hall.resolve(name) instanceof HallService.Resolved.Found found
        && found.ref().gallery().kind() == Gallery.Kind.MUSEUM
        && found.ref().cell().anchor(AnchorType.TROPHY).isPresent()) {
      return Optional.of(found.ref());
    }
    return Optional.empty();
  }

  private void redraw(HallService.CellRef ref) {
    if (reconciler != null) {
      var _ = reconciler.reconcile(ref);
    }
  }

  private @Nullable Void failed(CommandSource source, String what, Throwable failure) {
    LOG.error("{} failed", what, failure);
    source.reply(messages().get("museum.failed", "error", String.valueOf(failure.getMessage())));
    return null;
  }

  private String name(PlayerId player) {
    return platform.players().find(player).map(PlayerRef::name).orElse(player.toString());
  }

  private static String payload(String id, String kind, String key, String before) {
    return id + "/" + kind + "/" + key + "/" + before;
  }

  private static Position above(Position block, double height) {
    return Position.of(
        block.dimension(), block.blockX() + 0.5, block.blockY() + height, block.blockZ() + 0.5);
  }

  /** The item's id, such as {@code minecraft:heavy_core}, from its vanilla data. */
  static String itemId(NeutralItem item) {
    try {
      return Nbt.read(item.nbt()).get("id") instanceof String id ? id : "?";
    } catch (IOException e) {
      return "?";
    }
  }

  private Messages messages() {
    return config.get().messages();
  }
}
