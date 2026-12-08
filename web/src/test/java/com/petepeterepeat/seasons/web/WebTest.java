// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.petepeterepeat.seasons.api.AdvancementCatalogue;
import com.petepeterepeat.seasons.api.ArchiveView;
import com.petepeterepeat.seasons.api.AuditEntry;
import com.petepeterepeat.seasons.api.FirstClaim;
import com.petepeterepeat.seasons.api.GalleryView;
import com.petepeterepeat.seasons.api.LeaderboardEntry;
import com.petepeterepeat.seasons.api.Leaderboards;
import com.petepeterepeat.seasons.api.MuseumView;
import com.petepeterepeat.seasons.api.OnlinePlayer;
import com.petepeterepeat.seasons.api.PendingPlayer;
import com.petepeterepeat.seasons.api.PlayerAdvancements;
import com.petepeterepeat.seasons.api.PlayerName;
import com.petepeterepeat.seasons.api.PlayerProfile;
import com.petepeterepeat.seasons.api.SeasonSummary;
import com.petepeterepeat.seasons.api.SeasonView;
import com.petepeterepeat.seasons.api.SeasonsApi;
import com.petepeterepeat.seasons.api.WaypointView;
import com.petepeterepeat.seasons.api.event.SeasonsEvent;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.LoggerFactory;

/** Seasons Web over real HTTP on localhost, with a stand-in for Seasons API. */
class WebTest {
  @TempDir Path dir;
  private final MutableClock clock = new MutableClock(Instant.parse("2026-11-23T10:00:00Z"));
  private final UUID alex = UUID.randomUUID();
  private final UUID sam = UUID.randomUUID();
  private final HttpClient http = HttpClient.newHttpClient();
  private Web web;
  private int port;
  private final FakeApi api = new FakeApi();

  private final class FakeApi implements SeasonsApi {
    Optional<PlayerProfile> profile = Optional.empty();
    boolean savingFails;

    @Override
    public String version() {
      return "1.2.0";
    }

    @Override
    public OptionalInt currentSeason() {
      return OptionalInt.of(3);
    }

    @Override
    public Optional<SeasonView> season() {
      return Optional.of(
          new SeasonView(
              3,
              "active",
              Optional.of("frontier"),
              Optional.empty(),
              Optional.empty(),
              Optional.empty(),
              Optional.empty(),
              List.of(new SeasonView.ZoneView("old base", "block")),
              Optional.of(Instant.parse("2026-12-24T08:00:00Z"))));
    }

    @Override
    public List<OnlinePlayer> online() {
      return List.of(
          new OnlinePlayer(
              alex,
              "Alex",
              Optional.empty(),
              "minecraft:overworld",
              new OnlinePlayer.Region("biome", "minecraft:plains"),
              false));
    }

    @Override
    public CompletableFuture<Optional<PlayerProfile>> profile(UUID player) {
      return CompletableFuture.completedFuture(profile);
    }

    @Override
    public CompletableFuture<Optional<GalleryView>> gallery(int season) {
      return CompletableFuture.completedFuture(Optional.empty());
    }

    @Override
    public CompletableFuture<Optional<ArchiveView>> archive(int season, UUID player) {
      return CompletableFuture.completedFuture(Optional.empty());
    }

    @Override
    public CompletableFuture<Leaderboards> leaderboards(int season) {
      LeaderboardEntry e = new LeaderboardEntry(new PlayerName(alex, "Alex"), 3, false);
      return CompletableFuture.completedFuture(
          new Leaderboards(season, List.of(e), List.of(e), List.of(e)));
    }

    @Override
    public List<WaypointView> waypoints() {
      return List.of();
    }

    @Override
    public Subscription subscribe(Consumer<SeasonsEvent> listener) {
      return () -> {};
    }

    @Override
    public CompletableFuture<List<SeasonSummary>> seasons() {
      return CompletableFuture.completedFuture(
          List.of(
              new SeasonSummary(
                  2,
                  false,
                  Optional.of(Instant.parse("2026-09-01T10:00:00Z")),
                  Optional.of(Instant.parse("2026-10-01T10:00:00Z")),
                  4,
                  7,
                  true),
              new SeasonSummary(3, true, Optional.empty(), Optional.empty(), 1, 0, false)));
    }

    @Override
    public CompletableFuture<MuseumView> museum() {
      return CompletableFuture.completedFuture(
          new MuseumView(
              List.of(
                  new MuseumView.Trophy(
                      "museum:core",
                      Optional.of("The first core"),
                      2,
                      "Peter",
                      Instant.parse("2026-09-10T10:00:00Z"),
                      Optional.empty())),
              List.of(
                  new MuseumView.Egg(
                      2, new PlayerName(alex, "Alex"), Instant.parse("2026-09-20T10:00:00Z")))));
    }

    @Override
    public CompletableFuture<List<PendingPlayer>> pending() {
      return CompletableFuture.completedFuture(
          List.of(new PendingPlayer(new PlayerName(alex, "Alex"), 2)));
    }

    @Override
    public CompletableFuture<List<AuditEntry>> audit(int count) {
      return CompletableFuture.completedFuture(
          List.of(
              new AuditEntry(
                  Instant.parse("2026-11-23T09:00:00Z"), "Peter", "zone-add", "old-base", "ok")));
    }

    boolean samHidden;

    @Override
    public AdvancementCatalogue catalogue() {
      return new AdvancementCatalogue(
          List.of(
              new AdvancementCatalogue.Advancement(
                  "minecraft:story/root",
                  "Minecraft",
                  Optional.empty(),
                  List.of("crafting_table"),
                  false),
              new AdvancementCatalogue.Advancement(
                  "minecraft:story/mine_stone",
                  "Stone Age",
                  Optional.of("minecraft:story/root"),
                  List.of("get_stone"),
                  false),
              new AdvancementCatalogue.Advancement(
                  DataRoutes.ADVENTURING_TIME,
                  "Adventuring Time",
                  Optional.of("minecraft:story/root"),
                  List.of("minecraft:plains", "minecraft:desert", "minecraft:jungle"),
                  false),
              new AdvancementCatalogue.Advancement(
                  "minecraft:nether/secret",
                  "Secret",
                  Optional.of("minecraft:story/root"),
                  List.of("x"),
                  true)),
          List.of(
              "minecraft:plains", "minecraft:desert", "minecraft:jungle", "minecraft:deep_dark"),
          List.of("minecraft:diamond", "minecraft:elytra"));
    }

