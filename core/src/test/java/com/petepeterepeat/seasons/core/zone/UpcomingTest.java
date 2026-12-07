// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.zone;

import static org.assertj.core.api.Assertions.assertThat;

import com.petepeterepeat.seasons.core.config.ConfigLoader;
import com.petepeterepeat.seasons.core.config.SeasonFile;
import com.petepeterepeat.seasons.core.config.SeasonsConfig;
import com.petepeterepeat.seasons.core.season.Decorating;
import com.petepeterepeat.seasons.core.season.SeasonState;
import com.petepeterepeat.seasons.core.season.Stage;
import com.petepeterepeat.seasons.core.season.ZoneState;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** What's coming (1.8.0): each kind of moment, said the way the game and the dashboard say it. */
class UpcomingTest {
  private static final Instant LAUNCH = Instant.parse("2026-11-21T08:00:00Z");
  private static final Instant NOW = LAUNCH.plus(Duration.ofDays(14));

  private static final Zone END =
      new Zone(
          "end",
          "minecraft:the_end",
          new ZoneShape.YAbove(-64),
          ZoneMode.BLOCK,
          new UnlockCondition.At(
              ZonedDateTime.of(2026, 12, 5, 20, 0, 0, 0, ZoneOffset.ofHours(11))),
          ZoneMode.OFF,
          List.of(),
          Optional.empty());

  private static final Zone OLD =
      Zone.drawn("old-world", "minecraft:overworld", new ZoneShape.YAbove(-64));

  /** The bundled config with the window opening as given, rebuilt component by component. */
  private static SeasonsConfig config(SeasonsConfig.DecoratingOpens opens) {
    SeasonsConfig c = ConfigLoader.defaults().config();
    SeasonsConfig.Decorating d = c.decorating();
    SeasonsConfig.Decorating next =
        new SeasonsConfig.Decorating(
            opens,
            d.opensBefore(),
            d.lateCells(),
            d.finalStarts(),
            d.finalBefore(),
            d.lockAtEnd(),
            d.afterArchive());
    try {
      var components = SeasonsConfig.class.getRecordComponents();
      Object[] values = new Object[components.length];
      Class<?>[] types = new Class<?>[components.length];
      for (int i = 0; i < components.length; i++) {
        types[i] = components[i].getType();
        values[i] =
            components[i].getType() == SeasonsConfig.Decorating.class
                ? next
                : components[i].getAccessor().invoke(c);
      }
      return SeasonsConfig.class.getDeclaredConstructor(types).newInstance(values);
    } catch (ReflectiveOperationException e) {
      throw new IllegalStateException(e);
    }
  }

  private static UnlockCondition.Facts facts(SeasonState s) {
    return new UnlockCondition.Facts(
        NOW,
        s.launchedAt(),
        s.homecomingAt().isPresent(),
        s.zones().dragonKilled(),
        s.zones().dragonKilledAt(),
        s.zones().reachedEnd().size());
  }

  private static List<Upcoming.Moment> of(
      SeasonState s, UnlockCondition homecoming, SeasonsConfig.DecoratingOpens opens) {
    SeasonFile file =
        new SeasonFile(
            3,
            Optional.empty(),
            Optional.empty(),
            Map.of("end", END, "old-world", OLD),
            homecoming);
    List<ZoneMap.Live> zones =
        List.of(
            new ZoneMap.Live(END, ZoneMode.BLOCK, true),
            new ZoneMap.Live(OLD, ZoneMode.BLOCK, true));
    return Upcoming.of(s, Optional.of(file), config(opens), zones, facts(s));
  }

  private static Upcoming.Moment kind(
      List<Upcoming.Moment> moments, Upcoming.Kind kind, String target) {
    return moments.stream()
        .filter(m -> m.kind() == kind && m.target().equals(target))
        .findFirst()
        .orElseThrow();
  }

  private static SeasonState frontier() {
    return SeasonState.start(3, Stage.FRONTIER, Optional.of(LAUNCH)).withLaunchApplied();
  }

  @Test
  void homecomingAfterTheDragonWaitsForItThenCountsDown() {
    UnlockCondition wait = new UnlockCondition.DragonKilled(Duration.ofMinutes(15));
    Upcoming.Moment before =
        kind(
            of(frontier(), wait, SeasonsConfig.DecoratingOpens.HOMECOMING),
            Upcoming.Kind.HOMECOMING,
            "homecoming");
    assertThat(before.when()).isEqualTo(Upcoming.When.DRAGON);
    assertThat(before.after()).contains(Duration.ofMinutes(15));

    Instant kill = NOW.minus(Duration.ofMinutes(5));
    SeasonState killed = frontier().withZones(ZoneState.NONE.withDragonKilled(kill));
    Upcoming.Moment after =
        kind(
            of(killed, wait, SeasonsConfig.DecoratingOpens.HOMECOMING),
            Upcoming.Kind.HOMECOMING,
            "homecoming");
    assertThat(after.when()).isEqualTo(Upcoming.When.AT);
    assertThat(after.at()).contains(kill.plus(Duration.ofMinutes(15)));
    assertThat(after.from()).contains(kill);
  }

