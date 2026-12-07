// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.web;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.petepeterepeat.seasons.api.ArchiveView;
import com.petepeterepeat.seasons.api.FirstClaim;
import com.petepeterepeat.seasons.api.PlayerName;
import com.petepeterepeat.seasons.api.PlayerProfile;
import com.petepeterepeat.seasons.api.RecapView;
import com.petepeterepeat.seasons.api.SeasonFigures;
import com.petepeterepeat.seasons.api.SeasonsApi;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * History, recaps and exports (M12): every finished season's summary, a player's recap, a player's
 * own data as a zip, and yearbooks written by {@code /web yearbook}. Recaps are seen by those who
 * see {@code recaps} unless their player keeps them private ({@code /web recap private}); a player
 * always sees their own, and admins every one. Players hidden with {@code /web privacy} are left
 * out of figures others see. Read-only, like every route.
 */
final class RecapRoutes {
  static final Pattern RECAP = Pattern.compile("/api/v1/players/([^/]+)/recap/(\\d{1,4})");
  static final Pattern EXPORT = Pattern.compile("/api/v1/players/([^/]+)/export");
  static final Pattern YEARBOOK =
      Pattern.compile("/yearbook/(\\d{1,4})(/(?:[a-z0-9-]{1,40}/)?[A-Za-z0-9_.-]{0,64})?");

  /** A player may download their data once in this long. */
  static final Duration EXPORT_EVERY = Duration.ofHours(1);

  private final Routes routes;
  private final Supplier<Optional<SeasonsApi>> api;
  private final Clock clock;
  private final Audit audit;
  private final Path yearbooks;
  private final Map<UUID, Instant> exported = new ConcurrentHashMap<>();

  RecapRoutes(
      Routes routes, Supplier<Optional<SeasonsApi>> api, Clock clock, Audit audit, Path yearbooks) {
    this.routes = routes;
    this.api = api;
    this.clock = clock;
    this.audit = audit;
    this.yearbooks = yearbooks;
  }

  Optional<Reply> route(Routes.Request r) {
    String path = r.path();
    if (path.equals("/api/v1/figures")) {
      return Optional.of(get(r).orElseGet(() -> figures(r.viewer())));
    }
    Matcher recap = RECAP.matcher(path);
    if (recap.matches()) {
      return Optional.of(
          get(r)
              .orElseGet(
                  () -> recap(r.viewer(), recap.group(1), Integer.parseInt(recap.group(2)))));
    }
    Matcher export = EXPORT.matcher(path);
    if (export.matches()) {
      return Optional.of(get(r).orElseGet(() -> export(r.viewer(), export.group(1))));
    }
    if (path.startsWith("/yearbook/")) {
      return Optional.of(get(r).orElseGet(() -> yearbook(r.viewer(), path)));
    }
    return Optional.empty();
  }

  private static Optional<Reply> get(Routes.Request r) {
    if (!r.method().equals("GET")) {
      return Optional.of(Reply.error(405, "method-not-allowed").withHeader("Allow", "GET"));
    }
    if (r.bodyLength() > 0) {
      return Optional.of(Reply.error(413, "no-body-expected"));
    }
    return Optional.empty();
  }

  private static boolean own(Viewer viewer, UUID id) {
    return viewer instanceof Viewer.Player p && p.id().equals(id);
  }

  private static boolean admin(Viewer viewer) {
    return viewer instanceof Viewer.Player p && p.admin();
  }

  // Figures

  private Reply figures(Viewer viewer) {
    Optional<Reply> denied = routes.deny("history", viewer);
    if (denied.isPresent()) {
      return denied.get();
    }
    Optional<SeasonsApi> seasons = api.get();
    if (seasons.isEmpty()) {
      return Routes.unavailable();
    }
    List<SeasonFigures> all = Routes.await(seasons.get().figures()).orElse(List.of());
    boolean records = routes.sees("records", viewer);
    JsonObject o = new JsonObject();
    o.add("figures", Routes.strings(SeasonFigures.FIGURES));
    JsonArray list = new JsonArray();
    for (SeasonFigures season : all) {
      list.add(season(season, viewer, records));
    }
    o.add("seasons", list);
    return Reply.ok(o);
  }

