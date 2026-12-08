// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.announce;

import com.petepeterepeat.seasons.core.config.ConfigHolder;
import com.petepeterepeat.seasons.core.config.SeasonsConfig;
import com.petepeterepeat.seasons.core.config.ZonedTimes;
import com.petepeterepeat.seasons.core.log.SeasonsLog;
import com.petepeterepeat.seasons.core.message.Message;
import com.petepeterepeat.seasons.core.message.Messages;
import com.petepeterepeat.seasons.core.port.ScheduledTask;
import com.petepeterepeat.seasons.core.port.Scheduler;
import com.petepeterepeat.seasons.core.season.HumanTime;
import com.petepeterepeat.seasons.core.store.AtomicFiles;
import com.petepeterepeat.seasons.core.store.SerialWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/**
 * Scheduled announcements (M13): the season-end reminders generalised to any message. Each in
 * config.yml's {@code announcements} goes out in chat (and on Discord if it says so) at its time,
 * again every {@code repeat} after, with reminders {@code before} each time. What went out is kept
 * in {@code data/announced.txt}, so a restart doesn't send anything twice; a time missed while the
 * server was down is skipped, not sent late.
 */
public final class Announcements {
  private static final Logger LOG = SeasonsLog.get();

  /** How late an announcement may still go out, as when the server lagged. */
  static final Duration GRACE = Duration.ofMinutes(2);

  private final Scheduler scheduler;
  private final ConfigHolder config;
  private final Announcer announcer;
  private final SerialWriter writer;
  private final Clock clock;
  private final Path file;
  private final Set<String> sent = new LinkedHashSet<>();
  private @Nullable ScheduledTask task;

  public Announcements(
      Scheduler scheduler,
      ConfigHolder config,
      Announcer announcer,
      SerialWriter writer,
      Clock clock,
      Path data) {
    this.scheduler = scheduler;
    this.config = config;
    this.announcer = announcer;
    this.writer = writer;
    this.clock = clock;
    this.file = data.resolve("announced.txt");
  }

  public void start() {
    try {
      if (Files.exists(file)) {
        sent.addAll(Files.readAllLines(file, StandardCharsets.UTF_8));
      }
    } catch (IOException e) {
      LOG.warn("Can't read {}: {}", file, e.getMessage());
    }
    task = scheduler.runGlobalRepeating(Duration.ofSeconds(5), this::tick);
  }

  public void stop() {
    if (task != null) {
      task.cancel();
      task = null;
    }
  }

  /** What is due now: each announcement's time, or a reminder before it, within the grace. */
  record Due(String id, Instant at, Duration before, SeasonsConfig.Announcement announcement) {
    String key() {
      return id + "@" + at + "@" + before;
    }
  }

  void tick() {
    Instant now = clock.instant();
    List<Due> due = due(config.get().config().announcements(), now);
    boolean changed = false;
    for (Due d : due) {
      if (sent.add(d.key())) {
        changed = true;
        say(d);
      }
    }
    if (changed) {
      while (sent.size() > 500) {
        sent.remove(sent.iterator().next());
      }
      byte[] bytes = String.join("\n", sent).getBytes(StandardCharsets.UTF_8);
      var _ =
          writer.submit(() -> {
            Files.createDirectories(file.getParent());
            AtomicFiles.write(file, bytes);
            return Boolean.TRUE;
          });
    }
  }

  /** Everything due at {@code now}. */
  static List<Due> due(Map<String, SeasonsConfig.Announcement> all, Instant now) {
    List<Due> out = new ArrayList<>();
    for (Map.Entry<String, SeasonsConfig.Announcement> entry : all.entrySet()) {
      SeasonsConfig.Announcement a = entry.getValue();
      Optional<ZonedDateTime> first = first(a);
      if (first.isEmpty()) {
        continue;
      }
      List<Duration> offsets = new ArrayList<>(a.before());
      offsets.add(Duration.ZERO);
      for (Duration before : offsets) {
        Optional<Instant> next = occurrence(first.get().toInstant(), a.repeat(), now.plus(before));
        if (next.isEmpty()) {
          continue;
        }
        Instant at = next.get();
        Instant fires = at.minus(before);
        if (!now.isBefore(fires) && now.isBefore(fires.plus(GRACE))) {
          out.add(new Due(entry.getKey(), at, before, a));
        }
      }
    }
    return out;
  }

  /** The occurrence at or just before {@code reference}, if any has come. */
  static Optional<Instant> occurrence(Instant first, Duration repeat, Instant reference) {
    if (reference.isBefore(first)) {
      return Optional.empty();
    }
    if (repeat.isZero() || repeat.isNegative()) {
      return Optional.of(first);
    }
    long steps = Duration.between(first, reference).toMillis() / repeat.toMillis();
    return Optional.of(first.plus(repeat.multipliedBy(steps)));
  }

  private static Optional<ZonedDateTime> first(SeasonsConfig.Announcement a) {
    try {
      return Optional.of(ZonedTimes.parse(a.at()));
    } catch (IllegalArgumentException e) {
      return Optional.empty();
    }
  }

  private void say(Due d) {
    Messages m = config.get().messages();
    String text = d.announcement().text();
    Message line =
        d.before().isZero()
            ? m.get("announcement.now", "text", text)
            : m.get(
                "announcement.reminder",
                "text",
                text,
                "left",
                HumanTime.duration(m, d.before()),
                "time",
                HumanTime.time(d.at().atZone(java.time.ZoneId.systemDefault())));
    announcer.broadcast(List.of(line));
    if (d.announcement().discord()) {
      announcer.discord(List.of(line));
    }
  }
}
