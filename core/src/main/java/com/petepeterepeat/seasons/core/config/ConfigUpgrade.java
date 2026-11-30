// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.config;

import static java.nio.charset.StandardCharsets.UTF_8;

import com.petepeterepeat.seasons.core.audit.AuditLog;
import com.petepeterepeat.seasons.core.command.ArgumentType;
import com.petepeterepeat.seasons.core.command.Arguments;
import com.petepeterepeat.seasons.core.command.CommandNode;
import com.petepeterepeat.seasons.core.command.CommandSource;
import com.petepeterepeat.seasons.core.message.Messages;
import com.petepeterepeat.seasons.core.port.Platform;
import com.petepeterepeat.seasons.core.setup.Presets;
import com.petepeterepeat.seasons.core.store.AtomicFiles;
import com.petepeterepeat.seasons.core.store.SerialWriter;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import org.spongepowered.configurate.ConfigurationNode;
import org.spongepowered.configurate.yaml.YamlConfigurationLoader;

/**
 * {@code /season config check}, {@code upgrade} and {@code preset} (M11 plan, S6 and S7): what
 * config.yml and messages.yml lack or don't know, adding what they lack with its comments, and
 * writing a preset's settings. Every write keeps a backup, is loaded and put back if it doesn't
 * load, and is audited.
 */
public final class ConfigUpgrade {
  private static final String DRY_RUN = "--dry-run";
  private static final String SCHEMA = "schema-version";
  private static final String BUNDLED = "/com/petepeterepeat/seasons/core/";

  /** The files {@code check} and {@code upgrade} look at. */
  static final List<String> FILES = List.of(ConfigLoader.CONFIG, ConfigLoader.MESSAGES);

  /** Settings whose keys are the admin's own. */
  private static final List<String> FREE_FORM = List.of("awards");

  private final Platform platform;
  private final ConfigHolder config;
  private final ConfigLoader loader;
  private final ConfigEdits edits;
  private final SerialWriter writer;
  private final AuditLog audit;
  private final Path backups;
  private final Consumer<ConfigSnapshot> reloaded;

  public ConfigUpgrade(
      Platform platform,
      ConfigHolder config,
      ConfigLoader loader,
      ConfigEdits edits,
      SerialWriter writer,
      AuditLog audit,
      Path backups,
      Consumer<ConfigSnapshot> reloaded) {
    this.platform = platform;
    this.config = config;
    this.loader = loader;
    this.edits = edits;
    this.writer = writer;
    this.audit = audit;
    this.backups = backups;
    this.reloaded = reloaded;
  }

  /** The words under {@code /season config}, merged into its node. */
  public CommandNode node() {
    return CommandNode.literal("config")
        .permission(ConfigCommands.PERMISSION)
        .then(CommandNode.literal("check").executes(this::check))
        .then(
            CommandNode.literal("upgrade")
                .executes(this::upgrade)
                .then(
                    CommandNode.argument("options", ArgumentType.greedy())
                        .suggests((s, t) -> List.of(DRY_RUN))
                        .executes(this::upgrade)))
        .then(
            CommandNode.literal("preset")
                .then(
                    CommandNode.argument("preset", ArgumentType.word())
                        .suggests((s, t) -> Presets.NAMES)
                        .executes(this::preset)
                        .then(
                            CommandNode.argument("options", ArgumentType.greedy())
                                .suggests((s, t) -> List.of(DRY_RUN))
                                .executes(this::preset))))
        .build();
  }

  /** What a file lacks and what this version doesn't know in it. */
  public record Found(List<List<String>> missing, List<String> unknown) {}

  /** What a file in the settings folder lacks and has too much of. Any thread. */
  public Found look(String file) throws IOException {
    Path path = directory().resolve(file);
    if (Files.notExists(path)) {
      return new Found(List.of(), List.of());
    }
    ConfigurationNode written = node(Files.readString(path, UTF_8));
    ConfigurationNode bundled = node(bundled(file));
    List<List<String>> missing = new ArrayList<>();
    List<String> unknown = new ArrayList<>();
    missing(written, bundled, List.of(), missing);
    unknown(written, bundled, List.of(), unknown);
    return new Found(missing, unknown);
  }

