// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.hall;

import com.petepeterepeat.seasons.core.command.ArgumentType;
import com.petepeterepeat.seasons.core.command.Arguments;
import com.petepeterepeat.seasons.core.command.CommandNode;
import com.petepeterepeat.seasons.core.command.CommandSource;
import com.petepeterepeat.seasons.core.command.Flags;
import com.petepeterepeat.seasons.core.config.ConfigHolder;
import com.petepeterepeat.seasons.core.message.Messages;
import com.petepeterepeat.seasons.core.port.Displays.Outline;
import com.petepeterepeat.seasons.core.port.Platform;
import com.petepeterepeat.seasons.core.port.PlayerId;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/**
 * Laying out, clearing and redrawing cells by hand (1.8.2): {@code /hof cell layout <cell|gallery>
 * [--dry-run]} then {@code confirm}, {@code /hof cell clear <cell> [--keep-anchors] [--dry-run]},
 * {@code /hof cell clear undo [cell] [--force]} and {@code /hof gallery render <gallery>}.
 */
public final class CellLayoutCommands {
  private static final String DRY_RUN = "--dry-run";
  private static final String KEEP_ANCHORS = "--keep-anchors";
  private static final String FORCE = "--force";
  private static final String OWNED = "--owned";
  private static final java.util.regex.Pattern WORDS = java.util.regex.Pattern.compile("\\s+");

  /** How long a layout waits for {@code confirm}. */
  static final Duration WAIT = Duration.ofMinutes(2);

  private final ConfigHolder config;
  private final HallService hall;
  private final Optional<CellLayouts> layouts;
  private final HallRenderer renderer;
  private final Clock clock;
  private final Executor serverThread;

  /** Layouts shown as outlines and waiting for {@code confirm}, by who asked; server thread. */
  private final Map<String, Waiting> waiting = new HashMap<>();

  private record Waiting(List<CellLayouts.Result.Done> planned, Instant expires) {}

  public CellLayoutCommands(
      Platform platform,
      ConfigHolder config,
      HallService hall,
      Optional<CellLayouts> layouts,
      HallRenderer renderer,
      Clock clock) {
    this.config = config;
    this.hall = hall;
    this.layouts = layouts;
    this.renderer = renderer;
    this.clock = clock;
    this.serverThread = platform.scheduler()::runGlobal;
  }

  public CommandNode root() {
    return CommandNode.literal("hof")
        .then(
            CommandNode.literal("cell")
                .permission(HallCommands.PERMISSION_ADMIN)
                .then(
                    CommandNode.literal("layout")
                        .then(CommandNode.literal("confirm").executes(this::confirm))
                        .then(CommandNode.literal("cancel").executes(this::cancel))
                        .then(
                            CommandNode.argument("target", ArgumentType.id())
                                .executes(this::layout)
                                .then(
                                    CommandNode.argument("options", ArgumentType.greedy())
                                        .executes(this::layout))))
                .then(
                    CommandNode.literal("clear")
                        .then(
                            CommandNode.literal("undo")
                                .executes(this::undo)
                                .then(
                                    CommandNode.argument("options", ArgumentType.greedy())
                                        .executes(this::undo)))
                        .then(
                            CommandNode.argument("cell", ArgumentType.id())
                                .executes(this::clear)
                                .then(
                                    CommandNode.argument("options", ArgumentType.greedy())
                                        .executes(this::clear)))))
        .then(
            CommandNode.literal("gallery")
                .permission(HallCommands.PERMISSION_ADMIN)
                .then(
                    CommandNode.literal("render")
                        .then(
                            CommandNode.argument("gallery", ArgumentType.id())
                                .executes(this::render))))
        .build();
  }

