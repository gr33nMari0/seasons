// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.setup;

import com.petepeterepeat.seasons.core.config.ConfigProblem;
import com.petepeterepeat.seasons.core.config.ConfigSnapshot;
import com.petepeterepeat.seasons.core.config.SeasonFile;
import com.petepeterepeat.seasons.core.hall.Cell;
import com.petepeterepeat.seasons.core.hall.Gallery;
import com.petepeterepeat.seasons.core.hall.Museum;
import com.petepeterepeat.seasons.core.message.Message;
import com.petepeterepeat.seasons.core.message.Messages;
import com.petepeterepeat.seasons.core.season.SeasonState;
import com.petepeterepeat.seasons.core.zone.Zone;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Every setup check in one list (M11 plan, S5): what passes, what is worth a look and what must be
 * fixed before setup can finish, each with the command that fixes it.
 */
public final class SetupChecks {
  /** How a check came out. */
  public enum Level {
    PASS,
    WARN,
    FAIL
  }

  /**
   * One check.
   *
   * @param area what it is about: season, hall, museum, zones, spawn, files or integrations
   */
  public record Line(Level level, String area, Message message) {}

  /**
   * What the checks look at.
   *
   * @param hall what {@code /hof hall check} reports
   * @param map what BlueMap says, as {@code /season status} shows it
   * @param lacking how many settings and messages the files lack
   */
  public record Facts(
      ConfigSnapshot config,
      Optional<SeasonState> state,
      List<Message> hall,
      Optional<String> journalError,
      List<ConfigProblem> problems,
      boolean map,
      boolean web,
      int lacking,
      List<String> others) {
    public Facts {
      others = List.copyOf(others);
    }
  }

  private SetupChecks() {}

  public static List<Line> run(Facts facts) {
    List<Line> out = new ArrayList<>();
    Messages m = facts.config().messages();
    ConfigSnapshot config = facts.config();

    // Files
    if (facts.journalError().isPresent()) {
      out.add(fail("files", m.get("setup.check.journal", "error", facts.journalError().get())));
    }
    facts
        .problems()
        .forEach(p -> out.add(fail("files", m.get("setup.check.file", "what", p.describe(m)))));
    if (config.anyGalleryLeftOut()) {
      out.add(fail("files", m.get("setup.check.left-out")));
    }
    if (facts.lacking() > 0) {
      out.add(
          warn("files", m.get("setup.check.lacking", "count", Integer.toString(facts.lacking()))));
    }

    // Season
    if (facts.state().isEmpty()) {
      out.add(fail("season", m.get("setup.check.no-season")));
    } else {
      out.add(
          pass(
              "season",
              m.get(
                  "setup.check.season", "season", Integer.toString(facts.state().get().season()))));
    }
    int season = facts.state().map(SeasonState::season).orElse(0);

    // Hall
    if (facts.hall().isEmpty()) {
      out.add(pass("hall", m.get("setup.check.hall-clear")));
    }
    facts.hall().forEach(finding -> out.add(warn("hall", finding)));
    List<Gallery> galleries =
        config.allGalleries().stream()
            .filter(g -> g.kind() == Gallery.Kind.SEASON && g.season() == season)
            .toList();
    long cells = galleries.stream().mapToLong(g -> g.cells().size()).sum();
    if (season > 0 && cells == 0) {
      out.add(warn("hall", m.get("setup.check.no-cells", "season", Integer.toString(season))));
    } else if (cells > 0) {
      out.add(
          pass(
              "hall",
              m.get(
                  "setup.check.cells",
                  "count",
                  Long.toString(cells),
                  "season",
                  Integer.toString(season))));
      List<com.petepeterepeat.seasons.core.hall.AnchorType> wanted =
          config.config().cells().requiredAnchors();
      for (Gallery gallery : galleries) {
        for (Cell cell : gallery.cells()) {
          List<String> lacks =
              wanted.stream()
                  .filter(type -> cell.anchor(type).isEmpty())
                  .map(type -> type.id())
                  .toList();
          if (!lacks.isEmpty()) {
            out.add(
                warn(
                    "hall",
                    m.get(
                        "setup.check.anchors",
                        "cell",
                        gallery.id() + ":" + cell.id(),
                        "what",
                        String.join(", ", lacks),
                        "first",
                        lacks.getFirst())));
          }
        }
      }
    }

    // Museum
    boolean museum = config.allGalleries().stream().anyMatch(g -> g.kind() == Gallery.Kind.MUSEUM);
    if (museum && season > 0 && !Museum.hasEggPlinth(config.allGalleries(), season)) {
      out.add(warn("museum", m.get("setup.check.no-egg", "season", Integer.toString(season))));
    } else if (museum && season > 0) {
      out.add(pass("museum", m.get("setup.check.museum")));
    }

    // Zones and the next spawn
    Optional<SeasonFile> next = config.season(season + 1);
    Map<String, Zone> zones = next.map(SeasonFile::zones).orElse(Map.of());
    out.add(
        zones.isEmpty()
            ? warn("zones", m.get("setup.check.no-zones"))
            : pass("zones", m.get("setup.check.zones", "count", Integer.toString(zones.size()))));
    for (Zone zone : zones.values()) {
      next.flatMap(SeasonFile::spawn)
          .filter(zone::contains)
          .ifPresent(
              at -> out.add(fail("spawn", m.get("setup.check.spawn-in-zone", "zone", zone.id()))));
      next.map(SeasonFile::spawnCandidates)
          .orElse(Map.of())
          .forEach((name, at) -> {
            if (zone.contains(at)) {
              out.add(
                  fail(
                      "spawn",
                      m.get("setup.check.candidate-in-zone", "name", name, "zone", zone.id())));
            }
          });
    }
    boolean spawn =
        next.map(f -> f.spawn().isPresent() || !f.spawnCandidates().isEmpty()).orElse(false);
    out.add(
        spawn
            ? pass("spawn", m.get("setup.check.spawn"))
            : warn("spawn", m.get("setup.check.no-spawn")));

    // Integrations
    out.add(
        facts.map()
            ? pass("integrations", m.get("setup.check.map"))
            : warn("integrations", m.get("setup.check.no-map")));
    out.add(
        config.secrets().discordWebhook().isPresent()
            ? pass("integrations", m.get("setup.check.discord"))
            : warn("integrations", m.get("setup.check.no-discord")));
    if (facts.web()) {
      out.add(warn("integrations", m.get("setup.check.web")));
    }
    // Other plugins that need a setting beside Seasons (M15).
    for (String other : facts.others()) {
      String key = "setup.check.other." + other;
      if (m.has(key)) {
        out.add(warn("other plugins", m.get(key)));
      }
    }
    return out;
  }

  private static Line pass(String area, Message message) {
    return new Line(Level.PASS, area, message);
  }

  private static Line warn(String area, Message message) {
    return new Line(Level.WARN, area, message);
  }

  private static Line fail(String area, Message message) {
    return new Line(Level.FAIL, area, message);
  }
}
