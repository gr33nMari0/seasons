// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core;

import static org.assertj.core.api.Assertions.assertThat;

import com.petepeterepeat.seasons.core.announce.Webhooks;
import com.petepeterepeat.seasons.core.event.Decision;
import com.petepeterepeat.seasons.core.event.Intent;
import com.petepeterepeat.seasons.core.map.MapPublisher;
import com.petepeterepeat.seasons.core.port.BlockInfo;
import com.petepeterepeat.seasons.core.port.Capabilities;
import com.petepeterepeat.seasons.core.port.Capability;
import com.petepeterepeat.seasons.core.port.DroppedItems.Dropped;
import com.petepeterepeat.seasons.core.port.NeutralItem;
import com.petepeterepeat.seasons.core.port.PlayerRef;
import com.petepeterepeat.seasons.core.port.Position;
import com.petepeterepeat.seasons.core.store.SerialWriter;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * M11's Hall: the interaction policy, trading in the hub, placeholders, {@code /hof why} and the
 * cell kit (questions 387 to 390).
 */
class HallPolicyTest {
  private static final Position HUB = at(-10, 64, 5);
  private static final Position HALLWAY = at(15, 64, 15);
  private static final Position IN_C1 = at(5, 64, 5);
  private static final Position IN_C2 = at(11, 64, 5);

  @TempDir Path dir;
  private final FakePlatform fake = new FakePlatform();
  private Seasons seasons;
  private PlayerRef alex;
  private PlayerRef kim;

  private final Webhooks webhooks =
      new Webhooks() {
        @Override
        public void post(URI webhook, String content) {}

        @Override
        public void close() {}
      };

  private static Position at(int x, int y, int z) {
    return Position.of("minecraft:overworld", x, y, z);
  }

  @BeforeEach
  void setUp() throws IOException {
    Path galleries = dir.resolve("world/seasons/galleries");
    Files.createDirectories(galleries);
    Files.writeString(
        galleries.resolve("season-2.yml"),
        """
        schema-version: 1
        id: season-2
        season: 2
        bounds: { min: [0, 60, 0], max: [30, 80, 20] }
        entry: { pos: [1, 64, 1] }
        cells:
          c1:
            bounds: { min: [4, 64, 4], max: [8, 70, 8] }
            anchors:
              - { type: figure, pos: [6, 64, 7] }
              - { type: entry, pos: [5, 64, 5] }
              - { type: plaque, pos: [7, 64, 7] }
          c2:
            bounds: { min: [10, 64, 4], max: [14, 70, 8] }
            anchors:
              - { type: figure, pos: [12, 64, 7] }
        """);
    Files.writeString(
        dir.resolve("world/seasons/hall.yml"),
        """
        schema-version: 1
        hub: { min: [-30, 60, 0], max: [-1, 80, 20] }
        spawn: { pos: [-15, 64, 10] }
        """);
  }

  private void start(String config) throws IOException {
    Path file = dir.resolve("plugins/Seasons/config.yml");
    Files.createDirectories(file.getParent());
    Files.writeString(file, config);
    seasons =
        new Seasons(
            fake.platform(new Capabilities(EnumSet.allOf(Capability.class)), dir),
            "1.2.3",
            fake.clock,
            webhooks,
            MapPublisher.NONE,
            Map.of(),
            new SerialWriter(Runnable::run),
            Optional.empty());
    seasons.start();
    run("/season init 2");
    alex = join("Alex");
    kim = join("Kim");
    fake.withoutAdmin.add(alex.id());
    fake.withoutAdmin.add(kim.id());
    hof("/hof cell assign season-2:c1 Alex");
    hof("/hof cell assign season-2:c2 Kim");
  }

  @AfterEach
  void stop() {
    if (seasons != null) {
      seasons.stop();
    }
  }

  private List<String> run(String command) {
    TestSource source = TestSource.console();
    TestCommands.run(fake.commands.getFirst(), source, command);
    return source.text();
  }

  private List<String> hof(String command) {
    TestSource source = TestSource.console();
    TestCommands.run(fake.commands.get(1), source, command);
    return source.text();
  }