  /** The outlines of the layouts a player is asked to confirm, for {@link HallOutlines}. */
  public List<Outline> previews(PlayerId player) {
    Waiting found = waiting.get(player.uuid().toString());
    if (found == null || !clock.instant().isBefore(found.expires())) {
      return List.of();
    }
    List<Outline> boxes = new ArrayList<>();
    for (CellLayouts.Result.Done done : found.planned()) {
      done.ref()
          .cell()
          .bounds()
          .ifPresent(b ->
              boxes.add(
                  new Outline(b.min(), b.max(), "preview", Optional.of(done.ref().cell().id()))));
      for (Anchor anchor : done.plan().anchors()) {
        Bounds at =
            new Bounds(
                anchor.at().dimension(),
                anchor.at().blockX(),
                anchor.at().blockY(),
                anchor.at().blockZ(),
                anchor.at().blockX(),
                anchor.at().blockY() + (anchor.type() == AnchorType.FIGURE ? 1 : 0),
                anchor.at().blockZ());
        String kind = Outline.KINDS.contains(anchor.type().id()) ? anchor.type().id() : "point";
        boxes.add(new Outline(at.min(), at.max(), kind, Optional.of(anchor.type().id())));
      }
    }
    return boxes;
  }

  private Optional<CellLayouts> layouts(CommandSource source) {
    if (layouts.isEmpty()) {
      source.reply(messages().get("hof.layout.no-journal"));
    }
    return layouts;
  }

  private Optional<Flags.Parsed.Ok> flags(
      CommandSource source, Arguments arguments, Set<String> known) {
    Flags.Parsed parsed = Flags.parse(arguments.optionalString("options"), known);
    if (parsed instanceof Flags.Parsed.Unknown unknown) {
      source.reply(messages().get("hof.layout.unknown-flag", "flag", unknown.word()));
      return Optional.empty();
    }
    return Optional.of((Flags.Parsed.Ok) parsed);
  }

  /** The cells a target names: one cell, or every unowned cell of a gallery. */
  private Optional<List<HallService.CellRef>> targets(CommandSource source, String target) {
    Optional<Gallery> gallery = hall.gallery(target);
    if (gallery.isPresent()) {
      int season = gallery.get().season();
      List<HallService.CellRef> cells = new ArrayList<>();
      for (Cell cell : gallery.get().cells()) {
        if (cell.owner(season).isEmpty() && cell.bounds().isPresent()) {
          cells.add(new HallService.CellRef(gallery.get(), cell));
        }
      }
      return Optional.of(cells);
    }
    return switch (hall.resolve(target)) {
      case HallService.Resolved.Found found -> Optional.of(List.of(found.ref()));
      case HallService.Resolved.NotFound notFound -> {
        source.reply(messages().get("hof.no-cell", "cell", target));
        yield Optional.empty();
      }
      case HallService.Resolved.Ambiguous ambiguous -> {
        source.reply(messages().get("hof.ambiguous-cell", "cell", target));
        yield Optional.empty();
      }
    };
  }

  /** {@code /hof cell layout <cell|gallery> [--dry-run]}: shown, then {@code confirm}. */
  void layout(CommandSource source, Arguments arguments) {
    Optional<CellLayouts> laying = layouts(source);
    Optional<Flags.Parsed.Ok> flags = flags(source, arguments, Set.of(DRY_RUN));
    if (laying.isEmpty() || flags.isEmpty()) {
      return;
    }
    Optional<List<HallService.CellRef>> cells = targets(source, arguments.string("target"));
    if (cells.isEmpty()) {
      return;
    }
    boolean dryRun = flags.get().has(DRY_RUN);
    var _ =
        all(cells.get(), ref -> laying.get().layout(ref, actor(source), source.player(), true))
            .thenAcceptAsync(
                results -> {
                  List<CellLayouts.Result.Done> planned = new ArrayList<>();
                  for (CellLayouts.Result result : results) {
                    describe(source, result);
                    if (result instanceof CellLayouts.Result.Done done) {
                      planned.add(done);
                    }
                  }
                  if (planned.isEmpty()) {
                    source.reply(messages().get("hof.layout.nothing-to-do"));
                    return;
                  }
                  if (dryRun) {
                    return;
                  }
                  waiting.put(
                      key(source), new Waiting(List.copyOf(planned), clock.instant().plus(WAIT)));
                  source.reply(
                      messages()
                          .get("hof.layout.confirm", "count", Integer.toString(planned.size())));
                },
                serverThread);
  }