  /** A season's summary as the viewer may see it. */
  static JsonObject season(SeasonFigures season, Viewer viewer, boolean records) {
    JsonObject o = new JsonObject();
    o.addProperty("season", season.season());
    o.addProperty("firstSeen", season.firstSeen().toString());
    o.addProperty("lastSeen", season.lastSeen().toString());
    season.slayer().ifPresent(s -> o.add("slayer", Routes.player(s)));
    season.dragonAt().ifPresent(a -> o.addProperty("dragonAt", a.toString()));
    JsonArray firsts = new JsonArray();
    for (FirstClaim f : season.firsts()) {
      JsonObject fo = new JsonObject();
      fo.addProperty("key", f.key());
      fo.addProperty("label", f.label());
      fo.add("player", Routes.player(f.player()));
      fo.addProperty("at", f.at().toString());
      firsts.add(fo);
    }
    o.add("firsts", firsts);
    JsonArray awards = new JsonArray();
    for (SeasonFigures.Award a : season.awards()) {
      JsonObject ao = new JsonObject();
      ao.addProperty("id", a.id());
      ao.addProperty("measure", a.measure());
      ao.addProperty("value", a.value());
      JsonArray winners = new JsonArray();
      a.winners().forEach(w -> winners.add(Routes.player(w)));
      ao.add("winners", winners);
      awards.add(ao);
    }
    o.add("awards", awards);
    o.add("totals", numbers(season.totals()));
    o.addProperty("ranked", season.ranked());
    o.addProperty("playerCount", season.players().size());
    JsonArray players = new JsonArray();
    for (SeasonFigures.PlayerFigures p : season.players()) {
      boolean mine = own(viewer, p.player().id());
      if (!mine && !admin(viewer) && (!records || p.leaderboardHidden())) {
        continue;
      }
      players.add(player(p));
    }
    o.add("players", players);
    return o;
  }

  static JsonObject player(SeasonFigures.PlayerFigures p) {
    JsonObject po = new JsonObject();
    po.add("player", Routes.player(p.player()));
    po.addProperty("firstSeen", p.firstSeen().toString());
    po.addProperty("lastSeen", p.lastSeen().toString());
    po.addProperty("playTime", p.playTime());
    po.add("figures", numbers(p.figures()));
    JsonObject ranks = new JsonObject();
    p.ranks().forEach(ranks::addProperty);
    po.add("ranks", ranks);
    p.cell().ifPresent(c -> po.addProperty("cell", c));
    JsonArray firsts = new JsonArray();
    for (PlayerProfile.First f : p.firsts()) {
      JsonObject fo = new JsonObject();
      fo.addProperty("key", f.key());
      fo.addProperty("label", f.label());
      fo.addProperty("at", f.at().toString());
      firsts.add(fo);
    }
    po.add("firsts", firsts);
    po.add("awards", Routes.strings(p.awards()));
    po.addProperty("imported", p.imported());
    po.addProperty("hidden", p.leaderboardHidden());
    po.addProperty("recapHidden", p.recapHidden());
    return po;
  }

  private static JsonObject numbers(Map<String, Long> values) {
    JsonObject o = new JsonObject();
    for (String key : SeasonFigures.FIGURES) {
      if (values.containsKey(key)) {
        o.addProperty(key, values.get(key));
      }
    }
    return o;
  }

  // Recaps

  private Reply recap(Viewer viewer, String id, int number) {
    Optional<UUID> uuid = Routes.uuid(id);
    if (uuid.isEmpty()) {
      return Reply.error(404, "not-found");
    }
    boolean mine = own(viewer, uuid.get());
    if (!mine && !admin(viewer)) {
      Optional<Reply> denied = routes.deny("recaps", viewer);
      if (denied.isPresent()) {
        return denied.get();
      }
    }
    Optional<SeasonsApi> seasons = api.get();
    if (seasons.isEmpty()) {
      return Routes.unavailable();
    }
    Optional<RecapView> found =
        Routes.await(seasons.get().recap(uuid.get(), number)).flatMap(r -> r);
    // Private, as if it weren't there.
    if (found.isEmpty() || (found.get().hidden() && !mine && !admin(viewer))) {
      return Reply.error(404, "not-found");
    }
    RecapView view = found.get();
    JsonObject o = recapJson(view);
    o.addProperty("own", mine);
    // The season around them: where they sit among everyone, without names.
    Routes.await(seasons.get().figures())
        .flatMap(all -> all.stream().filter(s -> s.season() == number).findFirst())
        .ifPresent(season -> {
          season.player(uuid.get()).ifPresent(p -> o.add("me", player(p)));
          JsonObject spread = new JsonObject();
          for (String figure : SeasonFigures.FIGURES) {
            JsonArray values = new JsonArray();
            season.players().stream()
                .filter(p ->
                    !p.imported() && (!p.leaderboardHidden() || p.player().id().equals(uuid.get())))
                .mapToLong(p -> p.figure(figure))
                .sorted()
                .forEach(values::add);
            spread.add(figure, values);
          }
          o.add("spread", spread);
          o.add("totals", numbers(season.totals()));
          o.addProperty("ranked", season.ranked());
          o.addProperty("playerCount", season.players().size());
          o.addProperty("firstSeen", season.firstSeen().toString());
          o.addProperty("lastSeen", season.lastSeen().toString());
        });
    return Reply.ok(o);
  }

