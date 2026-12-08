// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.hall;

import com.petepeterepeat.seasons.core.command.ArgumentType;
import com.petepeterepeat.seasons.core.command.Arguments;
import com.petepeterepeat.seasons.core.command.CommandNode;
import com.petepeterepeat.seasons.core.command.CommandSource;
import com.petepeterepeat.seasons.core.command.Words;
import com.petepeterepeat.seasons.core.config.ConfigHolder;
import com.petepeterepeat.seasons.core.message.Messages;
import com.petepeterepeat.seasons.core.port.Platform;
import com.petepeterepeat.seasons.core.port.PlayerRef;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/**
 * Moving cells' contents by command (M14): {@code /hof cell contents swap|move|undo}, {@code /hof
 * gallery shift} and {@code /hof gallery order}. Merged into the {@code /hof} tree.
 */
public final class CellMoveCommands {
  private static final String DRY_RUN = "--dry-run";
  private static final String FORCE = "--force";

  private final Platform platform;
  private final ConfigHolder config;
  private final HallService hall;
  private final CellMoves moves;
  private final GalleryOrder order;

  public CellMoveCommands(
      Platform platform,
      ConfigHolder config,
      HallService hall,
      CellMoves moves,
      GalleryOrder order) {
    this.platform = platform;
    this.config = config;
    this.hall = hall;
    this.moves = moves;
    this.order = order;
  }

  public CommandNode root() {
    return CommandNode.literal("hof")
        .then(
            CommandNode.literal("cell")
                .permission(HallCommands.PERMISSION_ADMIN)
                .then(
                    CommandNode.literal("contents")
                        .then(
                            CommandNode.literal("swap")
                                .then(
                                    CommandNode.argument("cell", ArgumentType.id())
                                        .then(
                                            CommandNode.argument("other", ArgumentType.id())
                                                .executes(this::swap)
                                                .then(
                                                    CommandNode.argument(
                                                            "options", ArgumentType.greedy())
                                                        .suggests((s, t) -> List.of(DRY_RUN))
                                                        .executes(this::swap)))))
                        .then(
                            CommandNode.literal("move")
                                .then(
                                    CommandNode.argument("cell", ArgumentType.id())
                                        .then(
                                            CommandNode.argument("other", ArgumentType.id())
                                                .executes(this::move)
                                                .then(
                                                    CommandNode.argument(
                                                            "options", ArgumentType.greedy())
                                                        .suggests((s, t) -> List.of(DRY_RUN))
                                                        .executes(this::move)))))
                        .then(
                            CommandNode.literal("undo")
                                .executes(this::undo)
                                .then(
                                    CommandNode.argument("options", ArgumentType.greedy())
                                        .suggests((s, t) -> List.of(FORCE))
                                        .executes(this::undo)))))
        .then(
            CommandNode.literal("gallery")
                .permission(HallCommands.PERMISSION_ADMIN)
                .then(
                    CommandNode.literal("shift")
                        .then(
                            CommandNode.argument("gallery", ArgumentType.id())
                                .then(
                                    CommandNode.argument("from", ArgumentType.id())
                                        .then(
                                            CommandNode.argument("to", ArgumentType.id())
                                                .executes(this::shift)
                                                .then(
                                                    CommandNode.argument(
                                                            "options", ArgumentType.greedy())
                                                        .suggests((s, t) -> List.of(DRY_RUN))
                                                        .executes(this::shift))))))
                .then(
                    CommandNode.literal("order")
                        .then(
                            CommandNode.argument("gallery", ArgumentType.id())
                                .then(
                                    CommandNode.literal("by")
                                        .then(
                                            CommandNode.argument("by", ArgumentType.word())
                                                .suggests(
                                                    (s, t) -> List.of("rank", "name", "first-join"))
                                                .executes(this::order)
                                                .then(
                                                    CommandNode.argument(
                                                            "options", ArgumentType.greedy())
                                                        .suggests((s, t) -> List.of(DRY_RUN))
                                                        .executes(this::order)))))))
        .build();
  }

