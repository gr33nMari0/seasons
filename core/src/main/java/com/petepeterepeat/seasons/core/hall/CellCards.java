// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.hall;

import com.petepeterepeat.seasons.core.command.ArgumentType;
import com.petepeterepeat.seasons.core.command.Arguments;
import com.petepeterepeat.seasons.core.command.CommandNode;
import com.petepeterepeat.seasons.core.command.CommandSource;
import com.petepeterepeat.seasons.core.config.ConfigHolder;
import com.petepeterepeat.seasons.core.message.Messages;
import com.petepeterepeat.seasons.core.player.PlayerLookup;
import com.petepeterepeat.seasons.core.player.PlayerStore;
import com.petepeterepeat.seasons.core.port.Menus;
import com.petepeterepeat.seasons.core.port.Platform;
import com.petepeterepeat.seasons.core.port.PlayerId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Players' cells by hand (M11 plan, H2): {@code /hof cell placeholder} for someone who will never
 * return, {@code /hof cell card} for the lines on an imported or placeholder cell's plaque and
 * card, and {@code /hof cell render} to draw one cell now. Merged into the {@code /hof} tree.
 */
public final class CellCards {
  /** How many lines a card may have, and how long each may be. */
  static final int MAX_LINES = 6;

  static final int MAX_LENGTH = 100;

  private final Platform platform;
  private final ConfigHolder config;
  private final HallService hall;
  private final HallRenderer renderer;
  private final Reconciler reconciler;
  private final PlayerStore players;
  private final CellEdits edits;

  public CellCards(
      Platform platform,
      ConfigHolder config,
      HallService hall,
      HallRenderer renderer,
      Reconciler reconciler,
      PlayerStore players,
      CellEdits edits) {
    this.platform = platform;
    this.config = config;
    this.hall = hall;
    this.renderer = renderer;
    this.reconciler = reconciler;
    this.players = players;
    this.edits = edits;
  }

  public CommandNode root() {
    return CommandNode.literal("hof")
        .then(
            CommandNode.literal("cell")
                .permission(HallCommands.PERMISSION_ADMIN)
                .then(
                    CommandNode.literal("render")
                        .then(
                            CommandNode.argument("cell", ArgumentType.id()).executes(this::render)))
                .then(
                    CommandNode.literal("placeholder")
                        .then(
                            CommandNode.argument("cell", ArgumentType.id())
                                .then(
                                    CommandNode.argument("player", ArgumentType.word())
                                        .executes(this::placeholder))))
                .then(
                    CommandNode.literal("card")
                        .then(
                            CommandNode.argument("cell", ArgumentType.id())
                                .executes(this::show)
                                .then(
                                    CommandNode.literal("edit")
                                        .executes(this::edit)
                                        .then(
                                            CommandNode.argument("lines", ArgumentType.greedy())
                                                .executes(this::edit)))
                                .then(CommandNode.literal("clear").executes(this::clear)))))
        .build();
  }

  void render(CommandSource source, Arguments arguments) {
    Optional<HallService.CellRef> found = cell(source, arguments);
    if (found.isEmpty()) {
      return;
    }
    HallService.CellRef ref = found.get();
    if (ref.gallery().kind() == Gallery.Kind.LEGACY) {
      source.reply(messages().get("hof.why.legacy", "cell", ref.key()));
      return;
    }
    if (ref.cell().bounds().isEmpty()) {
      source.reply(messages().get("hof.why.no-bounds", "cell", ref.key()));
      return;
    }
    var _ =
        reconciler
            .reconcile(ref)
            .whenCompleteAsync(
                (repairs, failure) ->
                    source.reply(
                        failure == null
                            ? messages()
                                .get(
                                    repairs == 0 ? "hof.cell.rendered-same" : "hof.cell.rendered",
                                    "cell",
                                    ref.key(),
                                    "count",
                                    Integer.toString(repairs))
                            : messages()
                                .get(
                                    "hof.reconcile-failed",
                                    "gallery",
                                    ref.key(),
                                    "error",
                                    String.valueOf(failure.getMessage()))),
                platform.scheduler()::runGlobal);
  }