  private static void missing(
      ConfigurationNode written,
      ConfigurationNode bundled,
      List<String> prefix,
      List<List<String>> out) {
    for (Map.Entry<Object, ? extends ConfigurationNode> e : bundled.childrenMap().entrySet()) {
      List<String> path = with(prefix, e.getKey());
      ConfigurationNode mine = written.node(e.getKey());
      if (path.equals(List.of(SCHEMA))) {
        continue;
      }
      if (mine.virtual()) {
        out.add(path);
      } else if (e.getValue().isMap()
          && mine.isMap()
          && !FREE_FORM.contains(String.join(".", path))) {
        missing(mine, e.getValue(), path, out);
      }
    }
  }

  private static void unknown(
      ConfigurationNode written, ConfigurationNode bundled, List<String> prefix, List<String> out) {
    for (Map.Entry<Object, ? extends ConfigurationNode> e : written.childrenMap().entrySet()) {
      List<String> path = with(prefix, e.getKey());
      ConfigurationNode known = bundled.node(e.getKey());
      if (known.virtual()) {
        out.add(String.join(".", path));
      } else if (known.isMap()
          && e.getValue().isMap()
          && !FREE_FORM.contains(String.join(".", path))) {
        unknown(e.getValue(), known, path, out);
      }
    }
  }

  private static List<String> with(List<String> prefix, Object key) {
    List<String> path = new ArrayList<>(prefix);
    path.add(String.valueOf(key));
    return path;
  }

  /**
   * How many settings and messages the files lack, for the startup log; 0 if they can't be read.
   */
  public int lacking() {
    int count = 0;
    for (String file : FILES) {
      try {
        count += look(file).missing().size();
      } catch (IOException e) {
        return 0;
      }
    }
    return count;
  }

  void check(CommandSource source, Arguments arguments) {
    boolean clean = true;
    for (String file : FILES) {
      Found found;
      try {
        found = look(file);
      } catch (IOException e) {
        source.reply(messages().get("config.unreadable", "file", file));
        clean = false;
        continue;
      }
      for (List<String> path : found.missing()) {
        clean = false;
        source.reply(messages().get("config.lacks", "file", file, "path", String.join(".", path)));
      }
      for (String path : found.unknown()) {
        clean = false;
        source.reply(messages().get("config.not-known", "file", file, "path", path));
      }
    }
    source.reply(messages().get(clean ? "config.check-ok" : "config.check-next"));
  }

  void upgrade(CommandSource source, Arguments arguments) {
    boolean dryRun =
        arguments.optionalString("options").map(String::strip).filter(DRY_RUN::equals).isPresent();
    if (!dryRun && arguments.optionalString("options").filter(o -> !o.isBlank()).isPresent()) {
      source.reply(messages().get("config.upgrade-usage"));
      return;
    }
    Map<String, YamlUpgrade.Result> results = new LinkedHashMap<>();
    for (String file : FILES) {
      try {
        Found found = look(file);
        if (!found.missing().isEmpty()) {
          results.put(
              file,
              YamlUpgrade.add(
                  Files.readString(directory().resolve(file), UTF_8),
                  bundled(file),
                  found.missing()));
        }
      } catch (IOException e) {
        source.reply(messages().get("config.unreadable", "file", file));
        return;
      }
    }
    if (results.isEmpty()) {
      source.reply(messages().get("config.up-to-date"));
      return;
    }
    results.forEach((file, result) -> {
      result
          .added()
          .forEach(path ->
              source.reply(
                  messages()
                      .get(
                          dryRun ? "config.would-add" : "config.adds",
                          "file",
                          file,
                          "path",
                          path)));
      result
          .byHand()
          .forEach(
              line -> source.reply(messages().get("config.by-hand", "file", file, "what", line)));
    });
    if (dryRun) {
      source.reply(messages().get("config.upgrade-dry"));
      return;
    }
    Map<Path, String> texts = new LinkedHashMap<>();
    results.forEach((file, result) -> texts.put(directory().resolve(file), result.text()));
    write(
        source,
        texts,
        "config upgrade",
        String.join(", ", results.keySet()),
        () -> source.reply(messages().get("config.upgraded")));
  }

