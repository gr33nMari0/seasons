// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.zone;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.petepeterepeat.seasons.core.port.Position;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** M11's zone geometry: polygons, unions, differences, codes, drafts' marks and explored land. */
class ZoneToolsTest {
  private static final ZoneShape.Polygon TRIANGLE = polygon(0, 0, 100, 0, 0, 100);

  private static ZoneShape.Polygon polygon(double... xz) {
    List<ZoneShape.Corner> corners = new ArrayList<>();
    for (int i = 0; i < xz.length; i += 2) {
      corners.add(new ZoneShape.Corner(xz[i], xz[i + 1]));
    }
    return new ZoneShape.Polygon(corners, OptionalInt.empty(), OptionalInt.empty());
  }

  private static ZoneShape.Cylinder circle(double x, double z, double radius) {
    return new ZoneShape.Cylinder(x, z, radius, OptionalInt.empty(), OptionalInt.empty());
  }

  @Test
  void aPolygonHoldsTheBlocksWhoseMiddlesAreInsideIt() {
    assertThat(TRIANGLE.contains(10, 70, 10)).isTrue();
    assertThat(TRIANGLE.contains(49, 70, 49)).isTrue();
    assertThat(TRIANGLE.contains(50, 70, 50)).isFalse();
    assertThat(TRIANGLE.contains(-1, 70, 10)).isFalse();
    // A dent is outside.
    ZoneShape.Polygon arrow = polygon(0, 0, 100, 0, 50, 50, 100, 100, 0, 100);
    assertThat(arrow.contains(20, 70, 50)).isTrue();
    assertThat(arrow.contains(90, 70, 50)).isFalse();
    ZoneShape.Polygon low =
        new ZoneShape.Polygon(TRIANGLE.corners(), OptionalInt.of(0), OptionalInt.of(127));
    assertThat(low.contains(10, 127, 10)).isTrue();
    assertThat(low.contains(10, 128, 10)).isFalse();
    assertThat(low.contains(10, -1, 10)).isFalse();
  }

  @Test
  void reachesNeverMissesABlockThatIsInside() {
    Random random = new Random(11);
    for (int round = 0; round < 60; round++) {
      double[] xz = new double[2 * (3 + random.nextInt(8))];
      for (int i = 0; i < xz.length; i++) {
        xz[i] = random.nextInt(400) - 200;
      }
      ZoneShape.Polygon polygon = polygon(xz);
      ZoneShape shape =
          switch (round % 3) {
            case 0 -> polygon;
            case 1 -> new ZoneShape.Union(List.of(polygon, circle(50, 50, 40)));
            default -> new ZoneShape.Difference(List.of(polygon), List.of(circle(0, 0, 60)));
          };
      for (int cx = -14; cx < 14; cx++) {
        for (int cz = -14; cz < 14; cz++) {
          boolean any = false;
          for (int x = cx * 16; x < cx * 16 + 16 && !any; x++) {
            for (int z = cz * 16; z < cz * 16 + 16 && !any; z++) {
              any = shape.contains(x, 70, z);
            }
          }
          if (any) {
            assertThat(shape.reaches(cx * 16, cz * 16, cx * 16 + 15, cz * 16 + 15)).isTrue();
          }
        }
      }
    }
    assertThat(TRIANGLE.reaches(200, 200, 215, 215)).isFalse();
    assertThat(TRIANGLE.reaches(60, 60, 75, 75)).isFalse();
  }

