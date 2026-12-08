// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.web;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.petepeterepeat.seasons.api.AdvancementCatalogue;
import com.petepeterepeat.seasons.api.AuditEntry;
import com.petepeterepeat.seasons.api.AuditPage;
import com.petepeterepeat.seasons.api.AuditQuery;
import com.petepeterepeat.seasons.api.FirstClaim;
import com.petepeterepeat.seasons.api.HallMap;
import com.petepeterepeat.seasons.api.HallPlan;
import com.petepeterepeat.seasons.api.PlayerAdvancements;
import com.petepeterepeat.seasons.api.PlayerName;
import com.petepeterepeat.seasons.api.PlayerProfile;
import com.petepeterepeat.seasons.api.SeasonsApi;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The rich data endpoints (M10 plan, R1 to R9): the advancement catalogue and players' progress,
 * the firsts board, the history's charts, the Hall's floor plan and the refused interactions.
 * Others' counts follow {@code progress.counts}; which biomes and criteria someone has, {@code
 * progress.criteria}, and a player always sees their own. Someone hidden with {@code /web privacy}
 * is left out of what others see. Read-only, like every route.
 */
final class DataRoutes {
  /** Adventuring Time: its criteria are the biomes it needs. */
  static final String ADVENTURING_TIME = "minecraft:adventure/adventuring_time";

  static final Pattern PLAYER_ADVANCEMENTS =
      Pattern.compile("/api/v1/players/([^/]+)/advancements");
  static final Pattern PLAYER_HISTORY = Pattern.compile("/api/v1/players/([^/]+)/history");
  static final Pattern HALL_PLAN = Pattern.compile("/api/v1/hall/(\\d{1,4})/plan");

  /** How many of the audit log's latest entries the refusals are counted over. */
  static final int REFUSED_OVER = 500;

  private final Routes routes;
  private final Supplier<Optional<SeasonsApi>> api;
  private final History history;
  private final Supplier<Messages> messages;
  private final Clock clock;

  DataRoutes(
      Routes routes,
      Supplier<Optional<SeasonsApi>> api,
      History history,
      Supplier<Messages> messages,
      Clock clock) {
    this.routes = routes;
    this.api = api;
    this.history = history;
    this.messages = messages;
    this.clock = clock;
  }

