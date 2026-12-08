// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.api;

import com.petepeterepeat.seasons.api.event.SeasonsEvent;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/**
 * Read-only queries about the running Seasons plugin, and its events. Every method is safe from any
 * thread and never waits on the server thread: what needs the game is read from snapshots the
 * server thread refreshes, and what needs the disk completes a future on a worker.
 *
 * <p>Only Seasons implements this interface; other plugins call it. Methods may be added in a minor
 * version.
 */
public interface SeasonsApi {
  /** This API's version, which Seasons Web checks against the range it supports. */
  String API_VERSION = "1.12.0";

  /**
   * The Seasons plugin version.
   *
   * @return the version, such as {@code 1.0.0}
   */
  String version();

  /**
   * The season in progress.
   *
   * @return its number, or empty on a server that has never recorded a season
   */
  OptionalInt currentSeason();

  /** This API's version, such as {@code 1.3.0}. */
  default String apiVersion() {
    return API_VERSION;
  }

  /** The season now, or empty on a server that has never recorded a season. */
  Optional<SeasonView> season();

  /**
   * Who is online, from the latest snapshot, which the server thread refreshes every few seconds
   * and whenever someone joins or leaves. Players a vanish plugin hides are left out.
   */
  List<OnlinePlayer> online();

  /** Whether a player is online now, by the latest snapshot. */
  default boolean isOnline(UUID player) {
    return online().stream().anyMatch(p -> p.id().equals(player));
  }

  /** A player Seasons has a record of, with every season they played; empty for anyone else. */
  CompletableFuture<Optional<PlayerProfile>> profile(UUID player);

  /** Every cell of the galleries for a season, with their owners; empty if it has none. */
  CompletableFuture<Optional<GalleryView>> gallery(int season);

  /** What a player was archived with at the end of a season; empty if they have no archive. */
  CompletableFuture<Optional<ArchiveView>> archive(int season, UUID player);

  /**
   * A season's leaderboards: deaths, play time and distance, best first, over everyone who played
   * it. Players who hide themselves are included with {@link LeaderboardEntry#hidden()} set, so a
   * caller can leave them out.
   */
  CompletableFuture<Leaderboards> leaderboards(int season);

  /** The shared waypoints: server-wide places published on the map. */
  List<WaypointView> waypoints();

  /**
   * Calls {@code listener} with every event from now on, on a Seasons thread; the listener must
   * return quickly. Closing the subscription stops the calls.
   */
  Subscription subscribe(Consumer<SeasonsEvent> listener);

  /**
   * Hides a player from leaderboards, or shows them again: their choice, kept in their player
   * record. The future completes once it is saved; it fails if Seasons has no record of them.
   */
  CompletableFuture<Void> setLeaderboardHidden(UUID player, boolean hidden);

  /**
   * Every season on record, oldest first, from the players' records and the galleries: who played
   * each, the time between the first and last of them being seen, and its firsts (since 1.3).
   */
  default CompletableFuture<List<SeasonSummary>> seasons() {
    return CompletableFuture.completedFuture(List.of());
  }

  /** The setup checklist and checks (since 1.6). */
  default CompletableFuture<SetupView> setup() {
    return CompletableFuture.completedFuture(SetupView.NONE);
  }

  /** The museum's trophies and its egg wall (since 1.3). */
  default CompletableFuture<MuseumView> museum() {
    return CompletableFuture.completedFuture(new MuseumView(List.of(), List.of()));
  }

  /**
   * Players who played a season that has ended and aren't archived into it yet, such as those
   * offline at the end, whom catch-up archives when they next log in (since 1.3).
   */
  default CompletableFuture<List<PendingPlayer>> pending() {
    return CompletableFuture.completedFuture(List.of());
  }

  /**
   * The last {@code count} entries of Seasons' audit log, oldest first, without their details,
   * which can hold positions (since 1.3).
   */
  default CompletableFuture<List<AuditEntry>> audit(int count) {
    return CompletableFuture.completedFuture(List.of());
  }

