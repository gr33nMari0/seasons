// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.hall;

import com.petepeterepeat.seasons.core.audit.AuditLog;
import com.petepeterepeat.seasons.core.config.ConfigHolder;
import com.petepeterepeat.seasons.core.config.SeasonsConfig;
import com.petepeterepeat.seasons.core.log.SeasonsLog;
import com.petepeterepeat.seasons.core.player.PlayerRecord;
import com.petepeterepeat.seasons.core.port.PlayerId;
import com.petepeterepeat.seasons.core.season.SeasonState;
import com.petepeterepeat.seasons.core.store.AtomicFiles;
import com.petepeterepeat.seasons.core.store.SerialWriter;
import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import org.slf4j.Logger;

/**
 * Handing cells out by hand, and seeing and rewinding how they went out (1.8.2): {@code /season
 * decorate status|deal|redeal|undeal}. Every cell dealt by itself (the window opening, a deal, a
 * login) is written down with what the cell held then, in {@code data/deals.properties}, so a cell
 * nobody has touched since can be taken back and dealt again; a cell an admin assigned, or one its
 * owner has built in, is never taken back. Laying cells out before a deal is {@link CellLayouts}'.
 */
public final class Dealer {
  private static final Logger LOG = SeasonsLog.get();

  private final HallService hall;
  private final ConfigHolder config;
  private final Optional<CellLayouts> layouts;
  private final HallRenderer renderer;
  private final SerialWriter writer;
  private final AuditLog audit;
  private final Path book;
  private final Executor serverThread;

  /** Each dealt cell, by season and cell key; server thread only. */
  private final Map<String, Dealt> dealt = new LinkedHashMap<>();

  /**
   * One cell dealt by itself.
   *
   * @param deal which deal it went out in: the same number for one window or command's deal
   * @param held what the cell held when it went out, empty if that couldn't be read
   */
  public record Dealt(int season, String cell, PlayerId player, long deal, String held) {}

  public Dealer(
      HallService hall,
      ConfigHolder config,
      Optional<CellLayouts> layouts,
      HallRenderer renderer,
      SerialWriter writer,
      AuditLog audit,
      Path book,
      Executor serverThread) {
    this.hall = hall;
    this.config = config;
    this.layouts = layouts;
    this.renderer = renderer;
    this.writer = writer;
    this.audit = audit;
    this.book = book;
    this.serverThread = serverThread;
  }

  /** Reads what was dealt before a restart. Call once, before anything is dealt. */
  public void load() {
    if (!Files.exists(book)) {
      return;
    }
    try {
      Properties p = new Properties();
      p.load(new StringReader(Files.readString(book, StandardCharsets.UTF_8)));
      String held = p.getProperty(HELD);
      if (held != null) {
        hall.holdDeals(Integer.parseInt(held), true);
      }
      for (String key : p.stringPropertyNames()) {
        if (key.equals(HELD)) {
          continue;
        }
        String[] parts = p.getProperty(key).split(" ", -1);
        int slash = key.indexOf('/');
        if (parts.length < 3 || slash < 0) {
          continue;
        }
        Dealt d =
            new Dealt(
                Integer.parseInt(key.substring(0, slash)),
                key.substring(slash + 1),
                new PlayerId(UUID.fromString(parts[0])),
                Long.parseLong(parts[1]),
                parts[2]);
        dealt.put(key, d);
      }
    } catch (IOException | RuntimeException e) {
      LOG.warn("Can't read {}; cells dealt before can't be taken back", book, e);
    }
  }

  /** Writes a cell down as dealt: from {@link HallService#bindDealt}. Server thread. */
  public void dealt(PlayerId player, HallService.CellRef ref, long batch) {
    int season = ref.gallery().season();
    String held = layouts.map(l -> l.fingerprint(ref)).orElse("");
    long deal = batch != 0 ? batch : System.currentTimeMillis();
    dealt.put(key(season, ref.key()), new Dealt(season, ref.key(), player, deal, held));
    save();
  }

