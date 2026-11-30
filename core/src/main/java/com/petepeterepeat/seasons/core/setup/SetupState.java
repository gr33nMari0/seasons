// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.setup;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import org.spongepowered.configurate.ConfigurationNode;
import org.spongepowered.configurate.gson.GsonConfigurationLoader;

/**
 * {@code <world>/seasons/setup.json}: whether the server is being set up, how far the wizard got,
 * and its checkpoints.
 *
 * @param setup whether it is in Setup, where nothing is archived or launched
 * @param enforce whether zones are enforced in Setup, to try them
 * @param steps the wizard's steps that are done or skipped, by id
 * @param answers what was answered, by step
 * @param finishedAt when setup last finished
 * @param hinted whether admins of a server set up before 1.6 were told of {@code /season setup}
 * @param checkpoints oldest first
 */
public record SetupState(
    boolean setup,
    boolean enforce,
    Map<String, String> steps,
    Map<String, String> answers,
    Optional<Instant> finishedAt,
    boolean hinted,
    List<Checkpoint> checkpoints) {
  public static final int FORMAT_VERSION = 1;

  /**
   * One checkpoint.
   *
   * @param imports galleries imported since it was taken, which a rollback undoes first
   */
  public record Checkpoint(String name, Instant at, List<String> imports) {
    public Checkpoint {
      imports = List.copyOf(imports);
    }
  }

  public SetupState {
    steps = Map.copyOf(steps);
    answers = Map.copyOf(answers);
    checkpoints = List.copyOf(checkpoints);
  }

  /** A fresh install: in Setup, nothing done. */
  public static SetupState fresh() {
    return new SetupState(true, false, Map.of(), Map.of(), Optional.empty(), false, List.of());
  }

  /** A server set up before there was a Setup phase. */
  public static SetupState already() {
    return new SetupState(false, false, Map.of(), Map.of(), Optional.empty(), false, List.of());
  }

  public SetupState withStep(String id, String how) {
    Map<String, String> next = new TreeMap<>(steps);
    next.put(id, how);
    return new SetupState(setup, enforce, next, answers, finishedAt, hinted, checkpoints);
  }

  public SetupState withAnswer(String id, String answer) {
    Map<String, String> next = new TreeMap<>(answers);
    next.put(id, answer);
    return new SetupState(setup, enforce, steps, next, finishedAt, hinted, checkpoints);
  }

  public SetupState withEnforce(boolean next) {
    return new SetupState(setup, next, steps, answers, finishedAt, hinted, checkpoints);
  }

  public SetupState withHinted() {
    return new SetupState(setup, enforce, steps, answers, finishedAt, true, checkpoints);
  }

  public SetupState finished(Instant at) {
    return new SetupState(false, false, steps, answers, Optional.of(at), true, checkpoints);
  }

  public SetupState reopened() {
    return new SetupState(true, false, steps, answers, finishedAt, hinted, checkpoints);
  }

  public SetupState withCheckpoints(List<Checkpoint> next) {
    return new SetupState(setup, enforce, steps, answers, finishedAt, hinted, next);
  }

  /** Notes an import on every checkpoint before it. */
  public SetupState withImport(String gallery) {
    List<Checkpoint> next = new ArrayList<>();
    for (Checkpoint c : checkpoints) {
      List<String> imports = new ArrayList<>(c.imports());
      if (!imports.contains(gallery)) {
        imports.add(gallery);
      }
      next.add(new Checkpoint(c.name(), c.at(), imports));
    }
    return withCheckpoints(next);
  }

  /** Forgets an import that was undone. */
  public SetupState withoutImport(String gallery) {
    return withCheckpoints(
        checkpoints.stream()
            .map(c ->
                new Checkpoint(
                    c.name(),
                    c.at(),
                    c.imports().stream().filter(g -> !g.equals(gallery)).toList()))
            .toList());
  }

  public Optional<Checkpoint> checkpoint(String name) {
    return checkpoints.stream().filter(c -> c.name().equals(name)).findFirst();
  }

  static SetupState decode(String json) throws IOException {
    ConfigurationNode node =
        GsonConfigurationLoader.builder()
            .source(() -> new BufferedReader(new StringReader(json)))
            .build()
            .load();
    int version = node.node("format-version").getInt(0);
    if (version < 1 || version > FORMAT_VERSION) {
      throw new IOException("setup.json has format " + version + ", newer than this Seasons reads");
    }
    List<Checkpoint> checkpoints = new ArrayList<>();
    for (ConfigurationNode c : node.node("checkpoints").childrenList()) {
      List<String> imports = new ArrayList<>();
      c.node("imports").childrenList().forEach(i -> imports.add(i.getString("")));
      checkpoints.add(
          new Checkpoint(
              c.node("name").getString(""),
              Instant.parse(c.node("at").getString(Instant.EPOCH.toString())),
              imports));
    }
    String finished = node.node("finishedAt").getString();
    return new SetupState(
        node.node("setup").getBoolean(false),
        node.node("enforce").getBoolean(false),
        strings(node.node("steps")),
        strings(node.node("answers")),
        finished == null ? Optional.empty() : Optional.of(Instant.parse(finished)),
        node.node("hinted").getBoolean(false),
        checkpoints);
  }

  private static Map<String, String> strings(ConfigurationNode node) {
    Map<String, String> out = new TreeMap<>();
    node.childrenMap().forEach((key, value) -> out.put(String.valueOf(key), value.getString("")));
    return out;
  }

  String encode() {
    try {
      StringWriter out = new StringWriter();
      GsonConfigurationLoader loader =
          GsonConfigurationLoader.builder().indent(2).sink(() -> new BufferedWriter(out)).build();
      ConfigurationNode node = loader.createNode();
      node.node("format-version").set(FORMAT_VERSION);
      node.node("setup").set(setup);
      node.node("enforce").set(enforce);
      for (Map.Entry<String, String> e : new TreeMap<>(steps).entrySet()) {
        node.node("steps", e.getKey()).set(e.getValue());
      }
      for (Map.Entry<String, String> e : new TreeMap<>(answers).entrySet()) {
        node.node("answers", e.getKey()).set(e.getValue());
      }
      if (finishedAt.isPresent()) {
        node.node("finishedAt").set(finishedAt.get().toString());
      }
      node.node("hinted").set(hinted);
      for (Checkpoint c : checkpoints) {
        ConfigurationNode at = node.node("checkpoints").appendListNode();
        at.node("name").set(c.name());
        at.node("at").set(c.at().toString());
        at.node("imports").setList(String.class, c.imports());
      }
      loader.save(node);
      return out.toString();
    } catch (IOException e) {
      throw new IllegalStateException("The setup state can't be encoded", e);
    }
  }
}