  private List<String> hofAs(PlayerRef player, String command) {
    TestSource source = new TestSource(Optional.of(player.id()));
    TestCommands.run(fake.commands.get(1), source, command);
    return source.text();
  }

  private PlayerRef join(String name) {
    PlayerRef player = fake.join(name);
    fake.player(player).position = HUB;
    fake.sessions.joined(player, true);
    return player;
  }

  private boolean uses(PlayerRef player, String type, Position block) {
    fake.setBlock(
        block.blockX(),
        block.blockY(),
        block.blockZ(),
        new BlockInfo(type, false, true, false, true));
    return fake.handler.decide(new Intent.UseBlock(player.id(), block, true))
        instanceof Decision.Allow;
  }

  private List<FakePlatform.Drawn> drawn(String kind) {
    return fake.displays.values().stream().filter(d -> d.tag().endsWith("/" + kind)).toList();
  }

  @Test
  void theStrictPolicyIsDoorsAndCushionsOnly() throws IOException {
    start("schema-version: 1\n");
    assertThat(uses(alex, "minecraft:oak_door", HUB)).isTrue();
    for (String type :
        List.of("bell", "lever", "oak_button", "crafting_table", "lectern", "jukebox", "red_bed")) {
      assertThat(uses(alex, "minecraft:" + type, HUB)).as(type).isFalse();
    }
  }

  @Test
  void aKindIsAllowedExactlyWhereThePolicySays() throws IOException {
    start(
        """
        schema-version: 1
        hof:
          interactions:
            sound: [hub, own-cell]
            redstone: [locked-cells]
            craft: [hallways]
            doors: []
        """);
    assertThat(uses(alex, "minecraft:bell", HUB)).isTrue();
    assertThat(uses(alex, "minecraft:bell", HALLWAY)).isFalse();
    assertThat(uses(alex, "minecraft:bell", IN_C1)).isTrue();
    assertThat(uses(alex, "minecraft:bell", IN_C2)).isFalse();
    assertThat(uses(alex, "minecraft:lever", IN_C2)).isTrue();
    assertThat(uses(alex, "minecraft:lever", IN_C1)).isFalse();
    assertThat(uses(alex, "minecraft:loom", HALLWAY)).isTrue();
    assertThat(uses(alex, "minecraft:loom", HUB)).isFalse();
    assertThat(uses(alex, "minecraft:oak_trapdoor", HUB)).isFalse();

    // While Kim decorates theirs, it is someone else's open cell, not a locked one.
    run("/season decorate open");
    assertThat(uses(alex, "minecraft:lever", IN_C2)).isFalse();
  }

  @Test
  void aLecternIsReadOnlyWithABookOnIt() throws IOException {
    start("schema-version: 1\nhof: { interactions: { read: [hub] } }\n");
    assertThat(uses(alex, "minecraft:lectern", HUB)).isFalse();
    fake.containers.put(
        FakePlatform.key(HUB), List.of(Optional.of(FakeItems.item("minecraft:written_book", 1))));
    assertThat(uses(alex, "minecraft:lectern", HUB)).isTrue();
    assertThat(fake.handler.decide(new Intent.TakeBook(alex.id(), HUB)))
        .isInstanceOf(Decision.Deny.class);
  }

  @Test
  void aBoatIsRiddenWhereThePolicySaysAndNeverLeavesTheHall() throws IOException {
    start("schema-version: 1\nhof: { interactions: { ride: [hub] } }\n");
    assertThat(fake.handler.decide(new Intent.Mount(alex.id(), false, "minecraft:oak_boat", HUB)))
        .isEqualTo(Decision.allow());
    assertThat(
            fake.handler.decide(
                new Intent.Mount(alex.id(), false, "minecraft:oak_chest_boat", HUB)))
        .isInstanceOf(Decision.Deny.class);
    assertThat(fake.handler.decide(new Intent.Mount(alex.id(), false, "minecraft:horse", HUB)))
        .isInstanceOf(Decision.Deny.class);
    assertThat(fake.guard.vehicleMayMove(List.of(alex.id()), HUB, at(-100, 64, 5))).isFalse();
    assertThat(fake.guard.vehicleMayMove(List.of(), HUB, at(-100, 64, 5))).isFalse();
    assertThat(fake.guard.vehicleMayMove(List.of(alex.id()), HUB, HALLWAY)).isTrue();
  }

