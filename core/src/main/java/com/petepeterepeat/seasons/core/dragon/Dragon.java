// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.dragon;

import com.petepeterepeat.seasons.core.announce.Announcer;
import com.petepeterepeat.seasons.core.archive.VaultFiles;
import com.petepeterepeat.seasons.core.audit.AuditLog;
import com.petepeterepeat.seasons.core.config.ConfigSnapshot;
import com.petepeterepeat.seasons.core.config.SeasonsConfig;
import com.petepeterepeat.seasons.core.log.SeasonsLog;
import com.petepeterepeat.seasons.core.message.Messages;
import com.petepeterepeat.seasons.core.port.DragonEvents;
import com.petepeterepeat.seasons.core.port.NeutralItem;
import com.petepeterepeat.seasons.core.port.Platform;
import com.petepeterepeat.seasons.core.port.PlayerId;
import com.petepeterepeat.seasons.core.port.PlayerRef;
import com.petepeterepeat.seasons.core.port.Position;
import com.petepeterepeat.seasons.core.port.ScheduledTask;
import com.petepeterepeat.seasons.core.scenario.CrashPoint;
import com.petepeterepeat.seasons.core.scenario.CrashPoints;
import com.petepeterepeat.seasons.core.season.DragonState;
import com.petepeterepeat.seasons.core.season.DragonState.Egg;
import com.petepeterepeat.seasons.core.season.DragonState.Fight;
import com.petepeterepeat.seasons.core.season.DragonState.Kill;
import com.petepeterepeat.seasons.core.season.FirstsTracker;
import com.petepeterepeat.seasons.core.season.Phase;
import com.petepeterepeat.seasons.core.season.SeasonFirst;
import com.petepeterepeat.seasons.core.season.SeasonService;
import com.petepeterepeat.seasons.core.season.SeasonState;
import com.petepeterepeat.seasons.core.store.Journal;
import com.petepeterepeat.seasons.core.store.JournalKind;
import com.petepeterepeat.seasons.core.store.SerialWriter;
import com.petepeterepeat.seasons.core.vault.Vault;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/**
 * A dragon egg every season (see Ender vault, museum and dragon egg in the spec): the
 * previously-killed flag cleared at launch, the damage each player deals the End's dragon, the
 * slayer of the season's first kill, the fanfare, and the egg taken off the exit portal and handed
 * to the slayer (questions 178 to 186).
 *
 * <p>Handing the egg over is one transaction: the state says the egg is being taken, the journal
 * has {@code EGG_DELIVERED}, the egg leaves the portal, it goes on the slayer's Returned page under
 * a reference ({@code egg-s3}), and the vault's own withdrawal gives it to them from there. A crash
 * anywhere is finished at startup: an egg the vault was given is done; otherwise it is taken off
 * the portal if it is still there, and put on the Returned page.
 *
 * <p>While the egg is awaited and taken, the adapter freezes it on the portal, so nobody can move
 * it between Seasons seeing it and taking it. Once the season's first kill is past, startup and the
 * End loading set the previously-killed flag again and take off an egg the vault already holds,
 * since a crash can roll the End back to before both (questions 195 and 196).
 */
public final class Dragon implements DragonEvents {
  /** How often the exit portal is checked for the egg after a kill, and for how long. */
  public static final Duration WATCH_EVERY = Duration.ofSeconds(1);

  public static final int WATCH_CHECKS = 30;

  /** How high over the exit portal the fireworks go off, and how many. */
  private static final double FIREWORK_HEIGHT = 12;

  private static final int FIREWORKS = 5;
  private static final Duration FIREWORK_GAP = Duration.ofMillis(600);

  /** How often the damage dealt is saved while a fight goes on. */
  private static final Duration SAVE_EVERY = Duration.ofSeconds(1);

  private static final Logger LOG = SeasonsLog.get();

  private final Platform platform;
  private final Supplier<ConfigSnapshot> config;
  private final Announcer announcer;
  private final AuditLog audit;
  private final Optional<Journal> journal;
  private final Optional<Vault> vault;
  private final VaultFiles vaults;
  private final SerialWriter writer;
  private final CrashPoints crash;
  private final Clock clock;
  private final Executor serverThread;
  private @Nullable SeasonService seasons;

  /** The fight as it goes, saved at most once a second. */
  private Optional<Fight> fight = Optional.empty();

  private boolean unsaved;
  private @Nullable ScheduledTask saver;
  private @Nullable ScheduledTask watcher;

