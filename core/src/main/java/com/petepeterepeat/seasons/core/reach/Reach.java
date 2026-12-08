// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.reach;

import com.petepeterepeat.seasons.api.SeasonView;
import com.petepeterepeat.seasons.api.UpcomingView;
import com.petepeterepeat.seasons.core.config.ConfigHolder;
import com.petepeterepeat.seasons.core.log.SeasonsLog;
import com.petepeterepeat.seasons.core.message.Messages;
import com.petepeterepeat.seasons.core.port.Platform;
import com.petepeterepeat.seasons.core.port.PlayerId;
import com.petepeterepeat.seasons.core.port.PlayerRef;
import com.petepeterepeat.seasons.core.port.Position;
import com.petepeterepeat.seasons.core.port.ScheduledTask;
import com.petepeterepeat.seasons.core.season.HumanTime;
import com.petepeterepeat.seasons.core.season.SeasonFirst;
import com.petepeterepeat.seasons.core.season.SeasonState;
import com.petepeterepeat.seasons.core.snapshot.Measure;
import com.petepeterepeat.seasons.core.snapshot.Measures;
import com.petepeterepeat.seasons.core.zone.Zone;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.slf4j.Logger;

/**
 * Keeps {@link SeasonFacts} fresh (M15): once a second on the server thread, and the standings of
 * each measure placeholders may name as {@link Measures} works them out, off it. Tells whoever
 * listens when a player's contexts may have changed: their zones, or everyone's phase or stage.
 */
public final class Reach {
  private static final Logger LOG = SeasonsLog.get();

  /** The parts of the server Reach reads. */
  public record Sources(
      Supplier<Optional<SeasonView>> season,
      Supplier<Optional<SeasonState>> state,
      Supplier<List<Zone>> zones,
      BiFunction<PlayerId, Integer, Optional<String>> cell,
      Predicate<PlayerId> hidden,
      Supplier<Set<String>> measuresInUse) {}

  private final Platform platform;
  private final ConfigHolder config;
  private final Measures measures;
  private final Sources sources;
  private final Clock clock;

  /** Swapped in whole on the server thread; read anywhere. */
  private volatile SeasonFacts facts = SeasonFacts.NONE;

  private final Map<String, SeasonFacts.Board> boards = new ConcurrentHashMap<>();
  private final List<Consumer<Optional<UUID>>> changed = new CopyOnWriteArrayList<>();
  private Optional<ScheduledTask> timer = Optional.empty();

  /** Whether anything reads the boards (placeholders do); until then none are asked for. */
  private volatile boolean boardsWanted;

  public Reach(
      Platform platform, ConfigHolder config, Measures measures, Sources sources, Clock clock) {
    this.platform = platform;
    this.config = config;
    this.measures = measures;
    this.sources = sources;
    this.clock = clock;
  }

  public void start() {
    tick();
    timer = Optional.of(platform.scheduler().runGlobalRepeating(Duration.ofSeconds(1), this::tick));
  }

  public void stop() {
    timer.ifPresent(ScheduledTask::cancel);
    timer = Optional.empty();
  }

  /**
   * Keeps every measure placeholders may name worked out, for something that reads them, such as
   * PlaceholderAPI's placeholders. Without it no board is asked for, so Hall displays' standings
   * aren't fetched ahead of their own drawing.
   */
  public void wantBoards() {
    boardsWanted = true;
  }

  /** The latest facts; any thread. */
  public SeasonFacts facts() {
    return facts;
  }

  /**
   * Calls {@code listener} on the server thread with a player whose contexts may have changed, or
   * with nothing when everyone's may have (the phase or stage).
   */
  public void onContextsChanged(Consumer<Optional<UUID>> listener) {
    changed.add(listener);
  }

  /** The measures placeholders may name: the configured ones and those the Hall already uses. */
  public Set<String> measuresNamed() {
    Set<String> out = new HashSet<>(config.get().config().placeholders().measures());
    out.addAll(sources.measuresInUse().get());
    return Set.copyOf(out);
  }

  /** Makes the facts afresh; server thread. */
  void tick() {
    try {
      SeasonFacts before = facts;
      SeasonFacts after = make();
      facts = after;
      announce(before, after);
      refreshBoards(after);
    } catch (RuntimeException e) {
      LOG.warn("Couldn't refresh what placeholders and contexts read", e);
    }
  }

