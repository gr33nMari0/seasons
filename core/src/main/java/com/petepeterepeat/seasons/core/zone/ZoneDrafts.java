// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.zone;

import com.petepeterepeat.seasons.core.port.Platform;
import com.petepeterepeat.seasons.core.port.PlayerId;
import com.petepeterepeat.seasons.core.port.PlayerRef;
import com.petepeterepeat.seasons.core.port.Position;
import com.petepeterepeat.seasons.core.port.ScheduledTask;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;

/**
 * Zones drawn and not confirmed yet, and outlines being walked (M11 plan, Z2; questions 394). A
 * draft locks nothing: it shows on the map and to the admin who drew it, until it is confirmed or
 * dropped. Kept in memory, so a restart drops them. Server thread only.
 */
public final class ZoneDrafts {
  private static final Duration TICK = Duration.ofSeconds(1);

  /** How near an admin sees the marks of what they draw. */
  private static final int SEEN = 48;

  /** The most marks shown to one admin at once. */
  private static final int MAX_MARKS = 400;

  private final Platform platform;
  private final Map<String, Zone> drafts = new TreeMap<>();
  private final Map<PlayerId, Walk> walks = new HashMap<>();

  /** The draft each admin last made, which {@code confirm} takes when given none. */
  private final Map<PlayerId, String> last = new HashMap<>();

  private @Nullable ScheduledTask ticker;

  /** An outline being walked. */
  public record Walk(
      String id,
      String dimension,
      List<ZoneShape.Corner> corners,
      OptionalInt minY,
      OptionalInt maxY,
      boolean replace) {
    public Walk {
      corners = List.copyOf(corners);
    }

    Walk with(ZoneShape.Corner corner) {
      List<ZoneShape.Corner> next = new ArrayList<>(corners);
      next.add(corner);
      return new Walk(id, dimension, next, minY, maxY, replace);
    }

    Walk back() {
      return new Walk(
          id, dimension, corners.subList(0, Math.max(0, corners.size() - 1)), minY, maxY, replace);
    }
  }

  public ZoneDrafts(Platform platform) {
    this.platform = platform;
  }

  public void start() {
    ticker = platform.scheduler().runGlobalRepeating(TICK, this::mark);
  }

  public void stop() {
    if (ticker != null) {
      ticker.cancel();
      ticker = null;
    }
  }

  public List<Zone> all() {
    return List.copyOf(drafts.values());
  }

  public Collection<String> ids() {
    return List.copyOf(drafts.keySet());
  }

  public Optional<Zone> find(String id) {
    return Optional.ofNullable(drafts.get(id));
  }

  void put(Optional<PlayerId> by, Zone zone) {
    drafts.put(zone.id(), zone);
    by.ifPresent(player -> last.put(player, zone.id()));
  }

  boolean remove(String id) {
    last.values().removeIf(id::equals);
    return drafts.remove(id) != null;
  }

  /** The draft an admin last made, or the only one there is. */
  Optional<String> latest(Optional<PlayerId> by) {
    Optional<String> theirs = by.map(last::get).filter(drafts::containsKey);
    return theirs.isPresent()
        ? theirs
        : drafts.size() == 1 ? drafts.keySet().stream().findFirst() : Optional.empty();
  }

  public Optional<Walk> walk(PlayerId player) {
    return Optional.ofNullable(walks.get(player));
  }

  void begin(PlayerId player, Walk walk) {
    walks.put(player, walk);
  }

  /** Adds a corner to the outline an admin walks; empty if they walk none, or it is full. */
  public Optional<Walk> corner(PlayerId player, Position at) {
    Walk walk = walks.get(player);
    if (walk == null
        || !walk.dimension().equals(at.dimension())
        || walk.corners().size() >= ZoneShape.MAX_CORNERS) {
      return Optional.empty();
    }
    Walk next = walk.with(new ZoneShape.Corner(at.blockX() + 0.5, at.blockZ() + 0.5));
    walks.put(player, next);
    return Optional.of(next);
  }

  Optional<Walk> back(PlayerId player) {
    Walk walk = walks.get(player);
    if (walk == null) {
      return Optional.empty();
    }
    Walk next = walk.back();
    walks.put(player, next);
    return Optional.of(next);
  }

  Optional<Walk> finish(PlayerId player) {
    return Optional.ofNullable(walks.remove(player));
  }

  public void left(PlayerId player) {
    walks.remove(player);
    last.remove(player);
  }

  /** Once a second: each admin sees the corners and edges of what they draw, near them. */
  void mark() {
    for (PlayerRef online : platform.players().online()) {
      PlayerId player = online.id();
      List<ZoneShape.Corner> corners = null;
      Walk walk = walks.get(player);
      Position at = platform.players().position(player);
      if (walk != null && walk.dimension().equals(at.dimension())) {
        corners = walk.corners();
      } else {
        Zone draft = Optional.ofNullable(last.get(player)).map(drafts::get).orElse(null);
        if (draft != null
            && draft.dimension().equals(at.dimension())
            && draft.shape() instanceof ZoneShape.Polygon polygon) {
          corners = polygon.corners();
        }
      }
      if (corners != null && !corners.isEmpty()) {
        platform.players().marks(player, marks(corners, at));
      }
    }
  }

  /** Points along an outline's edges near a position, at its height. */
  static List<Position> marks(List<ZoneShape.Corner> corners, Position at) {
    List<Position> out = new ArrayList<>();
    for (int i = 0; i < corners.size(); i++) {
      ZoneShape.Corner a = corners.get(i);
      ZoneShape.Corner b = corners.get((i + 1) % corners.size());
      double length = Math.hypot(b.x() - a.x(), b.z() - a.z());
      if (length == 0) {
        add(out, a.x(), a.z(), at);
        continue;
      }
      // Only the stretch of the edge near the admin is walked, however long it is.
      double along =
          ((at.x() - a.x()) * (b.x() - a.x()) + (at.z() - a.z()) * (b.z() - a.z())) / length;
      double from = Math.max(0, Math.floor(along - SEEN));
      double to = Math.min(length, along + SEEN);
      for (double d = from; d <= to && out.size() < MAX_MARKS; d += 1) {
        add(out, a.x() + (b.x() - a.x()) * d / length, a.z() + (b.z() - a.z()) * d / length, at);
      }
    }
    return out;
  }

  private static void add(List<Position> out, double x, double z, Position at) {
    if (Math.hypot(x - at.x(), z - at.z()) <= SEEN && out.size() < MAX_MARKS) {
      out.add(Position.of(at.dimension(), x, at.y() + 1, z));
    }
  }
}