  /**
   * @param journal without one, nothing moves: the egg is left on the portal
   * @param vault without one, the same
   */
  public Dragon(
      Platform platform,
      Supplier<ConfigSnapshot> config,
      Announcer announcer,
      AuditLog audit,
      Optional<Journal> journal,
      Optional<Vault> vault,
      VaultFiles vaults,
      SerialWriter writer,
      CrashPoints crash,
      Clock clock) {
    this.platform = platform;
    this.config = config;
    this.announcer = announcer;
    this.audit = audit;
    this.journal = journal;
    this.vault = vault;
    this.vaults = vaults;
    this.writer = writer;
    this.crash = crash;
    this.clock = clock;
    this.serverThread = platform.scheduler()::runGlobal;
  }

  /** Hears of the season's first kill, once it is recorded (1.8.4): the museum shows its egg. */
  private java.util.function.IntConsumer slain = season -> {};

  public void bindSlain(java.util.function.IntConsumer next) {
    this.slain = next;
  }

  /** Where the season state lives; before {@link #start}. */
  public void bind(SeasonService service) {
    this.seasons = service;
  }

  /**
   * At startup, once the season state is loaded: clears a flag launch couldn't, and finishes
   * handing over an egg a restart interrupted.
   */
  public void start() {
    Optional<SeasonState> current = state();
    fight = current.flatMap(s -> s.dragon().fight());
    saver = platform.scheduler().runGlobalRepeating(SAVE_EVERY, this::save);
    if (current.isEmpty()) {
      return;
    }
    // Clears the flag again if the End came back with it set, as a restart can (question 412).
    endLoaded();
    Optional<Kill> kill = current.get().dragon().kill();
    if (kill.isPresent() && kill.get().slayer().isPresent()) {
      switch (kill.get().egg()) {
        case WAITING -> watch(current.get().season(), kill.get());
        case TAKING -> recoverTaking(current.get().season(), kill.get());
        default -> {}
      }
    }
  }

  public void stop() {
    save();
    if (saver != null) {
      saver.cancel();
      saver = null;
    }
    stopWatching();
    // A clean stop saves the End after this, so the egg handed over can't come back.
    endSaved();
  }

  /**
   * At launch, with {@code dragon.newEggEachSeason}: clears the flag so the next dragon drops an
   * egg. With the End not loaded, that waits until it loads.
   */
  public void launched() {
    if (!config.get().config().dragon().newEggEachSeason()) {
      return;
    }
    if (platform.dragonFight().setPreviouslyKilled(false)) {
      update(d -> d.withFlagPending(false));
      return;
    }
    update(d -> d.withFlagPending(true));
    announcer.admins(SeasonService.ADMIN_PERMISSION, "dragon.flag-pending");
  }

  @Override
  public void endLoaded() {
    boolean pending = state().map(s -> s.dragon().flagPending()).orElse(false);
    if (pending && platform.dragonFight().setPreviouslyKilled(false)) {
      LOG.info("The End loaded: cleared the dragon's previously-killed flag, as launch asked");
      update(d -> d.withFlagPending(false));
    } else if (awaitingEgg()
        && platform.dragonFight().previouslyKilled()
        && platform.dragonFight().setPreviouslyKilled(false)) {
      // The game may not save the flag launch cleared, so the End can load with it set again: a
      // season whose dragon nobody has killed yet still gets its egg (question 412).
      LOG.warn(
          "The End loaded with the dragon's previously-killed flag set though nobody has killed"
              + " this season's dragon; cleared it so the first kill drops an egg");
      audit.record(
          AuditLog.SEASONS,
          "dragon",
          "Season " + state().map(SeasonState::season).orElse(0),
          "flag-cleared",
          "the End loaded with it set before this season's first kill");
    }
    secure();
  }

  /**
   * Whether this season's first kill should drop an egg and hasn't happened: the season launched
   * under Seasons with {@code dragon.newEggEachSeason}, is being played, and its dragon lives.
   */
  private boolean awaitingEgg() {
    return config.get().config().dragon().newEggEachSeason()
        && counting()
        && state().flatMap(SeasonState::launchedAt).isPresent();
  }