  void swap(CommandSource source, Arguments arguments) {
    pair(source, arguments, false);
  }

  void move(CommandSource source, Arguments arguments) {
    pair(source, arguments, true);
  }

  private void pair(CommandSource source, Arguments arguments, boolean intoEmpty) {
    Optional<List<String>> options = options(source, arguments, List.of(DRY_RUN));
    if (options.isEmpty()) {
      return;
    }
    Optional<HallService.CellRef> a = cell(source, arguments.string("cell"));
    Optional<HallService.CellRef> b =
        a.isEmpty() ? Optional.empty() : cell(source, arguments.string("other"));
    if (b.isEmpty()) {
      return;
    }
    boolean dryRun = options.get().contains(DRY_RUN);
    CompletableFuture<CellMoves.Result> result =
        intoEmpty
            ? moves.move(a.get(), b.get(), actor(source), source.player(), dryRun)
            : moves.swap(a.get(), b.get(), actor(source), source.player(), dryRun);
    var _ = result.thenAccept(r -> reply(source, r, intoEmpty));
  }

  private void reply(CommandSource source, CellMoves.Result result, boolean intoEmpty) {
    switch (result) {
      case CellMoves.Result.Refused refused -> refusedReply(source, refused);
      case CellMoves.Result.Done done -> {
        String key =
            (done.dryRun() ? "hof.move.would-" : "hof.move.") + (intoEmpty ? "move" : "swap");
        source.reply(
            messages()
                .get(
                    key,
                    "cell",
                    done.a().key(),
                    "other",
                    done.b().key(),
                    "turn",
                    Integer.toString(done.turn() * 90)));
        if (!done.dryRun()) {
          hall.claimMoveUndo(source, done.a().key());
          source.reply(messages().get("hof.move.undo-offer"));
        }
      }
    }
  }

  private void refusedReply(CommandSource source, CellMoves.Result.Refused refused) {
    source.reply(
        messages().get("hof.move." + refused.key(), refused.placeholders().toArray(String[]::new)));
  }

  /** {@code /hof undo} after a move: the move that cell was last in, put back. */
  public void undoFor(CommandSource source, String cell) {
    var _ =
        moves
            .undo(Optional.of(cell), actor(source), source.player(), false)
            .thenAccept(result -> undoReply(source, result));
  }

  private void undoReply(CommandSource source, CellMoves.Result result) {
    switch (result) {
      case CellMoves.Result.Refused refused -> refusedReply(source, refused);
      case CellMoves.Result.Done done ->
          source.reply(
              messages().get("hof.move.undone", "cell", done.a().key(), "other", done.b().key()));
    }
  }

  void undo(CommandSource source, Arguments arguments) {
    List<String> words = Words.of(arguments.optionalString("options").orElse(""));
    boolean force = words.contains(FORCE);
    Optional<String> cell = Optional.empty();
    for (String word : words) {
      if (word.equals(FORCE)) {
        continue;
      }
      if (word.startsWith("--")) {
        source.reply(messages().get("hof.move.unknown-flag", "flag", word));
        return;
      }
      Optional<HallService.CellRef> ref = cell(source, word);
      if (ref.isEmpty()) {
        return;
      }
      cell = Optional.of(ref.get().key());
    }
    var _ =
        moves
            .undo(cell, actor(source), source.player(), force)
            .thenAccept(result -> {
              switch (result) {
                case CellMoves.Result.Refused refused -> refusedReply(source, refused);
                case CellMoves.Result.Done done ->
                    source.reply(
                        messages()
                            .get(
                                "hof.move.undone",
                                "cell",
                                done.a().key(),
                                "other",
                                done.b().key()));
              }
            });
  }

  void shift(CommandSource source, Arguments arguments) {
    Optional<List<String>> options = options(source, arguments, List.of(DRY_RUN));
    if (options.isEmpty()) {
      return;
    }
    Optional<Gallery> gallery = gallery(source, arguments.string("gallery"));
    if (gallery.isEmpty()) {
      return;
    }
    String from = arguments.string("from");
    String to = arguments.string("to");
    Optional<List<GalleryOrder.Step>> steps = GalleryOrder.shift(gallery.get(), from, to);
    if (steps.isEmpty()) {
      source.reply(
          messages()
              .get("hof.move.bad-shift", "gallery", gallery.get().id(), "from", from, "to", to));
      return;
    }
    runSteps(source, steps.get(), options.get().contains(DRY_RUN), gallery.get());
  }

