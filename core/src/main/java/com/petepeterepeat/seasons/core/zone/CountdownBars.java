// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.zone;

import com.petepeterepeat.seasons.core.message.Message;
import com.petepeterepeat.seasons.core.port.PlayerRef;
import com.petepeterepeat.seasons.core.port.Players;
import com.petepeterepeat.seasons.core.port.ProgressBar;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * What everyone sees while an unlock counts down: a boss bar for each, and the last seconds as a
 * title. Server thread only.
 */
final class CountdownBars {
  /** From how many seconds before the unlock each second shows as a title. */
  static final int TITLE_SECONDS = 10;

  /**
   * An unlock coming.
   *
   * @param target the zone, group or {@code homecoming}
   * @param bar the bar's text, without the time left
   * @param from when the wait began, for the bar's fill
   */
  record Pending(String target, Instant from, Instant at, BarText bar) {}

  /** The bar's text, given the time left as players read it, such as 14:32. */
  interface BarText {
    Message with(String left);

    /** The line under a seconds title, such as "The end opens". */
    Message subtitle();
  }

  private final Players players;
  private final java.util.function.LongFunction<Message> second;
  private final Map<String, ProgressBar> bars = new HashMap<>();
  private final Map<String, Long> titled = new HashMap<>();

  /**
   * @param second a second left, as a title
   */
  CountdownBars(Players players, java.util.function.LongFunction<Message> second) {
    this.players = players;
    this.second = second;
  }

  /** Shows these unlocks, and takes down the bars of any no longer coming. */
  void show(List<Pending> pending, Instant now) {
    Set<String> live = pending.stream().map(Pending::target).collect(Collectors.toSet());
    bars.entrySet()
        .removeIf(bar -> {
          if (live.contains(bar.getKey())) {
            return false;
          }
          bar.getValue().hide();
          return true;
        });
    titled.keySet().retainAll(live);
    for (Pending each : pending) {
      Duration left = Duration.between(now, each.at());
      if (left.isNegative()) {
        left = Duration.ZERO;
      }
      long length = Duration.between(each.from(), each.at()).toMillis();
      float progress = length <= 0 ? 0f : Math.clamp((float) left.toMillis() / length, 0f, 1f);
      Message title = each.bar().with(com.petepeterepeat.seasons.core.season.HumanTime.clock(left));
      ProgressBar bar = bars.get(each.target());
      if (bar == null) {
        bars.put(each.target(), players.showProgressBar(title, progress));
      } else {
        bar.update(title, progress);
      }
      long seconds = (left.toMillis() + 999) / 1000;
      if (seconds >= 1
          && seconds <= TITLE_SECONDS
          && !Optional.ofNullable(titled.get(each.target())).equals(Optional.of(seconds))) {
        titled.put(each.target(), seconds);
        Message number = second.apply(seconds);
        for (PlayerRef player : players.online()) {
          players.alert(player.id(), number, each.bar().subtitle());
        }
      }
    }
  }

  /** Takes every bar down, as Seasons stops. */
  void clear() {
    bars.values().forEach(ProgressBar::hide);
    bars.clear();
    titled.clear();
  }
}