  private SeasonFacts make() {
    Optional<SeasonView> season = sources.season().get();
    int number = season.map(SeasonView::season).orElse(0);
    Map<String, Optional<java.time.Instant>> zones = new LinkedHashMap<>();
    List<Zone> inForce = sources.zones().get();
    for (Zone zone : inForce) {
      zones.put(zone.id(), Optional.empty());
    }
    for (UpcomingView next : season.map(SeasonView::upcoming).orElse(List.of())) {
      if (next.kind().equals("zone") && next.at().isPresent()) {
        zones.put(next.target(), next.at());
      }
    }
    Map<String, String> firsts = new LinkedHashMap<>();
    for (SeasonFirst first : sources.state().get().map(s -> s.firsts(number)).orElse(List.of())) {
      firsts.put(first.key(), first.name());
    }
    Map<UUID, SeasonFacts.Player> players = new HashMap<>();
    for (PlayerRef online : platform.players().online()) {
      Position at = platform.players().position(online.id());
      Set<String> standing = new HashSet<>();
      for (Zone zone : inForce) {
        if (zone.contains(at)) {
          standing.add(zone.id());
        }
      }
      players.put(
          online.id().uuid(),
          new SeasonFacts.Player(
              number > 0 ? sources.cell().apply(online.id(), number) : Optional.empty(),
              standing,
              sources.hidden().test(online.id())));
    }
    return new SeasonFacts(clock.instant(), season, zones, firsts, players, Map.copyOf(boards));
  }

  private void announce(SeasonFacts before, SeasonFacts after) {
    if (changed.isEmpty()) {
      return;
    }
    Optional<String> wasStage = before.season().flatMap(SeasonView::stage);
    Optional<String> isStage = after.season().flatMap(SeasonView::stage);
    if (!before.phase().equals(after.phase()) || !wasStage.equals(isStage)) {
      changed.forEach(l -> l.accept(Optional.empty()));
      return;
    }
    for (Map.Entry<UUID, SeasonFacts.Player> p : after.players().entrySet()) {
      SeasonFacts.Player was = before.players().get(p.getKey());
      if (was == null || !Objects.equals(was.zones(), p.getValue().zones())) {
        changed.forEach(l -> l.accept(Optional.of(p.getKey())));
      }
    }
  }

  private void refreshBoards(SeasonFacts now) {
    if (now.season().isEmpty() || !boardsWanted) {
      boards.clear();
      return;
    }
    Set<String> named = measuresNamed();
    boards.keySet().retainAll(named);
    for (String id : named) {
      Optional<Measure> measure = Measure.parse(id).filter(measures::available);
      if (measure.isEmpty()) {
        continue;
      }
      var _ =
          measures
              .board(measure.get(), new Measure.Span.This())
              .thenAccept(board -> boards.put(id, board(measure.get(), board)))
              .exceptionally(failure -> {
                LOG.debug("Couldn't work out {} for placeholders", id, failure);
                return null;
              });
    }
  }

  private SeasonFacts.Board board(Measure measure, Measures.Board board) {
    Messages messages = config.get().messages();
    List<SeasonFacts.Ranked> shown = new ArrayList<>();
    Map<UUID, SeasonFacts.Ranked> everyone = new HashMap<>();
    int rank = 0;
    for (Measures.Standing s : board.standings()) {
      String text = text(measure, s.value(), messages);
      SeasonFacts.Ranked ranked =
          new SeasonFacts.Ranked(
              s.player().name(), s.value(), s.hidden() ? 0 : ++rank, text, s.hidden());
      if (!s.hidden()) {
        shown.add(ranked);
      }
      everyone.put(s.id().uuid(), ranked);
    }
    return new SeasonFacts.Board(shown, everyone);
  }

  /** A measure's value as players read it: play time in words, the rest as numbers. */
  static String text(Measure measure, long value, Messages messages) {
    if (measure.id().equals("play-time")) {
      return HumanTime.roughly(messages, Duration.ofSeconds(value));
    }
    return String.format(Locale.ROOT, "%,d", value);
  }
}