  /** This class's reply to a request, if the path is one of its own. */
  Optional<Reply> route(Routes.Request r) {
    String path = r.path();
    if (path.equals("/api/v1/advancements")) {
      return Optional.of(get(r).orElseGet(() -> catalogue(r.viewer())));
    }
    if (path.equals("/api/v1/advancements/progress")) {
      return Optional.of(get(r).orElseGet(() -> everyone(r.viewer())));
    }
    if (path.equals("/api/v1/firsts")) {
      return Optional.of(get(r).orElseGet(() -> firsts(r)));
    }
    if (path.equals("/api/v1/history/online")) {
      return Optional.of(get(r).orElseGet(() -> online(r)));
    }
    if (path.equals("/api/v1/admin/refused")) {
      return Optional.of(get(r).orElseGet(() -> refused(r.viewer())));
    }
    Matcher m = PLAYER_ADVANCEMENTS.matcher(path);
    if (m.matches()) {
      return Optional.of(get(r).orElseGet(() -> advancements(r.viewer(), m.group(1))));
    }
    Matcher h = PLAYER_HISTORY.matcher(path);
    if (h.matches()) {
      return Optional.of(get(r).orElseGet(() -> playerHistory(r, h.group(1))));
    }
    if (path.equals("/api/v1/hall/map")) {
      return Optional.of(get(r).orElseGet(() -> hallMap(r.viewer())));
    }
    Matcher plan = HALL_PLAN.matcher(path);
    if (plan.matches()) {
      return Optional.of(
          get(r).orElseGet(() -> hallPlan(r.viewer(), Integer.parseInt(plan.group(1)))));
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

  // The catalogue and progress (R1, R2)

  /** The widgets that draw from the catalogue: whoever sees one of them sees it. */
  private static final List<String> CATALOGUE_WIDGETS =
      List.of("biomes", "checklists", "firsts", "goals");

  private Reply catalogue(Viewer viewer) {
    if (CATALOGUE_WIDGETS.stream().noneMatch(w -> routes.sees(w, viewer))) {
      return routes.deny("checklists", viewer).orElse(Reply.error(404, "not-found"));
    }
    Optional<SeasonsApi> seasons = api.get();
    if (seasons.isEmpty()) {
      return Routes.unavailable();
    }
    AdvancementCatalogue c = seasons.get().catalogue();
    JsonArray list = new JsonArray();
    List<String> required = List.of();
    for (AdvancementCatalogue.Advancement a : c.advancements()) {
      JsonObject o = new JsonObject();
      o.addProperty("id", a.id());
      o.addProperty("title", a.title());
      a.parent().ifPresent(p -> o.addProperty("parent", p));
      o.add("criteria", Routes.strings(a.criteria()));
      o.addProperty("hidden", a.hidden());
      list.add(o);
      if (a.id().equals(ADVENTURING_TIME)) {
        required = a.criteria().stream().sorted().toList();
      }
    }
    Set<String> needed = new HashSet<>(required);
    JsonObject biomes = new JsonObject();
    biomes.addProperty("advancement", ADVENTURING_TIME);
    biomes.add("required", Routes.strings(required));
    // The biomes Adventuring Time doesn't need, such as the Deep Dark: a bonus to find.
    biomes.add(
        "bonus",
        Routes.strings(
            c.biomes().stream()
                .filter(b -> !needed.contains(b))
                .filter(b -> !b.equals("minecraft:the_void") && !b.equals("minecraft:custom"))
                .toList()));
    JsonObject o = new JsonObject();
    o.add("advancements", list);
    o.add("biomes", biomes);
    o.add("firstItems", Routes.strings(c.firstItems()));
    return Reply.ok(o);
  }

  /** How many visible advancements someone has done, and how many of the biomes. */
  private static JsonObject counts(AdvancementCatalogue c, PlayerAdvancements p) {
    Set<String> shown = new HashSet<>();
    int needed = 0;
    for (AdvancementCatalogue.Advancement a : c.advancements()) {
      if (!a.hidden()) {
        shown.add(a.id());
      }
      if (a.id().equals(ADVENTURING_TIME)) {
        needed = a.criteria().size();
      }
    }
    JsonObject o = new JsonObject();
    o.addProperty("done", p.done().stream().filter(shown::contains).count());
    o.addProperty("total", shown.size());
    o.addProperty("biomes", p.awarded().getOrDefault(ADVENTURING_TIME, List.of()).size());
    o.addProperty("biomesNeeded", needed);
    return o;
  }

  private Reply advancements(Viewer viewer, String id) {
    Optional<UUID> uuid = Routes.uuid(id);
    if (uuid.isEmpty()) {
      return Reply.error(404, "not-found");
    }
    boolean own = viewer instanceof Viewer.Player p && p.id().equals(uuid.get());
    boolean full = own || routes.sees("progress.criteria", viewer);
    if (!full) {
      Optional<Reply> denied = routes.deny("progress.counts", viewer);
      if (denied.isPresent()) {
        return denied.get();
      }
    }
    Optional<SeasonsApi> seasons = api.get();
    if (seasons.isEmpty()) {
      return Routes.unavailable();
    }
    Optional<PlayerAdvancements> found =
        Routes.await(seasons.get().advancements(uuid.get())).flatMap(p -> p);
    // Hidden from others (questions 370), as if they weren't there.
    if (found.isEmpty() || (found.get().hidden() && !full)) {
      return Reply.error(404, "not-found");
    }
    PlayerAdvancements p = found.get();
    JsonObject o = new JsonObject();
    o.add("player", Routes.player(p.player()));
    o.add("counts", counts(seasons.get().catalogue(), p));
    if (full) {
      Set<String> done = new HashSet<>(p.done());
      JsonObject all = new JsonObject();
      new TreeMap<>(p.awarded())
          .forEach((adv, criteria) -> {
            JsonObject one = new JsonObject();
            one.addProperty("done", done.contains(adv));
            one.add("awarded", Routes.strings(criteria));
            all.add(adv, one);
          });
      for (String adv : p.done()) {
        if (!all.has(adv)) {
          JsonObject one = new JsonObject();
          one.addProperty("done", true);
          one.add("awarded", new JsonArray());
          all.add(adv, one);
        }
      }
      o.add("advancements", all);
    }
    return Reply.ok(o);
  }

  /** Everyone's counts this season, most biomes first, for the leader's line (R1). */
  private Reply everyone(Viewer viewer) {
    Optional<Reply> denied = routes.deny("progress.counts", viewer);
    if (denied.isPresent()) {
      return denied.get();
    }
    Optional<SeasonsApi> seasons = api.get();
    if (seasons.isEmpty()) {
      return Routes.unavailable();
    }
    Optional<List<PlayerAdvancements>> all = Routes.await(seasons.get().allAdvancements());
    if (all.isEmpty()) {
      return Routes.unavailable();
    }
    AdvancementCatalogue c = seasons.get().catalogue();
    List<JsonObject> rows = new ArrayList<>();
    for (PlayerAdvancements p : all.get()) {
      boolean self = viewer instanceof Viewer.Player v && v.id().equals(p.id());
      if (p.hidden() && !self) {
        continue;
      }
      JsonObject counts = counts(c, p);
      JsonObject row = new JsonObject();
      row.add("player", Routes.player(p.player()));
      row.addProperty("done", counts.get("done").getAsLong());
      row.addProperty("biomes", counts.get("biomes").getAsLong());
      rows.add(row);
    }
    rows.sort(
        java.util.Comparator.comparingLong((JsonObject row) -> row.get("biomes").getAsLong())
            .thenComparingLong(row -> row.get("done").getAsLong())
            .reversed());
    JsonArray list = new JsonArray();
    rows.forEach(list::add);
    JsonObject o = new JsonObject();
    o.add("players", list);
    seasons.get().currentSeason().ifPresent(s -> o.addProperty("season", s));
    return Reply.ok(o);
  }

  // The firsts board (R3)

  private Reply firsts(Routes.Request r) {
    Optional<Reply> denied = routes.deny("firsts", r.viewer());
    if (denied.isPresent()) {
      return denied.get();
    }
    Optional<SeasonsApi> seasons = api.get();
    if (seasons.isEmpty()) {
      return Routes.unavailable();
    }
    OptionalInt current = seasons.get().currentSeason();
    String asked = r.query().getOrDefault("season", "");
    int number;
    if (asked.isEmpty()) {
      if (current.isEmpty()) {
        return Reply.error(404, "not-found");
      }
      number = current.getAsInt();
    } else {
      try {
        number = Integer.parseInt(asked);
      } catch (NumberFormatException e) {
        return Reply.error(400, "bad-season");
      }
    }
    boolean now = current.isPresent() && current.getAsInt() == number;
    Optional<List<FirstClaim>> claimed = Routes.await(seasons.get().firsts(number));
    if (claimed.isEmpty()) {
      return Routes.unavailable();
    }
    if (!now && claimed.get().isEmpty()) {
      return Reply.error(404, "not-found");
    }
    JsonArray claims = new JsonArray();
    Set<String> taken = new HashSet<>();
    Map<UUID, Integer> perPlayer = new LinkedHashMap<>();
    Map<UUID, PlayerName> names = new LinkedHashMap<>();
    for (FirstClaim f : claimed.get()) {
      taken.add(f.key());
      JsonObject o = new JsonObject();
      o.addProperty("key", f.key());
      o.addProperty("label", label(f.key(), f.label()));
      o.add("player", Routes.player(f.player()));
      o.addProperty("at", f.at().toString());
      claims.add(o);
      perPlayer.merge(f.player().id(), 1, Integer::sum);
      names.put(f.player().id(), f.player());
    }
    // Up for grabs: only while the season can still be won.
    JsonArray open = new JsonArray();
    if (now) {
      for (Map.Entry<String, String> f : possible(seasons.get().catalogue()).entrySet()) {
        if (!taken.contains(f.getKey())) {
          JsonObject o = new JsonObject();
          o.addProperty("key", f.getKey());
          o.addProperty("label", f.getValue());
          open.add(o);
        }
      }
    }
    JsonArray byPlayer = new JsonArray();
    names.values().stream()
        .sorted(
            java.util.Comparator.comparingInt((PlayerName n) -> perPlayer.getOrDefault(n.id(), 0))
                .reversed())
        .forEach(n -> {
          JsonObject o = new JsonObject();
          o.add("player", Routes.player(n));
          o.addProperty("count", perPlayer.getOrDefault(n.id(), 0));
          byPlayer.add(o);
        });
    JsonObject o = new JsonObject();
    o.addProperty("season", number);
    o.addProperty("current", now);
    o.add("claimed", claims);
    o.add("open", open);
    o.addProperty("total", claims.size() + open.size());
    o.addProperty("players", perPlayer.size());
    o.add("byPlayer", byPlayer);
    return Reply.ok(o);
  }

  /**
   * Every first there is to claim, by key with its name: the Nether, the End and the dragon, each
   * first item, and each advancement the advancement screen shows (a hidden one stays a surprise
   * until someone claims it).
   */
  private Map<String, String> possible(AdvancementCatalogue c) {
    Map<String, String> out = new LinkedHashMap<>();
    for (String key : List.of("nether", "end", "dragon")) {
      out.put(key, label(key, ""));
    }
    for (String item : c.firstItems()) {
      out.put("item:" + item, humanise(item));
    }
    for (AdvancementCatalogue.Advancement a : c.advancements()) {
      // A tab's root is given for opening the tab, so it's never much of a first.
      if (!a.hidden() && a.parent().isPresent()) {
        out.put("advancement:" + a.id(), a.title());
      }
    }
    return out;
  }

  /** A first's name: messages.yml's for the Nether, the End and the dragon. */
  private String label(String key, String given) {
    return switch (key) {
      case "nether", "end", "dragon" -> messages.get().get("dashboard.firsts.key." + key);
      default -> given;
    };
  }

  /** Such as "Heavy Core" for {@code minecraft:heavy_core}. */
  static String humanise(String id) {
    String bare = id.substring(id.indexOf(':') + 1);
    StringBuilder name = new StringBuilder();
    for (String word : bare.split("[_/]", -1)) {
      if (word.isEmpty()) {
        continue;
      }
      if (!name.isEmpty()) {
        name.append(' ');
      }
      name.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
    }
    return name.toString();
  }

  // History (R5, R6, R7, R9)

  private Reply online(Routes.Request r) {
    Optional<Reply> denied = routes.deny("server-glance", r.viewer());
    if (denied.isPresent()) {
      return denied.get();
    }
    if (!history.enabled()) {
      return Reply.error(404, "not-found");
    }
    String range = r.query().getOrDefault("range", "24h");
    Optional<Duration> back = History.range(range);
    if (back.isEmpty()) {
      return Reply.error(400, "bad-range");
    }
    Instant now = clock.instant();
    List<History.Online> samples = history.online(now.minus(back.get()));
    JsonArray points = new JsonArray();
    long[] sum = new long[24];
    long[] seen = new long[24];
    for (History.Online s : samples) {
      JsonObject p = new JsonObject();
      p.addProperty("t", s.at().toString());
      p.addProperty("v", s.online());
      points.add(p);
      int hour = s.at().atZone(ZoneOffset.UTC).getHour();
      sum[hour] += s.online();
      seen[hour]++;
    }
    // Busiest hours: the average online in each hour of the day, UTC; the page shifts it to local.
    JsonArray hours = new JsonArray();
    for (int h = 0; h < 24; h++) {
      hours.add(seen[h] == 0 ? 0.0 : Math.round(sum[h] * 10.0 / seen[h]) / 10.0);
    }
    JsonObject o = new JsonObject();
    o.addProperty("range", range);
    o.add("points", points);
    o.add("hours", hours);
    o.addProperty("now", now.toString());
    return Reply.ok(o);
  }

  private Reply playerHistory(Routes.Request r, String id) {
    Viewer viewer = r.viewer();
    Optional<UUID> uuid = Routes.uuid(id);
    if (uuid.isEmpty()) {
      return Reply.error(404, "not-found");
    }
    boolean own = viewer instanceof Viewer.Player p && p.id().equals(uuid.get());
    boolean admin = viewer instanceof Viewer.Player p && p.grants().any();
    if (!own && !admin) {
      Optional<Reply> denied = routes.deny("profiles", viewer);
      if (denied.isPresent()) {
        return denied.get();
      }
    }
    if (!history.enabled()) {
      return Reply.error(404, "not-found");
    }
    String range = r.query().getOrDefault("range", "24h");
    Optional<Duration> back = History.range(range);
    if (back.isEmpty()) {
      return Reply.error(400, "bad-range");
    }
    Optional<SeasonsApi> seasons = api.get();
    if (seasons.isEmpty()) {
      return Routes.unavailable();
    }
    if (!own && !admin) {
      Optional<PlayerProfile> profile =
          Routes.await(seasons.get().profile(uuid.get())).flatMap(p -> p);
      if (profile.isEmpty() || profile.get().leaderboardHidden()) {
        return Reply.error(404, "not-found");
      }
    }
    JsonArray points = new JsonArray();
    for (History.Player s : history.player(uuid.get(), clock.instant().minus(back.get()))) {
      JsonObject p = new JsonObject();
      p.addProperty("t", s.at().toString());
      JsonObject stats = new JsonObject();
      s.stats().forEach(stats::addProperty);
      p.add("stats", stats);
      points.add(p);
    }
    JsonObject o = new JsonObject();
    o.addProperty("range", range);
    o.add("points", points);
    return Reply.ok(o);
  }

  /** Server health's samples over the last day, for the admin's charts (R9). */
  JsonArray healthHistory() {
    JsonArray out = new JsonArray();
    if (!history.enabled()) {
      return out;
    }
    for (History.Online s : history.online(clock.instant().minus(Duration.ofHours(24)))) {
      JsonObject p = new JsonObject();
      p.addProperty("t", s.at().toString());
      p.addProperty("tps", s.tps());
      p.addProperty("tickMs", s.tickMs());
      out.add(p);
    }
    return out;
  }

  // The Hall's floor plan (R8)

  private Reply hallPlan(Viewer viewer, int number) {
    Optional<Reply> denied = routes.deny("hall", viewer);
    if (denied.isPresent()) {
      return denied.get();
    }
    Optional<SeasonsApi> seasons = api.get();
    if (seasons.isEmpty()) {
      return Routes.unavailable();
    }
    Optional<HallPlan> plan = Routes.await(seasons.get().hallPlan(number)).flatMap(p -> p);
    if (plan.isEmpty()) {
      return Reply.error(404, "not-found");
    }
    // Live cells (M15): what each one's plaque says of its owner, to viewers who see who's online.
    java.util.Map<String, com.petepeterepeat.seasons.api.LiveCell> live = new java.util.HashMap<>();
    if (routes.sees("online", viewer)) {
      Routes.await(seasons.get().liveCells(number))
          .orElse(List.of())
          .forEach(c -> live.put(c.gallery() + ":" + c.cell(), c));
    }
    JsonArray wings = new JsonArray();
    for (HallPlan.Wing w : plan.get().wings()) {
      JsonObject wing = wing(w);
      for (com.google.gson.JsonElement e : wing.getAsJsonArray("cells")) {
        JsonObject cell = e.getAsJsonObject();
        com.petepeterepeat.seasons.api.LiveCell c =
            live.get(w.gallery() + ":" + cell.get("cell").getAsString());
        if (c != null && !c.status().equals("none")) {
          JsonObject l = new JsonObject();
          l.addProperty("status", c.status());
          c.lastSeen().ifPresent(at -> l.addProperty("lastSeen", at.toString()));
          cell.add("live", l);
        }
      }
      wings.add(wing);
    }
    JsonObject o = new JsonObject();
    o.addProperty("season", number);
    o.add("wings", wings);
    plan.get().hub().ifPresent(hub -> o.add("hub", area(hub)));
    return Reply.ok(o);
  }

  /** A wing, its cells, and where it lies relative to the hub (1.8.0). */
  private static JsonObject wing(HallPlan.Wing w) {
    JsonObject wing = new JsonObject();
    wing.addProperty("gallery", w.gallery());
    wing.addProperty("width", w.width());
    wing.addProperty("depth", w.depth());
    JsonArray cells = new JsonArray();
    for (HallPlan.Tile t : w.cells()) {
      JsonObject cell = new JsonObject();
      cell.addProperty("cell", t.cell());
      cell.addProperty("x", t.x());
      cell.addProperty("z", t.z());
      cell.addProperty("w", t.width());
      cell.addProperty("d", t.depth());
      t.owner().ifPresent(owner -> cell.add("owner", Routes.player(owner)));
      cells.add(cell);
    }
    wing.add("cells", cells);
    w.area().ifPresent(a -> wing.add("area", area(a)));
    return wing;
  }

  private static JsonObject area(HallPlan.Area a) {
    JsonObject o = new JsonObject();
    o.addProperty("x", a.x());
    o.addProperty("z", a.z());
    o.addProperty("w", a.width());
    o.addProperty("d", a.depth());
    return o;
  }

  /** The whole Hall from above: the hub, and every gallery and museum relative to it (1.8.0). */
  private Reply hallMap(Viewer viewer) {
    Optional<Reply> denied = routes.deny("hall", viewer);
    if (denied.isPresent()) {
      return denied.get();
    }
    Optional<SeasonsApi> seasons = api.get();
    if (seasons.isEmpty()) {
      return Routes.unavailable();
    }
    Optional<HallMap> map = Routes.await(seasons.get().hallMap());
    if (map.isEmpty()) {
      return Routes.unavailable();
    }
    JsonArray galleries = new JsonArray();
    for (HallMap.Gallery g : map.get().galleries()) {
      JsonObject gallery = wing(g.wing());
      gallery.addProperty("kind", g.kind());
      g.season().ifPresent(n -> gallery.addProperty("season", n));
      galleries.add(gallery);
    }
    JsonObject o = new JsonObject();
    map.get().hub().ifPresent(hub -> o.add("hub", area(hub)));
    o.add("galleries", galleries);
    // Display areas and displays (M15), placed as galleries are.
    com.petepeterepeat.seasons.api.HallDisplayView shown =
        Routes.await(seasons.get().hallDisplays())
            .orElse(com.petepeterepeat.seasons.api.HallDisplayView.NONE);
    JsonArray areas = new JsonArray();
    for (com.petepeterepeat.seasons.api.HallDisplayView.Area a : shown.areas()) {
      JsonObject area = new JsonObject();
      area.addProperty("id", a.id());
      a.area().ifPresent(at -> area.add("area", area(at)));
      areas.add(area);
    }
    JsonArray displays = new JsonArray();
    for (com.petepeterepeat.seasons.api.HallDisplayView.Display d : shown.displays()) {
      JsonObject display = new JsonObject();
      display.addProperty("id", d.id());
      display.addProperty("kind", d.kind());
      d.measure().ifPresent(m -> display.addProperty("measure", m));
      display.addProperty("span", d.span());
      display.addProperty("box", d.box());
      d.at().ifPresent(at -> display.add("at", area(at)));
      display.addProperty("visit", d.visit());
      displays.add(display);
    }
    o.add("displayAreas", areas);
    o.add("displays", displays);
    return Reply.ok(o);
  }

  // Refused interactions (R9)

  /**
   * Refused interactions in the Hall and the zones, counted by kind over the audit log's latest
   * entries, to tune what the Hall lets visitors do (M11).
   */
  private Reply refused(Viewer viewer) {
    Optional<Reply> denied = routes.deny("audit-log", viewer);
    if (denied.isPresent()) {
      return denied.get();
    }
    Optional<SeasonsApi> seasons = api.get();
    if (seasons.isEmpty()) {
      return Routes.unavailable();
    }
    Optional<AuditPage> page =
        Routes.await(
            seasons
                .get()
                .audit(
                    new AuditQuery(
                        REFUSED_OVER, Optional.empty(), Optional.empty(), Optional.empty())));
    if (page.isEmpty()) {
      return Routes.unavailable();
    }
    Map<String, Integer> counts = new TreeMap<>();
    for (AuditEntry e : page.get().entries()) {
      if (e.result().equals("denied") || e.result().equals("refused")) {
        counts.merge(e.action(), 1, Integer::sum);
      }
    }
    JsonArray kinds = new JsonArray();
    counts.entrySet().stream()
        .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
        .forEach(e -> {
          JsonObject o = new JsonObject();
          o.addProperty("action", e.getKey());
          o.addProperty("count", e.getValue());
          kinds.add(o);
        });
    JsonObject o = new JsonObject();
    o.addProperty("looked", page.get().entries().size());
    o.add("kinds", kinds);
    return Reply.ok(o);
  }
}
