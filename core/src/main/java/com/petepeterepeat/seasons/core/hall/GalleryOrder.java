// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.hall;

import com.petepeterepeat.seasons.core.config.ConfigHolder;
import com.petepeterepeat.seasons.core.config.SeasonsConfig;
import com.petepeterepeat.seasons.core.log.SeasonsLog;
import com.petepeterepeat.seasons.core.player.PlayerRecord;
import com.petepeterepeat.seasons.core.player.PlayerStore;
import com.petepeterepeat.seasons.core.port.Platform;
import com.petepeterepeat.seasons.core.port.PlayerId;
import com.petepeterepeat.seasons.core.port.ScheduledTask;
import com.petepeterepeat.seasons.core.season.SeasonState;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import org.slf4j.Logger;

/**
 * Reordering a gallery (M14): {@code /hof gallery order} and {@code shift}, and keeping a gallery
 * with {@code order: rank} in rank order by itself. An ordering is planned as swaps of cells'
 * contents, each its own {@link CellMoves} transaction run one after another, so a crash in the
 * middle leaves the swaps before it done and the one under way rolled back. Ordering by itself runs
 * once a day at {@code cells.orderAt}, never while the decorating window is open unless {@code
 * cells.orderWhileDecorating} says so, and once when the window opens and once when it closes.
 */
public final class GalleryOrder {
  private static final Logger LOG = SeasonsLog.get();

  /** What a gallery's owned cells are ordered by. */
  public enum By {
    /** By {@code cells.rankBy}, the best nearest the Hall. */
    RANK,
    /** By owner's name, A nearest the Hall. */
    NAME,
    /** By when each owner first played the season, the first nearest the Hall. */
    FIRST_JOIN;

    public static Optional<By> of(String word) {
      return switch (word.toLowerCase(Locale.ROOT)) {
        case "rank" -> Optional.of(RANK);
        case "name" -> Optional.of(NAME);
        case "first-join" -> Optional.of(FIRST_JOIN);
        default -> Optional.empty();
      };
    }
  }

  /**
   * One step: swap {@code a}'s contents with {@code b}'s, or move {@code a}'s into empty {@code b}.
   */
  public record Step(HallService.CellRef a, HallService.CellRef b, boolean move) {}

  /** How a run of steps went. */
  public record Outcome(int done, List<Step> steps, Optional<CellMoves.Result.Refused> stopped) {}

  private final Platform platform;
  private final ConfigHolder config;
  private final HallService hall;
  private final PlayerStore players;
  private final CellMoves moves;
  private final Clock clock;
  private Notice notice = (gallery, done, total, why) -> {};
  private Optional<ScheduledTask> timer = Optional.empty();
  private Optional<LocalDate> orderedOn = Optional.empty();
  private boolean running;

  public GalleryOrder(
      Platform platform,
      ConfigHolder config,
      HallService hall,
      PlayerStore players,
      CellMoves moves,
      Clock clock) {
    this.platform = platform;
    this.config = config;
    this.hall = hall;
    this.players = players;
    this.moves = moves;
    this.clock = clock;
  }

  /** Where admins hear about an ordering that ran by itself. */
  public interface Notice {
    /**
     * A gallery was ordered by itself.
     *
     * @param why {@code daily}, {@code opened} or {@code closed}
     */
    void ordered(String gallery, int done, int total, String why);
  }

  public void bindNotice(Notice next) {
    notice = next;
  }

  /** Starts the daily check. */
  public void start() {
    timer = Optional.of(platform.scheduler().runGlobalRepeating(Duration.ofMinutes(1), this::tick));
  }

  public void stop() {
    timer.ifPresent(ScheduledTask::cancel);
    timer = Optional.empty();
  }