  /** The dragon's lines for {@code /season status}. */
  public List<com.petepeterepeat.seasons.core.message.Message> status() {
    Messages messages = config.get().messages();
    List<com.petepeterepeat.seasons.core.message.Message> lines = new java.util.ArrayList<>();
    Optional<SeasonState> current = state();
    if (current.isEmpty()) {
      return lines;
    }
    String gateways =
        platform.dragonFight().gateways().isPresent()
            ? Integer.toString(platform.dragonFight().gateways().getAsInt())
            : "?";
    Optional<Kill> kill = current.get().dragon().kill();
    if (kill.isPresent()) {
      lines.add(
          kill.get().slayer().isPresent()
              ? messages.get(
                  "status.dragon-slain",
                  "name",
                  kill.get().name(),
                  "egg",
                  kill.get().egg().name().toLowerCase(Locale.ROOT),
                  "gateways",
                  gateways)
              : messages.get("status.dragon-slain-nobody", "gateways", gateways));
    } else if (!config.get().config().dragon().newEggEachSeason()) {
      lines.add(messages.get("status.dragon-alive", "gateways", gateways));
    } else if (platform.dragonFight().exitPortal().isEmpty()) {
      lines.add(messages.get("status.dragon-unloaded"));
    } else if (platform.dragonFight().previouslyKilled()) {
      lines.add(messages.get("status.dragon-no-egg", "gateways", gateways));
    } else {
      lines.add(messages.get("status.dragon-egg", "gateways", gateways));
    }
    return lines;
  }

  @Override
  public void endSaved() {
    Optional<Kill> kill = state().flatMap(s -> s.dragon().kill());
    if (kill.isPresent() && handedOver(kill.get()) && kill.get().eggAt().isPresent()) {
      update(d -> d.withKill(kill.get().withEgg(kill.get().egg(), Optional.empty())));
    }
  }

  /**
   * Once the season's first kill is past, makes sure the End agrees, as a crash can roll it back:
   * the previously-killed flag set, so no later kill drops an egg, and no egg on the portal where
   * the vault was given one. Needs the End loaded; otherwise it waits for it to load.
   */
  private void secure() {
    Optional<Kill> kill = state().flatMap(s -> s.dragon().kill());
    if (kill.isEmpty() || kill.get().egg() == Egg.WAITING) {
      return;
    }
    if (!platform.dragonFight().previouslyKilled()
        && !platform.dragonFight().setPreviouslyKilled(true)) {
      return;
    }
    if (!handedOver(kill.get()) || kill.get().eggAt().isEmpty()) {
      return;
    }
    Position at = kill.get().eggAt().get();
    if (platform.dragonFight().removeEgg(at)) {
      LOG.warn("Took the dragon egg the vault already holds off the portal after a restart");
      audit.record(
          AuditLog.SEASONS,
          "egg",
          kill.get().name(),
          "removed",
          "Season "
              + state().map(SeasonState::season).orElse(0)
              + ": back on the portal after a restart, though the vault already had it");
    }
    endSaved();
  }

  /** Whether the egg went to the slayer's vault, so none belongs on the portal. */
  private static boolean handedOver(Kill kill) {
    return kill.egg() == Egg.RETURNED || kill.egg() == Egg.GIVEN;
  }

  @Override
  public void hurt(UUID dragon, PlayerId player, double dealt) {
    if (!counting() || dealt <= 0) {
      return;
    }
    Fight now =
        fight.filter(f -> f.dragon().equals(dragon)).orElseGet(() -> new Fight(dragon, List.of()));
    fight = Optional.of(now.hit(player, dealt));
    unsaved = true;
  }

  @Override
  public void died(UUID dragon, Optional<PlayerId> finalBlow) {
    if (!counting()) {
      return;
    }
    SeasonState current = state().orElseThrow();
    int season = current.season();
    Optional<Fight> fought = fight.filter(f -> f.dragon().equals(dragon));
    Optional<PlayerId> slayer = finalBlow.or(() -> fought.flatMap(Fight::mostDamage));
    fight = Optional.empty();
    unsaved = false;
    if (slayer.isEmpty()) {
      // No player had a hand in it: the egg stays on the portal, as in vanilla.
      update(d ->
          d.withKill(
              new Kill(
                  Optional.empty(),
                  "",
                  clock.instant(),
                  Egg.PORTAL,
                  Optional.empty(),
                  Optional.empty())));
      audit.record(AuditLog.SEASONS, "dragon", "Season " + season, "slain", "by no player");
      return;
    }
    PlayerId who = slayer.get();
    String name = name(who);
    Egg egg;
    if (platform.dragonFight().previouslyKilled()) {
      egg = Egg.NONE;
    } else if (config.get().config().dragon().eggTo() == SeasonsConfig.EggTo.PORTAL
        || journal.isEmpty()
        || vault.isEmpty()) {
      egg = Egg.PORTAL;
    } else {
      egg = Egg.WAITING;
    }
    Optional<Position> before =
        egg == Egg.WAITING ? platform.dragonFight().eggOnPortal() : Optional.empty();
    Kill kill = new Kill(slayer, name, clock.instant(), egg, before, Optional.empty());
    update(d -> d.withKill(kill));
    seasons().addFirst(new SeasonFirst(season, FirstsTracker.DRAGON, "", who, name, kill.at()));
    slain.accept(season);
    audit.record(
        AuditLog.SEASONS,
        "dragon",
        name,
        "slain",
        "Season " + season + (finalBlow.isPresent() ? ", final blow" : ", most damage"));
    LOG.info("Season {}'s dragon slain by {}", season, name);
    fanfare(name, season);
    if (egg == Egg.WAITING) {
      watch(season, kill);
    }
  }

