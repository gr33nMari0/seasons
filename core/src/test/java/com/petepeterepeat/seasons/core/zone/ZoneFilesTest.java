// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.zone;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.StringReader;
import java.io.StringWriter;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;
import org.spongepowered.configurate.ConfigurationNode;
import org.spongepowered.configurate.yaml.NodeStyle;
import org.spongepowered.configurate.yaml.YamlConfigurationLoader;

/** Zones and Homecoming as season files hold them, by hand or by command. */
class ZoneFilesTest {
  private static ConfigurationNode yaml(String text) throws Exception {
    return YamlConfigurationLoader.builder()
        .source(() -> new BufferedReader(new StringReader(text)))
        .build()
        .load();
  }

  @Test
  void theSpecsExampleReads() throws Exception {
    ConfigurationNode node =
        yaml(
            """
            zones:
              old-world:  { dimension: minecraft:overworld, shape: { cylinder: { center: [0, 0], radius: 12000 } }, mode: block, lockedUntil: homecoming, afterUnlock: off }
              old-nether: { dimension: minecraft:the_nether, shape: { cylinder: { center: [0, 0], radius: 1500, maxY: 127 } }, mode: block, lockedUntil: homecoming, afterUnlock: off }
            homecoming:
              unlock: { manual: true }
            """);
    Map<String, Zone> zones = ZoneFiles.zones(node.node("zones"));
    assertThat(zones).containsOnlyKeys("old-world", "old-nether");
    Zone nether = zones.get("old-nether");
    assertThat(nether.dimension()).isEqualTo("minecraft:the_nether");
    assertThat(nether.shape())
        .isEqualTo(new ZoneShape.Cylinder(0, 0, 1500, OptionalInt.empty(), OptionalInt.of(127)));
    assertThat(nether.mode()).isEqualTo(ZoneMode.BLOCK);
    assertThat(nether.afterUnlock()).isEqualTo(ZoneMode.OFF);
    assertThat(nether.lockedUntil()).isEqualTo(new UnlockCondition.Homecoming());
    assertThat(ZoneFiles.homecoming(node.node("homecoming")))
        .isEqualTo(new UnlockCondition.Manual());
  }

  @Test
  void conditionsOfEveryKindRead() throws Exception {
    ConfigurationNode node =
        yaml(
            """
            unlock: { any: [ { date: "2027-01-10T19:00+11:00" }, { all: [ { after: 21d }, { dragonKilled: true }, { playersReachedEnd: 3 } ] } ] }
            """);
    UnlockCondition read = ZoneFiles.homecoming(node);
    assertThat(read)
        .isEqualTo(
            new UnlockCondition.Any(
                List.of(
                    new UnlockCondition.At(java.time.ZonedDateTime.parse("2027-01-10T19:00+11:00")),
                    new UnlockCondition.All(
                        List.of(
                            new UnlockCondition.After(Duration.ofDays(21)),
                            new UnlockCondition.DragonKilled(),
                            new UnlockCondition.PlayersReachedEnd(3))))));
  }

  @Test
  void theOutsideAndHeightShapesRead() throws Exception {
    Map<String, Zone> zones =
        ZoneFiles.zones(
            yaml(
                """
                frontier: { shape: { outside: { circle: { center: [18450, -9120], radius: 6000 } } } }
                edge:     { shape: { outside: { box: { min: [30000, 30000], max: [-30000, -30000] } } } }
                sky:      { shape: { y-above: 200 } }
                roof:     { dimension: minecraft:the_nether, shape: { y-below: 127 } }
                """));
    assertThat(zones.get("frontier").shape())
        .isEqualTo(new ZoneShape.OutsideCircle(18450, -9120, 6000));
    assertThat(zones.get("edge").shape())
        .isEqualTo(new ZoneShape.OutsideBox(-30000, -30000, 30000, 30000));
    assertThat(zones.get("sky").shape()).isEqualTo(new ZoneShape.YAbove(200));
    assertThat(zones.get("roof").shape()).isEqualTo(new ZoneShape.YBelow(127));
    assertThat(zones.get("roof").dimension()).isEqualTo("minecraft:the_nether");
  }

  @Test
  void theDragonCanBeWaitedForAndWrittenBack() throws Exception {
    UnlockCondition wait = ZoneFiles.homecoming(yaml("unlock: { dragonKilled: 15m }"));
    assertThat(wait).isEqualTo(new UnlockCondition.DragonKilled(Duration.ofMinutes(15)));
    ConfigurationNode root = YamlConfigurationLoader.builder().build().createNode();
    ZoneFiles.writeHomecoming(root.node("homecoming"), wait);
    assertThat(ZoneFiles.homecoming(root.node("homecoming"))).isEqualTo(wait);
    ZoneFiles.writeHomecoming(root.node("homecoming"), new UnlockCondition.DragonKilled());
    assertThat(root.node("homecoming", "unlock", "dragonKilled").raw()).isEqualTo(true);
    assertThatThrownBy(() -> ZoneFiles.homecoming(yaml("unlock: { dragonKilled: false }")))
        .isInstanceOf(ZoneFiles.Invalid.class)
        .hasMessageContaining("how long after the kill");
    assertThatThrownBy(() -> ZoneFiles.homecoming(yaml("unlock: { dragonKilled: soon }")))
        .isInstanceOf(ZoneFiles.Invalid.class);
  }

