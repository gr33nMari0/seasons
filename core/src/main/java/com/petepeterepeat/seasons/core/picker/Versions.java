// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.picker;

import com.petepeterepeat.seasons.core.audit.AuditLog;
import com.petepeterepeat.seasons.core.command.ArgumentType;
import com.petepeterepeat.seasons.core.command.Arguments;
import com.petepeterepeat.seasons.core.command.CommandNode;
import com.petepeterepeat.seasons.core.command.CommandSource;
import com.petepeterepeat.seasons.core.command.Words;
import com.petepeterepeat.seasons.core.config.ConfigHolder;
import com.petepeterepeat.seasons.core.config.ConfigLoader;
import com.petepeterepeat.seasons.core.config.SeasonFile;
import com.petepeterepeat.seasons.core.config.SeasonFiles;
import com.petepeterepeat.seasons.core.log.SeasonsLog;
import com.petepeterepeat.seasons.core.message.Messages;
import com.petepeterepeat.seasons.core.port.Platform;
import com.petepeterepeat.seasons.core.season.SeasonState;
import com.petepeterepeat.seasons.core.store.SerialWriter;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import org.slf4j.Logger;

/**
 * The game versions each season ran (M13), in each season's file: recorded at launch and at every
 * start that finds a new version, and backdated by hand with {@code /season version set} for
 * seasons before Seasons. Detection only appends: it never changes what is recorded.
 */
public final class Versions {
  private static final Logger LOG = SeasonsLog.get();

  /** A game version as people write it, such as {@code 1.21.10} or {@code 26.3}. */
  static final Pattern VERSION = Pattern.compile("[0-9][0-9A-Za-z.+-]{0,31}");

  private final Platform platform;
  private final ConfigHolder config;
  private final ConfigLoader loader;
  private final SerialWriter writer;
  private final AuditLog audit;
  private final Supplier<Optional<SeasonState>> season;
  private final Path backups;
  private final Runnable reload;
  private final String permission;

  /**
   * @param reload reads the season files again once one is written
   */
  public Versions(
      Platform platform,
      ConfigHolder config,
      ConfigLoader loader,
      SerialWriter writer,
      AuditLog audit,
      Supplier<Optional<SeasonState>> season,
      Path backups,
      Runnable reload,
      String permission) {
    this.platform = platform;
    this.config = config;
    this.loader = loader;
    this.writer = writer;
    this.audit = audit;
    this.season = season;
    this.backups = backups;
    this.reload = reload;
    this.permission = permission;
  }

  private Messages messages() {
    return config.get().messages();
  }

  /** At startup: appends the running version to the season being played, if it's new to it. */
  public void started() {
    season.get().ifPresent(s -> seen(s.season()));
  }

  /** At launch: the new season records the version it starts on. */
  public void launched(int number) {
    seen(number);
  }

  private void seen(int number) {
    String version = platform.world().gameVersion();
    if (version.equals("unknown")) {
      return;
    }
    SeasonFile.Game game =
        config.get().season(number).map(SeasonFile::game).orElse(SeasonFile.Game.NONE);
    SeasonFile.Game next = game.seen(version);
    if (next.equals(game)) {
      return;
    }
    write(number, next, "Seasons");
    LOG.info("Season {} now records game version {}", number, version);
  }

  /** The new season's spawn land was generated on a version, such as the winning preview's. */
  public void generatedOn(int number, String version) {
    SeasonFile.Game game =
        config.get().season(number).map(SeasonFile::game).orElse(SeasonFile.Game.NONE);
    write(
        number,
        new SeasonFile.Game(game.versions(), game.lastKnown(), Optional.of(version)),
        "Seasons");
  }

