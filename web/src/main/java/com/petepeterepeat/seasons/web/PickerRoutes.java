// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.web;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.petepeterepeat.seasons.api.PickerReply;
import com.petepeterepeat.seasons.api.PickerSurvey;
import com.petepeterepeat.seasons.api.PickerVerdict;
import com.petepeterepeat.seasons.api.PickerView;
import com.petepeterepeat.seasons.api.SeasonsApi;
import com.petepeterepeat.seasons.api.VoteView;
import java.security.MessageDigest;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The season picker and votes on the dashboard (M13). Reads are for logged-in players only, and
 * only while a picker is open: the map's land, strongholds and pins, a verdict for any spot, the
 * coarse biome map. Pins and ballots are the dashboard's first writes, a player's own choices and
 * never a change to the world: logged-in players only, each with the session's CSRF token from this
 * site, rate limited and audited. A moderator's actions on the picker need {@code
 * seasons.web.admin.picker} or {@code seasons.picker.moderate}; setting the spawn stays in game.
 * Nothing here ever holds the seed: Seasons computes every view on the server.
 */
final class PickerRoutes {
  /** The largest body a write may have. */
  static final int MAX_BODY = 4096;

  /** Writes a player may make a minute. */
  static final int WRITES_PER_MINUTE = 30;

  /** Verdicts a player may ask for a minute. */
  static final int VERDICTS_PER_MINUTE = 120;

  private static final Pattern REMOVE =
      Pattern.compile("/api/v1/picker/pins/([a-z0-9]{1,8})/remove");
  private static final Pattern VOTE = Pattern.compile("/api/v1/votes/([0-9]{1,6})");

  private final Routes routes;
  private final Supplier<Optional<SeasonsApi>> api;
  private final Clock clock;
  private final Audit audit;
  private final RateLimiter limiter;
  private final WebConfig config;
  private final Supplier<Messages> messages;
  private final Push push;
  private final Supplier<String> serverName;

  PickerRoutes(
      Routes routes,
      Supplier<Optional<SeasonsApi>> api,
      Clock clock,
      Audit audit,
      RateLimiter limiter,
      WebConfig config,
      Supplier<Messages> messages,
      Push push,
      Supplier<String> serverName) {
    this.routes = routes;
    this.api = api;
    this.clock = clock;
    this.audit = audit;
    this.limiter = limiter;
    this.config = config;
    this.messages = messages;
    this.push = push;
    this.serverName = serverName;
  }

  /**
   * Whether the BlueMap addon may ask for a path from the map's own address (M13): the picker,
   * votes, and its own login.
   */
  static boolean crossOrigin(String path) {
    return path.equals("/api/v1/picker")
        || path.startsWith("/api/v1/picker/")
        || path.equals("/api/v1/votes")
        || path.startsWith("/api/v1/votes/")
        || path.startsWith("/api/v1/auth/map/");
  }

  /** Whether a path takes a body: the writes. */
  static boolean takesBody(String path) {
    return path.startsWith("/api/v1/auth/map/")
        || path.startsWith("/api/v1/picker/")
        || path.startsWith("/api/v1/votes/")
        || path.equals("/api/v1/admin/picker")
        || path.startsWith("/api/v1/push/")
        || path.equals("/api/v1/me/live-privacy");
  }

