// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.zone;

import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.stream.Stream;

/**
 * Where a zone is, in whole blocks: a block is inside or not, and a player is inside when the block
 * they stand in is.
 */
public sealed interface ZoneShape {
  /** Whether the block at these coordinates is inside. */
  boolean contains(int x, int y, int z);

  /**
   * Whether any block inside lies over a rectangle of columns, both corners included, at some
   * height: for indexing by chunk and for the map. May say yes when the answer is near enough.
   */
  boolean reaches(int minX, int minZ, int maxX, int maxZ);

  /** A box, both corners included. */
  record Box(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) implements ZoneShape {
    public Box {
      if (minX > maxX || minY > maxY || minZ > maxZ) {
        throw new IllegalArgumentException("A box's minimum corner can't be past its maximum");
      }
    }

    /** The box between two corners given in any order. */
    public static Box between(int x1, int y1, int z1, int x2, int y2, int z2) {
      return new Box(
          Math.min(x1, x2),
          Math.min(y1, y2),
          Math.min(z1, z2),
          Math.max(x1, x2),
          Math.max(y1, y2),
          Math.max(z1, z2));
    }

    @Override
    public boolean contains(int x, int y, int z) {
      return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
    }

    @Override
    public boolean reaches(int fromX, int fromZ, int toX, int toZ) {
      return toX >= minX && fromX <= maxX && toZ >= minZ && fromZ <= maxZ;
    }
  }

  /**
   * Every block whose middle lies within {@code radius} of the centre across x and z, between
   * {@code minY} and {@code maxY} (both included) where they are set.
   *
   * @param centerX the centre's x, as a coordinate: a centre of 0, 0 is the corner four blocks
   *     share
   */
  record Cylinder(double centerX, double centerZ, double radius, OptionalInt minY, OptionalInt maxY)
      implements ZoneShape {
    public Cylinder {
      if (!(radius > 0)) {
        throw new IllegalArgumentException("A cylinder's radius must be more than 0");
      }
      if (minY.isPresent() && maxY.isPresent() && minY.getAsInt() > maxY.getAsInt()) {
        throw new IllegalArgumentException("A cylinder's minY can't be above its maxY");
      }
    }

    @Override
    public boolean contains(int x, int y, int z) {
      if ((minY.isPresent() && y < minY.getAsInt()) || (maxY.isPresent() && y > maxY.getAsInt())) {
        return false;
      }
      double dx = x + 0.5 - centerX;
      double dz = z + 0.5 - centerZ;
      return dx * dx + dz * dz <= radius * radius;
    }

    @Override
    public boolean reaches(int minX, int minZ, int maxX, int maxZ) {
      // The rectangle's point nearest the centre, at the edges of its blocks.
      double x = Math.clamp(centerX, minX, maxX + 1.0);
      double z = Math.clamp(centerZ, minZ, maxZ + 1.0);
      return Math.hypot(x - centerX, z - centerZ) <= radius;
    }
  }

  /**
   * Every block whose middle lies beyond {@code radius} of the centre across x and z, at every
   * height: exactly the blocks a {@link Cylinder} with the same centre and radius and no y limits
   * leaves out.
   *
   * @param centerX the centre's x, as a coordinate, as for a cylinder
   */
  record OutsideCircle(double centerX, double centerZ, double radius) implements ZoneShape {
    public OutsideCircle {
      if (!(radius > 0)) {
        throw new IllegalArgumentException("An outside circle's radius must be more than 0");
      }
    }

    @Override
    public boolean contains(int x, int y, int z) {
      double dx = x + 0.5 - centerX;
      double dz = z + 0.5 - centerZ;
      return dx * dx + dz * dz > radius * radius;
    }

    @Override
    public boolean reaches(int minX, int minZ, int maxX, int maxZ) {
      // The middle of the rectangle's block furthest from the centre.
      double dx = Math.max(Math.abs(minX + 0.5 - centerX), Math.abs(maxX + 0.5 - centerX));
      double dz = Math.max(Math.abs(minZ + 0.5 - centerZ), Math.abs(maxZ + 0.5 - centerZ));
      return dx * dx + dz * dz > radius * radius;
    }
  }

