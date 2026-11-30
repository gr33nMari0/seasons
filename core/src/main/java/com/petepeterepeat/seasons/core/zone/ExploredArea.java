// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.zone;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * The area of a dimension players have generated, from its region files' names alone, as a circle
 * or an outline around it for an admin to look over (M11 plan, Z4). Land far from the rest, such as
 * a newer season's spawn, is left out: only the regions joined to the one nearest 0, 0 count.
 */
public final class ExploredArea {
  /** Blocks along a region's side. */
  public static final int REGION = 512;

  private static final Pattern NAME = Pattern.compile("r\\.(-?\\d{1,7})\\.(-?\\d{1,7})\\.mca");

  /** How many regions apart two may be and still be joined: a gap nobody flew over slowly. */
  private static final int GAP = 2;

  private ExploredArea() {}

  /** A region, by its place in the grid. */
  public record Region(int x, int z) {
    /** The middle of it, in blocks. */
    public int middleX() {
      return x * REGION + REGION / 2;
    }

    public int middleZ() {
      return z * REGION + REGION / 2;
    }
  }

  /**
   * The regions a folder of region files holds, empty files left out. Any thread but the server's.
   */
  public static Set<Region> regions(Path folder) throws IOException {
    Set<Region> found = new HashSet<>();
    if (!Files.isDirectory(folder)) {
      return found;
    }
    try (Stream<Path> files = Files.list(folder)) {
      for (Path file : (Iterable<Path>) files::iterator) {
        Matcher name = NAME.matcher(file.getFileName().toString());
        if (name.matches() && Files.size(file) > 0) {
          found.add(new Region(Integer.parseInt(name.group(1)), Integer.parseInt(name.group(2))));
        }
      }
    }
    return found;
  }

  /** The regions joined to the one nearest 0, 0. */
  public static Set<Region> joined(Set<Region> regions) {
    Optional<Region> start =
        regions.stream()
            .min(
                Comparator.<Region>comparingDouble(r -> Math.hypot(r.middleX(), r.middleZ()))
                    .thenComparingInt(Region::x)
                    .thenComparingInt(Region::z));
    Set<Region> reached = new HashSet<>();
    if (start.isEmpty()) {
      return reached;
    }
    Deque<Region> todo = new ArrayDeque<>();
    todo.add(start.get());
    reached.add(start.get());
    while (!todo.isEmpty()) {
      Region from = todo.poll();
      for (int dx = -GAP; dx <= GAP; dx++) {
        for (int dz = -GAP; dz <= GAP; dz++) {
          Region next = new Region(from.x() + dx, from.z() + dz);
          if (regions.contains(next) && reached.add(next)) {
            todo.add(next);
          }
        }
      }
    }
    return reached;
  }

  /** A circle around the regions, {@code margin} blocks beyond them; empty with no regions. */
  public static Optional<ZoneShape> circle(Set<Region> regions, int margin) {
    if (regions.isEmpty()) {
      return Optional.empty();
    }
    List<ZoneShape.Corner> hull = hull(regions, 0);
    double minX = hull.stream().mapToDouble(ZoneShape.Corner::x).min().orElseThrow();
    double maxX = hull.stream().mapToDouble(ZoneShape.Corner::x).max().orElseThrow();
    double minZ = hull.stream().mapToDouble(ZoneShape.Corner::z).min().orElseThrow();
    double maxZ = hull.stream().mapToDouble(ZoneShape.Corner::z).max().orElseThrow();
    double x = Math.rint((minX + maxX) / 2);
    double z = Math.rint((minZ + maxZ) / 2);
    double radius =
        hull.stream().mapToDouble(c -> Math.hypot(c.x() - x, c.z() - z)).max().orElseThrow();
    return Optional.of(
        new ZoneShape.Cylinder(
            x, z, Math.ceil(radius + margin), OptionalInt.empty(), OptionalInt.empty()));
  }

  /** The outline around the regions, {@code margin} blocks beyond them; empty with no regions. */
  public static Optional<ZoneShape> outline(Set<Region> regions, int margin) {
    if (regions.isEmpty()) {
      return Optional.empty();
    }
    List<ZoneShape.Corner> hull = new ArrayList<>(hull(regions, margin));
    // A hull of squares has few corners; should it have more than a polygon may, the corner that
    // changes it least goes, until it fits.
    while (hull.size() > ZoneShape.MAX_CORNERS) {
      int least = 0;
      double cost = Double.POSITIVE_INFINITY;
      for (int i = 0; i < hull.size(); i++) {
        ZoneShape.Corner a = hull.get((i + hull.size() - 1) % hull.size());
        ZoneShape.Corner b = hull.get(i);
        ZoneShape.Corner c = hull.get((i + 1) % hull.size());
        double area = Math.abs(turn(a, b, c));
        if (area < cost) {
          cost = area;
          least = i;
        }
      }
      hull.remove(least);
    }
    return Optional.of(new ZoneShape.Polygon(hull, OptionalInt.empty(), OptionalInt.empty()));
  }

  /** The convex hull of the regions' corners, pushed out by a margin. */
  private static List<ZoneShape.Corner> hull(Set<Region> regions, int margin) {
    List<ZoneShape.Corner> points = new ArrayList<>();
    for (Region r : regions) {
      double x0 = (double) r.x() * REGION - margin;
      double z0 = (double) r.z() * REGION - margin;
      double x1 = x0 + REGION + 2.0 * margin;
      double z1 = z0 + REGION + 2.0 * margin;
      points.add(new ZoneShape.Corner(x0, z0));
      points.add(new ZoneShape.Corner(x1, z0));
      points.add(new ZoneShape.Corner(x0, z1));
      points.add(new ZoneShape.Corner(x1, z1));
    }
    points.sort(
        Comparator.comparingDouble(ZoneShape.Corner::x).thenComparingDouble(ZoneShape.Corner::z));
    List<ZoneShape.Corner> hull = new ArrayList<>();
    for (int pass = 0; pass < 2; pass++) {
      int start = hull.size();
      for (ZoneShape.Corner point : points) {
        while (hull.size() >= start + 2
            && turn(hull.get(hull.size() - 2), hull.getLast(), point) <= 0) {
          hull.removeLast();
        }
        hull.add(point);
      }
      hull.removeLast();
      points = points.reversed();
    }
    return hull;
  }

  private static double turn(ZoneShape.Corner a, ZoneShape.Corner b, ZoneShape.Corner c) {
    return (b.x() - a.x()) * (c.z() - a.z()) - (b.z() - a.z()) * (c.x() - a.x());
  }
}
