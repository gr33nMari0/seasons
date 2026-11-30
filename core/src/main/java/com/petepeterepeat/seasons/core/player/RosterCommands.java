// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.player;

import com.petepeterepeat.seasons.core.audit.AuditLog;
import com.petepeterepeat.seasons.core.command.ArgumentType;
import com.petepeterepeat.seasons.core.command.Arguments;
import com.petepeterepeat.seasons.core.command.CommandNode;
import com.petepeterepeat.seasons.core.command.CommandSource;
import com.petepeterepeat.seasons.core.config.ConfigHolder;
import com.petepeterepeat.seasons.core.hall.Gallery;
import com.petepeterepeat.seasons.core.hall.HallService;
import com.petepeterepeat.seasons.core.message.Messages;
import com.petepeterepeat.seasons.core.port.Platform;
import com.petepeterepeat.seasons.core.port.PlayerId;
import com.petepeterepeat.seasons.core.season.SeasonState;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/**
 * {@code /season alt}, which links a person's other accounts to their main one, and {@code /season
 * returning}, which says the season a player away since before Seasons played last.
 */
public final class RosterCommands {
  private final Platform platform;
  private final ConfigHolder config;
  private final Roster roster;
  private final PlayerStore players;
  private final PlayerLookup lookup;
  private final HallService hall;
  private final Supplier<Optional<SeasonState>> state;
  private final AuditLog audit;
  private final String permission;

  public RosterCommands(
      Platform platform,
      ConfigHolder config,
      Roster roster,
      PlayerStore players,
      HallService hall,
      Supplier<Optional<SeasonState>> state,
      AuditLog audit,
      String permission) {
    this.platform = platform;
    this.config = config;
    this.roster = roster;
    this.players = players;
    this.lookup = new PlayerLookup(platform, players);
    this.hall = hall;
    this.state = state;
    this.audit = audit;
    this.permission = permission;
  }

  /** The nodes under {@code /season}. */
  public List<CommandNode> nodes() {
    return List.of(
        CommandNode.literal("alt")
            .permission(permission)
            .then(
                CommandNode.literal("add")
                    .then(
                        CommandNode.argument("alt", ArgumentType.word())
                            .then(
                                CommandNode.argument("main", ArgumentType.word())
                                    .executes(this::addAlt))))
            .then(
                CommandNode.literal("remove")
                    .then(
                        CommandNode.argument("alt", ArgumentType.word()).executes(this::removeAlt)))
            .then(CommandNode.literal("list").executes(this::listAlts))
            .build(),
        CommandNode.literal("returning")
            .permission(permission)
            .then(
                CommandNode.literal("set")
                    .then(
                        CommandNode.argument("player", ArgumentType.word())
                            .then(
                                CommandNode.argument(
                                        "season", ArgumentType.integer(1, Integer.MAX_VALUE))
                                    .executes(this::setReturning))))
            .then(
                CommandNode.literal("clear")
                    .then(
                        CommandNode.argument("player", ArgumentType.word())
                            .executes(this::clearReturning)))
            .then(CommandNode.literal("list").executes(this::listReturning))
            .build());
  }

  void addAlt(CommandSource source, Arguments arguments) {
    Optional<PlayerId> alt = find(source, arguments.string("alt"));
    Optional<PlayerId> main =
        alt.isEmpty() ? Optional.empty() : find(source, arguments.string("main"));
    if (alt.isEmpty() || main.isEmpty() || unreadable(source)) {
      return;
    }
    if (alt.get().equals(main.get())) {
      source.reply(messages().get("alt.itself", "name", hall.nameOf(alt.get())));
      return;
    }
    if (roster.isAlt(main.get())) {
      // One link deep, so whose an account is never depends on the order links were made in.
      source.reply(
          messages()
              .get(
                  "alt.main-is-alt",
                  "name",
                  hall.nameOf(main.get()),
                  "main",
                  hall.nameOf(roster.main(main.get()).orElseThrow())));
      return;
    }
    if (!roster.alts(alt.get()).isEmpty()) {
      source.reply(messages().get("alt.has-alts", "name", hall.nameOf(alt.get())));
      return;
    }
    saved(
        source,
        roster.addAlt(alt.get(), main.get()),
        "alt",
        hall.nameOf(alt.get()),
        "of " + hall.nameOf(main.get()),
        "alt.added",
        "name",
        hall.nameOf(alt.get()),
        "main",
        hall.nameOf(main.get()));
    for (Gallery gallery : hall.galleries()) {
      if (gallery.kind() == Gallery.Kind.SEASON) {
        gallery
            .cellOf(alt.get())
            .ifPresent(cell ->
                source.reply(
                    messages()
                        .get(
                            "alt.has-cell",
                            "name",
                            hall.nameOf(alt.get()),
                            "cell",
                            gallery.id() + ":" + cell.id())));
      }
    }
  }