  void order(CommandSource source, Arguments arguments) {
    Optional<List<String>> options = options(source, arguments, List.of(DRY_RUN));
    if (options.isEmpty()) {
      return;
    }
    Optional<Gallery> gallery = gallery(source, arguments.string("gallery"));
    if (gallery.isEmpty()) {
      return;
    }
    String word = arguments.string("by");
    Optional<GalleryOrder.By> by = GalleryOrder.By.of(word);
    if (by.isEmpty()) {
      source.reply(messages().get("hof.move.bad-order", "by", word));
      return;
    }
    boolean dryRun = options.get().contains(DRY_RUN);
    var _ =
        order
            .plan(gallery.get(), by.get())
            .thenAccept(steps -> runSteps(source, steps, dryRun, gallery.get()));
  }

  private void runSteps(
      CommandSource source, List<GalleryOrder.Step> steps, boolean dryRun, Gallery gallery) {
    if (steps.isEmpty()) {
      source.reply(messages().get("hof.move.in-order", "gallery", gallery.id()));
      return;
    }
    if (dryRun) {
      source.reply(
          messages()
              .get(
                  "hof.move.plan",
                  "gallery",
                  gallery.id(),
                  "count",
                  Integer.toString(steps.size())));
      for (GalleryOrder.Step step : steps) {
        source.reply(
            messages()
                .get(
                    step.move() ? "hof.move.plan-move" : "hof.move.plan-swap",
                    "cell",
                    step.a().cell().id(),
                    "other",
                    step.b().cell().id()));
      }
      return;
    }
    if (!moves.supported()) {
      source.reply(messages().get("hof.move.unsupported"));
      return;
    }
    var _ =
        order
            .run(steps, actor(source), source.player())
            .thenAccept(outcome -> {
              if (outcome.stopped().isPresent()) {
                source.reply(
                    messages()
                        .get(
                            "hof.move.stopped",
                            "done",
                            Integer.toString(outcome.done()),
                            "count",
                            Integer.toString(steps.size())));
                refusedReply(source, outcome.stopped().get());
              } else {
                source.reply(
                    messages()
                        .get(
                            "hof.move.ordered",
                            "gallery",
                            gallery.id(),
                            "count",
                            Integer.toString(outcome.done())));
              }
            });
  }

  private Optional<List<String>> options(
      CommandSource source, Arguments arguments, List<String> allowed) {
    List<String> words = Words.of(arguments.optionalString("options").orElse(""));
    for (String word : words) {
      if (!allowed.contains(word)) {
        source.reply(messages().get("hof.move.unknown-flag", "flag", word));
        return Optional.empty();
      }
    }
    return Optional.of(words);
  }

  private Optional<Gallery> gallery(CommandSource source, String id) {
    Optional<Gallery> found = hall.gallery(id);
    if (found.isEmpty()) {
      source.reply(messages().get("hof.no-gallery", "gallery", id));
    }
    return found;
  }

  private Optional<HallService.CellRef> cell(CommandSource source, String name) {
    return switch (hall.resolve(name)) {
      case HallService.Resolved.Found found -> Optional.of(found.ref());
      case HallService.Resolved.NotFound notFound -> {
        source.reply(messages().get("hof.no-cell", "cell", name));
        yield Optional.empty();
      }
      case HallService.Resolved.Ambiguous ambiguous -> {
        source.reply(messages().get("hof.ambiguous-cell", "cell", name));
        yield Optional.empty();
      }
    };
  }

  private String actor(CommandSource source) {
    return source
        .player()
        .flatMap(p -> platform.players().find(p))
        .map(PlayerRef::name)
        .orElse("console");
  }

  private Messages messages() {
    return config.get().messages();
  }
}