    @Override
    public CompletableFuture<Optional<PlayerAdvancements>> advancements(UUID player) {
      if (player.equals(alex)) {
        return CompletableFuture.completedFuture(
            Optional.of(
                new PlayerAdvancements(
                    new PlayerName(alex, "Alex"),
                    java.util.Map.of(
                        DataRoutes.ADVENTURING_TIME,
                        List.of("minecraft:desert", "minecraft:plains"),
                        "minecraft:story/mine_stone",
                        List.of("get_stone")),
                    List.of("minecraft:story/mine_stone"),
                    false)));
      }
      if (player.equals(sam)) {
        return CompletableFuture.completedFuture(
            Optional.of(
                new PlayerAdvancements(
                    new PlayerName(sam, "Sam"),
                    java.util.Map.of(DataRoutes.ADVENTURING_TIME, List.of("minecraft:jungle")),
                    List.of(),
                    samHidden)));
      }
      return CompletableFuture.completedFuture(Optional.empty());
    }

    @Override
    public CompletableFuture<List<FirstClaim>> firsts(int season) {
      return CompletableFuture.completedFuture(
          season != 3
              ? List.of()
              : List.of(
                  new FirstClaim(
                      "advancement:minecraft:story/mine_stone",
                      "Stone Age",
                      new PlayerName(alex, "Alex"),
                      Instant.parse("2026-11-23T09:30:00Z"))));
    }

    boolean figureShown = true;

    @Override
    public CompletableFuture<Optional<com.petepeterepeat.seasons.api.HallPlan>> hallPlan(
        int season) {
      return CompletableFuture.completedFuture(
          Optional.of(
              new com.petepeterepeat.seasons.api.HallPlan(
                  season,
                  List.of(
                      new com.petepeterepeat.seasons.api.HallPlan.Wing(
                          "season-3",
                          10,
                          10,
                          List.of(
                              new com.petepeterepeat.seasons.api.HallPlan.Tile(
                                  "c1", 0, 0, 3, 3, Optional.of(new PlayerName(alex, "Alex"))),
                              new com.petepeterepeat.seasons.api.HallPlan.Tile(
                                  "c2", 4, 0, 3, 3, Optional.of(new PlayerName(sam, "Sam")))),
                          Optional.empty())),
                  Optional.empty())));
    }

    @Override
    public CompletableFuture<List<com.petepeterepeat.seasons.api.LiveCell>> liveCells(int season) {
      return CompletableFuture.completedFuture(
          List.of(
              new com.petepeterepeat.seasons.api.LiveCell(
                  3, "season-3", "c1", new PlayerName(alex, "Alex"), "online", Optional.empty()),
              new com.petepeterepeat.seasons.api.LiveCell(
                  3, "season-3", "c2", new PlayerName(sam, "Sam"), "none", Optional.empty())));
    }

    @Override
    public CompletableFuture<com.petepeterepeat.seasons.api.HallDisplayView> hallDisplays() {
      return CompletableFuture.completedFuture(
          new com.petepeterepeat.seasons.api.HallDisplayView(
              List.of(
                  new com.petepeterepeat.seasons.api.HallDisplayView.Area(
                      "plaza", Optional.empty())),
              List.of(
                  new com.petepeterepeat.seasons.api.HallDisplayView.Display(
                      "best",
                      "podium",
                      Optional.of("play-time"),
                      "this",
                      "plaza",
                      Optional.empty(),
                      "/hof"))));
    }

    @Override
    public CompletableFuture<Optional<com.petepeterepeat.seasons.api.LivePrivacy>> livePrivacy(
        UUID player) {
      return CompletableFuture.completedFuture(
          Optional.of(
              new com.petepeterepeat.seasons.api.LivePrivacy(
                  figureShown, true, true, true, true, true)));
    }

    @Override
    public CompletableFuture<com.petepeterepeat.seasons.api.LivePrivacy> setLivePrivacy(
        UUID player, String part, boolean shown) {
      if (part.equals("figure")) {
        figureShown = shown;
      }
      return CompletableFuture.completedFuture(
          new com.petepeterepeat.seasons.api.LivePrivacy(
              figureShown, true, true, true, true, true));
    }

    @Override
    public CompletableFuture<Void> setLeaderboardHidden(UUID player, boolean hidden) {
      return savingFails
          ? CompletableFuture.failedFuture(new IllegalStateException("disk full"))
          : CompletableFuture.completedFuture(null);
    }
  }

  @BeforeEach
  void start() throws Exception {
    try (ServerSocket free = new ServerSocket(0)) {
      port = free.getLocalPort();
    }
    Path folder = dir.resolve("plugin");
    Files.createDirectories(folder);
    Files.writeString(
        folder.resolve("web.yml"),
        "enabled: true\nbind: 127.0.0.1:"
            + port
            + "\nrate-limits:\n  requests-per-minute-per-ip: 30\n");
    web =
        new Web(
            folder,
            dir.resolve("data"),
            LoggerFactory.getLogger("test"),
            clock,
            () -> Optional.of(api),
            Optional::empty,
            () -> "Test server",
            "1.2.0");
    web.start();
    assertThat(web.reload()).isEqualTo("listening on 127.0.0.1:" + port);
  }

  @AfterEach
  void stop() {
    web.close();
  }