  private void write(int number, SeasonFile.Game game, String by) {
    Path file = loader.seasonFile(number);
    var _ =
        writer
            .submit(() -> {
              SeasonFiles.writeGame(file, backups, number, game);
              return Boolean.TRUE;
            })
            .thenRun(() ->
                platform
                    .scheduler()
                    .runGlobal(() -> {
                      audit.record(
                          by,
                          "season-version",
                          "season " + number,
                          "recorded",
                          game.describe()
                              + ", generated on "
                              + game.generatedOn().orElse(SeasonFile.Game.UNKNOWN));
                      reload.run();
                    }))
            .exceptionally(e -> {
              LOG.error("Can't record season {}'s game versions", number, e);
              return null;
            });
  }

  // Commands

  /** {@code /season version}. */
  public CommandNode node() {
    return CommandNode.literal("version")
        .permission(permission)
        .then(CommandNode.literal("show").executes(this::show))
        .then(
            CommandNode.literal("set")
                .then(
                    CommandNode.argument("season", ArgumentType.integer(1, Integer.MAX_VALUE))
                        .then(
                            CommandNode.argument("version", ArgumentType.word())
                                .executes(this::set)
                                .then(
                                    CommandNode.argument("options", ArgumentType.greedy())
                                        .suggests((s, t) -> List.of("--last", "--generated"))
                                        .executes(this::set)))))
        .build();
  }

  void show(CommandSource source, Arguments arguments) {
    Messages m = messages();
    Map<Integer, SeasonFile> seasons = new TreeMap<>(config.get().seasons());
    source.reply(m.get("version.header", "running", platform.world().gameVersion()));
    if (seasons.isEmpty()) {
      source.reply(m.get("version.none"));
      return;
    }
    for (SeasonFile file : seasons.values()) {
      source.reply(
          m.get(
              "version.line",
              "season",
              Integer.toString(file.season()),
              "versions",
              file.game().describe(),
              "generated",
              file.game().generatedOn().orElse(SeasonFile.Game.UNKNOWN)));
    }
  }

  /**
   * {@code set <season> <version> [--last] [--generated <version|unknown>]}: the versions a past
   * season ran, written over what was recorded. Several versions are separated by commas.
   */
  void set(CommandSource source, Arguments arguments) {
    Messages m = messages();
    int number = arguments.integer("season");
    List<String> versions = new ArrayList<>();
    for (String v : arguments.string("version").split(",", -1)) {
      if (!VERSION.matcher(v.strip()).matches()) {
        source.reply(m.get("version.bad", "version", v));
        return;
      }
      versions.add(v.strip());
    }
    List<String> words = new ArrayList<>(Words.of(arguments.optionalString("options").orElse("")));
    boolean last = words.remove("--last");
    Optional<String> generated = Optional.empty();
    int at = words.indexOf("--generated");
    if (at >= 0) {
      if (at + 1 >= words.size()) {
        source.reply(m.get("version.usage"));
        return;
      }
      String g = words.get(at + 1);
      if (!g.equals(SeasonFile.Game.UNKNOWN) && !VERSION.matcher(g).matches()) {
        source.reply(m.get("version.bad", "version", g));
        return;
      }
      generated = Optional.of(g);
      words.remove(at + 1);
      words.remove(at);
    }
    if (!words.isEmpty()) {
      source.reply(m.get("version.usage"));
      return;
    }
    Optional<SeasonState> now = season.get();
    if (now.isEmpty() || number > now.get().season() + 1) {
      source.reply(m.get("version.no-season", "season", Integer.toString(number)));
      return;
    }
    SeasonFile.Game game =
        new SeasonFile.Game(
            versions, last, generated.filter(g -> !g.equals(SeasonFile.Game.UNKNOWN)));
    String by =
        source
            .player()
            .flatMap(p -> platform.players().find(p))
            .map(p -> p.name())
            .orElse("console");
    write(number, game, by);
    source.reply(
        m.get(
            "version.set",
            "season",
            Integer.toString(number),
            "versions",
            game.describe(),
            "generated",
            game.generatedOn().orElse(SeasonFile.Game.UNKNOWN)));
  }
}