  @Test
  void tradingIsInTheHubOnlyAndOnlyWhenTheSettingSays() throws IOException {
    start("schema-version: 1\nhof: { exchange: after-homecoming }\n");
    PlayerRef admin = fake.join("Admin");
    fake.player(admin).position = at(2000, 70, 2000);
    run("/season end --now");
    assertThat(drops(alex)).isFalse();
    TestCommands.run(
        fake.commands.getFirst(), new TestSource(Optional.of(admin.id())), "/season spawn set");
    run("/season launch");
    fake.player(alex).position = HUB;
    fake.player(kim).position = HUB;
    // A launched season is the Frontier until Homecoming.
    assertThat(drops(alex)).isFalse();
    run("/season unlock homecoming");
    assertThat(drops(alex)).isTrue();
    assertThat(fake.handler.decide(new Intent.PickupItem(kim.id(), HUB)))
        .isEqualTo(Decision.allow());
    fake.player(alex).position = HALLWAY;
    assertThat(drops(alex)).isFalse();
    fake.player(alex).position = IN_C1;
    assertThat(drops(alex)).isFalse();
  }

  private boolean drops(PlayerRef player) {
    return fake.handler.decide(new Intent.DropItem(player.id())) instanceof Decision.Allow;
  }

  private Dropped lying(PlayerRef by, Position where, boolean fresh) {
    Dropped item =
        new Dropped(
            UUID.randomUUID(),
            by.id(),
            FakeItems.item("minecraft:diamond", 3),
            where,
            fresh,
            Duration.ofSeconds(10));
    fake.floor.add(item);
    return item;
  }

  @Test
  void whatIsLeftOnTheFloorGoesBackToWhoeverDroppedIt() throws IOException {
    start("schema-version: 1\nhof: { exchange: always }\n");
    lying(alex, HUB, true);
    fake.tick();
    assertThat(fake.floor).hasSize(1);

    // Rolled off the hub's floor.
    lying(alex, HALLWAY, true);
    fake.tick();
    assertThat(fake.floor).hasSize(1);
    assertThat(carries(alex)).isEqualTo(1);

    // Read back from the world after a restart: it may be in the vault already, so only there, and
    // the same item found again adds nothing.
    Dropped again = lying(alex, HUB, false);
    fake.tick();
    fake.floor.add(again);
    fake.tick();
    assertThat(fake.floor).hasSize(1);
    assertThat(carries(alex)).isEqualTo(1);
    assertThat(
            new com.petepeterepeat.seasons.core.archive.VaultFiles(
                    dir.resolve("world/seasons/data/vaults"))
                .read(alex.id())
                .returned())
        .hasSize(1);

    // The end countdown starts: trading is over.
    run("/season end");
    fake.tick();
    assertThat(fake.floor).isEmpty();
    assertThat(carries(alex)).isEqualTo(2);
  }

  @Test
  void aPlayerWhoLeavesTakesTheirItemsAndOneWithNoRoomFindsThemInTheVault() throws IOException {
    start("schema-version: 1\nhof: { exchange: always }\n");
    lying(alex, HUB, true);
    fake.sessions.left(alex.id());
    assertThat(fake.floor).isEmpty();
    assertThat(carries(alex)).isEqualTo(1);

    lying(kim, HUB, true);
    fake.leave(kim);
    run("/season end");
    fake.tick();
    assertThat(fake.floor).isEmpty();
    assertThat(Files.exists(dir.resolve("world/seasons/data/vaults/" + kim.id() + ".dat")))
        .isTrue();
  }

  private long carries(PlayerRef player) {
    NeutralItem diamonds = FakeItems.item("minecraft:diamond", 3);
    return fake.player(player).inventory.storage().stream()
        .filter(Optional.of(diamonds)::equals)
        .count();
  }