  /**
   * Two cells' contents swapped (M14): each cell's deal record follows its contents, so a cell
   * nobody touched since it was dealt can still be taken back from where it went. Server thread.
   *
   * @param beforeA what {@code a} held before the swap, as {@link CellLayouts#fingerprint} says
   */
  public void swapped(
      HallService.CellRef a, String beforeA, HallService.CellRef b, String beforeB) {
    Map<String, Dealt> next = new LinkedHashMap<>();
    boolean changed = false;
    for (Map.Entry<String, Dealt> e : dealt.entrySet()) {
      Dealt d = e.getValue();
      if (d.cell().equals(a.key()) || d.cell().equals(b.key())) {
        boolean fromA = d.cell().equals(a.key());
        HallService.CellRef to = fromA ? b : a;
        String before = fromA ? beforeA : beforeB;
        String held =
            !d.held().isEmpty() && d.held().equals(before)
                ? layouts.map(l -> l.fingerprint(to)).orElse("")
                : d.held().isEmpty() ? "" : "moved";
        next.put(
            key(d.season(), to.key()), new Dealt(d.season(), to.key(), d.player(), d.deal(), held));
        changed = true;
      } else {
        next.put(e.getKey(), d);
      }
    }
    if (changed) {
      dealt.clear();
      dealt.putAll(next);
      save();
    }
  }

  /**
   * Whether a season's cells need laying out before a deal: a layout is on and an unowned cell of a
   * gallery that deals cells lacks an anchor the layout places.
   */
  public boolean needsPreparing(int season) {
    if (layouts.isEmpty() || !layouts.get().enabled()) {
      return false;
    }
    return !toPrepare(season).isEmpty();
  }

  private List<HallService.CellRef> toPrepare(int season) {
    List<HallService.CellRef> out = new ArrayList<>();
    for (HallService.CellRef ref : hall.dealable(season, true)) {
      if (CellLayouts.needsLayout(ref.cell())) {
        out.add(ref);
      }
    }
    return out;
  }

  /**
   * Lays out each unowned cell of a season that needs it, one after another, before a deal. Cells
   * that can't be are left as they are and admins hear which and why. Completes with the refusals.
   */
  public CompletableFuture<List<CellLayouts.Result.Refused>> prepare(int season) {
    if (layouts.isEmpty() || !layouts.get().enabled()) {
      return CompletableFuture.completedFuture(List.of());
    }
    CellLayouts laying = layouts.get();
    List<CellLayouts.Result.Refused> refused = new ArrayList<>();
    CompletableFuture<Void> chain = CompletableFuture.completedFuture(null);
    for (HallService.CellRef ref : toPrepare(season)) {
      chain =
          chain.thenCompose(previous ->
              laying
                  .layout(ref, AuditLog.SEASONS, Optional.empty(), false)
                  .thenAccept(result -> {
                    if (result instanceof CellLayouts.Result.Refused no) {
                      refused.add(no);
                    }
                  }));
    }
    return chain.thenApplyAsync(
        done -> {
          for (CellLayouts.Result.Refused no : refused) {
            alert.accept(no);
          }
          return refused;
        },
        serverThread);
  }

  /** Tells admins of a cell that couldn't be laid out. */
  private java.util.function.Consumer<CellLayouts.Result.Refused> alert = no -> {};

  public void bindAlert(java.util.function.Consumer<CellLayouts.Result.Refused> next) {
    this.alert = next;
  }

  /** What dealing by hand came to. */
  public sealed interface Outcome {
    /** Refused, with a {@code messages.yml} key under {@code decorate.}. */
    record Refused(String key) implements Outcome {}

    /** Done, said with a {@code messages.yml} key under {@code decorate.} (1.8.4). */
    record Said(String key) implements Outcome {}

    /** Who got (or, for a dry run, would get) which cell. */
    record Dealt(List<Map.Entry<PlayerId, HallService.CellRef>> cells, boolean dryRun)
        implements Outcome {}

    /**
     * Cells taken back (or that would be), and those kept with why.
     *
     * @param kept each kept cell's key, with a {@code messages.yml} key under {@code
     *     decorate.kept.}
     */
    record TakenBack(List<Dealer.Dealt> taken, Map<String, String> kept, boolean dryRun)
        implements Outcome {}
  }

  /** Why a deal by hand can't run now, if it can't: the window must be open. */
  private Optional<String> refusal(Optional<SeasonState> state) {
    if (state.isEmpty()
        || !(state.get().phase() instanceof com.petepeterepeat.seasons.core.season.Phase.Active
            || state.get().phase()
                instanceof com.petepeterepeat.seasons.core.season.Phase.Countdown)) {
      return Optional.of("refused");
    }
    if (!state.get().decorating().open()) {
      return Optional.of("not-open");
    }
    if (hall.dealing(state.get().season())) {
      return Optional.of("dealing");
    }
    return Optional.empty();
  }