  @Test
  void whatCommandsWriteReadsBackTheSame() throws Exception {
    Zone zone =
        new Zone(
            "far-build",
            "minecraft:overworld",
            ZoneShape.Box.between(9000, -64, 200, 9100, 320, 300),
            ZoneMode.NO_BUILD,
            new UnlockCondition.All(
                List.of(
                    new UnlockCondition.After(Duration.ofDays(7)),
                    new UnlockCondition.DragonKilled())),
            ZoneMode.NO_BUILD,
            List.of(ZoneShape.Box.between(9010, 60, 210, 9020, 80, 220)),
            Optional.of("<red>Keep out</red>"));
    Zone circle =
        Zone.drawn(
            "base",
            "minecraft:overworld",
            new ZoneShape.Cylinder(500, -20, 30, OptionalInt.of(-10), OptionalInt.of(80)));
    List<Zone> shapes =
        List.of(
            Zone.drawn("frontier", "minecraft:overworld", new ZoneShape.OutsideCircle(3000, 0, 50)),
            Zone.drawn("edge", "minecraft:overworld", new ZoneShape.OutsideBox(-5, -6, 7, 8)),
            Zone.drawn("sky", "minecraft:overworld", new ZoneShape.YAbove(200)),
            Zone.drawn("roof", "minecraft:the_nether", new ZoneShape.YBelow(127)));
    ConfigurationNode root = YamlConfigurationLoader.builder().build().createNode();
    ZoneFiles.write(root.node("zones"), zone);
    ZoneFiles.write(root.node("zones"), circle);
    for (Zone shaped : shapes) {
      ZoneFiles.write(root.node("zones"), shaped);
    }
    StringWriter out = new StringWriter();
    YamlConfigurationLoader.builder()
        .nodeStyle(NodeStyle.BLOCK)
        .sink(() -> new BufferedWriter(out))
        .build()
        .save(root);
    // A bare off reads as false in YAML, so it is written quoted, and read back either way.
    assertThat(out.toString()).doesNotContain("afterUnlock: off\n").contains("radius: 30\n");
    Map<String, Zone> read = ZoneFiles.zones(yaml(out.toString()).node("zones"));
    assertThat(read).containsEntry("far-build", zone).containsEntry("base", circle);
    assertThat(read.values()).containsAll(shapes);
    assertThat(out.toString()).contains("y-above: 200\n").contains("y-below: 127\n");
  }

  @Test
  void brokenZonesSayWhere() {
    assertThatThrownBy(() ->
            ZoneFiles.zones(yaml("ring: { shape: { outside: { center: [0, 0], radius: 5 } } }")))
        .isInstanceOf(ZoneFiles.Invalid.class)
        .hasMessageContaining("one circle or one box")
        .extracting(e -> ((ZoneFiles.Invalid) e).path())
        .isEqualTo("zones.ring.shape.outside");
    assertThatThrownBy(() ->
            ZoneFiles.zones(
                yaml("ring: { shape: { outside: { circle: { center: [0, 0], radius: 0 } } } }")))
        .extracting(e -> ((ZoneFiles.Invalid) e).path())
        .isEqualTo("zones.ring.shape.outside.circle.radius");
    assertThatThrownBy(() ->
            ZoneFiles.zones(
                yaml("ring: { shape: { outside: { box: { min: [0, 0, 0], max: [1, 1] } } } }")))
        .extracting(e -> ((ZoneFiles.Invalid) e).path())
        .isEqualTo("zones.ring.shape.outside.box.min");
    assertThatThrownBy(() ->
            ZoneFiles.zones(
                yaml(
                    "ring: { shape: { outside: { circle: { center: [0, 0], radius: 5 }, box: {"
                        + " min: [0, 0], max: [1, 1] } } } }")))
        .extracting(e -> ((ZoneFiles.Invalid) e).path())
        .isEqualTo("zones.ring.shape.outside");
    assertThatThrownBy(() -> ZoneFiles.zones(yaml("sky: { shape: { y-above: high } }")))
        .extracting(e -> ((ZoneFiles.Invalid) e).path())
        .isEqualTo("zones.sky.shape.y-above");
    assertThatThrownBy(() -> ZoneFiles.zones(yaml("sky: { shape: { y-below: 1.5 } }")))
        .extracting(e -> ((ZoneFiles.Invalid) e).path())
        .isEqualTo("zones.sky.shape.y-below");
    assertThatThrownBy(() -> ZoneFiles.zones(yaml("sky: { shape: { sphere: 5 } }")))
        .hasMessageContaining(
            "cylinder, box, polygon, outside, y-above, y-below, union or difference, not sphere");
    assertThatThrownBy(() ->
            ZoneFiles.zones(yaml("base: { shape: { cylinder: { center: [0, 0], radius: -3 } } }")))
        .isInstanceOf(ZoneFiles.Invalid.class)
        .extracting(e -> ((ZoneFiles.Invalid) e).path())
        .isEqualTo("zones.base.shape.cylinder.radius");
    assertThatThrownBy(() ->
            ZoneFiles.zones(
                yaml(
                    "base: { shape: { box: { min: [0, 0, 0], max: [1, 1, 1] } }, afterUnlock:"
                        + " block }")))
        .hasMessageContaining("off or no-build");
    assertThatThrownBy(() ->
            ZoneFiles.zones(yaml("Base: { shape: { box: { min: [0, 0, 0], max: [1, 1, 1] } } }")))
        .hasMessageContaining("lower-case");
    assertThatThrownBy(() -> ZoneFiles.homecoming(yaml("unlock: { date: tomorrow }")))
        .extracting(e -> ((ZoneFiles.Invalid) e).path())
        .isEqualTo("homecoming.unlock.date");
  }
}