  void removeAlt(CommandSource source, Arguments arguments) {
    Optional<PlayerId> alt = find(source, arguments.string("alt"));
    if (alt.isEmpty() || unreadable(source)) {
      return;
    }
    String name = hall.nameOf(alt.get());
    if (!roster.isAlt(alt.get())) {
      source.reply(messages().get("alt.not-alt", "name", name));
      return;
    }
    saved(source, roster.removeAlt(alt.get()), "alt", name, "removed", "alt.removed", "name", name);
  }

  void listAlts(CommandSource source, Arguments arguments) {
    Map<PlayerId, PlayerId> alts = roster.alts();
    if (alts.isEmpty()) {
      source.reply(messages().get("alt.none"));
      return;
    }
    alts.entrySet().stream()
        .sorted(
            Comparator.comparing(e -> hall.nameOf(e.getValue()) + " " + hall.nameOf(e.getKey())))
        .forEach(e ->
            source.reply(
                messages()
                    .get(
                        "alt.line",
                        "name",
                        hall.nameOf(e.getKey()),
                        "main",
                        hall.nameOf(e.getValue()))));
  }

  void setReturning(CommandSource source, Arguments arguments) {
    Optional<PlayerId> player = find(source, arguments.string("player"));
    if (player.isEmpty() || unreadable(source)) {
      return;
    }
    int season = arguments.integer("season");
    String name = hall.nameOf(player.get());
    Optional<SeasonState> current = state.get();
    if (current.isEmpty() || !LoginPlan.finished(season, current.get())) {
      source.reply(messages().get("returning.not-over", "season", Integer.toString(season)));
      return;
    }
    if (players.find(player.get()).isPresent()
        || platform.players().find(player.get()).isPresent()) {
      // What they carry is already known to be of a season Seasons saw.
      source.reply(messages().get("returning.known", "name", name));
      return;
    }
    saved(
        source,
        roster.setReturning(player.get(), season),
        "returning",
        name,
        "Season " + season,
        "returning.set",
        "name",
        name,
        "season",
        Integer.toString(season));
  }

  void clearReturning(CommandSource source, Arguments arguments) {
    Optional<PlayerId> player = find(source, arguments.string("player"));
    if (player.isEmpty() || unreadable(source)) {
      return;
    }
    String name = hall.nameOf(player.get());
    if (players.find(player.get()).isPresent() || roster.returning(player.get()).isEmpty()) {
      source.reply(messages().get("returning.not-set", "name", name));
      return;
    }
    saved(
        source,
        roster.clearReturning(player.get()),
        "returning",
        name,
        "cleared",
        "returning.cleared",
        "name",
        name);
  }

  void listReturning(CommandSource source, Arguments arguments) {
    Map<PlayerId, Integer> set = roster.returning();
    if (set.isEmpty()) {
      source.reply(messages().get("returning.none"));
      return;
    }
    set.entrySet().stream()
        .sorted(Comparator.comparing(e -> hall.nameOf(e.getKey())))
        .forEach(e ->
            source.reply(
                messages()
                    .get(
                        "returning.line",
                        "name",
                        hall.nameOf(e.getKey()),
                        "season",
                        Integer.toString(e.getValue()))));
  }

  private Optional<PlayerId> find(CommandSource source, String typed) {
    Optional<PlayerId> found = lookup.find(typed);
    if (found.isEmpty()) {
      source.reply(messages().get("hof.unknown-player", "name", typed));
    }
    return found;
  }

  private boolean unreadable(CommandSource source) {
    if (!roster.readable()) {
      source.reply(messages().get("roster.unreadable"));
      return true;
    }
    return false;
  }

  private void saved(
      CommandSource source,
      CompletableFuture<Void> save,
      String action,
      String target,
      String details,
      String key,
      String... placeholders) {
    String actor =
        source
            .player()
            .flatMap(p -> platform.players().knownName(p))
            .orElseGet(() -> messages().text("config.console-name"));
    var _ =
        save.whenCompleteAsync(
            (done, failure) -> {
              if (failure != null) {
                source.reply(messages().get("roster.not-saved", "error", String.valueOf(failure)));
                return;
              }
              audit.record(actor, action, target, "ok", details);
              source.reply(messages().get(key, placeholders));
            },
            platform.scheduler()::runGlobal);
  }

  private Messages messages() {
    return config.get().messages();
  }
}