  static JsonObject recapJson(RecapView view) {
    JsonObject o = new JsonObject();
    o.add("player", Routes.player(view.player()));
    o.addProperty("season", view.season());
    o.addProperty("hidden", view.hidden());
    o.addProperty("headline", view.headline());
    JsonArray cards = new JsonArray();
    for (RecapView.Card c : view.cards()) {
      JsonObject co = new JsonObject();
      co.addProperty("kind", c.kind());
      co.addProperty("text", c.text());
      c.figure().ifPresent(f -> co.addProperty("figure", f));
      c.value().ifPresent(v -> co.addProperty("value", v));
      c.rank().ifPresent(v -> co.addProperty("rank", v));
      if (c.of() > 0) {
        co.addProperty("of", c.of());
      }
      c.before().ifPresent(v -> co.addProperty("before", v));
      c.beforeSeason().ifPresent(v -> co.addProperty("beforeSeason", v));
      cards.add(co);
    }
    o.add("cards", cards);
    return o;
  }

  // A player's own data

  private Reply export(Viewer viewer, String id) {
    Optional<UUID> uuid = Routes.uuid(id);
    if (uuid.isEmpty()) {
      return Reply.error(404, "not-found");
    }
    if (viewer instanceof Viewer.Anonymous) {
      return Reply.error(401, "unauthorized");
    }
    if (!own(viewer, uuid.get()) && !admin(viewer)) {
      return Reply.error(403, "forbidden");
    }
    Viewer.Player who = (Viewer.Player) viewer;
    Instant now = clock.instant();
    Instant last = exported.get(who.id());
    if (last != null && now.isBefore(last.plus(EXPORT_EVERY))) {
      long wait = Duration.between(now, last.plus(EXPORT_EVERY)).toSeconds();
      return Reply.error(429, "export-limit")
          .withHeader("Retry-After", Long.toString(Math.max(1, wait)));
    }
    Optional<SeasonsApi> seasons = api.get();
    if (seasons.isEmpty()) {
      return Routes.unavailable();
    }
    SeasonsApi s = seasons.get();
    Optional<PlayerProfile> profile = Routes.await(s.profile(uuid.get())).flatMap(p -> p);
    if (profile.isEmpty()) {
      return Reply.error(404, "not-found");
    }
    exported.put(who.id(), now);
    byte[] zip;
    try {
      zip = zip(s, profile.get(), now);
    } catch (IOException e) {
      return Reply.error(500, "export-failed");
    }
    audit.record(who.name(), "web.export", profile.get().name(), "ok", zip.length + " bytes");
    String file = "seasons-" + profile.get().name() + ".zip";
    return Reply.binary("application/zip", Blob.of(zip))
        .withHeader("Content-Disposition", "attachment; filename=\"" + file + "\"")
        .privately();
  }