  /**
   * The swaps that put a gallery's owned cells in order for its season: the cells they're in,
   * nearest the Hall first, take the owners in order. Completes on the server thread.
   */
  public CompletableFuture<List<Step>> plan(Gallery gallery, By by) {
    int season = gallery.season();
    List<HallService.CellRef> owned = new ArrayList<>();
    for (Cell cell : gallery.cells()) {
      if (cell.bounds().isPresent() && cell.owner(season).isPresent()) {
        owned.add(new HallService.CellRef(gallery, cell));
      }
    }
    if (owned.size() < 2) {
      return CompletableFuture.completedFuture(List.of());
    }
    return order(season, owned, by)
        .thenApplyAsync(
            ranked -> {
              List<HallService.CellRef> places = hall.nearestFirst(owned);
              // Where each owner is now, by cell key; updated as the swaps are planned.
              Map<String, PlayerId> holder = new HashMap<>();
              for (HallService.CellRef ref : owned) {
                holder.put(ref.key(), ref.cell().owner(season).orElseThrow());
              }
              List<Step> steps = new ArrayList<>();
              for (int i = 0; i < places.size() && i < ranked.size(); i++) {
                HallService.CellRef place = places.get(i);
                PlayerId wanted = ranked.get(i);
                if (wanted.equals(holder.get(place.key()))) {
                  continue;
                }
                HallService.CellRef from = null;
                for (HallService.CellRef other : places) {
                  if (wanted.equals(holder.get(other.key()))) {
                    from = other;
                    break;
                  }
                }
                if (from == null) {
                  continue;
                }
                steps.add(new Step(place, from, false));
                PlayerId was = holder.get(place.key());
                holder.put(place.key(), wanted);
                holder.put(from.key(), was);
              }
              return steps;
            },
            platform.scheduler()::runGlobal);
  }

  /** The owners of some cells in the order wanted, best first. */
  private CompletableFuture<List<PlayerId>> order(
      int season, List<HallService.CellRef> owned, By by) {
    List<PlayerId> owners =
        owned.stream().map(ref -> ref.cell().owner(season).orElseThrow()).toList();
    return switch (by) {
      case RANK ->
          hall.rankedBy(season, config.get().config().cells().rankBy())
              .thenApply(ranked -> {
                List<PlayerId> out = new ArrayList<>();
                for (PlayerId p : ranked) {
                  if (owners.contains(p)) {
                    out.add(p);
                  }
                }
                // Owners the ranking doesn't know (it leaves nobody out, but a record may be
                // missing) keep the end, in the order their cells are.
                for (PlayerId p : owners) {
                  if (!out.contains(p)) {
                    out.add(p);
                  }
                }
                return out;
              });
      case NAME ->
          CompletableFuture.completedFuture(
              owners.stream()
                  .sorted(
                      Comparator.comparing((PlayerId p) -> hall.nameOf(p).toLowerCase(Locale.ROOT)))
                  .toList());
      case FIRST_JOIN ->
          CompletableFuture.completedFuture(
              owners.stream()
                  .sorted(
                      Comparator.comparing((PlayerId p) ->
                          players
                              .find(p)
                              .map(PlayerRecord::seasons)
                              .map(s -> s.get(season))
                              .map(PlayerRecord.SeasonPlay::firstSeen)
                              .orElse(java.time.Instant.MAX)))
                  .toList());
    };
  }

  /**
   * The moves that shift a gallery's cells from {@code from} up to {@code to} along by one, in the
   * gallery's cell order: {@code to} must be empty, and ends holding its neighbour's contents, and
   * so on back to {@code from}, which ends empty. Empty if the cells aren't both in the gallery.
   */
  public static Optional<List<Step>> shift(Gallery gallery, String from, String to) {
    List<Cell> cells = gallery.cells();
    int i = indexOf(cells, from);
    int j = indexOf(cells, to);
    if (i < 0 || j < 0 || i == j) {
      return Optional.empty();
    }
    List<Step> steps = new ArrayList<>();
    int step = i < j ? 1 : -1;
    for (int at = j; at != i; at -= step) {
      Cell source = cells.get(at - step);
      Cell into = cells.get(at);
      steps.add(
          new Step(
              new HallService.CellRef(gallery, source),
              new HallService.CellRef(gallery, into),
              true));
    }
    return Optional.of(steps);
  }

  private static int indexOf(List<Cell> cells, String id) {
    for (int i = 0; i < cells.size(); i++) {
      if (cells.get(i).id().equals(id)) {
        return i;
      }
    }
    return -1;
  }

  /**
   * Runs steps one after another, each its own transaction; stops at the first refused. Completes
   * on the server thread.
   */
  public CompletableFuture<Outcome> run(List<Step> steps, String actor, Optional<PlayerId> player) {
    return next(steps, 0, actor, player);
  }