  void placeholder(CommandSource source, Arguments arguments) {
    Optional<HallService.CellRef> found = cell(source, arguments);
    if (found.isEmpty()) {
      return;
    }
    HallService.CellRef ref = found.get();
    Gallery gallery = ref.gallery();
    if (gallery.kind() != Gallery.Kind.SEASON) {
      source.reply(messages().get("hof.placeholder.not-season", "gallery", gallery.id()));
      return;
    }
    if (edits.held(source, gallery)) {
      return;
    }
    String name = arguments.string("player");
    if (name.equals("none")) {
      if (!ref.cell().placeholder()) {
        source.reply(messages().get("hof.placeholder.none", "cell", ref.key()));
        return;
      }
      renderer.clear(ref);
      edits.saved(
          source,
          hall.save(gallery.withCell(ref.cell().withPlaceholder(false))),
          messages().get("hof.placeholder.removed", "cell", ref.key()));
      return;
    }
    Optional<PlayerId> player = player(name);
    if (player.isEmpty()) {
      source.reply(messages().get("hof.unknown-player", "name", name));
      return;
    }
    int season = gallery.season();
    Optional<PlayerId> owner = ref.cell().owner(season);
    if (owner.isPresent() && !owner.get().equals(player.get())) {
      source.reply(
          messages()
              .get("hof.placeholder.owned", "cell", ref.key(), "name", hall.nameOf(owner.get())));
      return;
    }
    PlayerId shown = player.get();
    var _ =
        hall.hasArchive(shown, season)
            .whenCompleteAsync(
                (archived, failure) -> {
                  if (failure != null) {
                    source.reply(messages().get("hof.why.unreadable", "name", name));
                  } else if (archived) {
                    source.reply(
                        messages()
                            .get(
                                "hof.placeholder.archived",
                                "name",
                                hall.nameOf(shown),
                                "season",
                                Integer.toString(season)));
                  } else {
                    place(source, ref.key(), shown);
                  }
                },
                platform.scheduler()::runGlobal);
  }

  /** Gives a cell to a player who has no archive for its season, and shows their placeholder. */
  private void place(CommandSource source, String key, PlayerId player) {
    if (!(hall.resolve(key) instanceof HallService.Resolved.Found(HallService.CellRef ref))) {
      source.reply(messages().get("hof.no-cell", "cell", key));
      return;
    }
    Gallery gallery = ref.gallery();
    int season = gallery.season();
    if (edits.held(source, gallery)) {
      return;
    }
    Optional<PlayerId> owner = ref.cell().owner(season);
    if (owner.isPresent() && !owner.get().equals(player)) {
      source.reply(
          messages()
              .get("hof.placeholder.owned", "cell", ref.key(), "name", hall.nameOf(owner.get())));
      return;
    }
    // A player owns one cell a season: any other cell of theirs is freed.
    Optional<HallService.CellRef> other = hall.cellOf(player, season);
    if (other.isPresent() && !other.get().key().equals(ref.key())) {
      renderer.clear(other.get());
      var _ = hall.assign(other.get(), season, Optional.empty());
    }
    Gallery now = hall.gallery(gallery.id()).orElse(gallery);
    Cell next =
        now.cell(ref.cell().id())
            .orElse(ref.cell())
            .withOwner(season, Optional.of(player))
            .withPlaceholder(true);
    var save = hall.save(now.withCell(next));
    var _ = renderer.render(player, season);
    edits.saved(
        source,
        save,
        messages()
            .get(
                "hof.placeholder.added",
                "cell",
                ref.key(),
                "name",
                hall.nameOf(player),
                "season",
                Integer.toString(season)));
  }

  /** {@code /hof cell card <cell>}: what it says now. */
  void show(CommandSource source, Arguments arguments) {
    Optional<HallService.CellRef> found = cell(source, arguments);
    if (found.isEmpty()) {
      return;
    }
    List<String> card = found.get().cell().card();
    source.reply(
        messages()
            .get(
                card.isEmpty() ? "hof.card.empty" : "hof.card.shows",
                "cell",
                found.get().key(),
                "count",
                Integer.toString(card.size())));
    card.forEach(line -> source.reply(messages().get("hof.card.line", "text", line)));
  }