  /** The zip of a player's own data: as JSON, and the same in words. */
  static byte[] zip(SeasonsApi s, PlayerProfile p, Instant now) throws IOException {
    JsonObject root = new JsonObject();
    root.addProperty("format", "seasons-player-export");
    root.addProperty("format-version", 1);
    root.addProperty("exported", now.toString());
    root.add("player", Routes.player(new PlayerName(p.id(), p.name())));
    List<SeasonFigures> all = Routes.await(s.figures()).orElse(List.of());
    StringBuilder text = new StringBuilder();
    text.append(p.name()).append("'s seasons, exported ").append(now).append("\n\n");
    JsonArray seasons = new JsonArray();
    for (PlayerProfile.PlayedSeason played : p.seasons()) {
      JsonObject so = new JsonObject();
      so.addProperty("season", played.season());
      so.addProperty("firstSeen", played.firstSeen().toString());
      so.addProperty("lastSeen", played.lastSeen().toString());
      so.addProperty("playTimeSeconds", played.playTime().toSeconds());
      played.cell().ifPresent(c -> so.addProperty("cell", c));
      so.add("awards", Routes.strings(played.awards()));
      JsonArray firsts = new JsonArray();
      for (PlayerProfile.First f : played.firsts()) {
        JsonObject fo = new JsonObject();
        fo.addProperty("key", f.key());
        fo.addProperty("label", f.label());
        fo.addProperty("at", f.at().toString());
        firsts.add(fo);
      }
      so.add("firsts", firsts);
      JsonObject stats = new JsonObject();
      new java.util.TreeMap<>(played.statistics()).forEach(stats::addProperty);
      so.add("statistics", stats);
      text.append("Season ").append(played.season()).append("\n");
      text.append("  Played ")
          .append(played.firstSeen())
          .append(" to ")
          .append(played.lastSeen())
          .append("\n");
      played.cell().ifPresent(c -> text.append("  Cell: ").append(c).append("\n"));
      all.stream()
          .filter(f -> f.season() == played.season())
          .findFirst()
          .flatMap(f -> f.player(p.id()))
          .ifPresent(f -> {
            so.add("summary", player(f));
            f.figures()
                .forEach((k, v) ->
                    text.append("  ")
                        .append(k)
                        .append(": ")
                        .append(v)
                        .append(f.ranks().containsKey(k) ? " (rank " + f.ranks().get(k) + ")" : "")
                        .append("\n"));
          });
      Routes.await(s.recap(p.id(), played.season()))
          .flatMap(r -> r)
          .ifPresent(r -> {
            so.add("recap", recapJson(r));
            text.append("  Recap:\n");
            r.cards().forEach(c -> text.append("    ").append(c.text()).append("\n"));
          });
      Routes.await(s.archive(played.season(), p.id()))
          .flatMap(a -> a)
          .ifPresent(a -> {
            JsonArray gear = new JsonArray();
            text.append("  Archived with:\n");
            for (ArchiveView.ItemView item : a.items()) {
              gear.add(Routes.item(item));
              text.append("    ").append(item.count()).append(" × ").append(item.id());
              item.name().ifPresent(n -> text.append(" \"").append(n).append('"'));
              for (ArchiveView.Enchantment e : item.enchantments()) {
                text.append(", ").append(e.id()).append(' ').append(e.level());
              }
              text.append(" (").append(item.section()).append(")\n");
            }
            so.add("archive", gear);
          });
      text.append("\n");
      seasons.add(so);
    }
    root.add("seasons", seasons);
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    try (ZipOutputStream zip = new ZipOutputStream(out)) {
      zip.putNextEntry(new ZipEntry("seasons.json"));
      zip.write(
          new GsonBuilder()
              .setPrettyPrinting()
              .create()
              .toJson(root)
              .getBytes(StandardCharsets.UTF_8));
      zip.closeEntry();
      zip.putNextEntry(new ZipEntry("seasons.txt"));
      zip.write(text.toString().getBytes(StandardCharsets.UTF_8));
      zip.closeEntry();
      zip.putNextEntry(new ZipEntry("README.txt"));
      zip.write(
          ("Your Seasons data: every season you played, its figures and recap, and what you were"
                  + " archived with, as items in words. seasons.json has the same as data. It is a"
                  + " copy to keep; it can't put anything back on the server.\n")
              .getBytes(StandardCharsets.UTF_8));
      zip.closeEntry();
    }
    return out.toByteArray();
  }

  // Yearbooks

  private Reply yearbook(Viewer viewer, String path) {
    Optional<Reply> denied = routes.deny("hall", viewer);
    if (denied.isPresent()) {
      return denied.get();
    }
    Matcher m = YEARBOOK.matcher(path);
    if (!m.matches() || path.contains("..")) {
      return Reply.error(404, "not-found");
    }
    String rest = m.group(2) == null || m.group(2).equals("/") ? "/index.html" : m.group(2);
    if (rest.endsWith("/")) {
      rest = rest + "index.html";
    }
    Path root = yearbooks.resolve("s" + m.group(1)).normalize();
    Path file = root.resolve(rest.substring(1)).normalize();
    if (!file.startsWith(root) || !Files.isRegularFile(file)) {
      return Reply.error(404, "not-found");
    }
    try {
      byte[] bytes = Files.readAllBytes(file);
      return Reply.binary(Assets.type(file.getFileName().toString()), Blob.of(bytes));
    } catch (IOException e) {
      return Reply.error(404, "not-found");
    }
  }
}