  @Test
  void aCellWhoseOwnerIsAwayShowsAPlaceholderUntilTheyAreArchived() throws IOException {
    start("schema-version: 1\n");
    fake.leave(kim);
    run("/season end --now");
    assertThat(drawn("placeholder"))
        .singleElement()
        .satisfies(d -> assertThat(d.tag()).contains("/c2/"));
    assertThat(drawn("figure"))
        .singleElement()
        .satisfies(d -> assertThat(d.tag()).contains("/c1/"));
    assertThat(hof("/hof why season-2:c2")).anyMatch(l -> l.contains("hasn't logged in since"));
    assertThat(hof("/hof player Kim")).anyMatch(l -> l.contains("placeholder drawn"));

    kim = join("Kim");
    assertThat(drawn("placeholder")).isEmpty();
    assertThat(drawn("figure")).hasSize(2);
    assertThat(hof("/hof why Kim")).anyMatch(l -> l.contains("Nothing is missing"));
  }

  @Test
  void placeholdersCanBeTurnedOffAndAskedForByHand() throws IOException {
    start("schema-version: 1\ncells: { placeholder: false }\n");
    fake.leave(kim);
    run("/season end --now");
    assertThat(drawn("placeholder")).isEmpty();
    assertThat(hof("/hof cell placeholder season-2:c2 Kim"))
        .containsExactly("Cell season-2:c2 shows a placeholder of Kim for Season 2.");
    assertThat(drawn("placeholder")).hasSize(1);
    assertThat(hof("/hof cell card season-2:c2 edit Founder|Built the farm"))
        .containsExactly("Wrote season-2:c2's card.");
    assertThat(hof("/hof cell card season-2:c2")).contains("  Founder", "  Built the farm");
    assertThat(hof("/hof cell card season-2:c1 edit Hi"))
        .singleElement()
        .asString()
        .contains("comes from its player's archive");
    assertThat(hof("/hof cell placeholder season-2:c2 none"))
        .containsExactly("Cell season-2:c2 has no placeholder of its own now.");
    assertThat(drawn("placeholder")).isEmpty();
  }

  @Test
  void whyNamesEachMissingStep() throws IOException {
    start("schema-version: 1\n");
    assertThat(hof("/hof why season-2:c1")).anyMatch(l -> l.contains("still being played"));
    hof("/hof cell unassign season-2:c1");
    assertThat(hof("/hof why season-2:c1")).anyMatch(l -> l.contains("Nobody owns it"));
    run("/season end --now");
    fake.setBlock(12, 64, 7, new BlockInfo("minecraft:stone", true, false, false));
    assertThat(hof("/hof why season-2:c2")).anyMatch(l -> l.contains("is in the way"));
    assertThat(hof("/hof why nobody")).containsExactly("There is no cell or player nobody.");
  }

  @Test
  void theKitMovesAnOwnersAnchorsInTheirOwnCellOnlyWhileTheyDecorate() throws IOException {
    start("schema-version: 1\n");
    fake.player(alex).position = IN_C1;
    assertThat(hofAs(alex, "/hof kit"))
        .containsExactly("The kit works in your own cell, while you may decorate it.");
    run("/season decorate open");
    assertThat(hofAs(alex, "/hof kit")).anyMatch(l -> l.equals("Still to place: archive."));

    // Right-click the floor: the figure moves there.
    use(alex, at(5, 63, 6), "up", false);
    fake.choices.getLast().click("minecraft:armor_stand");
    assertThat(anchor("figure")).contains("5, 64, 6");
    // An archive, which it lacks, goes on the block clicked.
    use(alex, at(8, 64, 8), "up", false);
    fake.choices.getLast().click("minecraft:chest");
    assertThat(anchor("archive")).contains("8, 64, 8");
    // Nothing in someone else's cell, and no gate.
    int menus = fake.choices.size();
    use(alex, at(11, 63, 6), "up", false);
    assertThat(fake.choices).hasSize(menus);
    assertThat(fake.choices.getLast().icons()).doesNotContain("minecraft:iron_bars");
    // Out of the cell the kit is taken back.
    fake.player(alex).position = HUB;
    fake.tick();
    assertThat(fake.wands).doesNotContain(alex.id());
  }

  private void use(PlayerRef player, Position block, String face, boolean left) {
    fake.handler.decide(new Intent.UseWand(player.id(), block, face, left, false));
  }

  private String anchor(String type) {
    return hof("/hof cell anchors season-2:c1").stream()
        .filter(l -> l.contains(type))
        .findFirst()
        .orElse("");
  }
}
