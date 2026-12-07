// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.web;

import com.petepeterepeat.seasons.api.ArchiveView;
import com.petepeterepeat.seasons.api.FirstClaim;
import com.petepeterepeat.seasons.api.GalleryView;
import com.petepeterepeat.seasons.api.PlayerName;
import com.petepeterepeat.seasons.api.SeasonFigures;
import com.petepeterepeat.seasons.api.SeasonsApi;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * A season's yearbook (M12): a static site of a finished season, its story in firsts and awards,
 * its Hall and a page per player, that opens straight from disk or anywhere it is hosted. Nothing
 * is loaded from another site and no script runs: fonts, tokens and art are copied from the shared
 * design. Every player's figures and gear are in it, unless they keep them private with {@code /web
 * recap private} or {@code /web privacy}; then they appear by name in their cell only.
 */
final class Yearbook {
  private static final DateTimeFormatter DAY =
      DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ROOT);

  /** The figures each player's page shows, in order, with how they read. */
  private static final Map<String, String> SHOWN = new LinkedHashMap<>();

  static {
    SHOWN.put("play-time", "Play time");
    SHOWN.put("travelled", "Distance travelled");
    SHOWN.put("deaths", "Deaths");
    SHOWN.put("mob-kills", "Mobs killed");
    SHOWN.put("diamonds", "Diamonds mined");
    SHOWN.put("debris", "Ancient debris mined");
    SHOWN.put("placed", "Blocks placed");
    SHOWN.put("mined", "Blocks mined");
    SHOWN.put("advancements", "Advancements");
    SHOWN.put("furthest", "Furthest block placed");
    SHOWN.put("fish", "Fish caught");
    SHOWN.put("trades", "Villager trades");
    SHOWN.put("bred", "Animals bred");
  }

  private Yearbook() {}

  /** What was written. */
  record Written(Path folder, Path zip, int pages) {}

  /**
   * Writes Season {@code season}'s yearbook into {@code out/s<season>/}, and the same zipped beside
   * it. Off the server thread: everything comes from Seasons API.
   *
   * @return empty if the season has no summary
   */
  static Optional<Written> write(
      SeasonsApi api, int season, String serverName, Assets assets, Path out, Instant now)
      throws IOException {
    Optional<SeasonFigures> found =
        Routes.await(api.figures()).orElse(List.of()).stream()
            .filter(s -> s.season() == season)
            .findFirst();
    if (found.isEmpty()) {
      return Optional.empty();
    }
    SeasonFigures figures = found.get();
    Optional<GalleryView> gallery = Routes.await(api.gallery(season)).flatMap(g -> g);
    Path folder = out.resolve("s" + season);
    if (Files.exists(folder)) {
      try (Stream<Path> old = Files.walk(folder)) {
        for (Path p : old.sorted(Comparator.reverseOrder()).toList()) {
          Files.delete(p);
        }
      }
    }
    Files.createDirectories(folder.resolve("players"));
    Files.createDirectories(folder.resolve("fonts"));
    Files.createDirectories(folder.resolve("art"));
    // The shared design: tokens, fonts and the art the pages use.
    StringBuilder css = new StringBuilder();
    assets.text("design/tokens.css").ifPresent(t -> css.append(t).append('\n'));
    assets.text("design/fonts.css").ifPresent(t -> css.append(t).append('\n'));
    css.append(STYLE);
    Files.writeString(folder.resolve("style.css"), css, StandardCharsets.UTF_8);
    for (String name : assets.under("design/fonts/")) {
      if (name.endsWith(".woff2")) {
        Optional<byte[]> bytes = assets.bytes(name);
        if (bytes.isPresent()) {
          Files.write(
              folder.resolve("fonts").resolve(name.substring("design/fonts/".length())),
              bytes.get());
        }
      }
    }
    for (String art :
        List.of(
            "trophy",
            "hourglass",
            "egg",
            "figure-gold",
            "figure-diamond",
            "figure-iron",
            "figure-netherite")) {
      Optional<byte[]> bytes = assets.bytes("design/art/" + art + ".svg");
      if (bytes.isPresent()) {
        Files.write(folder.resolve("art").resolve(art + ".svg"), bytes.get());
      }
    }
    int pages = 1;
    Files.writeString(
        folder.resolve("index.html"),
        index(figures, gallery, serverName, now),
        StandardCharsets.UTF_8);
    for (SeasonFigures.PlayerFigures p : figures.players()) {
      Optional<ArchiveView> archive =
          open(p)
              ? Routes.await(api.archive(season, p.player().id())).flatMap(a -> a)
              : Optional.empty();
      Files.writeString(
          folder.resolve("players").resolve(p.player().id() + ".html"),
          playerPage(figures, p, archive, serverName),
          StandardCharsets.UTF_8);
      pages++;
    }
    Path zip = out.resolve("yearbook-s" + season + ".zip");
    try (OutputStream file = Files.newOutputStream(zip);
        ZipOutputStream z = new ZipOutputStream(file);
        Stream<Path> walk = Files.walk(folder)) {
      for (Path p : walk.filter(Files::isRegularFile).sorted().toList()) {
        z.putNextEntry(
            new ZipEntry(
                "yearbook-s" + season + "/" + folder.relativize(p).toString().replace('\\', '/')));
        z.write(Files.readAllBytes(p));
        z.closeEntry();
      }
    }
    return Optional.of(new Written(folder, zip, pages));
  }

  /** Whether a player's figures and gear are in the yearbook: unless they keep them private. */
  static boolean open(SeasonFigures.PlayerFigures p) {
    return !p.recapHidden() && !p.leaderboardHidden() && !p.imported();
  }

  // The season's page

  static String index(
      SeasonFigures s, Optional<GalleryView> gallery, String serverName, Instant now) {
    String number = Integer.toString(s.season());
    StringBuilder b = new StringBuilder();
    head(b, "Season " + number + " yearbook · " + serverName, "");
    long days = Math.max(1, Duration.between(s.firstSeen(), s.lastSeen()).toDays() + 1);
    b.append("<header class=\"hero\"><img class=\"hero-art\" src=\"art/hourglass.svg\" alt=\"\">")
        .append("<div><p class=\"eyebrow\">")
        .append(esc(serverName))
        .append("</p>")
        .append("<h1>Season ")
        .append(number)
        .append(" yearbook</h1>")
        .append("<p class=\"lede\">")
        .append(day(s.firstSeen()))
        .append(" to ")
        .append(day(s.lastSeen()))
        .append("</p></div></header>\n<main>\n");
    b.append(
        "<section aria-labelledby=\"glance\"><h2 id=\"glance\">At a glance</h2><ul class=\"tiles\">");
    tile(b, Integer.toString(s.players().size()), "players");
    tile(b, group(days), days == 1 ? "day" : "days");
    tile(b, hours(s.totals().getOrDefault("play-time", 0L)), "played together");
    tile(b, blocks(s.totals().getOrDefault("travelled", 0L)), "travelled");
    tile(b, group(s.totals().getOrDefault("diamonds", 0L)), "diamonds mined");
    tile(b, Integer.toString(s.firsts().size()), "season firsts");
    b.append("</ul>");
    s.slayer()
        .ifPresent(slayer -> {
          b.append("<p class=\"dragon\"><img src=\"art/egg.svg\" alt=\"\"> The ender dragon fell");
          s.dragonAt()
              .ifPresent(at ->
                  b.append(" on day ")
                      .append(Math.max(1, Duration.between(s.firstSeen(), at).toDays() + 1)));
          b.append(" to ").append(link(s, slayer)).append(".</p>");
        });
    b.append("</section>\n");

    if (!s.awards().isEmpty()) {
      b.append(
          "<section aria-labelledby=\"awards\"><h2 id=\"awards\">Awards</h2><ul class=\"awards\">");
      for (SeasonFigures.Award a : s.awards()) {
        b.append("<li><img src=\"art/trophy.svg\" alt=\"\"><h3>")
            .append(esc(awardName(a.id())))
            .append("</h3><p>");
        List<String> names = new ArrayList<>();
        a.winners().forEach(w -> names.add(link(s, w)));
        b.append(String.join(", ", names)).append("</p></li>");
      }
      b.append("</ul></section>\n");
    }

    if (!s.firsts().isEmpty()) {
      b.append(
          "<section aria-labelledby=\"firsts\"><h2 id=\"firsts\">The season in firsts</h2><ol class=\"timeline\">");
      s.firsts().stream()
          .sorted(Comparator.comparing(FirstClaim::at))
          .forEach(f ->
              b.append("<li><span class=\"when\">Day ")
                  .append(Math.max(1, Duration.between(s.firstSeen(), f.at()).toDays() + 1))
                  .append("</span> ")
                  .append(link(s, f.player()))
                  .append(' ')
                  .append(esc(firstWords(f.key(), f.label())))
                  .append("</li>"));
      b.append("</ol></section>\n");
    }

    List<SeasonFigures.PlayerFigures> open = s.players().stream().filter(Yearbook::open).toList();
    if (!open.isEmpty()) {
      b.append(
          "<section aria-labelledby=\"tops\"><h2 id=\"tops\">Top of the season</h2><div class=\"boards\">");
      for (String key :
          List.of("play-time", "travelled", "diamonds", "mob-kills", "placed", "advancements")) {
        List<SeasonFigures.PlayerFigures> top =
            open.stream()
                .filter(p -> p.figure(key) > 0)
                .sorted(Comparator.comparingLong((SeasonFigures.PlayerFigures p) -> -p.figure(key)))
                .limit(5)
                .toList();
        if (top.isEmpty()) {
          continue;
        }
        long best = top.getFirst().figure(key);
        b.append("<figure class=\"board\"><figcaption>")
            .append(esc(SHOWN.getOrDefault(key, key)))
            .append("</figcaption><ol>");
        for (SeasonFigures.PlayerFigures p : top) {
          b.append("<li><span class=\"who\">").append(link(s, p.player())).append("</span>");
          bar(b, p.figure(key), best);
          b.append("<span class=\"value\">")
              .append(esc(value(key, p.figure(key))))
              .append("</span></li>");
        }
        b.append("</ol></figure>");
      }
      b.append("</div></section>\n");
    }

    b.append("<section aria-labelledby=\"hall\"><h2 id=\"hall\">The Hall of Fame</h2>");
    List<GalleryView.CellView> cells = gallery.map(GalleryView::cells).orElse(List.of());
    if (cells.isEmpty()) {
      b.append("<p>This season has no cells on record.</p>");
    } else {
      b.append("<ul class=\"cells\">");
      String[] armour = {"figure-diamond", "figure-gold", "figure-iron", "figure-netherite"};
      int i = 0;
      for (GalleryView.CellView c : cells) {
        b.append("<li><img src=\"art/")
            .append(armour[i++ % armour.length])
            .append(".svg\" alt=\"\"><span class=\"cell\">")
            .append(esc(c.gallery()))
            .append(" / ")
            .append(esc(c.cell()))
            .append("</span>");
        if (c.owner().isPresent()) {
          b.append("<span class=\"owner\">").append(link(s, c.owner().get())).append("</span>");
        } else {
          b.append("<span class=\"owner empty\">Free</span>");
        }
        if (!c.awards().isEmpty()) {
          b.append("<span class=\"badge\">")
              .append(c.awards().size())
              .append(c.awards().size() == 1 ? " award" : " awards")
              .append("</span>");
        }
        b.append("</li>");
      }
      b.append("</ul>");
    }
    b.append("</section>\n");

    b.append(
        "<section aria-labelledby=\"everyone\"><h2 id=\"everyone\">Everyone who played</h2><ul class=\"names\">");
    for (SeasonFigures.PlayerFigures p : s.players()) {
      b.append("<li>").append(link(s, p.player())).append("</li>");
    }
    b.append("</ul></section>\n</main>\n");
    foot(b, now);
    return b.toString();
  }

  // A player's page

  static String playerPage(
      SeasonFigures s,
      SeasonFigures.PlayerFigures p,
      Optional<ArchiveView> archive,
      String serverName) {
    StringBuilder b = new StringBuilder();
    head(b, p.player().name() + " · Season " + s.season() + " · " + serverName, "../");
    b.append(
            "<header class=\"hero small\"><img class=\"hero-art\" src=\"../art/figure-diamond.svg\" alt=\"\"><div>")
        .append("<p class=\"eyebrow\"><a href=\"../index.html\">Season ")
        .append(s.season())
        .append(" yearbook</a></p>")
        .append("<h1>")
        .append(esc(p.player().name()))
        .append("</h1>");
    p.cell()
        .ifPresent(c ->
            b.append("<p class=\"lede\">Cell ").append(esc(c.replace("/", " / "))).append("</p>"));
    b.append("</div></header>\n<main>\n");
    if (!p.awards().isEmpty() || !p.firsts().isEmpty()) {
      b.append(
          "<section aria-labelledby=\"honours\"><h2 id=\"honours\">Honours</h2><ul class=\"honours\">");
      for (String award : p.awards()) {
        b.append("<li class=\"award\"><img src=\"../art/trophy.svg\" alt=\"\">")
            .append(esc(awardName(award)))
            .append("</li>");
      }
      for (var f : p.firsts()) {
        b.append("<li>First to ")
            .append(
                esc(
                    firstWords(f.key(), f.label())
                        .replaceFirst("^reached ", "reach ")
                        .replaceFirst("^slew ", "slay ")
                        .replaceFirst("^found ", "find ")
                        .replaceFirst("^completed ", "complete ")))
            .append(", day ")
            .append(Math.max(1, Duration.between(s.firstSeen(), f.at()).toDays() + 1))
            .append("</li>");
      }
      b.append("</ul></section>\n");
    }
    if (open(p)) {
      b.append(
          "<section aria-labelledby=\"figures\"><h2 id=\"figures\">The season in figures</h2><dl class=\"figures\">");
      for (Map.Entry<String, String> shown : SHOWN.entrySet()) {
        String key = shown.getKey();
        long mine = p.figure(key);
        long best =
            s.players().stream()
                .filter(Yearbook::open)
                .mapToLong(o -> o.figure(key))
                .max()
                .orElse(0);
        b.append("<div><dt>")
            .append(esc(shown.getValue()))
            .append("</dt><dd><span class=\"value\">")
            .append(esc(value(key, mine)))
            .append("</span>");
        Integer rank = p.ranks().get(key);
        if (rank != null && s.ranked() > 1) {
          b.append("<span class=\"rank\">")
              .append(ordinal(rank))
              .append(" of ")
              .append(s.ranked())
              .append("</span>");
        }
        bar(b, mine, best);
        b.append("</dd></div>");
      }
      b.append("</dl></section>\n");
      archive.ifPresent(a -> {
        if (a.items().isEmpty()) {
          return;
        }
        b.append(
            "<section aria-labelledby=\"gear\"><h2 id=\"gear\">What they ended the season with</h2><ul class=\"gear\">");
        for (ArchiveView.ItemView item : a.items()) {
          b.append("<li><span class=\"count\">")
              .append(item.count())
              .append("×</span> ")
              .append(esc(item.name().orElse(itemName(item.id()))));
          if (!item.enchantments().isEmpty()) {
            List<String> en = new ArrayList<>();
            item.enchantments().forEach(e -> en.add(itemName(e.id()) + " " + roman(e.level())));
            b.append("<span class=\"enchants\">")
                .append(esc(String.join(", ", en)))
                .append("</span>");
          }
          b.append("</li>");
        }
        b.append("</ul></section>\n");
      });
    } else if (!p.imported()) {
      b.append("<p class=\"private\">")
          .append(esc(p.player().name()))
          .append(" keeps their figures private.</p>\n");
    } else {
      b.append(
          "<p class=\"private\">This cell comes from before Seasons, so its figures aren't known.</p>\n");
    }
    b.append("</main>\n");
    foot(b, s.written());
    return b.toString();
  }

  // Pieces

  private static void head(StringBuilder b, String title, String up) {
    b.append("<!doctype html>\n<html lang=\"en\">\n<head>\n<meta charset=\"utf-8\">\n")
        .append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n")
        .append("<meta name=\"generator\" content=\"Seasons\">\n")
        .append("<title>")
        .append(esc(title))
        .append("</title>\n")
        .append("<link rel=\"stylesheet\" href=\"")
        .append(up)
        .append("style.css\">\n</head>\n<body>\n");
  }

  private static void foot(StringBuilder b, Instant at) {
    b.append("<footer><p>Written by Seasons on ")
        .append(day(at))
        .append(".</p></footer>\n</body>\n</html>\n");
  }

  private static void tile(StringBuilder b, String value, String label) {
    b.append("<li><span class=\"tile-value\">")
        .append(esc(value))
        .append("</span><span class=\"tile-label\">")
        .append(esc(label))
        .append("</span></li>");
  }

  /** A bar as SVG, so no style is written inline. */
  private static void bar(StringBuilder b, long value, long best) {
    double share = best <= 0 ? 0 : Math.max(0.02, (double) value / best);
    b.append(
            "<svg class=\"bar\" viewBox=\"0 0 100 6\" preserveAspectRatio=\"none\" aria-hidden=\"true\">")
        .append("<rect class=\"track\" width=\"100\" height=\"6\" rx=\"3\"/>")
        .append("<rect class=\"fill\" width=\"")
        .append(String.format(Locale.ROOT, "%.1f", share * 100))
        .append("\" height=\"6\" rx=\"3\"/></svg>");
  }

  private static String link(SeasonFigures s, PlayerName who) {
    boolean played = s.player(who.id()).isPresent();
    return played
        ? "<a href=\"players/" + who.id() + ".html\">" + esc(who.name()) + "</a>"
        : esc(who.name());
  }

  static String value(String key, long v) {
    return switch (key) {
      case "play-time" -> hours(v);
      case "travelled", "furthest" -> blocks(v);
      default -> group(v);
    };
  }

  private static String hours(long seconds) {
    long h = seconds / 3600;
    return h > 0 ? group(h) + (h == 1 ? " hour" : " hours") : (seconds / 60) + " min";
  }

  private static String blocks(long n) {
    return group(n) + " blocks";
  }

  private static String group(long n) {
    return String.format(Locale.ROOT, "%,d", n);
  }

  private static String day(Instant at) {
    return DAY.format(LocalDate.ofInstant(at, ZoneId.systemDefault()));
  }

  static String ordinal(int n) {
    int tens = n % 100;
    String suffix =
        tens >= 11 && tens <= 13
            ? "th"
            : switch (n % 10) {
              case 1 -> "st";
              case 2 -> "nd";
              case 3 -> "rd";
              default -> "th";
            };
    return n + suffix;
  }

  private static String roman(int n) {
    String[] r = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
    return n >= 0 && n < r.length ? r[n] : Integer.toString(n);
  }

  /** An id as words: minecraft:diamond_sword is Diamond Sword. */
  static String itemName(String id) {
    String bare = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
    StringBuilder out = new StringBuilder();
    for (String word : java.util.regex.Pattern.compile("_").splitAsStream(bare).toList()) {
      if (!word.isEmpty()) {
        out.append(out.isEmpty() ? "" : " ")
            .append(Character.toUpperCase(word.charAt(0)))
            .append(word.substring(1));
      }
    }
    return out.toString();
  }

  private static String awardName(String id) {
    return switch (id) {
      case "most-deaths" -> "Most deaths";
      case "furthest-travelled" -> "Furthest travelled";
      case "most-dedicated" -> "Most dedicated";
      case "deepest-pockets" -> "Deepest pockets";
      case "dragon-slayer" -> "Dragon slayer";
      case "furthest-builder" -> "Furthest builder";
      case "most-advancements" -> "Most advancements";
      default -> itemName(id.replace('-', '_'));
    };
  }

  private static String firstWords(String key, String label) {
    if (key.equals("nether")) {
      return "reached the Nether";
    }
    if (key.equals("end")) {
      return "reached the End";
    }
    if (key.equals("dragon")) {
      return "slew the ender dragon";
    }
    if (key.startsWith("item:")) {
      return "found " + label;
    }
    return "completed " + label;
  }

  static String esc(String text) {
    StringBuilder out = new StringBuilder(text.length());
    for (int i = 0; i < text.length(); i++) {
      char c = text.charAt(i);
      switch (c) {
        case '<' -> out.append("&lt;");
        case '>' -> out.append("&gt;");
        case '&' -> out.append("&amp;");
        case '"' -> out.append("&quot;");
        case '\'' -> out.append("&#39;");
        default -> out.append(c);
      }
    }
    return out.toString();
  }

  /** The yearbook's own look, over the shared tokens. */
  static final String STYLE =
      """
      /* The yearbook (M12) */
      *, *::before, *::after { box-sizing: border-box; }
      body { margin: 0; background: var(--bg); color: var(--text); font-family: var(--font-body); line-height: 1.55; }
      a { color: var(--link, var(--gold)); }
      main, footer { max-width: 68rem; margin: 0 auto; padding: 0 1rem; }
      h1, h2, h3 { font-family: var(--font-pixel); font-weight: 600; line-height: 1.15; }
      h2 { font-size: 1.6rem; margin: 2.5rem 0 1rem; }
      .hero { display: flex; gap: 1.5rem; align-items: center; padding: 3rem 1rem 2rem; max-width: 68rem; margin: 0 auto; }
      .hero.small { padding-top: 2rem; }
      .hero-art { width: 6rem; height: 6rem; flex: none; }
      .hero h1 { font-size: clamp(2rem, 6vw, 3.5rem); margin: 0.2rem 0; }
      .eyebrow { margin: 0; color: var(--text-2); text-transform: uppercase; letter-spacing: 0.12em; font-size: 0.8rem; }
      .lede { margin: 0; color: var(--text-2); font-size: 1.1rem; }
      .tiles { list-style: none; padding: 0; margin: 0; display: grid; grid-template-columns: repeat(auto-fit, minmax(10rem, 1fr)); gap: 0.75rem; }
      .tiles li, .awards li, .board, .cells li, .figures > div { background: var(--surface); border: 1px solid var(--border); border-radius: 12px; padding: 1rem; }
      .tile-value { display: block; font-family: var(--font-pixel); font-size: 1.8rem; color: var(--accent); }
      .tile-label { color: var(--text-2); }
      .dragon { display: flex; gap: 0.75rem; align-items: center; font-size: 1.1rem; }
      .dragon img { width: 2.5rem; height: 2.5rem; }
      .awards { list-style: none; padding: 0; display: grid; grid-template-columns: repeat(auto-fill, minmax(14rem, 1fr)); gap: 0.75rem; }
      .awards img { width: 2.5rem; height: 2.5rem; }
      .awards h3 { margin: 0.4rem 0 0.2rem; font-size: 1.1rem; }
      .awards p { margin: 0; }
      .timeline { list-style: none; padding: 0 0 0 1rem; border-left: 3px solid var(--border); }
      .timeline li { margin: 0 0 0.6rem; }
      .when { display: inline-block; min-width: 4.5rem; color: var(--accent); font-family: var(--font-mono); }
      .boards { display: grid; grid-template-columns: repeat(auto-fill, minmax(19rem, 1fr)); gap: 0.75rem; }
      .board { margin: 0; }
      .board figcaption { font-weight: 700; margin-bottom: 0.5rem; }
      .board ol { list-style: none; padding: 0; margin: 0; counter-reset: place; }
      .board li { display: grid; grid-template-columns: 7rem 1fr auto; gap: 0.5rem; align-items: center; margin: 0.25rem 0; }
      .who { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
      .value { font-family: var(--font-mono); }
      .bar { width: 100%; height: 0.5rem; }
      .bar .track { fill: var(--border); }
      .bar .fill { fill: var(--accent); }
      .cells { list-style: none; padding: 0; display: grid; grid-template-columns: repeat(auto-fill, minmax(9rem, 1fr)); gap: 0.75rem; }
      .cells li { display: flex; flex-direction: column; align-items: center; text-align: center; gap: 0.25rem; }
      .cells img { width: 3rem; height: 3rem; }
      .cell { font-family: var(--font-mono); font-size: 0.8rem; color: var(--text-2); }
      .owner.empty { color: var(--text-2); }
      .badge { font-size: 0.75rem; border: 1px solid var(--accent); color: var(--accent); border-radius: 999px; padding: 0 0.5rem; }
      .names { columns: 12rem; padding-left: 1.2rem; }
      .honours { list-style: none; padding: 0; display: flex; flex-wrap: wrap; gap: 0.5rem; }
      .honours li { border: 1px solid var(--border); border-radius: 999px; padding: 0.25rem 0.9rem; display: flex; gap: 0.4rem; align-items: center; }
      .honours img { width: 1.25rem; height: 1.25rem; }
      .figures { display: grid; grid-template-columns: repeat(auto-fill, minmax(15rem, 1fr)); gap: 0.75rem; margin: 0; }
      .figures dt { color: var(--text-2); }
      .figures dd { margin: 0; display: flex; flex-wrap: wrap; gap: 0.25rem 0.75rem; align-items: baseline; }
      .figures .value { font-size: 1.4rem; }
      .rank { color: var(--accent); }
      .gear { columns: 18rem; padding-left: 1.2rem; }
      .count { font-family: var(--font-mono); color: var(--text-2); }
      .enchants { display: block; color: var(--text-2); font-size: 0.85rem; }
      .private { color: var(--text-2); font-style: italic; }
      footer { color: var(--text-2); padding: 3rem 1rem; }
      """;
}