  /** {@code /hof cell layout confirm}. */
  void confirm(CommandSource source, Arguments arguments) {
    Optional<CellLayouts> laying = layouts(source);
    if (laying.isEmpty()) {
      return;
    }
    Waiting found = waiting.remove(key(source));
    if (found == null || !clock.instant().isBefore(found.expires())) {
      source.reply(messages().get("hof.layout.nothing-waiting"));
      return;
    }
    var _ =
        all(
                found.planned().stream().map(CellLayouts.Result.Done::ref).toList(),
                ref -> laying.get().layout(ref, actor(source), source.player(), false))
            .thenAcceptAsync(
                results -> {
                  int done = 0;
                  Optional<String> last = Optional.empty();
                  for (CellLayouts.Result result : results) {
                    if (result instanceof CellLayouts.Result.Done d) {
                      done++;
                      last = Optional.of(d.ref().key());
                      if (d.plan().changesBlocks()) {
                        hall.claimCellUndo(source, d.ref().key());
                      }
                      redraw(d.ref());
                    } else {
                      describe(source, result);
                    }
                  }
                  source.reply(messages().get("hof.layout.done", "count", Integer.toString(done)));
                  if (last.isPresent()) {
                    source.reply(messages().get("hof.layout.undo-offer", "cell", last.get()));
                  }
                },
                serverThread);
  }

  void cancel(CommandSource source, Arguments arguments) {
    source.reply(
        messages()
            .get(
                waiting.remove(key(source)) != null
                    ? "hof.layout.cancelled"
                    : "hof.layout.nothing-waiting"));
  }

  /** {@code /hof cell clear <cell> [--keep-anchors] [--owned] [--dry-run]}. */
  void clear(CommandSource source, Arguments arguments) {
    Optional<CellLayouts> laying = layouts(source);
    Optional<Flags.Parsed.Ok> flags =
        flags(source, arguments, Set.of(DRY_RUN, KEEP_ANCHORS, OWNED));
    if (laying.isEmpty() || flags.isEmpty()) {
      return;
    }
    String name = arguments.string("cell");
    if (!(hall.resolve(name) instanceof HallService.Resolved.Found(HallService.CellRef ref))) {
      source.reply(messages().get("hof.no-cell", "cell", name));
      return;
    }
    Optional<PlayerId> owner = ref.cell().owner(ref.gallery().season());
    boolean dryRun = flags.get().has(DRY_RUN);
    if (owner.isPresent() && !dryRun && !flags.get().has(OWNED)) {
      source.reply(
          messages()
              .get("hof.layout.clear-owned", "cell", ref.key(), "name", hall.nameOf(owner.get())));
      return;
    }
    boolean keep = flags.get().has(KEEP_ANCHORS);
    var _ =
        laying
            .get()
            .clear(ref, actor(source), source.player(), keep, dryRun)
            .thenAcceptAsync(
                result -> {
                  if (result instanceof CellLayouts.Result.Done done) {
                    if (dryRun) {
                      source.reply(messages().get("hof.layout.would-clear", "cell", ref.key()));
                      return;
                    }
                    hall.claimCellUndo(source, done.ref().key());
                    if (!keep) {
                      renderer.clear(done.ref());
                    } else {
                      redraw(done.ref());
                    }
                    source.reply(messages().get("hof.layout.cleared", "cell", ref.key()));
                    source.reply(messages().get("hof.layout.undo-offer", "cell", ref.key()));
                  } else {
                    describe(source, result);
                  }
                },
                serverThread);
  }

  /** {@code /hof cell clear undo [cell] [--force]}. */
  void undo(CommandSource source, Arguments arguments) {
    Optional<CellLayouts> laying = layouts(source);
    if (laying.isEmpty()) {
      return;
    }
    List<String> words = new ArrayList<>();
    boolean force = false;
    for (String word : WORDS.split(arguments.optionalString("options").orElse("").trim(), -1)) {
      if (word.isEmpty()) {
        continue;
      }
      if (word.equals(FORCE)) {
        force = true;
      } else if (word.startsWith("--")) {
        source.reply(messages().get("hof.layout.unknown-flag", "flag", word));
        return;
      } else {
        words.add(word);
      }
    }
    Optional<HallService.CellRef> ref = Optional.empty();
    if (!words.isEmpty()) {
      if (!(hall.resolve(words.getFirst())
          instanceof HallService.Resolved.Found(HallService.CellRef found))) {
        source.reply(messages().get("hof.no-cell", "cell", words.getFirst()));
        return;
      }
      ref = Optional.of(found);
    }
    undoCell(source, ref, force);
  }