  void edit(CommandSource source, Arguments arguments) {
    Optional<HallService.CellRef> found = editable(source, arguments);
    if (found.isEmpty()) {
      return;
    }
    Optional<String> typed = arguments.optionalString("lines");
    if (typed.isPresent()) {
      save(source, found.get().key(), List.of(typed.get().split("\\|", -1)));
      return;
    }
    if (source.player().isEmpty() || !form(source.player().get(), source, found.get())) {
      source.reply(messages().get("hof.card.usage", "cell", found.get().key()));
    }
  }

  void clear(CommandSource source, Arguments arguments) {
    Optional<HallService.CellRef> found = editable(source, arguments);
    if (found.isPresent()) {
      save(source, found.get().key(), List.of());
    }
  }

  /** The card as a form, a field a line. */
  private boolean form(PlayerId player, CommandSource source, HallService.CellRef ref) {
    List<Menus.Field> fields = new ArrayList<>();
    for (int i = 0; i < MAX_LINES; i++) {
      fields.add(
          new Menus.Field.Text(
              "line" + (i + 1),
              messages().get("hof.card.field", "n", Integer.toString(i + 1)),
              i < ref.cell().card().size() ? ref.cell().card().get(i) : "",
              MAX_LENGTH));
    }
    Menus.Form form =
        new Menus.Form(
            messages().get("hof.card.title", "cell", ref.key()),
            List.of(messages().get("hof.card.body")),
            fields,
            List.of(
                new Menus.Button("save", messages().get("hof.card.save")),
                new Menus.Button("cancel", messages().get("hof.card.cancel"))));
    return platform
        .menus()
        .openForm(
            player,
            form,
            (button, values) -> {
              if (button.equals("save")
                  && platform.permissions().has(player, HallCommands.PERMISSION_ADMIN)) {
                List<String> lines = new ArrayList<>();
                for (int i = 1; i <= MAX_LINES; i++) {
                  lines.add(values.getOrDefault("line" + i, ""));
                }
                save(source, ref.key(), lines);
              }
            });
  }

  private void save(CommandSource source, String key, List<String> typed) {
    List<String> lines = typed.stream().map(String::strip).filter(l -> !l.isEmpty()).toList();
    if (lines.size() > MAX_LINES || lines.stream().anyMatch(l -> l.length() > MAX_LENGTH)) {
      source.reply(
          messages()
              .get(
                  "hof.card.too-long",
                  "lines",
                  Integer.toString(MAX_LINES),
                  "length",
                  Integer.toString(MAX_LENGTH)));
      return;
    }
    if (!(hall.resolve(key) instanceof HallService.Resolved.Found found)) {
      source.reply(messages().get("hof.no-cell", "cell", key));
      return;
    }
    if (edits.held(source, found.ref().gallery())) {
      return;
    }
    edits.saved(
        source,
        hall.save(found.ref().gallery().withCell(found.ref().cell().withCard(lines))),
        messages().get(lines.isEmpty() ? "hof.card.cleared" : "hof.card.saved", "cell", key));
  }

  /** Only a cell with no record of its own has a card to write: an import, or a placeholder. */
  private Optional<HallService.CellRef> editable(CommandSource source, Arguments arguments) {
    Optional<HallService.CellRef> found = cell(source, arguments);
    if (found.isPresent()
        && !found.get().cell().imported()
        && !hall.placeholderShown(found.get())) {
      source.reply(messages().get("hof.card.not-editable", "cell", found.get().key()));
      return Optional.empty();
    }
    return found;
  }

  private Optional<HallService.CellRef> cell(CommandSource source, Arguments arguments) {
    String name = arguments.string("cell");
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

  private Optional<PlayerId> player(String name) {
    return new PlayerLookup(platform, players).find(name);
  }

  private Messages messages() {
    return config.get().messages();
  }
}