  @Test
  void zonesSayWhenTheyOpenAndACountdownBeatsTheirCondition() {
    List<Upcoming.Moment> moments =
        of(frontier(), new UnlockCondition.Manual(), SeasonsConfig.DecoratingOpens.BEFORE_END);
    Upcoming.Moment end = kind(moments, Upcoming.Kind.ZONE, "end");
    assertThat(end.when()).isEqualTo(Upcoming.When.AT);
    assertThat(end.name()).isEqualTo("end");
    assertThat(end.dimension()).contains("minecraft:the_end");
    assertThat(kind(moments, Upcoming.Kind.ZONE, "old-world").when())
        .isEqualTo(Upcoming.When.HOMECOMING);
    assertThat(kind(moments, Upcoming.Kind.HOMECOMING, "homecoming").when())
        .isEqualTo(Upcoming.When.MANUAL);

    SeasonState counting =
        frontier()
            .withZones(
                ZoneState.NONE.withCountdown(
                    "end", new ZoneState.Countdown(NOW, NOW.plus(Duration.ofSeconds(10)))));
    Upcoming.Moment soon =
        kind(
            of(counting, new UnlockCondition.Manual(), SeasonsConfig.DecoratingOpens.BEFORE_END),
            Upcoming.Kind.ZONE,
            "end");
    assertThat(soon.when()).isEqualTo(Upcoming.When.COUNTDOWN);
    assertThat(soon.at()).contains(NOW.plus(Duration.ofSeconds(10)));
    // Soonest first: the countdown leads.
    assertThat(
            Upcoming.soonestFirst(
                    of(
                        counting,
                        new UnlockCondition.Manual(),
                        SeasonsConfig.DecoratingOpens.BEFORE_END))
                .getFirst())
        .isEqualTo(soon);
  }

  @Test
  void theDecoratingWindowSaysWhenItOpens() {
    SeasonState s = frontier();
    assertThat(
            kind(
                    of(s, new UnlockCondition.Manual(), SeasonsConfig.DecoratingOpens.HOMECOMING),
                    Upcoming.Kind.DECORATING,
                    "decorating")
                .when())
        .isEqualTo(Upcoming.When.HOMECOMING);
    assertThat(
            kind(
                    of(s, new UnlockCondition.Manual(), SeasonsConfig.DecoratingOpens.MANUAL),
                    Upcoming.Kind.DECORATING,
                    "decorating")
                .when())
        .isEqualTo(Upcoming.When.MANUAL);
    Upcoming.Moment beforeEnd =
        kind(
            of(s, new UnlockCondition.Manual(), SeasonsConfig.DecoratingOpens.BEFORE_END),
            Upcoming.Kind.DECORATING,
            "decorating");
    assertThat(beforeEnd.when()).isEqualTo(Upcoming.When.BEFORE_END);
    assertThat(beforeEnd.after()).contains(Duration.ofDays(7));

    ZonedDateTime end = NOW.plus(Duration.ofDays(10)).atZone(ZoneOffset.UTC);
    SeasonState planned = s.withPlannedEnd(Optional.of(end), NOW);
    Upcoming.Moment dated =
        kind(
            of(planned, new UnlockCondition.Manual(), SeasonsConfig.DecoratingOpens.BEFORE_END),
            Upcoming.Kind.DECORATING,
            "decorating");
    assertThat(dated.at()).contains(end.toInstant().minus(Duration.ofDays(7)));
    assertThat(
            kind(
                    of(
                        planned,
                        new UnlockCondition.Manual(),
                        SeasonsConfig.DecoratingOpens.BEFORE_END),
                    Upcoming.Kind.END,
                    "end")
                .at())
        .contains(end.toInstant());

    SeasonState open = s.withDecorating(Decorating.NONE.opened(NOW));
    assertThat(
            kind(
                    of(
                        open,
                        new UnlockCondition.Manual(),
                        SeasonsConfig.DecoratingOpens.HOMECOMING),
                    Upcoming.Kind.DECORATING,
                    "decorating")
                .when())
        .isEqualTo(Upcoming.When.OPEN);
    assertThat(
            kind(
                    of(s, new UnlockCondition.Manual(), SeasonsConfig.DecoratingOpens.BEFORE_END),
                    Upcoming.Kind.END,
                    "end")
                .when())
        .isEqualTo(Upcoming.When.NONE);
  }
}