  /**
   * A page of Seasons' audit log, filtered by kind and player, paging back with a cursor (since
   * 1.5). Without it, the last {@link AuditQuery#count()} entries as {@link #audit(int)} reads
   * them.
   */
  default CompletableFuture<AuditPage> audit(AuditQuery query) {
    return audit(query.count()).thenApply(entries -> new AuditPage(entries, Optional.empty()));
  }

  /**
   * The player last seen with a name, ignoring case, such as for a short link to their profile
   * (since 1.4).
   */
  default CompletableFuture<Optional<UUID>> playerId(String name) {
    return CompletableFuture.completedFuture(Optional.empty());
  }

  /**
   * The server's advancements, the biomes it has, and the items that count as firsts (since 1.5),
   * from the latest snapshot; empty until the server has loaded them.
   */
  default AdvancementCatalogue catalogue() {
    return AdvancementCatalogue.EMPTY;
  }

  /**
   * A player's progress in this season's advancements (since 1.5); empty if they haven't played
   * this season, or the game has nothing saved for them.
   */
  default CompletableFuture<Optional<PlayerAdvancements>> advancements(UUID player) {
    return CompletableFuture.completedFuture(Optional.empty());
  }

  /**
   * The progress of everyone who has played this season (since 1.5), as {@link #advancements(UUID)}
   * reads it. Players who hide themselves are included with {@link PlayerAdvancements#hidden()}
   * set, so a caller can leave them out.
   */
  default CompletableFuture<List<PlayerAdvancements>> allAdvancements() {
    return CompletableFuture.completedFuture(List.of());
  }

  /** A season's firsts, oldest first (since 1.5); empty for a season with none. */
  default CompletableFuture<List<FirstClaim>> firsts(int season) {
    return CompletableFuture.completedFuture(List.of());
  }

  /**
   * The whole Hall seen from above (since 1.8): the hub and every gallery and museum, relative to
   * the hub's centre.
   */
  default CompletableFuture<HallMap> hallMap() {
    return CompletableFuture.completedFuture(new HallMap(Optional.empty(), List.of()));
  }

  /** A season's Hall of Fame as a floor plan (since 1.5); empty if it has no galleries. */
  default CompletableFuture<Optional<HallPlan>> hallPlan(int season) {
    return CompletableFuture.completedFuture(Optional.empty());
  }

  /**
   * Every finished season's summary, oldest first (since 1.9), with each player's privacy as it is
   * now. Hidden players are included with their flags set, so a caller can leave them out.
   */
  default CompletableFuture<List<SeasonFigures>> figures() {
    return CompletableFuture.completedFuture(List.of());
  }

  /**
   * A player's recap of a finished season (since 1.9); empty if they didn't play it or it has no
   * summary yet. A hidden recap is returned with {@link RecapView#hidden()} set: the caller decides
   * who may see it.
   */
  default CompletableFuture<Optional<RecapView>> recap(UUID player, int season) {
    return CompletableFuture.completedFuture(Optional.empty());
  }

  /**
   * Keeps a player's recaps, and their figures in yearbooks, private, or shares them again: their
   * choice, kept in their player record (since 1.9). Fails if Seasons has no record of them.
   */
  default CompletableFuture<Void> setRecapHidden(UUID player, boolean hidden) {
    return CompletableFuture.failedFuture(new UnsupportedOperationException("Seasons before 1.9"));
  }

  /**
   * The season picker as a viewer sees it (since 1.10); empty while none is open. With no viewer,
   * as an anonymous visitor would: callers only show it to logged-in players.
   */
  default CompletableFuture<Optional<PickerView>> picker(Optional<UUID> viewer) {
    return CompletableFuture.completedFuture(Optional.empty());
  }