  /** {@code /season config preset <name> [--dry-run]}. */
  void preset(CommandSource source, Arguments arguments) {
    boolean dryRun =
        arguments.optionalString("options").map(String::strip).filter(DRY_RUN::equals).isPresent();
    preset(source, arguments.string("preset"), dryRun, () -> {});
  }

  /** Writes a preset's settings, or shows what it would change. */
  public void preset(CommandSource source, String name, boolean dryRun, Runnable done) {
    Map<String, String> wanted = Presets.settings(name);
    if (wanted.isEmpty()) {
      source.reply(messages().get("config.preset-unknown", "preset", name));
      return;
    }
    Map<String, String> now = config.get().settings();
    Map<String, String> changing = new LinkedHashMap<>();
    wanted.forEach((path, value) -> {
      if (!value.equals(now.get(path))) {
        changing.put(path, value);
      }
    });
    if (changing.isEmpty()) {
      source.reply(messages().get("config.preset-same", "preset", name));
      done.run();
      return;
    }
    changing.forEach((path, value) ->
        source.reply(
            messages()
                .get(
                    "config.preset-line",
                    "path",
                    path,
                    "before",
                    now.getOrDefault(path, "?"),
                    "value",
                    value)));
    if (dryRun) {
      source.reply(messages().get("config.preset-dry", "preset", name));
      return;
    }
    Path file = loader.configFile();
    edits.edit(
        source,
        new ConfigEdits.Change(ConfigLoader.CONFIG + " preset", "", name),
        file,
        () -> {
          String text = Files.exists(file) ? Files.readString(file, UTF_8) : "";
          AtomicFiles.writeKeepingBackups(
              file, Presets.apply(text, changing).getBytes(UTF_8), backups);
        },
        "config.preset-failed",
        () -> {
          source.reply(messages().get("config.preset-done", "preset", name));
          done.run();
        });
  }

  /** Writes some files, loads everything, and puts them all back if it doesn't load. */
  private void write(
      CommandSource source, Map<Path, String> texts, String action, String target, Runnable done) {
    var _ =
        writer
            .submit(() -> {
              Map<Path, byte[]> before = new LinkedHashMap<>();
              for (Path file : texts.keySet()) {
                before.put(file, Files.readAllBytes(file));
              }
              for (Map.Entry<Path, String> e : texts.entrySet()) {
                AtomicFiles.writeKeepingBackups(e.getKey(), e.getValue().getBytes(UTF_8), backups);
              }
              ConfigLoader.Result result = loader.load();
              if (result.snapshot().isEmpty()) {
                for (Map.Entry<Path, byte[]> e : before.entrySet()) {
                  AtomicFiles.write(e.getKey(), e.getValue());
                }
              }
              return result;
            })
            .whenCompleteAsync(
                (result, failure) -> {
                  if (failure != null || result.snapshot().isEmpty()) {
                    source.reply(
                        messages()
                            .get(
                                "config.upgrade-failed",
                                "error",
                                failure != null
                                    ? String.valueOf(failure.getMessage())
                                    : result.problems().stream()
                                        .findFirst()
                                        .map(p -> p.describe(messages()))
                                        .orElse("?")));
                    return;
                  }
                  config.set(result.snapshot().get());
                  reloaded.accept(result.snapshot().get());
                  audit.record(edits.actor(source), "config", target, "ok", action);
                  done.run();
                },
                platform.scheduler()::runGlobal);
  }

  private Path directory() {
    return Objects.requireNonNull(loader.configFile().getParent());
  }

  private static ConfigurationNode node(String text) throws IOException {
    return YamlConfigurationLoader.builder()
        .source(() -> new BufferedReader(new StringReader(text)))
        .build()
        .load();
  }

  private static String bundled(String file) throws IOException {
    try (InputStream in = ConfigUpgrade.class.getResourceAsStream(BUNDLED + file)) {
      return new String(Objects.requireNonNull(in, file).readAllBytes(), UTF_8);
    }
  }

  private Messages messages() {
    return config.get().messages();
  }
}