  /** {@code /season decorate deal [--dry-run]}. */
  public CompletableFuture<Outcome> deal(String actor, boolean dryRun) {
    return deal(actor, dryRun, false);
  }

  /**
   * {@code /season decorate deal [--late] [--dry-run]}: with {@code late}, the players who wait for
   * final decorating are dealt too, without starting it (1.8.4).
   */
  public CompletableFuture<Outcome> deal(String actor, boolean dryRun, boolean late) {
    Optional<SeasonState> state = hall.seasonState();
    Optional<String> refused = refusal(state);
    if (refused.isPresent()) {
      return CompletableFuture.completedFuture(new Outcome.Refused(refused.get()));
    }
    int season = state.get().season();
    if (dryRun) {
      boolean withLayout = layouts.map(CellLayouts::enabled).orElse(false);
      return hall.rankFor(season)
          .exceptionally(failure -> List.of())
          .thenApplyAsync(
              rank ->
                  (Outcome) new Outcome.Dealt(hall.preview(season, rank, withLayout, late), true),
              serverThread);
    }
    return hall.deal(
            season,
            () ->
                hall.seasonState()
                    .map(s -> s.season() == season && s.decorating().open())
                    .orElse(false),
            late)
        .thenApplyAsync(
            cells -> {
              List<Map.Entry<PlayerId, HallService.CellRef>> out = new ArrayList<>();
              for (HallService.CellRef ref : cells) {
                ref.cell().owner(season).ifPresent(owner -> out.add(Map.entry(owner, ref)));
              }
              save();
              audit.record(
                  actor,
                  late ? "decorate-deal-late" : "decorate-deal",
                  "season " + season,
                  "ok",
                  out.size() + " cells");
              return (Outcome) new Outcome.Dealt(out, false);
            },
            serverThread);
  }

  /**
   * {@code /season decorate undeal [--all] [--dry-run]}: the last deal's cells (or every dealt
   * cell) that nobody has touched since taken back.
   */
  public CompletableFuture<Outcome> undeal(String actor, boolean all, boolean dryRun) {
    Optional<SeasonState> state = hall.seasonState();
    Optional<String> refused = refusal(state);
    if (refused.isPresent()) {
      return CompletableFuture.completedFuture(new Outcome.Refused(refused.get()));
    }
    int season = state.get().season();
    List<Dealt> mine =
        new ArrayList<>(dealt.values().stream().filter(d -> d.season() == season).toList());
    if (!all) {
      long last = mine.stream().mapToLong(Dealt::deal).max().orElse(0);
      mine.removeIf(d -> d.deal() != last);
    }
    List<HallService.CellRef> cells = new ArrayList<>();
    for (Dealt d : mine) {
      if (hall.resolve(d.cell()) instanceof HallService.Resolved.Found(HallService.CellRef ref)) {
        cells.add(ref);
      }
    }
    CompletableFuture<?> loading =
        CompletableFuture.allOf(
            cells.stream()
                .map(ref ->
                    layouts
                        .map(l -> l.loaded(ref))
                        .orElse(renderer.loaded(ref.cell().bounds().orElseThrow())))
                .toArray(CompletableFuture[]::new));
    return loading.thenApplyAsync(
        ok -> {
          List<Dealt> taken = new ArrayList<>();
          Map<String, String> kept = new LinkedHashMap<>();
          for (Dealt d : mine) {
            Optional<HallService.CellRef> found =
                hall.resolve(d.cell()) instanceof HallService.Resolved.Found(HallService.CellRef r)
                    ? Optional.of(r)
                    : Optional.empty();
            if (found.isEmpty()) {
              dealt.remove(key(season, d.cell()));
              continue;
            }
            HallService.CellRef ref = found.get();
            if (!ref.cell().owner(season).equals(Optional.of(d.player()))) {
              kept.put(d.cell(), "moved");
              dealt.remove(key(season, d.cell()));
              continue;
            }
            String now = layouts.map(l -> l.fingerprint(ref)).orElse("");
            if (d.held().isEmpty() || !d.held().equals(now)) {
              kept.put(d.cell(), d.held().isEmpty() ? "unknown" : "touched");
              continue;
            }
            taken.add(d);
            if (!dryRun) {
              renderer.clear(ref);
              hall.assign(ref, season, Optional.empty());
              dealt.remove(key(season, d.cell()));
            }
          }
          if (!dryRun) {
            // Nobody online is handed a cell by themselves until the next deal (questions 428).
            hall.holdDeals(season, true);
            save();
            audit.record(
                actor,
                all ? "decorate-undeal-all" : "decorate-undeal",
                "season " + season,
                "ok",
                taken.size() + " taken back, " + kept.size() + " kept");
          }
          return (Outcome) new Outcome.TakenBack(taken, kept, dryRun);
        },
        serverThread);
  }