  /** What's at a spot on the picker's map (since 1.10), while a picker is open. */
  default CompletableFuture<Optional<PickerVerdict>> pickerVerdict(int x, int z) {
    return CompletableFuture.completedFuture(Optional.empty());
  }

  /** The picker's coarse biome map (since 1.10), once surveyed and while a picker is open. */
  default CompletableFuture<Optional<PickerSurvey>> pickerSurvey() {
    return CompletableFuture.completedFuture(Optional.empty());
  }

  /**
   * A player's pin on the picker's map (since 1.10): their own choice, never a change to the world.
   * Refused, with why, if they may not take part, have pinned their most, or pinning is shut.
   */
  default CompletableFuture<PickerReply> pickerPin(UUID player, int x, int z, String name) {
    return CompletableFuture.completedFuture(PickerReply.refused("Seasons before 1.10"));
  }

  /** Takes back one of a player's own pins (since 1.10). */
  default CompletableFuture<PickerReply> pickerUnpin(UUID player, String pin) {
    return CompletableFuture.completedFuture(PickerReply.refused("Seasons before 1.10"));
  }

  /**
   * A player's ballot in the picker's open round (since 1.10), best first; one choice unless the
   * round is ranked. Changeable until the round ends; an alt votes through its main account.
   */
  default CompletableFuture<PickerReply> pickerVote(UUID player, List<String> choices) {
    return CompletableFuture.completedFuture(PickerReply.refused("Seasons before 1.10"));
  }

  /**
   * A moderator's action on the picker (since 1.10), as {@code /season pick <action> <arguments>}
   * would do it: pins, rounds and the winner, never the world. Setting the spawn stays in game. The
   * caller checks the moderator may.
   */
  default CompletableFuture<PickerReply> pickerModerate(
      UUID moderator, String action, List<String> arguments) {
    return CompletableFuture.completedFuture(PickerReply.refused("Seasons before 1.10"));
  }

  /** Every vote open now and the recently closed ones (since 1.10), as a viewer sees them. */
  default CompletableFuture<List<VoteView>> votes(Optional<UUID> viewer) {
    return CompletableFuture.completedFuture(List.of());
  }

  /** A player's ballot in a vote (since 1.10), changeable until it closes. */
  default CompletableFuture<PickerReply> vote(UUID player, String vote, String option) {
    return CompletableFuture.completedFuture(PickerReply.refused("Seasons before 1.10"));
  }

  /**
   * Where players open the dashboard (since 1.10), such as {@code https://seasons.example.com}, so
   * Seasons' Discord posts about the picker and votes can link to it; empty when there's none.
   */
  default void dashboard(Optional<String> url) {}

  /**
   * The live cells of a season being played (since 1.12), with what each one's plaque says of its
   * owner. Empty for a finished season, or before 1.12.
   */
  default CompletableFuture<List<LiveCell>> liveCells(int season) {
    return CompletableFuture.completedFuture(List.of());
  }

  /** The Hall's displays and display areas (since 1.12). */
  default CompletableFuture<HallDisplayView> hallDisplays() {
    return CompletableFuture.completedFuture(HallDisplayView.NONE);
  }

  /** A player's own live-cell privacy (since 1.12); empty before 1.12. */
  default CompletableFuture<Optional<LivePrivacy>> livePrivacy(UUID player) {
    return CompletableFuture.completedFuture(Optional.empty());
  }

  /**
   * Turns a part of a player's live cell ({@code figure}, {@code inventory} or {@code online}) off
   * for themselves, or back on as the server has it (since 1.12): a player's own choice, as {@code
   * /hof privacy}. Runs on the server thread.
   *
   * @return their choices after the change
   */
  default CompletableFuture<LivePrivacy> setLivePrivacy(UUID player, String part, boolean shown) {
    return CompletableFuture.failedFuture(new UnsupportedOperationException("Seasons before 1.12"));
  }

  /** A subscription to events. */
  interface Subscription extends AutoCloseable {
    @Override
    void close();
  }
}