  Optional<Reply> route(Routes.Request r) {
    String path = r.path();
    switch (path) {
      case "/api/v1/picker" -> {
        return Optional.of(get(r).orElseGet(() -> picker(r.viewer())));
      }
      case "/api/v1/picker/status" -> {
        return Optional.of(get(r).orElseGet(this::status));
      }
      case "/api/v1/picker/verdict" -> {
        return Optional.of(get(r).orElseGet(() -> verdict(r)));
      }
      case "/api/v1/picker/biomes" -> {
        return Optional.of(get(r).orElseGet(() -> biomes(r)));
      }
      case "/api/v1/picker/pins" -> {
        return Optional.of(write(r, "picker").orElseGet(() -> pin(r)));
      }
      case "/api/v1/picker/ballot" -> {
        return Optional.of(write(r, "picker").orElseGet(() -> ballot(r)));
      }
      case "/api/v1/admin/picker" -> {
        return Optional.of(write(r, "picker").orElseGet(() -> moderate(r)));
      }
      case "/api/v1/votes" -> {
        return Optional.of(get(r).orElseGet(() -> votes(r.viewer())));
      }
      case "/api/v1/calendar" -> {
        return Optional.of(get(r).orElseGet(() -> calendar(r.viewer())));
      }
      case "/calendar.ics" -> {
        return Optional.of(get(r).orElseGet(() -> ics(r.viewer())));
      }
      case "/api/v1/push" -> {
        return Optional.of(get(r).orElseGet(() -> pushState(r.viewer())));
      }
      case "/api/v1/push/subscribe" -> {
        return Optional.of(writeAny(r).orElseGet(() -> subscribe(r)));
      }
      case "/api/v1/push/unsubscribe" -> {
        return Optional.of(writeAny(r).orElseGet(() -> unsubscribe(r)));
      }
      case "/api/v1/me/live-privacy" -> {
        // A player's own live-cell privacy (M15): read with GET, changed with POST.
        if (r.method().equals("GET")) {
          return Optional.of(get(r).orElseGet(() -> livePrivacy(r.viewer())));
        }
        return Optional.of(writeAny(r).orElseGet(() -> setLivePrivacy(r)));
      }
      default -> {}
    }
    Matcher remove = REMOVE.matcher(path);
    if (remove.matches()) {
      return Optional.of(write(r, "picker").orElseGet(() -> unpin(r, remove.group(1))));
    }
    Matcher vote = VOTE.matcher(path);
    if (vote.matches()) {
      return Optional.of(write(r, "votes").orElseGet(() -> vote(r, vote.group(1))));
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

  /**
   * A write's checks, in order: POST, a logged-in player who sees the key, the request from this
   * site with the session's CSRF token, and the player's rate limit.
   */
  private Optional<Reply> write(Routes.Request r, String key) {
    if (!r.method().equals("POST")) {
      return Optional.of(Reply.error(405, "method-not-allowed").withHeader("Allow", "POST"));
    }
    if (!(r.viewer() instanceof Viewer.Player p)) {
      return Optional.of(Reply.error(401, "unauthorized"));
    }
    Optional<Reply> denied = routes.deny(key, r.viewer());
    if (denied.isPresent()) {
      return denied;
    }
    // The BlueMap addon's token comes in a header, never by itself, so it needs no CSRF token.
    if (!p.pickerOnly()
        && (!sameSite(r) || !constantEquals(r.csrf(), Routes.csrf(p.sessionId())))) {
      return Optional.of(Reply.error(403, "csrf"));
    }
    long wait = limiter.take("write:" + p.id(), WRITES_PER_MINUTE);
    if (wait > 0) {
      return Optional.of(
          Reply.error(429, "rate-limited").withHeader("Retry-After", Long.toString(wait)));
    }
    return Optional.empty();
  }

  /** A write's checks for something every logged-in player may do, such as notifications. */
  private Optional<Reply> writeAny(Routes.Request r) {
    if (!r.method().equals("POST")) {
      return Optional.of(Reply.error(405, "method-not-allowed").withHeader("Allow", "POST"));
    }
    if (!(r.viewer() instanceof Viewer.Player p)) {
      return Optional.of(Reply.error(401, "unauthorized"));
    }
    if (!sameSite(r) || !constantEquals(r.csrf(), Routes.csrf(p.sessionId()))) {
      return Optional.of(Reply.error(403, "csrf"));
    }
    long wait = limiter.take("write:" + p.id(), WRITES_PER_MINUTE);
    if (wait > 0) {
      return Optional.of(
          Reply.error(429, "rate-limited").withHeader("Retry-After", Long.toString(wait)));
    }
    return Optional.empty();
  }

  // The calendar and notifications

  private Reply calendar(Viewer viewer) {
    Optional<Reply> denied = routes.deny("calendar", viewer);
    if (denied.isPresent()) {
      return denied.get();
    }
    return Reply.ok(Calendar.json(Calendar.events(config.settings().events()), clock.instant()));
  }

  private Reply ics(Viewer viewer) {
    Optional<Reply> denied = routes.deny("calendar", viewer);
    if (denied.isPresent()) {
      return denied.get();
    }
    String host = config.publicUrl().map(java.net.URI::getHost).orElse("localhost");
    String body = Calendar.ics(Calendar.events(config.settings().events()), serverName.get(), host);
    return new Reply(
        200,
        "text/calendar; charset=utf-8",
        body,
        java.util.Map.of("Content-Disposition", "inline; filename=\"seasons.ics\""),
        List.of(),
        false);
  }

  private Reply pushState(Viewer viewer) {
    JsonObject o = new JsonObject();
    o.addProperty("enabled", push.enabled());
    push.publicKey().ifPresent(k -> o.addProperty("key", k));
    if (viewer instanceof Viewer.Player p) {
      o.addProperty("devices", push.devices(p.id()));
    }
    return Reply.ok(o).privately();
  }

  private Reply subscribe(Routes.Request r) {
    Viewer.Player p = (Viewer.Player) r.viewer();
    Optional<JsonObject> body = body(r);
    if (body.isEmpty()
        || !body.get().has("endpoint")
        || !body.get().has("keys")
        || !body.get().get("keys").isJsonObject()) {
      return Reply.error(400, "bad-request");
    }
    JsonObject keys = body.get().getAsJsonObject("keys");
    boolean ok =
        push.subscribe(
            p.id(),
            text(body.get().get("endpoint")),
            keys.has("p256dh") ? text(keys.get("p256dh")) : "",
            keys.has("auth") ? text(keys.get("auth")) : "");
    audit.record(p.name(), "push", "notifications", ok ? "on" : "refused", "");
    JsonObject o = new JsonObject();
    o.addProperty("ok", ok);
    return Reply.json(ok ? 200 : 400, o).privately();
  }

  private Reply unsubscribe(Routes.Request r) {
    Viewer.Player p = (Viewer.Player) r.viewer();
    Optional<String> endpoint =
        body(r).filter(b -> b.has("endpoint")).map(b -> text(b.get("endpoint")));
    push.unsubscribe(p.id(), endpoint);
    audit.record(p.name(), "push", "notifications", "off", "");
    JsonObject o = new JsonObject();
    o.addProperty("ok", true);
    return Reply.ok(o).privately();
  }

  /** A write must come from the dashboard's own address when the browser says where from. */
  private boolean sameSite(Routes.Request r) {
    if (r.origin().isEmpty()) {
      return true;
    }
    return config
        .publicUrl()
        .map(u -> WebConfig.origin(u).equalsIgnoreCase(r.origin()))
        .orElse(true);
  }

  private static boolean constantEquals(String a, String b) {
    return MessageDigest.isEqual(
        a.getBytes(java.nio.charset.StandardCharsets.UTF_8),
        b.getBytes(java.nio.charset.StandardCharsets.UTF_8));
  }

  // A player's live cell (M15)

  private Reply livePrivacy(Viewer viewer) {
    if (!(viewer instanceof Viewer.Player p)) {
      return Reply.error(401, "unauthorized");
    }
    Optional<SeasonsApi> seasons = api.get();
    if (seasons.isEmpty()) {
      return Routes.unavailable();
    }
    Optional<com.petepeterepeat.seasons.api.LivePrivacy> privacy =
        Routes.await(seasons.get().livePrivacy(p.id())).flatMap(x -> x);
    return privacy
        .map(PickerRoutes::livePrivacyJson)
        .orElseGet(() -> Reply.error(404, "not-found"));
  }

  private Reply setLivePrivacy(Routes.Request r) {
    Viewer.Player p = (Viewer.Player) r.viewer();
    Optional<JsonObject> body = body(r);
    if (body.isEmpty()
        || !body.get().has("part")
        || !body.get().has("shown")
        || !body.get().get("shown").isJsonPrimitive()
        || !body.get().get("shown").getAsJsonPrimitive().isBoolean()) {
      return Reply.error(400, "bad-request");
    }
    String part = text(body.get().get("part"));
    if (!List.of("figure", "inventory", "online").contains(part)) {
      return Reply.error(400, "bad-request");
    }
    boolean shown = body.get().get("shown").getAsBoolean();
    Optional<SeasonsApi> seasons = api.get();
    if (seasons.isEmpty()) {
      return Routes.unavailable();
    }
    Optional<com.petepeterepeat.seasons.api.LivePrivacy> after =
        Routes.await(seasons.get().setLivePrivacy(p.id(), part, shown));
    if (after.isEmpty()) {
      return Routes.unavailable();
    }
    audit.record(p.name(), "live-privacy", part, shown ? "shown" : "hidden", "");
    return livePrivacyJson(after.get());
  }

  private static Reply livePrivacyJson(com.petepeterepeat.seasons.api.LivePrivacy privacy) {
    JsonObject o = new JsonObject();
    o.add("figure", livePart(privacy.figure(), privacy.figureAllowed()));
    o.add("inventory", livePart(privacy.inventory(), privacy.inventoryAllowed()));
    o.add("online", livePart(privacy.online(), privacy.onlineAllowed()));
    return Reply.ok(o).privately();
  }

  private static JsonObject livePart(boolean shown, boolean allowed) {
    JsonObject one = new JsonObject();
    one.addProperty("shown", shown);
    one.addProperty("allowed", allowed);
    return one;
  }

  private static Optional<JsonObject> body(Routes.Request r) {
    try {
      JsonElement parsed = JsonParser.parseString(r.body());
      return parsed.isJsonObject() ? Optional.of(parsed.getAsJsonObject()) : Optional.empty();
    } catch (JsonParseException | IllegalStateException e) {
      return Optional.empty();
    }
  }

  private static Reply replied(PickerReply reply) {
    JsonObject o = new JsonObject();
    o.addProperty("ok", reply.ok());
    o.addProperty("message", reply.message());
    reply.id().ifPresent(id -> o.addProperty("id", id));
    return Reply.json(reply.ok() ? 200 : 409, o).privately();
  }

  // Reads

  private Reply picker(Viewer viewer) {
    Optional<Reply> denied = routes.deny("picker", viewer);
    if (denied.isPresent()) {
      return denied.get();
    }
    Optional<SeasonsApi> seasons = api.get();
    if (seasons.isEmpty()) {
      return Routes.unavailable();
    }
    if (!ApiVersions.atLeast(seasons.get(), "1.10")) {
      return Reply.ok(closed()).privately();
    }
    Optional<UUID> who = viewer instanceof Viewer.Player p ? Optional.of(p.id()) : Optional.empty();
    Optional<PickerView> view = Routes.await(seasons.get().picker(who)).flatMap(v -> v);
    JsonObject o = view.map(PickerRoutes::json).orElseGet(PickerRoutes::closed);
    if (viewer instanceof Viewer.Player p && o.has("you")) {
      o.getAsJsonObject("you").addProperty("name", p.name());
    }
    return Reply.ok(o).privately();
  }

  /**
   * Whether a picker is open, and for which season (M13): public, as the picker's opening is
   * announced anyway, so the BlueMap addon knows whether to offer itself. Nothing of the map.
   */
  private Reply status() {
    Optional<SeasonsApi> seasons = api.get();
    JsonObject o = new JsonObject();
    o.addProperty("open", false);
    if (seasons.isPresent() && ApiVersions.atLeast(seasons.get(), "1.10")) {
      Routes.await(seasons.get().picker(Optional.empty()))
          .flatMap(v -> v)
          .ifPresent(v -> {
            o.addProperty("open", true);
            o.addProperty("season", v.season());
          });
    }
    return Reply.ok(o).withHeader("Cache-Control", "no-store");
  }

  private static JsonObject closed() {
    JsonObject o = new JsonObject();
    o.addProperty("open", false);
    return o;
  }

  static JsonObject json(PickerView v) {
    JsonObject o = new JsonObject();
    o.addProperty("open", true);
    o.addProperty("season", v.season());
    o.addProperty("pinning", v.pinning());
    o.addProperty("opened", v.opened().toString());
    o.addProperty("gameVersion", v.gameVersion());
    JsonArray ring = new JsonArray();
    v.ring().forEach(ring::add);
    o.add("ring", ring);
    JsonArray lands = new JsonArray();
    for (PickerView.Land l : v.lands()) {
      JsonObject lo = new JsonObject();
      lo.addProperty("season", l.season());
      lo.addProperty("x", l.x());
      lo.addProperty("z", l.z());
      lo.addProperty("radius", l.radius());
      lo.addProperty("versions", l.versions());
      lands.add(lo);
    }
    o.add("lands", lands);
    JsonArray zones = new JsonArray();
    for (PickerView.ZoneOutline z : v.zones()) {
      JsonObject zo = new JsonObject();
      zo.addProperty("zone", z.zone());
      zo.addProperty("label", z.label());
      JsonArray corners = new JsonArray();
      for (PickerView.Point p : z.corners()) {
        JsonArray c = new JsonArray();
        c.add(p.x());
        c.add(p.z());
        corners.add(c);
      }
      zo.add("corners", corners);
      zones.add(zo);
    }
    o.add("zones", zones);
    JsonArray patches = new JsonArray();
    for (PickerView.Patch p : v.patches()) {
      JsonArray a = new JsonArray();
      a.add(p.kind());
      a.add(p.minX());
      a.add(p.minZ());
      a.add(p.maxX());
      a.add(p.maxZ());
      patches.add(a);
    }
    o.add("patches", patches);
    JsonArray strongholds = new JsonArray();
    for (PickerView.Point p : v.strongholds()) {
      JsonArray a = new JsonArray();
      a.add(p.x());
      a.add(p.z());
      strongholds.add(a);
    }
    o.add("strongholds", strongholds);
    JsonArray pins = new JsonArray();
    for (PickerView.Pin p : v.pins()) {
      JsonObject po = new JsonObject();
      po.addProperty("id", p.id());
      po.addProperty("name", p.name());
      po.addProperty("x", p.x());
      po.addProperty("z", p.z());
      p.owner().ifPresent(owner -> po.add("owner", Routes.player(owner)));
      po.addProperty("suggested", p.suggested());
      po.add("verdict", verdict(p.verdict()));
      p.bypass().ifPresent(b -> po.addProperty("bypass", b));
      po.addProperty("preview", p.preview());
      po.addProperty("previewDone", p.previewDone());
      po.addProperty("previewTotal", p.previewTotal());
      p.previewVersion().ifPresent(pv -> po.addProperty("previewVersion", pv));
      po.addProperty("votes", p.votes());
      pins.add(po);
    }
    o.add("pins", pins);
    v.round()
        .ifPresentOrElse(
            r -> {
              JsonObject ro = new JsonObject();
              ro.addProperty("number", r.number());
              ro.addProperty("kind", r.kind());
              ro.addProperty("method", r.method());
              ro.add("candidates", Routes.strings(r.candidates()));
              JsonObject counts = new JsonObject();
              r.counts().forEach(counts::addProperty);
              ro.add("counts", counts);
              ro.add("voters", Routes.strings(r.voters()));
              r.endsAt().ifPresent(e -> ro.addProperty("endsAt", e.toString()));
              ro.addProperty("closed", r.closed());
              ro.add("through", Routes.strings(r.through()));
              r.winner().ifPresent(w -> ro.addProperty("winner", w));
              ro.addProperty("tie", r.tie());
              o.add("round", ro);
            },
            () -> o.add("round", JsonNull.INSTANCE));
    v.winner().ifPresent(w -> o.addProperty("winner", w));
    v.accepted().ifPresent(a -> o.addProperty("accepted", a.toString()));
    v.you()
        .ifPresent(y -> {
          JsonObject yo = new JsonObject();
          yo.addProperty("mayTakePart", y.mayTakePart());
          yo.addProperty("pinsLeft", y.pinsLeft());
          yo.add("ballot", Routes.strings(y.ballot()));
          o.add("you", yo);
        });
    v.focus().ifPresent(f -> o.addProperty("focus", f));
    o.addProperty("presenterView", v.presenterView());
    JsonObject previews = new JsonObject();
    previews.addProperty("used", v.previews().used());
    previews.addProperty("budget", v.previews().budget());
    previews.addProperty("busy", v.previews().busy());
    o.add("previews", previews);
    return o;
  }

  static JsonObject verdict(PickerVerdict v) {
    JsonObject o = new JsonObject();
    o.addProperty("x", v.x());
    o.addProperty("z", v.z());
    v.biome().ifPresent(b -> o.addProperty("biome", b));
    if (v.strongholdDistance().isPresent()) {
      o.addProperty("stronghold", v.strongholdDistance().getAsLong());
    }
    v.nearestSeason().ifPresent(s -> o.addProperty("nearestSeason", s));
    if (v.nearestSeasonDistance().isPresent()) {
      o.addProperty("nearestDistance", v.nearestSeasonDistance().getAsLong());
    }
    o.addProperty("fromOrigin", v.fromOrigin());
    o.addProperty("kind", v.kind());
    o.addProperty("good", v.good());
    o.addProperty("headline", v.headline());
    o.add("warnings", Routes.strings(v.warnings()));
    o.add("notes", Routes.strings(v.notes()));
    return o;
  }

  private Reply verdict(Routes.Request r) {
    Optional<Reply> denied = routes.deny("picker", r.viewer());
    if (denied.isPresent()) {
      return denied.get();
    }
    if (r.viewer() instanceof Viewer.Player p) {
      long wait = limiter.take("verdict:" + p.id(), VERDICTS_PER_MINUTE);
      if (wait > 0) {
        return Reply.error(429, "rate-limited").withHeader("Retry-After", Long.toString(wait));
      }
    }
    int x;
    int z;
    try {
      x = Integer.parseInt(r.query().getOrDefault("x", ""));
      z = Integer.parseInt(r.query().getOrDefault("z", ""));
    } catch (NumberFormatException e) {
      return Reply.error(400, "bad-request");
    }
    if (Math.abs(x) > 30_000_000 || Math.abs(z) > 30_000_000) {
      return Reply.error(400, "bad-request");
    }
    Optional<SeasonsApi> seasons = api.get();
    if (seasons.isEmpty()) {
      return Routes.unavailable();
    }
    return Routes.await(seasons.get().pickerVerdict(x, z))
        .flatMap(v -> v)
        .map(v -> Reply.ok(verdict(v)).privately())
        .orElseGet(() -> Reply.error(404, "not-found").privately());
  }

  private Reply biomes(Routes.Request r) {
    Optional<Reply> denied = routes.deny("picker", r.viewer());
    if (denied.isPresent()) {
      return denied.get();
    }
    Optional<SeasonsApi> seasons = api.get();
    if (seasons.isEmpty()) {
      return Routes.unavailable();
    }
    Optional<PickerSurvey> survey = Routes.await(seasons.get().pickerSurvey()).flatMap(s -> s);
    if (survey.isEmpty()) {
      return Reply.error(404, "not-found").privately();
    }
    String etag =
        "\"" + survey.get().made().toEpochMilli() + "-" + survey.get().resolution() + "\"";
    if (etag.equals(r.ifNoneMatch())) {
      return new Reply(304, Reply.JSON, "", java.util.Map.of("ETag", etag), List.of(), true);
    }
    JsonObject o = new JsonObject();
    o.addProperty("bound", survey.get().bound());
    o.addProperty("resolution", survey.get().resolution());
    o.add("palette", Routes.strings(survey.get().palette()));
    JsonArray rows = new JsonArray();
    for (int[] row : survey.get().rows()) {
      JsonArray a = new JsonArray();
      for (int v : row) {
        a.add(v);
      }
      rows.add(a);
    }
    o.add("rows", rows);
    o.addProperty("made", survey.get().made().toString());
    return Reply.ok(o).withHeader("ETag", etag).privately();
  }

  private Reply votes(Viewer viewer) {
    Optional<Reply> denied = routes.deny("votes", viewer);
    if (denied.isPresent()) {
      return denied.get();
    }
    Optional<SeasonsApi> seasons = api.get();
    if (seasons.isEmpty()) {
      return Routes.unavailable();
    }
    Optional<UUID> who = viewer instanceof Viewer.Player p ? Optional.of(p.id()) : Optional.empty();
    List<VoteView> all = Routes.await(seasons.get().votes(who)).orElse(List.of());
    JsonArray list = new JsonArray();
    for (VoteView v : all) {
      JsonObject o = new JsonObject();
      o.addProperty("id", v.id());
      o.addProperty("kind", v.kind());
      o.addProperty("question", v.question());
      o.add("options", Routes.strings(v.options()));
      JsonObject counts = new JsonObject();
      v.counts().forEach(counts::addProperty);
      o.add("counts", counts);
      o.addProperty("ballots", v.ballots());
      o.addProperty("quorum", v.quorum());
      o.addProperty("deadline", v.deadline().toString());
      o.addProperty("anonymous", v.anonymous());
      o.add("voters", Routes.strings(v.voters()));
      o.addProperty("closed", v.closed());
      v.winner().ifPresent(w -> o.addProperty("winner", w));
      o.addProperty("passed", v.passed());
      if (viewer instanceof Viewer.Player p && p.admin()) {
        v.command().ifPresent(c -> o.addProperty("command", c));
      }
      v.yours().ifPresent(y -> o.addProperty("yours", y));
      list.add(o);
    }
    JsonObject o = new JsonObject();
    o.add("votes", list);
    o.addProperty("at", clock.instant().toString());
    return Reply.ok(o).privately();
  }

  // Writes

  private Reply pin(Routes.Request r) {
    Viewer.Player p = (Viewer.Player) r.viewer();
    Optional<JsonObject> body = body(r);
    if (body.isEmpty() || !body.get().has("x") || !body.get().has("z")) {
      return Reply.error(400, "bad-request");
    }
    int x;
    int z;
    try {
      x = body.get().get("x").getAsInt();
      z = body.get().get("z").getAsInt();
    } catch (RuntimeException e) {
      return Reply.error(400, "bad-request");
    }
    String name = body.get().has("name") ? text(body.get().get("name")) : "";
    Optional<SeasonsApi> seasons = api.get();
    if (seasons.isEmpty()) {
      return Routes.unavailable();
    }
    Optional<PickerReply> reply = Routes.await(seasons.get().pickerPin(p.id(), x, z, name));
    if (reply.isEmpty()) {
      return Routes.unavailable();
    }
    audit.record(
        p.name(),
        "picker-pin",
        reply.get().id().orElse("-"),
        reply.get().ok() ? "pinned" : "refused",
        "");
    return replied(reply.get());
  }

  private Reply unpin(Routes.Request r, String pin) {
    Viewer.Player p = (Viewer.Player) r.viewer();
    Optional<SeasonsApi> seasons = api.get();
    if (seasons.isEmpty()) {
      return Routes.unavailable();
    }
    Optional<PickerReply> reply = Routes.await(seasons.get().pickerUnpin(p.id(), pin));
    if (reply.isEmpty()) {
      return Routes.unavailable();
    }
    audit.record(p.name(), "picker-unpin", pin, reply.get().ok() ? "removed" : "refused", "");
    return replied(reply.get());
  }

  private Reply ballot(Routes.Request r) {
    Viewer.Player p = (Viewer.Player) r.viewer();
    Optional<JsonObject> body = body(r);
    if (body.isEmpty() || !body.get().has("choices") || !body.get().get("choices").isJsonArray()) {
      return Reply.error(400, "bad-request");
    }
    List<String> choices = new ArrayList<>();
    for (JsonElement e : body.get().getAsJsonArray("choices")) {
      String choice = text(e);
      if (!choice.matches("[a-z0-9]{1,8}") || choices.size() >= 16) {
        return Reply.error(400, "bad-request");
      }
      choices.add(choice);
    }
    Optional<SeasonsApi> seasons = api.get();
    if (seasons.isEmpty()) {
      return Routes.unavailable();
    }
    Optional<PickerReply> reply = Routes.await(seasons.get().pickerVote(p.id(), choices));
    if (reply.isEmpty()) {
      return Routes.unavailable();
    }
    audit.record(p.name(), "picker-vote", "ballot", reply.get().ok() ? "cast" : "refused", "");
    return replied(reply.get());
  }

  private Reply moderate(Routes.Request r) {
    Viewer.Player p = (Viewer.Player) r.viewer();
    if (!p.grants().has(Grants.Grant.PICKER)) {
      return Reply.error(403, "forbidden");
    }
    Optional<JsonObject> body = body(r);
    if (body.isEmpty() || !body.get().has("action")) {
      return Reply.error(400, "bad-request");
    }
    String action = text(body.get().get("action"));
    if (!action.matches("[a-z-]{1,24}")) {
      return Reply.error(400, "bad-request");
    }
    List<String> args = new ArrayList<>();
    if (body.get().has("args") && body.get().get("args").isJsonArray()) {
      for (JsonElement e : body.get().getAsJsonArray("args")) {
        String arg = text(e);
        if (arg.length() > 120 || args.size() >= 12) {
          return Reply.error(400, "bad-request");
        }
        args.add(arg);
      }
    }
    Optional<SeasonsApi> seasons = api.get();
    if (seasons.isEmpty()) {
      return Routes.unavailable();
    }
    Optional<PickerReply> reply = Routes.await(seasons.get().pickerModerate(p.id(), action, args));
    if (reply.isEmpty()) {
      return Routes.unavailable();
    }
    audit.record(
        p.name(),
        "picker-moderate",
        action,
        reply.get().ok() ? "done" : "refused",
        String.join(" ", args));
    return replied(reply.get());
  }

  private Reply vote(Routes.Request r, String id) {
    Viewer.Player p = (Viewer.Player) r.viewer();
    Optional<JsonObject> body = body(r);
    if (body.isEmpty() || !body.get().has("option")) {
      return Reply.error(400, "bad-request");
    }
    String option = text(body.get().get("option"));
    if (option.isEmpty() || option.length() > 80) {
      return Reply.error(400, "bad-request");
    }
    Optional<SeasonsApi> seasons = api.get();
    if (seasons.isEmpty()) {
      return Routes.unavailable();
    }
    Optional<PickerReply> reply = Routes.await(seasons.get().vote(p.id(), id, option));
    if (reply.isEmpty()) {
      return Routes.unavailable();
    }
    audit.record(p.name(), "vote", "vote " + id, reply.get().ok() ? "cast" : "refused", "");
    return replied(reply.get());
  }

  /** A string from a JSON value, as plain text, without control characters. */
  private static String text(JsonElement e) {
    if (e == null || !e.isJsonPrimitive()) {
      return "";
    }
    return e.getAsString().replaceAll("\\p{Cntrl}", "").strip();
  }

  /** For tests: the hex form of a token. */
  static String hex(byte[] bytes) {
    return HexFormat.of().formatHex(bytes);
  }

  Supplier<Messages> messages() {
    return messages;
  }
}