  /**
   * {@code /season decorate redeal [--dry-run]}: every untouched dealt cell taken back, then dealt
   * again.
   */
  public CompletableFuture<List<Outcome>> redeal(String actor, boolean dryRun) {
    return undeal(actor, true, dryRun)
        .thenCompose(back -> {
          if (back instanceof Outcome.Refused) {
            return CompletableFuture.completedFuture(List.of(back));
          }
          if (dryRun) {
            return CompletableFuture.completedFuture(List.of(back));
          }
          return deal(actor, false).thenApply(again -> List.of(back, again));
        });
  }

  /** What {@code /season decorate status} reports about a season's cells. */
  public record Status(
      int season,
      boolean open,
      Optional<java.time.Instant> openedAt,
      SeasonsConfig.DecoratingOpens opens,
      SeasonsConfig.CellAssignment assignment,
      String rankBy,
      boolean dealing,
      int owned,
      int free,
      int toLayOut,
      int tooSmall,
      int dealtByItself,
      List<String> waiting,
      int galleries,
      List<String> late,
      Optional<java.time.Instant> finalAt,
      boolean finalStarted) {}

  /**
   * {@code /season decorate final [--dry-run]} (1.8.4): final decorating starts now, as it starts
   * by itself. The dry run lists who it would deal which cell.
   */
  public CompletableFuture<Outcome> startFinal(String actor, boolean dryRun) {
    Optional<SeasonState> state = hall.seasonState();
    if (state.isEmpty()
        || !(state.get().phase() instanceof com.petepeterepeat.seasons.core.season.Phase.Active)) {
      return CompletableFuture.completedFuture(new Outcome.Refused("final-refused"));
    }
    if (state.get().decorating().finalStarted()) {
      return CompletableFuture.completedFuture(new Outcome.Refused("final-already"));
    }
    int season = state.get().season();
    if (dryRun) {
      boolean withLayout = layouts.map(CellLayouts::enabled).orElse(false);
      return hall.rankFor(season)
          .exceptionally(failure -> List.of())
          .thenApplyAsync(
              rank ->
                  (Outcome) new Outcome.Dealt(hall.preview(season, rank, withLayout, true), true),
              serverThread);
    }
    HallService.FinalResult result = hall.startFinal();
    if (result instanceof HallService.FinalResult.Refused refused) {
      return CompletableFuture.completedFuture(
          new Outcome.Refused(refused.messageKey().substring("decorate.".length())));
    }
    audit.record(actor, "decorate-final", "season " + season, "ok", "started");
    return CompletableFuture.completedFuture(new Outcome.Said("final-started"));
  }

  /** The season's decorating and cells, for {@code /season decorate status}. */
  public Optional<Status> status() {
    Optional<SeasonState> state = hall.seasonState();
    if (state.isEmpty()) {
      return Optional.empty();
    }
    int season = state.get().season();
    SeasonsConfig settings = config.get().config();
    int owned = 0;
    int free = 0;
    int toLayOut = 0;
    int tooSmall = 0;
    boolean withLayout = layouts.map(CellLayouts::enabled).orElse(false);
    List<Gallery> galleries = hall.seasonGalleries(season);
    for (Gallery gallery : galleries) {
      for (Cell cell : gallery.cells()) {
        if (cell.owner(season).isPresent()) {
          owned++;
          continue;
        }
        if (cell.bounds().isPresent() && !HallService.layoutFits(cell.bounds().get())) {
          if (cell.anchor(AnchorType.FIGURE).isEmpty()) {
            tooSmall++;
            continue;
          }
        }
        if (cell.anchor(AnchorType.FIGURE).isPresent()) {
          free++;
          if (withLayout && CellLayouts.needsLayout(cell)) {
            toLayOut++;
          }
        } else if (withLayout && cell.bounds().isPresent()) {
          free++;
          toLayOut++;
        }
      }
    }
    List<PlayerRecord> late = hall.waitingForFinal(season);
    List<String> waiting =
        hall.withoutCell(season).stream()
            .filter(r -> !late.contains(r))
            .map(PlayerRecord::lastName)
            .toList();
    int byItself = (int) dealt.values().stream().filter(d -> d.season() == season).count();
    return Optional.of(
        new Status(
            season,
            state.get().decorating().open(),
            state.get().decorating().openedAt(),
            settings.decorating().opens(),
            hall.assignment(season),
            settings.cells().rankBy(),
            hall.dealing(season),
            owned,
            free,
            toLayOut,
            tooSmall,
            byItself,
            waiting,
            galleries.size(),
            hall.waitingForFinal(season).stream().map(PlayerRecord::lastName).toList(),
            hall.finalAt(state.get()),
            state.get().decorating().finalStarted()));
  }

