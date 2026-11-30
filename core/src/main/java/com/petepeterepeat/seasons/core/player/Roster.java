// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.player;

import static java.nio.charset.StandardCharsets.UTF_8;

import com.petepeterepeat.seasons.core.log.SeasonsLog;
import com.petepeterepeat.seasons.core.port.PlayerId;
import com.petepeterepeat.seasons.core.store.AtomicFiles;
import com.petepeterepeat.seasons.core.store.SerialWriter;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.spongepowered.configurate.ConfigurationNode;
import org.spongepowered.configurate.gson.GsonConfigurationLoader;

/**
 * {@code data/roster.json}: what an admin says about accounts, whether or not Seasons has seen them
 * (questions 407 and 408). Which account is whose alt, and which season a player Seasons has no
 * record of played last, so what they carry is archived into that one. Read anywhere; changed only
 * on the server thread.
 */
public final class Roster {
  /** The {@code format-version} this build reads and writes. */
  public static final int FORMAT_VERSION = 1;

  private static final Logger LOG = SeasonsLog.get();

  private final Path file;
  private final SerialWriter writer;
  private final Map<PlayerId, PlayerId> alts = new ConcurrentHashMap<>();
  private final Map<PlayerId, Integer> returning = new ConcurrentHashMap<>();
  private volatile boolean readable = true;

  public Roster(Path file, SerialWriter writer) {
    this.file = file;
    this.writer = writer;
  }

  /** Reads the file, once, at startup. One that can't be read is left alone, and never replaced. */
  public void load() {
    alts.clear();
    returning.clear();
    if (Files.notExists(file)) {
      return;
    }
    try {
      ConfigurationNode node =
          GsonConfigurationLoader.builder()
              .source(() -> new BufferedReader(new StringReader(Files.readString(file, UTF_8))))
              .build()
              .load();
      int version = node.node("format-version").getInt(0);
      if (version < 1 || version > FORMAT_VERSION) {
        throw new IOException(
            "roster has format-version " + version + "; this Seasons reads " + FORMAT_VERSION);
      }
      node.node("alts")
          .childrenMap()
          .forEach((alt, main) -> alts.put(id(alt.toString()), id(main.getString(""))));
      node.node("returning")
          .childrenMap()
          .forEach((player, season) -> returning.put(id(player.toString()), season.getInt()));
    } catch (IOException | RuntimeException e) {
      readable = false;
      alts.clear();
      returning.clear();
      LOG.error("Can't read {}; alts and returning players' seasons are ignored", file, e);
    }
  }

  private static PlayerId id(String uuid) {
    return new PlayerId(UUID.fromString(uuid));
  }

  /** Whether the file could be read; if not, nothing is changed, so it isn't lost. */
  public boolean readable() {
    return readable;
  }

  public boolean isAlt(PlayerId player) {
    return alts.containsKey(player);
  }

  /** Whose alt an account is, if it is one. */
  public Optional<PlayerId> main(PlayerId alt) {
    return Optional.ofNullable(alts.get(alt));
  }

  /** A main account's alts, in a fixed order. */
  public List<PlayerId> alts(PlayerId main) {
    return alts.entrySet().stream()
        .filter(e -> e.getValue().equals(main))
        .map(Map.Entry::getKey)
        .sorted(Comparator.comparing(PlayerId::toString))
        .toList();
  }

  /** Every alt with its main account. */
  public Map<PlayerId, PlayerId> alts() {
    return Map.copyOf(alts);
  }

  /** Whether two accounts are one person's. */
  public boolean samePerson(PlayerId one, PlayerId other) {
    return main(one).orElse(one).equals(main(other).orElse(other));
  }

  /** The season a player without a record played last, if an admin said. */
  public OptionalInt returning(PlayerId player) {
    Integer season = returning.get(player);
    return season == null ? OptionalInt.empty() : OptionalInt.of(season);
  }

  /** Everyone whose season is set. */
  public Map<PlayerId, Integer> returning() {
    return Map.copyOf(returning);
  }

  public CompletableFuture<Void> addAlt(PlayerId alt, PlayerId main) {
    return change(now -> alts.put(alt, main));
  }

  public CompletableFuture<Void> removeAlt(PlayerId alt) {
    return change(now -> alts.remove(alt));
  }

  public CompletableFuture<Void> setReturning(PlayerId player, int season) {
    return change(now -> returning.put(player, season));
  }

  public CompletableFuture<Void> clearReturning(PlayerId player) {
    return change(now -> returning.remove(player));
  }

  private CompletableFuture<Void> change(Consumer<Roster> change) {
    if (!readable) {
      return CompletableFuture.failedFuture(new IOException(file + " can't be read"));
    }
    change.accept(this);
    String json = encode();
    return writer
        .submit(() -> {
          AtomicFiles.write(file, json.getBytes(UTF_8));
          return Boolean.TRUE;
        })
        .thenApply(done -> null);
  }

  private String encode() {
    try {
      GsonConfigurationLoader loader = GsonConfigurationLoader.builder().indent(2).build();
      ConfigurationNode node = loader.createNode();
      node.node("format-version").set(FORMAT_VERSION);
      for (Map.Entry<PlayerId, PlayerId> entry : alts.entrySet()) {
        node.node("alts", entry.getKey().toString()).set(entry.getValue().toString());
      }
      for (Map.Entry<PlayerId, Integer> entry : returning.entrySet()) {
        node.node("returning", entry.getKey().toString()).set(entry.getValue());
      }
      StringWriter out = new StringWriter();
      GsonConfigurationLoader.builder()
          .indent(2)
          .sink(() -> new BufferedWriter(out))
          .build()
          .save(node);
      return out.toString();
    } catch (IOException e) {
      throw new IllegalStateException("Can't encode the roster", e);
    }
  }
}