  private CompletableFuture<Outcome> next(
      List<Step> steps, int at, String actor, Optional<PlayerId> player) {
    if (at >= steps.size()) {
      return CompletableFuture.completedFuture(new Outcome(at, steps, Optional.empty()));
    }
    Step step = steps.get(at);
    CompletableFuture<CellMoves.Result> one =
        step.move()
            ? moves.move(current(step.a()), current(step.b()), actor, player, false)
            : moves.swap(current(step.a()), current(step.b()), actor, player, false);
    return one.thenCompose(result -> {
      if (result instanceof CellMoves.Result.Refused refused) {
        return CompletableFuture.completedFuture(new Outcome(at, steps, Optional.of(refused)));
      }
      return next(steps, at + 1, actor, player);
    });
  }

  private HallService.CellRef current(HallService.CellRef ref) {
    return hall.gallery(ref.gallery().id())
        .flatMap(g -> g.cell(ref.cell().id()).map(c -> new HallService.CellRef(g, c)))
        .orElse(ref);
  }

  /**
   * The galleries kept in rank order by themselves, of the season being played; as the window
   * opens, also the ranked ones that dealt cells at first join, in arrival order (M14).
   */
  private List<Gallery> ordered(SeasonState state, boolean opening) {
    return hall.seasonGalleries(state.season()).stream()
        .filter(g ->
            g.settings().order().filter("rank"::equalsIgnoreCase).isPresent()
                || (opening
                    && g.dealAt(config.get().config()) == SeasonsConfig.DealAt.FIRST_JOIN
                    && g.assignment(config.get().config()) == SeasonsConfig.CellAssignment.RANKED))
        .toList();
  }

  /** Each minute: once a day at {@code cells.orderAt}, orders what should be. */
  void tick() {
    Optional<SeasonState> state = hall.seasonState();
    if (state.isEmpty() || running) {
      return;
    }
    ZonedDateTime now = ZonedDateTime.now(clock.withZone(ZoneId.systemDefault()));
    Optional<LocalTime> parsed = timeOfDay(config.get().config().cells().orderAt());
    if (parsed.isEmpty()) {
      return;
    }
    LocalTime at = parsed.get();
    if (now.toLocalTime().isBefore(at) || orderedOn.filter(now.toLocalDate()::equals).isPresent()) {
      return;
    }
    orderedOn = Optional.of(now.toLocalDate());
    if (state.get().decorating().open() && !config.get().config().cells().orderWhileDecorating()) {
      return;
    }
    orderAll(state.get(), "daily", false);
  }

  /**
   * A time of day written {@code HH:MM}; YAML 1.1 reads an unquoted {@code 05:00} as the number of
   * minutes, 300, so that is taken too.
   */
  static Optional<LocalTime> timeOfDay(String text) {
    String t = text.strip();
    try {
      if (t.matches("\\d+")) {
        int minutes = Integer.parseInt(t);
        return minutes < 24 * 60
            ? Optional.of(LocalTime.of(minutes / 60, minutes % 60))
            : Optional.empty();
      }
      return Optional.of(LocalTime.parse(t.length() == 4 ? "0" + t : t));
    } catch (java.time.format.DateTimeParseException | NumberFormatException e) {
      return Optional.empty();
    }
  }

  /** The window opened or closed: galleries with {@code order: rank} are ordered now. */
  public void windowChanged(String why) {
    hall.seasonState().ifPresent(state -> orderAll(state, why, why.equals("opened")));
  }

  private void orderAll(SeasonState state, String why, boolean opening) {
    List<Gallery> galleries = ordered(state, opening);
    if (galleries.isEmpty() || !moves.supported()) {
      return;
    }
    running = true;
    CompletableFuture<Void> chain = CompletableFuture.completedFuture(null);
    for (Gallery gallery : galleries) {
      chain =
          chain.thenCompose(ok ->
              plan(hall.gallery(gallery.id()).orElse(gallery), By.RANK)
                  .thenCompose(steps -> run(steps, "Seasons", Optional.empty()))
                  .thenAccept(outcome -> {
                    if (outcome.done() > 0 || outcome.stopped().isPresent()) {
                      notice.ordered(gallery.id(), outcome.done(), outcome.steps().size(), why);
                    }
                    outcome
                        .stopped()
                        .ifPresent(r ->
                            LOG.info(
                                "Ordering {} by rank stopped after {} of {} swaps: {} {}",
                                gallery.id(),
                                outcome.done(),
                                outcome.steps().size(),
                                r.key(),
                                r.placeholders()));
                  }));
    }
    var _ =
        chain.whenComplete((ok, failure) -> {
          running = false;
          if (failure != null) {
            LOG.error("Ordering galleries by rank failed", failure);
          }
        });
  }
}