  /** Every column outside a rectangle, both corners of which are inside it, at every height. */
  record OutsideBox(int minX, int minZ, int maxX, int maxZ) implements ZoneShape {
    public OutsideBox {
      if (minX > maxX || minZ > maxZ) {
        throw new IllegalArgumentException("A box's minimum corner can't be past its maximum");
      }
    }

    /** The outside of the rectangle between two corners given in any order. */
    public static OutsideBox between(int x1, int z1, int x2, int z2) {
      return new OutsideBox(Math.min(x1, x2), Math.min(z1, z2), Math.max(x1, x2), Math.max(z1, z2));
    }

    @Override
    public boolean contains(int x, int y, int z) {
      return x < minX || x > maxX || z < minZ || z > maxZ;
    }

    @Override
    public boolean reaches(int fromX, int fromZ, int toX, int toZ) {
      return fromX < minX || toX > maxX || fromZ < minZ || toZ > maxZ;
    }
  }

  /** Every block at {@code y} and above, across the whole dimension. */
  record YAbove(int y) implements ZoneShape {
    @Override
    public boolean contains(int x, int y, int z) {
      return y >= this.y;
    }

    @Override
    public boolean reaches(int minX, int minZ, int maxX, int maxZ) {
      return true;
    }
  }

  /** Every block at {@code y} and below, across the whole dimension. */
  record YBelow(int y) implements ZoneShape {
    @Override
    public boolean contains(int x, int y, int z) {
      return y <= this.y;
    }

    @Override
    public boolean reaches(int minX, int minZ, int maxX, int maxZ) {
      return true;
    }
  }

  /** A corner of a polygon, as coordinates across x and z. */
  record Corner(double x, double z) {}

  /**
   * Every block whose middle lies inside an outline of three to {@link #MAX_CORNERS} corners across
   * x and z, between {@code minY} and {@code maxY} (both included) where they are set. Where the
   * outline crosses itself, what it winds around an odd number of times is inside (M11 plan, Z1).
   */
  record Polygon(List<Corner> corners, OptionalInt minY, OptionalInt maxY) implements ZoneShape {
    public Polygon {
      corners = List.copyOf(corners);
      if (corners.size() < 3 || corners.size() > MAX_CORNERS) {
        throw new IllegalArgumentException("A polygon has 3 to " + MAX_CORNERS + " corners");
      }
      if (minY.isPresent() && maxY.isPresent() && minY.getAsInt() > maxY.getAsInt()) {
        throw new IllegalArgumentException("A polygon's minY can't be above its maxY");
      }
    }

    @Override
    public boolean contains(int x, int y, int z) {
      return (minY.isEmpty() || y >= minY.getAsInt())
          && (maxY.isEmpty() || y <= maxY.getAsInt())
          && holds(x + 0.5, z + 0.5);
    }

    /** Whether a point across x and z is inside the outline. */
    private boolean holds(double x, double z) {
      boolean inside = false;
      for (int i = 0, j = corners.size() - 1; i < corners.size(); j = i++) {
        Corner a = corners.get(i);
        Corner b = corners.get(j);
        if ((a.z() > z) != (b.z() > z)
            && x < (b.x() - a.x()) * (z - a.z()) / (b.z() - a.z()) + a.x()) {
          inside = !inside;
        }
      }
      return inside;
    }

    @Override
    public boolean reaches(int fromX, int fromZ, int toX, int toZ) {
      double x1 = fromX;
      double z1 = fromZ;
      double x2 = toX + 1.0;
      double z2 = toZ + 1.0;
      Extent extent = extent().orElseThrow();
      if (x2 < extent.minX() || x1 > extent.maxX() || z2 < extent.minZ() || z1 > extent.maxZ()) {
        return false;
      }
      for (Corner corner : corners) {
        if (corner.x() >= x1 && corner.x() <= x2 && corner.z() >= z1 && corner.z() <= z2) {
          return true;
        }
      }
      if (holds(x1, z1) || holds(x2, z1) || holds(x1, z2) || holds(x2, z2)) {
        return true;
      }
      for (int i = 0, j = corners.size() - 1; i < corners.size(); j = i++) {
        Corner a = corners.get(i);
        Corner b = corners.get(j);
        if (crosses(a, b, x1, z1, x2, z1)
            || crosses(a, b, x1, z2, x2, z2)
            || crosses(a, b, x1, z1, x1, z2)
            || crosses(a, b, x2, z1, x2, z2)) {
          return true;
        }
      }
      return false;
    }

