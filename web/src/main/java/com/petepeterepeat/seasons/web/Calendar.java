// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.web;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * The events calendar (M13): web.yml's {@code events}, on the dashboard, as an {@code .ics} feed a
 * phone's calendar can follow, and as reminders before each start. Admins write the events; their
 * text is shown as plain text everywhere.
 */
final class Calendar {
  /** How long an event lasts when web.yml gives no end. */
  static final Duration DEFAULT_LENGTH = Duration.ofHours(1);

  /** How long after its end an event stays listed. */
  static final Duration KEPT = Duration.ofDays(1);

  /** How late a reminder may still go out. */
  static final Duration GRACE = Duration.ofMinutes(2);

  private static final DateTimeFormatter ICS =
      DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC);

  /** An event with its times read. */
  record Event(
      String id, String title, Instant start, Instant end, String text, List<Duration> remind) {}

  private final Set<String> reminded = new LinkedHashSet<>();

  private Calendar() {}

  static Calendar create() {
    return new Calendar();
  }

  /** web.yml's events with good times, soonest first; those with bad ones are left out. */
  static List<Event> events(List<WebSettings.Event> configured) {
    List<Event> out = new ArrayList<>();
    for (WebSettings.Event e : configured) {
      Optional<Instant> start = time(e.start());
      if (e.title() == null || e.title().isBlank() || start.isEmpty()) {
        continue;
      }
      Instant end =
          Optional.ofNullable(e.end())
              .flatMap(Calendar::time)
              .filter(t -> t.isAfter(start.get()))
              .orElse(start.get().plus(DEFAULT_LENGTH));
      out.add(
          new Event(
              id(e.title(), start.get()),
              e.title().strip(),
              start.get(),
              end,
              e.text() == null ? "" : e.text().strip(),
              e.remind()));
    }
    out.sort(java.util.Comparator.comparing(Event::start));
    return out;
  }

  static Optional<Instant> time(String text) {
    if (text == null || text.isBlank()) {
      return Optional.empty();
    }
    try {
      return Optional.of(OffsetDateTime.parse(text.strip()).toInstant());
    } catch (DateTimeParseException e) {
      try {
        return Optional.of(Instant.parse(text.strip()));
      } catch (DateTimeParseException again) {
        return Optional.empty();
      }
    }
  }

  private static String id(String title, Instant start) {
    try {
      byte[] hash =
          MessageDigest.getInstance("SHA-256")
              .digest((title + "@" + start).getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(hash, 0, 8);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  /** The events still to come or under way, for the dashboard. */
  static JsonObject json(List<Event> events, Instant now) {
    JsonArray list = new JsonArray();
    for (Event e : events) {
      if (e.end().plus(KEPT).isBefore(now)) {
        continue;
      }
      JsonObject o = new JsonObject();
      o.addProperty("id", e.id());
      o.addProperty("title", e.title());
      o.addProperty("start", e.start().toString());
      o.addProperty("end", e.end().toString());
      o.addProperty("text", e.text());
      list.add(o);
    }
    JsonObject o = new JsonObject();
    o.add("events", list);
    o.addProperty("ics", "/calendar.ics");
    return o;
  }

  /** The events as an iCalendar feed (RFC 5545). */
  static String ics(List<Event> events, String server, String host) {
    StringBuilder out = new StringBuilder();
    line(out, "BEGIN:VCALENDAR");
    line(out, "VERSION:2.0");
    line(out, "PRODID:-//Seasons//Seasons Web//EN");
    line(out, "CALSCALE:GREGORIAN");
    line(out, "X-WR-CALNAME:" + escape(server));
    for (Event e : events) {
      line(out, "BEGIN:VEVENT");
      line(out, "UID:" + e.id() + "@" + escape(host));
      line(out, "DTSTAMP:" + ICS.format(e.start()));
      line(out, "DTSTART:" + ICS.format(e.start()));
      line(out, "DTEND:" + ICS.format(e.end()));
      line(out, "SUMMARY:" + escape(e.title()));
      if (!e.text().isEmpty()) {
        line(out, "DESCRIPTION:" + escape(e.text()));
      }
      for (Duration before : e.remind()) {
        line(out, "BEGIN:VALARM");
        line(out, "ACTION:DISPLAY");
        line(out, "DESCRIPTION:" + escape(e.title()));
        line(out, "TRIGGER:-PT" + Math.max(1, before.toMinutes()) + "M");
        line(out, "END:VALARM");
      }
      line(out, "END:VEVENT");
    }
    line(out, "END:VCALENDAR");
    return out.toString();
  }

  /** Text as iCalendar writes it: backslash, comma, semicolon and newlines escaped. */
  static String escape(String text) {
    return text.replace("\\", "\\\\")
        .replace(";", "\\;")
        .replace(",", "\\,")
        .replace("\r", "")
        .replace("\n", "\\n");
  }

  /** A content line, folded at 75 octets as RFC 5545 asks. */
  private static void line(StringBuilder out, String text) {
    byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
    if (bytes.length <= 75) {
      out.append(text).append("\r\n");
      return;
    }
    StringBuilder current = new StringBuilder();
    int size = 0;
    boolean first = true;
    for (int i = 0; i < text.length(); ) {
      int cp = text.codePointAt(i);
      String ch = new String(Character.toChars(cp));
      int width = ch.getBytes(StandardCharsets.UTF_8).length;
      if (size + width > (first ? 75 : 74)) {
        out.append(first ? "" : " ").append(current).append("\r\n");
        current.setLength(0);
        size = 0;
        first = false;
      }
      current.append(ch);
      size += width;
      i += Character.charCount(cp);
    }
    out.append(first ? "" : " ").append(current).append("\r\n");
  }

  /**
   * The reminders due now: each event's start, and each remind before it, within a short grace,
   * once each.
   */
  synchronized List<Reminder> due(List<Event> events, Instant now) {
    List<Reminder> out = new ArrayList<>();
    for (Event e : events) {
      List<Duration> offsets = new ArrayList<>(e.remind());
      offsets.add(Duration.ZERO);
      for (Duration before : offsets) {
        Instant at = e.start().minus(before);
        if (!now.isBefore(at)
            && now.isBefore(at.plus(GRACE))
            && reminded.add(e.id() + "/" + before)) {
          out.add(new Reminder(e, before));
        }
      }
    }
    while (reminded.size() > 500) {
      reminded.remove(reminded.iterator().next());
    }
    return out;
  }

  /** A reminder: an event, and how long before its start. */
  record Reminder(Event event, Duration before) {}
}