  private HttpResponse<String> get(String path, String cookie) throws Exception {
    HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path));
    if (!cookie.isEmpty()) {
      b.header("Cookie", cookie);
    }
    return http.send(b.build(), HttpResponse.BodyHandlers.ofString());
  }

  private HttpResponse<String> post(String path) throws Exception {
    return http.send(
        HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
            .POST(HttpRequest.BodyPublishers.noBody())
            .build(),
        HttpResponse.BodyHandlers.ofString());
  }

  @Test
  void publicResponsesMayBeCachedBrieflyAndCarryTheSecurityHeaders() throws Exception {
    HttpResponse<String> season = get("/api/v1/season", "");
    assertThat(season.statusCode()).isEqualTo(200);
    assertThat(season.headers().firstValue("Cache-Control")).contains("public, max-age=5");
    assertThat(season.headers().firstValue("Content-Security-Policy").orElseThrow())
        .contains("frame-ancestors 'none'");
    assertThat(season.headers().firstValue("X-Content-Type-Options")).contains("nosniff");
    HttpResponse<String> boards = get("/api/v1/leaderboards", "");
    assertThat(boards.statusCode()).isEqualTo(401);
    assertThat(boards.headers().firstValue("Cache-Control")).contains("private, no-store");
  }

  @Test
  void theDeviceCodeLoginEndToEnd() throws Exception {
    HttpResponse<String> asked = post("/api/v1/auth/device");
    assertThat(asked.statusCode()).isEqualTo(200);
    String code = JsonParser.parseString(asked.body()).getAsJsonObject().get("code").getAsString();
    String device = asked.headers().firstValue("Set-Cookie").orElseThrow().split(";", -1)[0];
    WebCommands commands = new WebCommands(web, Optional::empty, clock);
    assertThat(commands.link(alex, "Alex", false, code))
        .extracting(Line::key)
        .containsExactly("link.linked");
    HttpResponse<String> polled = get("/api/v1/auth/poll", device);
    assertThat(polled.statusCode()).isEqualTo(200);
    String session =
        polled.headers().allValues("Set-Cookie").stream()
            .filter(c -> c.startsWith(Routes.SESSION_COOKIE))
            .findFirst()
            .orElseThrow()
            .split(";", -1)[0];
    assertThat(polled.body()).doesNotContain(session.substring(session.indexOf('=') + 1));
    HttpResponse<String> boards = get("/api/v1/leaderboards", session);
    assertThat(boards.statusCode()).isEqualTo(200);
    assertThat(boards.headers().firstValue("Cache-Control")).contains("private, no-store");
    JsonObject you = JsonParser.parseString(boards.body()).getAsJsonObject().getAsJsonObject("you");
    assertThat(you.get("hidden").getAsBoolean()).isFalse();
    assertThat(commands.sessions(alex)).extracting(Line::key).contains("sessions.header");
    assertThat(commands.logout(alex, "Alex", Optional.of("all")))
        .extracting(Line::key)
        .containsExactly("logout.all");
    assertThat(get("/api/v1/leaderboards", session).statusCode()).isEqualTo(401);
  }

  /** A logged-in session's cookie, for Alex. */
  private String logIn() throws Exception {
    HttpResponse<String> asked = post("/api/v1/auth/device");
    String code = JsonParser.parseString(asked.body()).getAsJsonObject().get("code").getAsString();
    String device = asked.headers().firstValue("Set-Cookie").orElseThrow().split(";", -1)[0];
    new WebCommands(web, Optional::empty, clock).link(alex, "Alex", false, code);
    return get("/api/v1/auth/poll", device).headers().allValues("Set-Cookie").stream()
        .filter(c -> c.startsWith(Routes.SESSION_COOKIE))
        .findFirst()
        .orElseThrow()
        .split(";", -1)[0];
  }

  private HttpResponse<String> write(String path, String cookie, String csrf, String body)
      throws Exception {
    HttpRequest.Builder b =
        HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body));
    if (!cookie.isEmpty()) {
      b.header("Cookie", cookie);
    }
    if (!csrf.isEmpty()) {
      b.header(Routes.CSRF_HEADER, csrf);
    }
    return http.send(b.build(), HttpResponse.BodyHandlers.ofString());
  }

  /** The dashboard in the reader's language (M15): lang/ files and the pseudo-locale. */
  @Test
  void theDashboardsTextsFollowTheLanguageItAsksFor() throws Exception {
    com.google.gson.JsonObject english =
        JsonParser.parseString(get("/api/v1/dashboard", "").body()).getAsJsonObject();
    assertThat(english.getAsJsonObject("texts").get("leaderboards.title").getAsString())
        .isEqualTo("Leaderboards");
    assertThat(english.get("lang").getAsString()).isEqualTo("en");
    assertThat(
            JsonParser.parseString(get("/api/v1/dashboard?lang=en-US", "").body())
                .getAsJsonObject()
                .getAsJsonObject("texts")
                .get("leaderboards.title")
                .getAsString())
        .isEqualTo("Leaderboards");

    Files.createDirectories(dir.resolve("plugin/lang"));
    Files.writeString(
        dir.resolve("plugin/lang/de_de.yml"),
        "dashboard:\n  leaderboards:\n    title: \"Bestenlisten\"\n");
    new WebCommands(web, Optional::empty, clock).reload();
    com.google.gson.JsonObject german =
        JsonParser.parseString(get("/api/v1/dashboard?lang=de-AT", "").body()).getAsJsonObject();
    assertThat(german.getAsJsonObject("texts").get("leaderboards.title").getAsString())
        .isEqualTo("Bestenlisten");
    assertThat(german.get("lang").getAsString()).isEqualTo("de-AT");
    com.google.gson.JsonObject pseudo =
        JsonParser.parseString(get("/api/v1/dashboard?lang=en-XA", "").body()).getAsJsonObject();
    assertThat(pseudo.getAsJsonObject("texts").get("leaderboards.title").getAsString())
        .isEqualTo("⟦Léádérböárdš ~~~~⟧");
  }

  /** The live Hall on the dashboard (M15): statuses on the plan, displays, a player's privacy. */
  @Test
  void theHallPlanShowsLiveStatusesAndAPlayerChangesTheirOwnLivePrivacy() throws Exception {
    String session = logIn();
    com.google.gson.JsonObject plan =
        JsonParser.parseString(get("/api/v1/hall/3/plan", session).body()).getAsJsonObject();
    com.google.gson.JsonArray cells =
        plan.getAsJsonArray("wings").get(0).getAsJsonObject().getAsJsonArray("cells");
    assertThat(cells.get(0).getAsJsonObject().getAsJsonObject("live").get("status").getAsString())
        .isEqualTo("online");
    // A status the plaque doesn't say isn't sent.
    assertThat(cells.get(1).getAsJsonObject().has("live")).isFalse();

    com.google.gson.JsonObject map =
        JsonParser.parseString(get("/api/v1/hall/map", session).body()).getAsJsonObject();
    assertThat(map.getAsJsonArray("displays").get(0).getAsJsonObject().get("box").getAsString())
        .isEqualTo("plaza");
    assertThat(map.getAsJsonArray("displayAreas")).hasSize(1);

    assertThat(get("/api/v1/me/live-privacy", "").statusCode()).isEqualTo(401);
    String csrf =
        JsonParser.parseString(get("/api/v1/dashboard", session).body())
            .getAsJsonObject()
            .getAsJsonObject("viewer")
            .get("csrf")
            .getAsString();
    String off = "{\"part\":\"figure\",\"shown\":false}";
    assertThat(write("/api/v1/me/live-privacy", session, "", off).statusCode()).isEqualTo(403);
    assertThat(
            write("/api/v1/me/live-privacy", session, csrf, "{\"part\":\"vault\",\"shown\":false}")
                .statusCode())
        .isEqualTo(400);
    HttpResponse<String> changed = write("/api/v1/me/live-privacy", session, csrf, off);
    assertThat(changed.statusCode()).isEqualTo(200);
    assertThat(
            JsonParser.parseString(get("/api/v1/me/live-privacy", session).body())
                .getAsJsonObject()
                .getAsJsonObject("figure")
                .get("shown")
                .getAsBoolean())
        .isFalse();
  }

  /** Pins and ballots, the first writes (M13): logged-in players, with this session's token. */
  @Test
  void writesNeedALoginAndTheSessionsCsrfToken() throws Exception {
    String ballot = "{\"choices\":[\"p1\"]}";
    assertThat(write("/api/v1/picker/ballot", "", "", ballot).statusCode()).isEqualTo(401);
    String session = logIn();
    assertThat(write("/api/v1/picker/ballot", session, "", ballot).statusCode()).isEqualTo(403);
    assertThat(write("/api/v1/picker/ballot", session, "forged", ballot).statusCode())
        .isEqualTo(403);
    String csrf =
        JsonParser.parseString(get("/api/v1/dashboard", session).body())
            .getAsJsonObject()
            .getAsJsonObject("viewer")
            .get("csrf")
            .getAsString();
    // Past every check, to a Seasons that says no.
    assertThat(write("/api/v1/picker/ballot", session, csrf, ballot).statusCode()).isIn(409, 503);
    assertThat(
            write("/api/v1/picker/ballot", session, csrf, "{\"choices\":[\"<b>\"]}").statusCode())
        .isEqualTo(400);
    assertThat(write("/api/v1/admin/picker", session, csrf, "{\"action\":\"end\"}").statusCode())
        .isEqualTo(403);
    assertThat(get("/api/v1/picker", "").statusCode()).isEqualTo(401);
    HttpResponse<String> ics = get("/calendar.ics", "");
    assertThat(ics.statusCode()).isEqualTo(200);
    assertThat(ics.headers().firstValue("Content-Type"))
        .hasValueSatisfying(t -> assertThat(t).startsWith("text/calendar"));
    assertThat(get("/sw.js", "").statusCode()).isEqualTo(200);
    assertThat(get("/pick", "").body()).contains("<!doctype html>");
  }

  private HttpResponse<String> fromMap(String method, String path, String token, String body)
      throws Exception {
    HttpRequest.Builder b =
        HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
            .header("Origin", "https://map.example.com")
            .method(
                method,
                body.isEmpty()
                    ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofString(body));
    if (!body.isEmpty()) {
      b.header("Content-Type", "application/json");
    }
    if (!token.isEmpty()) {
      b.header("Authorization", "Bearer " + token);
    }
    return http.send(b.build(), HttpResponse.BodyHandlers.ofString());
  }

  /**
   * The BlueMap addon (M13): from the map's own address only, it logs in with a /web link code,
   * gets a token that reaches the picker and votes and nothing else, and reads the replies.
   */
  @Test
  void theMapsAddonLogsInWithACodeAndItsTokenReachesOnlyThePicker() throws Exception {
    withPublicUrl(
        """
        links:
          - { label: Map, url: "https://map.example.com/", embed: frame }
        rate-limits:
          requests-per-minute-per-ip: 300
        """);
    HttpResponse<String> preflight = fromMap("OPTIONS", "/api/v1/picker/ballot", "", "");
    assertThat(preflight.statusCode()).isEqualTo(204);
    assertThat(preflight.headers().firstValue("Access-Control-Allow-Origin"))
        .contains("https://map.example.com");
    assertThat(preflight.headers().firstValue("Access-Control-Allow-Headers"))
        .hasValueSatisfying(h -> assertThat(h).contains("Authorization"));
    // Another address gets nothing it may read, and no code.
    HttpResponse<String> elsewhere =
        http.send(
            HttpRequest.newBuilder(
                    URI.create("http://127.0.0.1:" + port + "/api/v1/auth/map/device"))
                .header("Origin", "https://evil.example")
                .POST(HttpRequest.BodyPublishers.noBody())
                .build(),
            HttpResponse.BodyHandlers.ofString());
    assertThat(elsewhere.statusCode()).isEqualTo(403);
    assertThat(elsewhere.headers().firstValue("Access-Control-Allow-Origin")).isEmpty();

    HttpResponse<String> asked = fromMap("POST", "/api/v1/auth/map/device", "", "{}");
    assertThat(asked.statusCode()).isEqualTo(200);
    JsonObject issued = JsonParser.parseString(asked.body()).getAsJsonObject();
    String device = issued.get("device").getAsString();
    assertThat(
            fromMap("POST", "/api/v1/auth/map/poll", "", "{\"device\":\"" + device + "\"}")
                .statusCode())
        .isEqualTo(202);
    new WebCommands(web, Optional::empty, clock)
        .link(alex, "Alex", true, issued.get("code").getAsString());
    clock.advance(java.time.Duration.ofSeconds(5));
    HttpResponse<String> polled =
        fromMap("POST", "/api/v1/auth/map/poll", "", "{\"device\":\"" + device + "\"}");
    assertThat(polled.statusCode()).isEqualTo(200);
    String token =
        JsonParser.parseString(polled.body()).getAsJsonObject().get("token").getAsString();

    // The picker answers the token from the map's address, past login and without a CSRF token.
    HttpResponse<String> picker = fromMap("GET", "/api/v1/picker", token, "");
    assertThat(picker.statusCode()).isEqualTo(200);
    assertThat(picker.headers().firstValue("Access-Control-Allow-Origin"))
        .contains("https://map.example.com");
    assertThat(
            fromMap("POST", "/api/v1/picker/ballot", token, "{\"choices\":[\"p1\"]}").statusCode())
        .isIn(409, 503);
    // Nothing else: other paths, or the token as a cookie, aren't the picker's.
    assertThat(fromMap("GET", "/api/v1/leaderboards", token, "").statusCode()).isEqualTo(401);
    // As a cookie it's no session at all (1.10.1), so no write can skip the CSRF check with it.
    assertThat(get("/api/v1/leaderboards", Routes.SESSION_COOKIE + "=" + token).statusCode())
        .isEqualTo(401);
    // An admin's picker token is no admin's: the moderator panel refuses it.
    assertThat(fromMap("POST", "/api/v1/admin/picker", token, "{\"action\":\"end\"}").statusCode())
        .isNotEqualTo(200);
    assertThat(fromMap("POST", "/api/v1/auth/map/logout", token, "{}").statusCode()).isEqualTo(200);
    assertThat(fromMap("GET", "/api/v1/picker", token, "").statusCode()).isEqualTo(401);
  }

  /** /web privacy's answers are lines from messages.yml, never an exception's own words. */
  @Test
  void privacyAnswersFromMessagesYml() throws Exception {
    WebCommands commands = new WebCommands(web, () -> Optional.of(api), clock);
    assertThat(commands.privacy(alex).get())
        .as("no record of Alex yet")
        .containsExactly(Line.of("privacy.no-record"));
    api.profile = Optional.of(new PlayerProfile(alex, "Alex", Optional.empty(), List.of(), false));
    assertThat(commands.privacy(alex).get()).containsExactly(Line.of("privacy.hidden"));
    api.savingFails = true;
    assertThat(commands.privacy(alex).get())
        .as("a failure says where to look, not what the exception said")
        .containsExactly(Line.of("privacy.failed"));
    assertThat(new WebCommands(web, Optional::empty, clock).privacy(alex).get())
        .containsExactly(Line.of("privacy.unavailable"));
  }

  @Test
  void wrongCodesAreLimitedPerAccount() {
    WebCommands commands = new WebCommands(web, Optional::empty, clock);
    for (int i = 0; i < 5; i++) {
      assertThat(commands.link(alex, "Alex", false, "ZZZZ-ZZZZ"))
          .extracting(Line::key)
          .containsExactly("link.invalid");
    }
    assertThat(commands.link(alex, "Alex", false, "ZZZZ-ZZZZ"))
        .extracting(Line::key)
        .containsExactly("link.locked");
  }

  @Test
  void perVisitorRateLimit() throws Exception {
    int limited = 0;
    for (int i = 0; i < 31; i++) {
      HttpResponse<String> r = get("/api/v1/season", "");
      if (r.statusCode() == 429) {
        limited++;
        assertThat(r.headers().firstValue("Retry-After")).isPresent();
      }
    }
    assertThat(limited).isEqualTo(1);
  }

  @Test
  void unknownAndWrongMethods() throws Exception {
    assertThat(get("/api/v1/nothing", "").statusCode()).isEqualTo(404);
    assertThat(post("/api/v1/season").statusCode()).isEqualTo(405);
    assertThat(get("/api/v1/players/not-a-uuid", "").statusCode()).isEqualTo(404);
  }

  private String login() throws Exception {
    HttpResponse<String> asked = post("/api/v1/auth/device");
    String code = JsonParser.parseString(asked.body()).getAsJsonObject().get("code").getAsString();
    String device = asked.headers().firstValue("Set-Cookie").orElseThrow().split(";", -1)[0];
    var _ = new WebCommands(web, Optional::empty, clock).link(alex, "Alex", false, code);
    return get("/api/v1/auth/poll", device).headers().allValues("Set-Cookie").stream()
        .filter(c -> c.startsWith(Routes.SESSION_COOKIE))
        .findFirst()
        .orElseThrow()
        .split(";", -1)[0];
  }

  @Test
  void thePageSettingsSayWhatThisViewerMaySee() throws Exception {
    HttpResponse<String> anon = get("/api/v1/dashboard", "");
    assertThat(anon.statusCode()).isEqualTo(200);
    JsonObject a = JsonParser.parseString(anon.body()).getAsJsonObject();
    assertThat(a.get("name").getAsString()).isEqualTo("Test server");
    assertThat(a.getAsJsonObject("viewer").get("kind").getAsString()).isEqualTo("anonymous");
    List<String> widgets =
        a.getAsJsonArray("widgets").asList().stream().map(e -> e.getAsString()).toList();
    assertThat(widgets)
        .contains(
            "season", "online", "event-feed", "hall", "museum", "history", "converter", "rules")
        .doesNotContain("leaderboards", "server-health", "pending-players", "audit-log");
    assertThat(a.getAsJsonObject("fields").get("hall.gear").getAsBoolean()).isFalse();
    assertThat(a.get("map").isJsonNull()).as("no framed link, no map").isTrue();
    assertThat(a.getAsJsonObject("screens").getAsJsonArray("second-screen").size()).isEqualTo(6);
    assertThat(a.getAsJsonObject("texts").get("feed.join").getAsString())
        .isEqualTo("<name> joined");
    assertThat(anon.headers().firstValue("Cache-Control")).contains("public, max-age=5");

    String session = login();
    HttpResponse<String> logged = get("/api/v1/dashboard", session);
    JsonObject p = JsonParser.parseString(logged.body()).getAsJsonObject();
    assertThat(p.getAsJsonObject("viewer").get("name").getAsString()).isEqualTo("Alex");
    assertThat(p.getAsJsonArray("widgets").toString()).contains("leaderboards");
    assertThat(p.getAsJsonObject("fields").get("hall.gear").getAsBoolean()).isTrue();
    assertThat(logged.headers().firstValue("Cache-Control")).contains("private, no-store");
  }

  @Test
  void historyAndTheMuseumArePublicAndTheAdminListsAreForAdmins() throws Exception {
    HttpResponse<String> seasons = get("/api/v1/seasons", "");
    assertThat(seasons.statusCode()).isEqualTo(200);
    assertThat(seasons.body()).contains("\"players\":4").contains("\"current\":true");
    HttpResponse<String> museum = get("/api/v1/museum", "");
    assertThat(museum.statusCode()).isEqualTo(200);
    assertThat(museum.body()).contains("The first core").contains("\"slayer\"");
    assertThat(get("/api/v1/admin/pending", "").statusCode()).isEqualTo(401);
    assertThat(get("/api/v1/admin/audit", "").statusCode()).isEqualTo(401);
    String session = login();
    assertThat(get("/api/v1/admin/pending", session).statusCode()).isEqualTo(403);
    web.sessions().setAdmin(alex, true);
    HttpResponse<String> pending = get("/api/v1/admin/pending", session);
    assertThat(pending.statusCode()).isEqualTo(200);
    assertThat(pending.body()).contains("\"season\":2").contains("Alex");
    HttpResponse<String> audit = get("/api/v1/admin/audit", session);
    assertThat(audit.body()).contains("zone-add").doesNotContain("details");
  }

  @Test
  void thePageAndItsFilesAreTheSameForEveryoneAndCachedByEtag() throws Exception {
    HttpResponse<String> page = get("/hall/2", "");
    assertThat(page.statusCode()).isEqualTo(200);
    assertThat(page.headers().firstValue("Content-Type")).contains("text/html; charset=utf-8");
    assertThat(page.body()).contains("/app/app.mjs");
    String session = login();
    HttpResponse<String> app = get("/app/app.mjs", session);
    assertThat(app.statusCode()).isEqualTo(200);
    assertThat(app.headers().firstValue("Cache-Control")).contains("no-cache");
    assertThat(app.headers().firstValue("Content-Security-Policy").orElseThrow())
        .contains("script-src 'self'");
    String etag = app.headers().firstValue("ETag").orElseThrow();
    HttpResponse<String> again =
        http.send(
            HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/app/app.mjs"))
                .header("If-None-Match", etag)
                .build(),
            HttpResponse.BodyHandlers.ofString());
    assertThat(again.statusCode()).isEqualTo(304);
    assertThat(post("/app/app.mjs").statusCode()).isEqualTo(405);
    assertThat(get("/app/../web.yml", "").statusCode()).isEqualTo(404);
  }

  @Test
  void theSeasonSaysWhenHomecomingIsPlannedAndItsZonesByName() throws Exception {
    assertThat(get("/api/v1/season", "").body())
        .contains("\"plannedHomecoming\":\"2026-12-24T08:00:00Z\"")
        .contains("\"name\":\"old base\",\"mode\":\"block\"");
  }

  @Test
  void aHiddenMapIsNoLinkEither() throws Exception {
    Files.writeString(
        dir.resolve("plugin/web.yml"),
        "enabled: true\nbind: 127.0.0.1:"
            + port
            + "\nlinks:\n  - { label: Map, url: \"https://map.example.com\", embed: frame }\n"
            + "  - { label: Discord, url: \"https://discord.gg/x\" }\n"
            + "visibility:\n  map: hidden\n");
    assertThat(web.reload()).startsWith("listening on");
    String links = get("/api/v1/links", "").body();
    assertThat(links).contains("Discord").doesNotContain("map.example.com");
    assertThat(get("/api/v1/dashboard", "").body()).contains("\"map\":null");
  }

  // Link previews (M9, questions 337)

  private void withPublicUrl(String extra) throws Exception {
    Files.writeString(
        dir.resolve("plugin/web.yml"),
        "enabled: true\nbind: 127.0.0.1:"
            + port
            + "\npublic-url: https://seasons.example.com\nname: Example SMP\n"
            + extra);
    assertThat(web.reload()).startsWith("listening on");
  }

  private static String meta(String html, String property) {
    java.util.regex.Matcher m =
        java.util.regex.Pattern.compile(
                "<meta (?:property|name)=\""
                    + java.util.regex.Pattern.quote(property)
                    + "\" content=\"([^\"]*)\"")
            .matcher(html);
    return m.find() ? m.group(1) : "";
  }

  @Test
  void everyPageCarriesItsPreviewTagsAndThePictureIsDrawn() throws Exception {
    withPublicUrl("");
    String home = get("/", "").body();
    assertThat(meta(home, "og:title")).isEqualTo("Season 3 · Example SMP");
    assertThat(meta(home, "og:description")).contains("Frontier").contains("1 online");
    assertThat(meta(home, "twitter:card")).isEqualTo("summary_large_image");
    String image = meta(home, "og:image");
    assertThat(image).matches("https://seasons\\.example\\.com/og/server/-[0-9a-f]{12}\\.png");

    HttpResponse<byte[]> png =
        http.send(
            HttpRequest.newBuilder(
                    URI.create(
                        "http://127.0.0.1:"
                            + port
                            + image.substring("https://seasons.example.com".length())))
                .build(),
            HttpResponse.BodyHandlers.ofByteArray());
    assertThat(png.statusCode()).isEqualTo(200);
    assertThat(png.headers().firstValue("Content-Type")).contains("image/png");
    java.awt.image.BufferedImage drawn =
        javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(png.body()));
    assertThat(drawn.getWidth()).isEqualTo(1200);
    assertThat(drawn.getHeight()).isEqualTo(630);
    assertThat(png.headers().firstValue("Cache-Control"))
        .hasValueSatisfying(c -> assertThat(c).contains("immutable"));
  }

  @Test
  void aPlayersPreviewNamesThemOnlyIfAnyoneMaySeeTheirSummaryAndTheyArentHidden() throws Exception {
    api.profile = Optional.of(new PlayerProfile(alex, "Alex", Optional.empty(), List.of(), false));
    withPublicUrl("");
    assertThat(meta(get("/player/" + alex, "").body(), "og:title")).isEqualTo("Alex · Example SMP");

    api.profile = Optional.of(new PlayerProfile(alex, "Alex", Optional.empty(), List.of(), true));
    assertThat(meta(get("/player/" + alex, "").body(), "og:title"))
        .isEqualTo("A player on Example SMP");

    api.profile = Optional.of(new PlayerProfile(alex, "Alex", Optional.empty(), List.of(), false));
    withPublicUrl("visibility:\n  profiles.summary: players\n");
    String html = get("/player/" + alex, "").body();
    assertThat(html).doesNotContain("Alex");
    assertThat(meta(html, "og:description")).isEqualTo("Log in to see their profile.");
  }

  @Test
  void withoutAPublicAddressOrWithPreviewsOffThereAreNoTags() throws Exception {
    assertThat(get("/", "").body())
        .contains("<title>Test server</title>")
        .doesNotContain("og:image");
    withPublicUrl("previews:\n  enabled: false\n");
    assertThat(get("/", "").body()).doesNotContain("og:image");
    assertThat(get("/og/server/-0123456789ab.png", "").statusCode()).isEqualTo(404);
  }

  @Test
  void aShortLinkGoesToThePlayersProfileOrHome() throws Exception {
    HttpResponse<String> r = get("/p/Nobody", "");
    assertThat(r.statusCode()).isEqualTo(302);
    assertThat(r.headers().firstValue("Location")).contains("/");
  }

  @Test
  void escapingKeepsTagsOutOfTheHead() {
    assertThat(Previews.escape("<b>\"Alex\" & 'Sam'</b>"))
        .isEqualTo("&lt;b&gt;&quot;Alex&quot; &amp; &#39;Sam&#39;&lt;/b&gt;");
  }

  private void writeWebYml(String body) throws Exception {
    Files.writeString(
        dir.resolve("plugin/web.yml"), "enabled: true\nbind: 127.0.0.1:" + port + "\n" + body);
  }

  @Test
  void reloadAppliesWhatChecksOutAndKeepsRunningOtherwise() throws Exception {
    WebCommands commands = new WebCommands(web, Optional::empty, clock);
    writeWebYml("name: Example SMP\n");
    assertThat(commands.reload()).extracting(Line::key).startsWith("reload.done", "reload.changed");
    assertThat(commands.reload().get(1).values()).isEmpty();
    assertThat(commands.reload()).extracting(Line::key).contains("reload.unchanged");
    Files.writeString(dir.resolve("plugin/web.yml"), "enabled: true\nbind: nowhere\n");
    List<Line> kept = commands.reload();
    assertThat(kept).extracting(Line::key).startsWith("reload.kept", "reload.problem");
    assertThat(kept.get(1).values().get("problem")).startsWith("bind: ");
    assertThat(get("/api/v1/season", "").statusCode()).as("still serving").isEqualTo(200);
    assertThat(web.config().settings().name()).isEqualTo("Example SMP");
  }

  @Test
  void theCheckSeesItsOwnRequestArriveThroughTheProxy() throws Exception {
    writeWebYml(
        """
        public-url: https://seasons.example.com
        proxy:
          trusted: [127.0.0.1]
          client-ip-header: CF-Connecting-IP
        game-addresses: [play.example.com]
        """);
    assertThat(web.reload()).startsWith("listening");
    WebCheck.Network net =
        new WebCheck.Network() {
          @Override
          public CompletableFuture<WebCheck.Fetched> fetch(String url) {
            // The tunnel: the public address, carried to the dashboard with the visitor's address.
            URI asked = URI.create(url);
            HttpRequest request =
                HttpRequest.newBuilder(
                        URI.create(
                            "http://127.0.0.1:"
                                + port
                                + asked.getRawPath()
                                + "?"
                                + asked.getRawQuery()))
                    .header("CF-Connecting-IP", "198.51.100.7")
                    .build();
            return http.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(r -> new WebCheck.Fetched(r.statusCode(), r.body(), Optional.empty()));
          }

          @Override
          public CompletableFuture<List<String>> records(String name, int type) {
            return CompletableFuture.completedFuture(
                type == 33 ? List.of("0 5 25566 mc.example.com.") : List.of());
          }
        };
    WebCommands commands = new WebCommands(web, Optional::empty, clock);
    List<Line> lines =
        commands
            .check(
                net,
                name ->
                    CompletableFuture.completedFuture(
                        List.of("v=seasons1; url=https://seasons.example.com")),
                origin ->
                    CompletableFuture.completedFuture(Optional.of(List.of("play.example.com"))))
            .get(20, java.util.concurrent.TimeUnit.SECONDS);
    Messages m = web.messages();
    List<String> text =
        lines.stream()
            .map(l ->
                l.key()
                    + " "
                    + l.values().getOrDefault("area", "")
                    + ": "
                    + l.values().getOrDefault("text", ""))
            .toList();
    assertThat(text)
        .contains(
            "check.pass Address: https://seasons.example.com answers as this dashboard.",
            "check.pass Proxy: requests arrive from 127.0.0.1, which proxy.trusted lists, with CF-Connecting-IP.",
            "check.pass DNS: play.example.com points at mc.example.com:25566 with its SRV record.")
        .anyMatch(t -> t.startsWith("check.pass Discovery: play.example.com: found"));
    assertThat(lines.getLast().key()).isEqualTo("check.summary");
    assertThat(m.get("check.summary")).contains("<passed>");
  }

  // M10: rich data

  private JsonObject json(HttpResponse<String> res) {
    return JsonParser.parseString(res.body()).getAsJsonObject();
  }

  @Test
  void theCatalogueAndTheFirstsBoardArePublic() throws Exception {
    JsonObject catalogue = json(get("/api/v1/advancements", ""));
    assertThat(catalogue.getAsJsonObject("biomes").getAsJsonArray("required")).hasSize(3);
    assertThat(catalogue.getAsJsonObject("biomes").getAsJsonArray("bonus").toString())
        .isEqualTo("[\"minecraft:deep_dark\"]");
    JsonObject board = json(get("/api/v1/firsts", ""));
    assertThat(board.getAsJsonArray("claimed")).hasSize(1);
    String open = board.getAsJsonArray("open").toString();
    assertThat(open)
        .contains("\"nether\"", "item:minecraft:diamond", "Adventuring Time")
        .doesNotContain("Stone Age", "Secret", "minecraft:story/root");
    assertThat(board.get("total").getAsInt()).isEqualTo(1 + board.getAsJsonArray("open").size());
    assertThat(board.get("players").getAsInt()).isEqualTo(1);
    assertThat(get("/api/v1/firsts?season=2", "").statusCode()).isEqualTo(404);
    assertThat(get("/api/v1/firsts?season=x", "").statusCode()).isEqualTo(400);
  }

  @Test
  void aPlayerSeesTheirOwnProgressAndOnlyOthersCounts() throws Exception {
    assertThat(get("/api/v1/players/" + alex + "/advancements", "").statusCode()).isEqualTo(401);
    String session = login();
    JsonObject own = json(get("/api/v1/players/" + alex + "/advancements", session));
    assertThat(own.getAsJsonObject("counts").get("biomes").getAsInt()).isEqualTo(2);
    assertThat(own.getAsJsonObject("counts").get("biomesNeeded").getAsInt()).isEqualTo(3);
    assertThat(own.getAsJsonObject("counts").get("done").getAsInt()).isEqualTo(1);
    assertThat(own.getAsJsonObject("advancements").has(DataRoutes.ADVENTURING_TIME)).isTrue();
    JsonObject other = json(get("/api/v1/players/" + sam + "/advancements", session));
    assertThat(other.getAsJsonObject("counts").get("biomes").getAsInt()).isEqualTo(1);
    assertThat(other.has("advancements")).isFalse();
    api.samHidden = true;
    assertThat(get("/api/v1/players/" + sam + "/advancements", session).statusCode())
        .isEqualTo(404);
  }

  @Test
  void theHistorySamplesAndChartsWhoWasOnline() throws Exception {
    assertThat(web.history().sampleNow(Optional.of(api), Optional.empty()).join())
        .isEqualTo("Sampled: 1 online, 0 players");
    clock.advance(java.time.Duration.ofHours(1));
    var _ = web.history().sampleNow(Optional.of(api), Optional.empty()).join();
    JsonObject online = json(get("/api/v1/history/online?range=24h", ""));
    assertThat(online.getAsJsonArray("points")).hasSize(2);
    assertThat(online.getAsJsonArray("hours")).hasSize(24);
    assertThat(online.getAsJsonArray("hours").get(10).getAsDouble()).isEqualTo(1.0);
    assertThat(get("/api/v1/history/online?range=1y", "").statusCode()).isEqualTo(400);
    assertThat(Files.exists(dir.resolve("data/history/online-2026-11-23.jsonl"))).isTrue();
  }

  @Test
  void theHeadlineStatsAreSecondsBlocksAndCounts() {
    assertThat(
            History.headline(
                java.util.Map.of(
                    "minecraft:play_time", 1200L,
                    "minecraft:walk_one_cm", 10_000L,
                    "minecraft:fly_one_cm", 5_000L,
                    "minecraft:fall_one_cm", 99_900L,
                    "minecraft:deaths", 2L)))
        .containsEntry("play-time", 60L)
        .containsEntry("distance", 150L)
        .containsEntry("deaths", 2L);
  }

  @Test
  void noticesComeDownAtTheirUntil() throws Exception {
    Files.writeString(
        dir.resolve("plugin/web.yml"),
        "enabled: true\nbind: 127.0.0.1:"
            + port
            + "\nnotices:\n  - { title: Party, text: Saturday }\n"
            + "  - { title: Old, text: Gone, until: 2026-11-22 }\n"
            + "  - { title: Today, text: Until midnight, until: 2026-11-23 }\n");
    web.reload();
    String notices = json(get("/api/v1/dashboard", "")).getAsJsonArray("notices").toString();
    assertThat(notices).contains("Party", "Today").doesNotContain("Old");
    assertThat(WebConfig.until("2026-11-23")).contains(Instant.parse("2026-11-24T00:00:00Z"));
    assertThat(WebConfig.until("soon")).isEmpty();
  }
}