    private static boolean crosses(Corner a, Corner b, double x1, double z1, double x2, double z2) {
      double d1 = side(a, b, x1, z1);
      double d2 = side(a, b, x2, z2);
      Corner c = new Corner(x1, z1);
      Corner d = new Corner(x2, z2);
      double d3 = side(c, d, a.x(), a.z());
      double d4 = side(c, d, b.x(), b.z());
      return d1 * d2 <= 0 && d3 * d4 <= 0;
    }

    private static double side(Corner a, Corner b, double x, double z) {
      return (b.x() - a.x()) * (z - a.z()) - (b.z() - a.z()) * (x - a.x());
    }

    @Override
    public Optional<Extent> extent() {
      double minX = Double.POSITIVE_INFINITY;
      double minZ = Double.POSITIVE_INFINITY;
      double maxX = Double.NEGATIVE_INFINITY;
      double maxZ = Double.NEGATIVE_INFINITY;
      for (Corner corner : corners) {
        minX = Math.min(minX, corner.x());
        minZ = Math.min(minZ, corner.z());
        maxX = Math.max(maxX, corner.x());
        maxZ = Math.max(maxZ, corner.z());
      }
      return Optional.of(new Extent(minX, minZ, maxX, maxZ));
    }
  }

  /** Every block in any of some shapes (M11 plan, Z1). */
  record Union(List<ZoneShape> of) implements ZoneShape {
    public Union {
      of = List.copyOf(of);
      if (of.isEmpty()) {
        throw new IllegalArgumentException("A union is of at least one shape");
      }
      checkDepth(of);
    }

    @Override
    public boolean contains(int x, int y, int z) {
      for (ZoneShape shape : of) {
        if (shape.contains(x, y, z)) {
          return true;
        }
      }
      return false;
    }

    @Override
    public boolean reaches(int minX, int minZ, int maxX, int maxZ) {
      for (ZoneShape shape : of) {
        if (shape.reaches(minX, minZ, maxX, maxZ)) {
          return true;
        }
      }
      return false;
    }

    @Override
    public Optional<Extent> extent() {
      return Extent.around(of);
    }
  }

  /** Every block in any of some shapes and in none of the others (M11 plan, Z1). */
  record Difference(List<ZoneShape> of, List<ZoneShape> minus) implements ZoneShape {
    public Difference {
      of = List.copyOf(of);
      minus = List.copyOf(minus);
      if (of.isEmpty() || minus.isEmpty()) {
        throw new IllegalArgumentException("A difference is of shapes, minus shapes");
      }
      checkDepth(of);
      checkDepth(minus);
    }

    @Override
    public boolean contains(int x, int y, int z) {
      boolean in = false;
      for (ZoneShape shape : of) {
        if (shape.contains(x, y, z)) {
          in = true;
          break;
        }
      }
      if (!in) {
        return false;
      }
      for (ZoneShape shape : minus) {
        if (shape.contains(x, y, z)) {
          return false;
        }
      }
      return true;
    }

    @Override
    public boolean reaches(int minX, int minZ, int maxX, int maxZ) {
      for (ZoneShape shape : of) {
        if (shape.reaches(minX, minZ, maxX, maxZ)) {
          return true;
        }
      }
      return false;
    }

    @Override
    public Optional<Extent> extent() {
      return Extent.around(of);
    }
  }

  /** The most corners a polygon may have. */
  int MAX_CORNERS = 64;

  /** How deep unions and differences nest: one of shapes of shapes of shapes. */
  int MAX_DEPTH = 3;

  /** How deep a shape nests: 1 for a plain one. */
  static int depth(ZoneShape shape) {
    return switch (shape) {
      case Union u -> 1 + u.of().stream().mapToInt(ZoneShape::depth).max().orElse(0);
      case Difference d ->
          1
              + Stream.concat(d.of().stream(), d.minus().stream())
                  .mapToInt(ZoneShape::depth)
                  .max()
                  .orElse(0);
      default -> 1;
    };
  }