  /** Damage counts while the season is played, until its first kill. */
  private boolean counting() {
    Optional<SeasonState> current = state();
    return current.isPresent()
        && current.get().phase() instanceof Phase.Active
        && current.get().dragon().kill().isEmpty();
  }

  /**
   * A title and sound for everyone online, fireworks over the exit portal, a chat broadcast and a
   * Discord post.
   */
  private void fanfare(String name, int season) {
    Messages messages = config.get().messages();
    for (PlayerRef online : platform.players().online()) {
      platform
          .players()
          .celebrate(
              online.id(),
              messages.get("dragon.title"),
              messages.get("dragon.subtitle", "name", name));
    }
    platform
        .dragonFight()
        .exitPortal()
        .ifPresent(portal -> {
          Position above =
              Position.of(
                  portal.dimension(),
                  portal.blockX() + 0.5,
                  portal.blockY() + FIREWORK_HEIGHT,
                  portal.blockZ() + 0.5);
          for (int i = 0; i < FIREWORKS; i++) {
            platform
                .scheduler()
                .runGlobalLater(
                    FIREWORK_GAP.multipliedBy(i), () -> platform.players().fireworks(above));
          }
        });
    announcer.broadcast("dragon.slain", "name", name);
    announcer.discord("dragon.discord", "name", name, "season", Integer.toString(season));
  }

  /** Checks the exit portal once a second for the new egg, for up to 30 seconds. */
  private void watch(int season, Kill kill) {
    stopWatching();
    platform.dragonFight().guardEgg(true);
    int[] checks = {0};
    watcher =
        platform
            .scheduler()
            .runGlobalRepeating(
                WATCH_EVERY,
                () -> {
                  Optional<Kill> now = state().flatMap(s -> s.dragon().kill());
                  if (state().map(SeasonState::season).orElse(0) != season
                      || now.isEmpty()
                      || now.get().egg() != Egg.WAITING) {
                    stopWatching();
                    if (now.isEmpty() || now.get().egg() != Egg.TAKING) {
                      platform.dragonFight().guardEgg(false);
                    }
                    return;
                  }
                  Optional<Position> egg =
                      platform
                          .dragonFight()
                          .eggOnPortal()
                          .filter(at -> !kill.eggBefore().map(b -> same(b, at)).orElse(false));
                  if (egg.isPresent()) {
                    stopWatching();
                    take(season, now.get(), egg.get());
                  } else if (++checks[0] >= WATCH_CHECKS) {
                    stopWatching();
                    platform.dragonFight().guardEgg(false);
                    update(d -> d.withKill(now.get().withEgg(Egg.MISSING, Optional.empty())));
                    audit.record(
                        AuditLog.SEASONS, "egg", kill.name(), "missing", "Season " + season);
                    announcer.admins(
                        SeasonService.ADMIN_PERMISSION,
                        "dragon.egg-missing",
                        "season",
                        Integer.toString(season),
                        "name",
                        kill.name());
                  }
                });
  }

  private void stopWatching() {
    if (watcher != null) {
      watcher.cancel();
      watcher = null;
    }
  }