  /** Puts a cell back from its last layout or clear: for {@code /hof undo} too. */
  public void undoCell(CommandSource source, Optional<HallService.CellRef> ref, boolean force) {
    Optional<CellLayouts> laying = layouts(source);
    if (laying.isEmpty()) {
      return;
    }
    var _ =
        laying
            .get()
            .undo(ref, actor(source), source.player(), force)
            .thenAcceptAsync(
                result -> {
                  if (result instanceof CellLayouts.Result.Done done) {
                    redraw(done.ref());
                    source.reply(messages().get("hof.layout.undone", "cell", done.ref().key()));
                  } else {
                    describe(source, result);
                  }
                },
                serverThread);
  }

  /** {@code /hof gallery render <gallery>}: every owned cell drawn again now. */
  void render(CommandSource source, Arguments arguments) {
    String id = arguments.string("gallery");
    Optional<Gallery> gallery = hall.gallery(id);
    if (gallery.isEmpty()) {
      source.reply(messages().get("hof.no-gallery", "gallery", id));
      return;
    }
    int season = gallery.get().season();
    int count = 0;
    for (Cell cell : gallery.get().cells()) {
      Optional<PlayerId> owner = cell.owner(season);
      if (owner.isPresent()) {
        count++;
        var _ = renderer.render(owner.get(), season);
      }
    }
    source.reply(
        messages().get("hof.layout.rendered", "gallery", id, "count", Integer.toString(count)));
  }

  /** Draws an owned cell's displays again, as its anchors moved. */
  private void redraw(HallService.CellRef ref) {
    int season = ref.gallery().season();
    ref.cell()
        .owner(season)
        .ifPresent(owner -> {
          var _ = renderer.render(owner, season);
        });
  }

  private void describe(CommandSource source, CellLayouts.Result result) {
    Messages messages = messages();
    switch (result) {
      case CellLayouts.Result.Done done -> {
        DefaultLayout.Plan plan = done.plan();
        String anchors =
            String.join(", ", plan.anchors().stream().map(a -> a.type().id()).toList());
        source.reply(
            messages.get(
                plan.clear() ? "hof.layout.plan-clear" : "hof.layout.plan",
                "cell",
                done.ref().key(),
                "anchors",
                anchors.isEmpty() ? "-" : anchors));
        if (!plan.missed().isEmpty()) {
          source.reply(
              messages.get(
                  "hof.layout.missed",
                  "cell",
                  done.ref().key(),
                  "anchors",
                  String.join(", ", plan.missed().stream().map(AnchorType::id).toList())));
        }
      }
      case CellLayouts.Result.Nothing nothing ->
          source.reply(messages.get("hof.layout.has-all", "cell", nothing.ref().key()));
      case CellLayouts.Result.Refused refused ->
          source.reply(
              messages.get(
                  "hof.layout." + refused.key(), refused.placeholders().toArray(String[]::new)));
    }
  }

  /** Runs one step per cell, one after another, collecting what each came to. */
  private static CompletableFuture<List<CellLayouts.Result>> all(
      List<HallService.CellRef> cells,
      java.util.function.Function<HallService.CellRef, CompletableFuture<CellLayouts.Result>>
          step) {
    List<CellLayouts.Result> out = new ArrayList<>();
    CompletableFuture<Void> chain = CompletableFuture.completedFuture(null);
    for (HallService.CellRef ref : cells) {
      chain = chain.thenCompose(previous -> step.apply(ref).thenAccept(out::add));
    }
    return chain.thenApply(done -> out);
  }

  private String actor(CommandSource source) {
    return source.player().map(hall::nameOf).orElse("console");
  }

  private static String key(CommandSource source) {
    return source.player().map(p -> p.uuid().toString()).orElse("console");
  }

  private Messages messages() {
    return config.get().messages();
  }
}