  private static void checkDepth(List<ZoneShape> shapes) {
    for (ZoneShape shape : shapes) {
      if (depth(shape) >= MAX_DEPTH) {
        throw new IllegalArgumentException(
            "Unions and differences nest at most " + MAX_DEPTH + " deep");
      }
    }
  }

  /** The rectangle a shape fits in across x and z, at the edges of its blocks. */
  record Extent(double minX, double minZ, double maxX, double maxZ) {
    static Optional<Extent> around(List<ZoneShape> shapes) {
      Extent all = null;
      for (ZoneShape shape : shapes) {
        Optional<Extent> next = shape.extent();
        if (next.isEmpty()) {
          return Optional.empty();
        }
        Extent e = next.get();
        all =
            all == null
                ? e
                : new Extent(
                    Math.min(all.minX(), e.minX()),
                    Math.min(all.minZ(), e.minZ()),
                    Math.max(all.maxX(), e.maxX()),
                    Math.max(all.maxZ(), e.maxZ()));
      }
      return Optional.ofNullable(all);
    }
  }

  /** The rectangle it fits in; empty for a shape without end. */
  default Optional<Extent> extent() {
    return switch (this) {
      case Box b -> Optional.of(new Extent(b.minX(), b.minZ(), b.maxX() + 1.0, b.maxZ() + 1.0));
      case Cylinder c ->
          Optional.of(
              new Extent(
                  c.centerX() - c.radius(),
                  c.centerZ() - c.radius(),
                  c.centerX() + c.radius(),
                  c.centerZ() + c.radius()));
      default -> Optional.empty();
    };
  }

  /** How many columns of blocks it covers, near enough; empty for a shape without end. */
  default OptionalLong area() {
    Optional<Extent> found = extent();
    if (found.isEmpty()) {
      return OptionalLong.empty();
    }
    Extent e = found.get();
    double stepX = Math.max(1, (e.maxX() - e.minX()) / 256);
    double stepZ = Math.max(1, (e.maxZ() - e.minZ()) / 256);
    java.util.Set<Integer> heights = new java.util.TreeSet<>(List.of(-64, 0, 64, 128, 256, 319));
    addHeights(this, heights);
    long hits = 0;
    for (double x = e.minX(); x < e.maxX(); x += stepX) {
      for (double z = e.minZ(); z < e.maxZ(); z += stepZ) {
        if (covers((int) Math.floor(x), (int) Math.floor(z), heights)) {
          hits++;
        }
      }
    }
    return OptionalLong.of(Math.round(hits * stepX * stepZ));
  }

  /** Every height a shape starts or stops at, and the ones beside it. */
  private static void addHeights(ZoneShape shape, java.util.Set<Integer> out) {
    switch (shape) {
      case Box b -> around(out, b.minY(), b.maxY());
      case Cylinder c -> {
        c.minY().ifPresent(y -> around(out, y, y));
        c.maxY().ifPresent(y -> around(out, y, y));
      }
      case Polygon p -> {
        p.minY().ifPresent(y -> around(out, y, y));
        p.maxY().ifPresent(y -> around(out, y, y));
      }
      case YAbove above -> around(out, above.y(), above.y());
      case YBelow below -> around(out, below.y(), below.y());
      case Union u -> u.of().forEach(part -> addHeights(part, out));
      case Difference d -> {
        d.of().forEach(part -> addHeights(part, out));
        d.minus().forEach(part -> addHeights(part, out));
      }
      case OutsideCircle _, OutsideBox _ -> {}
    }
  }

  private static void around(java.util.Set<Integer> out, int low, int high) {
    out.add(low - 1);
    out.add(low);
    out.add(high);
    out.add(high + 1);
  }

  /** Whether any block of a column is inside, at one of the heights anything changes at. */
  private boolean covers(int x, int z, java.util.Set<Integer> heights) {
    for (int y : heights) {
      if (contains(x, y, z)) {
        return true;
      }
    }
    return false;
  }
}