  /** The egg is on the portal: records that it is being taken, journals, then takes it. */
  private void take(int season, Kill kill, Position at) {
    Kill taking = kill.withEgg(Egg.TAKING, Optional.of(at));
    update(d -> d.withKill(taking));
    PlayerId slayer = taking.slayer().orElseThrow();
    seasons()
        .afterSave(() -> {
          var _ =
              journal
                  .orElseThrow()
                  .append(JournalKind.EGG_DELIVERED, slayer, season, payload(season, at))
                  .thenRunAsync(
                      () -> {
                        crash.reached(CrashPoint.EGG_JOURNALLED, slayer);
                        clearAndReturn(season, taking, at, false);
                      },
                      serverThread)
                  .exceptionally(failure -> {
                    LOG.error("Handing over Season {}'s dragon egg stopped", season, failure);
                    return null;
                  });
        });
  }

  /**
   * Takes the egg off the portal and puts it on the slayer's Returned page, then gives it to them
   * if they are online. Run again by recovery, it changes nothing done already, and an egg already
   * off the portal is one it took before the crash.
   *
   * @param recovering whether a crash interrupted the hand-over; otherwise an egg gone from the
   *     portal left it some other way, it is still in the world, and the vault gets none
   */
  private void clearAndReturn(int season, Kill kill, Position at, boolean recovering) {
    PlayerId slayer = kill.slayer().orElseThrow();
    boolean removed = platform.dragonFight().removeEgg(at);
    platform.dragonFight().guardEgg(false);
    if (!removed && !recovering) {
      update(d -> d.withKill(kill.withEgg(Egg.MISSING, Optional.empty())));
      audit.record(AuditLog.SEASONS, "egg", kill.name(), "moved", "Season " + season);
      announcer.admins(
          SeasonService.ADMIN_PERMISSION,
          "dragon.egg-moved",
          "season",
          Integer.toString(season),
          "name",
          kill.name());
      return;
    }
    crash.reached(CrashPoint.EGG_CLEARED, slayer);
    var _ =
        writer
            .submit(() ->
                vaults.addReturned(
                    slayer, egg(season, kill.name()), clock.instant(), Optional.of(ref(season))))
            .thenRunAsync(
                () -> {
                  update(d -> d.withKill(kill.withEgg(Egg.RETURNED, kill.eggAt())));
                  audit.record(
                      AuditLog.SEASONS,
                      "egg",
                      kill.name(),
                      "returned",
                      "Season "
                          + season
                          + (removed ? ": taken off the portal" : ": already off the portal"));
                  if (!recovering) {
                    // Who holds the egg now, for everyone: the slayer, in hand or on their
                    // vault's Returned page.
                    String number = Integer.toString(season);
                    announcer.broadcast(
                        "dragon.egg-awarded", "name", kill.name(), "season", number);
                    announcer.discord(
                        "dragon.egg-awarded-discord", "name", kill.name(), "season", number);
                  }
                  seasons().afterSave(() -> handOver(season, kill));
                },
                serverThread)
            .exceptionally(failure -> {
              LOG.error("Can't put Season {}'s dragon egg on the Returned page", season, failure);
              return null;
            });
  }

  /** Gives the egg from the Returned page, if the slayer is online and has room. */
  private void handOver(int season, Kill kill) {
    PlayerId slayer = kill.slayer().orElseThrow();
    crash.reached(CrashPoint.EGG_RETURNED, slayer);
    if (vault.isEmpty() || platform.players().find(slayer).isEmpty()) {
      return;
    }
    var _ =
        vault
            .get()
            .deliver(slayer, ref(season), "dragon.egg-given", "dragon.egg-returned")
            .thenAcceptAsync(
                given -> {
                  if (given && state().map(SeasonState::season).orElse(0) == season) {
                    update(d ->
                        d.withKill(
                            d.kill().map(k -> k.withEgg(Egg.GIVEN, k.eggAt())).orElseThrow()));
                  }
                },
                serverThread);
  }

  /** An egg being taken when the server stopped: finished as far as it got. */
  private void recoverTaking(int season, Kill kill) {
    PlayerId slayer = kill.slayer().orElseThrow();
    platform.dragonFight().guardEgg(true);
    var _ =
        writer
            .submit(() -> vaults.delivered(slayer, ref(season)))
            .thenAcceptAsync(
                delivered -> {
                  LOG.warn("Finishing handing over Season {}'s dragon egg after a restart", season);
                  if (delivered) {
                    update(d -> d.withKill(kill.withEgg(Egg.RETURNED, kill.eggAt())));
                    secure();
                  } else {
                    clearAndReturn(season, kill, kill.eggAt().orElseThrow(), true);
                  }
                },
                serverThread)
            .exceptionally(failure -> {
              LOG.error("Can't finish handing over Season {}'s dragon egg", season, failure);
              return null;
            });
  }