  @Test
  void aDifferenceIsWhatIsLeftAndTheyNestThreeDeep() {
    ZoneShape square = new ZoneShape.Box(-100, -64, -100, 99, 320, 99);
    ZoneShape ring = new ZoneShape.Difference(List.of(square), List.of(circle(0, 0, 50)));
    assertThat(ring.contains(0, 70, 0)).isFalse();
    assertThat(ring.contains(80, 70, 80)).isTrue();
    assertThat(ring.contains(120, 70, 0)).isFalse();
    assertThat(ring.area().orElseThrow()).isBetween(31_500L, 32_800L);
    ZoneShape two = new ZoneShape.Union(List.of(ring, TRIANGLE));
    assertThat(two.contains(5, 70, 5)).isTrue();
    assertThat(ZoneShape.depth(two)).isEqualTo(3);
    assertThatThrownBy(() -> new ZoneShape.Union(List.of(two)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("3 deep");
    assertThatThrownBy(() -> new ZoneShape.Difference(List.of(square), List.of()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> polygon(0, 0, 1, 1)).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> polygon(new double[130])).isInstanceOf(IllegalArgumentException.class);
    assertThat(new ZoneShape.YAbove(10).area()).isEmpty();
  }

  @Test
  void aCodeCarriesAShapeWholeOrNotAtAll() {
    ZoneShape shape =
        new ZoneShape.Difference(
            List.of(new ZoneShape.Box(-5000, -64, -5000, 5000, 319, 5000), TRIANGLE),
            List.of(circle(12.5, -8, 300)));
    String code = ZoneCode.write("minecraft:overworld", shape);
    assertThat(code).startsWith("SZ1.").hasSizeLessThan(256);
    assertThat(ZoneCode.read(code)).contains(new ZoneCode.Contents("minecraft:overworld", shape));
    assertThat(ZoneCode.read(" " + code + " ")).isPresent();
    assertThat(ZoneCode.read(code.substring(0, code.length() - 3))).isEmpty();
    assertThat(ZoneCode.read(code.replace("SZ1.", "SZ1.A"))).isEmpty();
    assertThat(ZoneCode.read("hello")).isEmpty();
    assertThat(ZoneCode.read("SZ1..00000000")).isEmpty();
  }

  @Test
  void exploredLandIsTheRegionsJoinedToTheOneNearestTheOrigin(@TempDir Path dir)
      throws IOException {
    for (String name :
        List.of("r.0.0.mca", "r.0.1.mca", "r.-1.0.mca", "r.3.0.mca", "r.40.40.mca", "notes.txt")) {
      Files.writeString(dir.resolve(name), "x");
    }
    Files.createFile(dir.resolve("r.1.1.mca"));
    Set<ExploredArea.Region> regions = ExploredArea.regions(dir);
    // An empty file is no land, and 3 regions away is not joined.
    assertThat(regions).hasSize(5);
    Set<ExploredArea.Region> joined = ExploredArea.joined(regions);
    assertThat(joined).hasSize(3);

    ZoneShape circle = ExploredArea.circle(joined, 100).orElseThrow();
    ZoneShape outline = ExploredArea.outline(joined, 100).orElseThrow();
    for (ExploredArea.Region r : joined) {
      assertThat(circle.contains(r.middleX(), 70, r.middleZ())).isTrue();
      assertThat(outline.contains(r.middleX(), 70, r.middleZ())).isTrue();
    }
    assertThat(circle.contains(3000, 70, 0)).isFalse();
    assertThat(outline.contains(3000, 70, 0)).isFalse();
    assertThat(outline.contains(-512 - 99, 70, 10)).isTrue();
    assertThat(outline.contains(-512 - 101, 70, 10)).isFalse();
    assertThat(ExploredArea.circle(Set.of(), 0)).isEmpty();
    assertThat(ExploredArea.regions(dir.resolve("none"))).isEmpty();
  }

  @Test
  void onlyTheMarksNearAnAdminAreShownHoweverLongTheEdge() {
    List<Position> marks =
        ZoneDrafts.marks(
            polygon(-100_000, 0, 100_000, 0, 0, 100_000).corners(),
            Position.of("minecraft:overworld", 5000, 64, 10));
    assertThat(marks).isNotEmpty().hasSizeLessThanOrEqualTo(400);
    assertThat(marks).allMatch(p -> Math.abs(p.x() - 5000) <= 48);
    assertThat(Optional.of(marks.getFirst().z())).contains(0.0);
  }

  @Test
  void theAreaOfAShapeBetweenHeightsIsItsGround() {
    assertThat(new ZoneShape.Box(0, 65, 0, 99, 90, 99).area()).hasValue(10_000);
    assertThat(
            new ZoneShape.Difference(
                    List.of(new ZoneShape.Box(0, 65, 0, 99, 90, 99)),
                    List.of(new ZoneShape.Box(0, 0, 0, 49, 89, 99)))
                .area())
        .as("a layer of it is left over the part taken away")
        .hasValue(10_000);
  }
}