  /**
   * What will go wrong when the season's cells are dealt, for status, {@code /hof hall check}, the
   * end's dry run and the countdowns' admin line: each a {@code messages.yml} key under {@code
   * decorate.problem.} with its placeholders. Empty when nothing will.
   */
  public List<Map.Entry<String, List<String>>> problems() {
    List<Map.Entry<String, List<String>>> out = new ArrayList<>();
    Optional<Status> found = status();
    if (found.isEmpty()) {
      return out;
    }
    Status s = found.get();
    String season = Integer.toString(s.season());
    boolean byItself = s.opens() != SeasonsConfig.DecoratingOpens.MANUAL;
    if (s.galleries() == 0) {
      // Only where the Hall is in use: another season has a gallery.
      boolean hallInUse = hall.galleries().stream().anyMatch(g -> g.kind() == Gallery.Kind.SEASON);
      if (byItself && hallInUse) {
        out.add(Map.entry("no-gallery", List.of("season", season)));
      }
      return out;
    }
    if (!hall.dealsCells(s.season())) {
      return out;
    }
    boolean withLayout = layouts.map(CellLayouts::enabled).orElse(false);
    int figureless = 0;
    for (Gallery gallery : hall.seasonGalleries(s.season())) {
      for (Cell cell : gallery.cells()) {
        if (cell.owner(s.season()).isEmpty() && cell.anchor(AnchorType.FIGURE).isEmpty()) {
          figureless++;
        }
      }
    }
    if (!withLayout && figureless > 0) {
      out.add(
          Map.entry("no-figure", List.of("season", season, "count", Integer.toString(figureless))));
    }
    if (s.tooSmall() > 0) {
      out.add(
          Map.entry(
              "too-small", List.of("season", season, "count", Integer.toString(s.tooSmall()))));
    }
    if (s.waiting().size() > s.free()) {
      out.add(
          Map.entry(
              "short",
              List.of("season", season, "count", Integer.toString(s.waiting().size() - s.free()))));
    }
    if (withLayout && s.toLayOut() > 0 && !s.open()) {
      out.add(
          Map.entry(
              "will-lay-out", List.of("season", season, "count", Integer.toString(s.toLayOut()))));
    }
    return out;
  }

  /** Every dealt cell of a season, for tests and status. */
  public List<Dealt> dealt(int season) {
    return dealt.values().stream().filter(d -> d.season() == season).toList();
  }

  private static String key(int season, String cell) {
    return season + "/" + cell;
  }

  /** The key in the book of the season whose cells are held back after an undeal. */
  private static final String HELD = "held";

  private void save() {
    Properties p = new Properties();
    hall.seasonState()
        .map(SeasonState::season)
        .filter(hall::dealsHeld)
        .ifPresent(season -> p.setProperty(HELD, Integer.toString(season)));
    for (Map.Entry<String, Dealt> e : dealt.entrySet()) {
      Dealt d = e.getValue();
      p.setProperty(e.getKey(), d.player().uuid() + " " + d.deal() + " " + d.held());
    }
    var _ =
        writer
            .submit(() -> {
              StringWriter out = new StringWriter();
              p.store(out, "Cells Seasons dealt by itself, for /season decorate undeal and redeal");
              Files.createDirectories(book.getParent());
              AtomicFiles.write(book, out.toString().getBytes(StandardCharsets.UTF_8));
              return Boolean.TRUE;
            })
            .whenComplete((done, failure) -> {
              if (failure != null) {
                LOG.error("Can't write {}", book, failure);
              }
            });
  }
}