  /** Saves the damage dealt, if it changed. */
  private void save() {
    if (unsaved && counting()) {
      Optional<Fight> now = fight;
      update(d -> d.withFight(now));
    }
    unsaved = false;
  }

  private void update(java.util.function.UnaryOperator<DragonState> change) {
    seasons().updateDragon(change);
  }

  private Optional<SeasonState> state() {
    return seasons == null ? Optional.empty() : seasons.state();
  }

  private SeasonService seasons() {
    if (seasons == null) {
      throw new IllegalStateException("Dragon used before bind");
    }
    return seasons;
  }

  private String name(PlayerId player) {
    return platform
        .players()
        .find(player)
        .map(PlayerRef::name)
        .or(() -> platform.players().knownName(player))
        .orElse(player.toString());
  }

  /** What the vault remembers the season's egg by. */
  static String ref(int season) {
    return "egg-s" + season;
  }

  /**
   * A dragon egg named for its season and slayer (1.8.4): "Season 3 Dragon Egg", "Slain by Alex".
   */
  NeutralItem egg(int season, String slayer) {
    Messages messages = config.get().messages();
    String number = Integer.toString(season);
    return platform
        .dragonFight()
        .eggItem(
            messages.get("dragon.egg-name", "season", number),
            messages.get("dragon.egg-lore", "season", number, "name", slayer));
  }

  /** What giving a season's egg again came to (1.8.4). */
  public sealed interface GiveResult {
    /** Refused, with a {@code messages.yml} key under {@code dragon.give.}. */
    record Refused(String key) implements GiveResult {}

    /**
     * On the player's Returned page, and in their inventory if they were online with room.
     *
     * @param name who was given it
     * @param slayer who slew the season's dragon, as the egg's lore says
     * @param inHand whether it went into their inventory, not only onto their Returned page
     */
    record Given(PlayerId player, String name, String slayer, boolean inHand)
        implements GiveResult {}
  }

  /**
   * {@code /season egg give <season> [player]} (1.8.4): a new egg for a season whose slayer is
   * recorded, named for it, to the slayer or to another player: on their vault's Returned page,
   * then into their inventory if they are online with room. The museum's display egg is untouched.
   */
  public java.util.concurrent.CompletableFuture<GiveResult> giveAgain(
      int season, Optional<PlayerId> to, Optional<String> toName, String actor) {
    Optional<SeasonState> current = state();
    Optional<SeasonFirst> slain =
        current.flatMap(s ->
            s.firsts(season).stream()
                .filter(f -> f.key().equals(FirstsTracker.DRAGON))
                .findFirst());
    if (slain.isEmpty()) {
      return java.util.concurrent.CompletableFuture.completedFuture(
          new GiveResult.Refused("no-slayer"));
    }
    if (vault.isEmpty()) {
      return java.util.concurrent.CompletableFuture.completedFuture(
          new GiveResult.Refused("no-vault"));
    }
    PlayerId player = to.orElse(slain.get().player());
    String name = toName.orElse(slain.get().name());
    String reference = ref(season) + "-again-" + java.util.UUID.randomUUID();
    NeutralItem egg = egg(season, slain.get().name());
    return vault
        .get()
        .returnItem(
            player,
            egg,
            "Season " + season + " dragon egg, given again by " + actor,
            Optional.of(reference))
        .thenComposeAsync(
            done -> {
              audit.record(
                  actor,
                  "egg-give",
                  name,
                  "ok",
                  "Season " + season + ", slain by " + slain.get().name());
              if (platform.players().find(player).isEmpty()) {
                return java.util.concurrent.CompletableFuture.completedFuture(false);
              }
              return vault
                  .get()
                  .deliver(player, reference, "dragon.egg-given-again", "dragon.egg-returned");
            },
            serverThread)
        .thenApply(
            inHand -> (GiveResult) new GiveResult.Given(player, name, slain.get().name(), inHand));
  }

  private static String payload(int season, Position at) {
    return String.format(
        Locale.ROOT,
        "s%d@%s/%d,%d,%d",
        season,
        at.dimension(),
        at.blockX(),
        at.blockY(),
        at.blockZ());
  }

  private static boolean same(Position a, Position b) {
    return a.dimension().equals(b.dimension())
        && a.blockX() == b.blockX()
        && a.blockY() == b.blockY()
        && a.blockZ() == b.blockZ();
  }
}
