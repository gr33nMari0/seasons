// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core;

import static org.assertj.core.api.Assertions.assertThat;

import com.petepeterepeat.seasons.api.RecapView;
import com.petepeterepeat.seasons.api.SeasonFigures;
import com.petepeterepeat.seasons.core.announce.Webhooks;
import com.petepeterepeat.seasons.core.history.Bundles;
import com.petepeterepeat.seasons.core.history.SummaryFiles;
import com.petepeterepeat.seasons.core.map.MapPublisher;
import com.petepeterepeat.seasons.core.message.Message;
import com.petepeterepeat.seasons.core.message.Messages;
import com.petepeterepeat.seasons.core.port.Capabilities;
import com.petepeterepeat.seasons.core.port.Capability;
import com.petepeterepeat.seasons.core.port.PlayerRef;
import com.petepeterepeat.seasons.core.scenario.ScenarioHooks;
import com.petepeterepeat.seasons.core.store.SerialWriter;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Season summaries, recaps, history and bundles (M12), through Seasons as a server runs it: a
 * season ends, its summary is written once its awards are, and recaps open.
 */
class RecapsTest {
  @TempDir Path dir;
  private FakePlatform fake = new FakePlatform();
  private Seasons seasons;
  private ScenarioHooks hooks;
  private final List<String> posts = new ArrayList<>();

  private final Webhooks webhooks =
      new Webhooks() {
        @Override
        public void post(URI webhook, String content) {
          posts.add(content);
        }

        @Override
        public void close() {}
      };

  private void start() {
    hooks = TestHooks.of(() -> {});
    seasons =
        new Seasons(
            fake.platform(new Capabilities(EnumSet.allOf(Capability.class)), dir),
            "1.2.3",
            fake.clock,
            webhooks,
            MapPublisher.NONE,
            Map.of("SEASONS_DISCORD_WEBHOOK", "https://discord.example/hook"),
            new SerialWriter(Runnable::run),
            Optional.of(hooks));
    seasons.start();
  }

  private void restart() {
    seasons.stop();
    FakePlatform before = fake;
    fake = new FakePlatform();
    fake.players.putAll(before.players);
    start();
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

  private List<String> runAs(PlayerRef player, String command) {
    TestSource source = new TestSource(Optional.of(player.id()));
    TestCommands.run(fake.commands.getFirst(), source, command);
    return source.text();
  }

  private PlayerRef join(String name) {
    PlayerRef player = fake.join(name);
    if (fake.sessions != null) {
      fake.sessions.joined(player, fake.player(player).saves > 0);
    }
    return player;
  }

  private List<String> broadcasts() {
    return fake.broadcasts.stream().map(Messages::plain).toList();
  }

  private static List<String> book(List<List<Message>> pages) {
    return pages.stream().flatMap(List::stream).map(Messages::plain).toList();
  }

  private void setSpawn(int x, int z) {
    PlayerRef admin = fake.join("Admin");
    fake.player(admin).position =
        com.petepeterepeat.seasons.core.port.Position.of(
            "minecraft:overworld", x + 0.3, -60, z + 0.7);
    TestSource source = new TestSource(Optional.of(admin.id()));
    TestCommands.run(fake.commands.getFirst(), source, "/season spawn set");
    fake.leave(admin);
  }

  /** Season 2 with Alex, Sam and Jo, ended. Jo is offline at the end. */
  private PlayerRef[] playSeasonTwo() {
    start();
    run("/season init 2");
    PlayerRef alex = join("Alex");
    PlayerRef sam = join("Sam");
    PlayerRef jo = join("Jo");
    fake.player(alex)
        .statistics
        .putAll(Map.of("minecraft:deaths", 3L, "minecraft:walk_one_cm", 900_000L));
    fake.player(sam)
        .statistics
        .putAll(Map.of("minecraft:deaths", 9L, "minecraft:walk_one_cm", 300_000L));
    fake.player(jo).statistics.putAll(Map.of("minecraft:walk_one_cm", 100L));
    fake.leave(jo);
    run("/season end --now");
    return new PlayerRef[] {alex, sam, jo};
  }

  @Test
  void theSummaryIsWrittenAndRecapsOpenAtTheIntermission() throws IOException {
    PlayerRef[] p = playSeasonTwo();
    PlayerRef alex = p[0];

    Path file = dir.resolve("world/seasons/data/summaries/s2.json");
    assertThat(file).exists();
    SeasonFigures two = new SummaryFiles(file.getParent()).read(2).orElseThrow();
    assertThat(two.players()).extracting(f -> f.player().name()).containsExactly("Alex", "Sam");
    SeasonFigures.PlayerFigures alexs = two.player(alex.id().uuid()).orElseThrow();
    assertThat(alexs.figure("travelled")).isEqualTo(9000);
    assertThat(alexs.ranks()).containsEntry("travelled", 1).containsEntry("deaths", 2);
    assertThat(two.totals()).containsEntry("travelled", 12000L).containsEntry("deaths", 12L);

    assertThat(broadcasts()).contains("Season 2's recaps are ready. Open yours");
    assertThat(posts).anyMatch(post -> post.startsWith("Season 2's recaps are ready"));
    List<String> opened = book(fake.player(alex).books.getLast());
    assertThat(opened)
        .contains(
            "Your Season 2",
            "Distance travelled: 9,000 blocks, 1st of 2.",
            "Together, 2 players spent 0 seconds, travelled 12,000 blocks and mined 0 diamonds.");
    assertThat(opened).noneMatch(line -> line.contains("deaths:") || line.contains("2nd of 2"));

    // The season card gets the recap's line.
    assertThat(hooks.card(alex.id(), 2).join())
        .contains("Recap: 1st for distance travelled · 1 award");

    // Jo, offline at the end, is archived at login: they join the summary, and theirs opens.
    PlayerRef jo = join("Jo");
    assertThat(seasons.figures().join().getFirst().players()).hasSize(3);
    assertThat(book(fake.player(jo).books.getLast())).contains("Your Season 2");
    // Only once.
    int books = fake.player(jo).books.size();
    fake.leave(jo);
    join("Jo");
    assertThat(fake.player(jo).books).hasSize(books);
  }

  @Test
  void recapsAreSharedUnlessTheirPlayerKeepsThemPrivate() {
    PlayerRef[] p = playSeasonTwo();
    PlayerRef alex = p[0];
    PlayerRef sam = p[1];
    int before = fake.player(sam).books.size();
    fake.denied.put(sam.id(), Set.of("seasons.admin.season"));

    runAs(sam, "/season recap 2 Alex");
    assertThat(fake.player(sam).books).hasSize(before + 1);

    seasons.setRecapHidden(alex.id().uuid(), true).join();
    assertThat(runAs(sam, "/season recap 2 Alex")).contains("Alex keeps their recaps private.");
    RecapView view = seasons.recap(alex.id().uuid(), 2).join().orElseThrow();
    assertThat(view.hidden()).isTrue();
    // Their own, and the console's.
    assertThat(runAs(alex, "/season recap")).isEmpty();
    assertThat(run("/season recap 2 Alex")).contains("Distance travelled: 9,000 blocks, 1st of 2.");
    // The privacy is kept in their record.
    restart();
    assertThat(seasons.recap(alex.id().uuid(), 2).join().orElseThrow().hidden()).isTrue();
  }

  @Test
  void historyAndRecordsAcrossSeasons() {
    PlayerRef[] p = playSeasonTwo();
    PlayerRef alex = p[0];
    setSpawn(300, 300);
    run("/season launch");
    fake.player(alex).statistics.put("minecraft:walk_one_cm", 2_700_000L);
    run("/season end --now");

    assertThat(run("/season history"))
        .anySatisfy(line -> assertThat(line).startsWith("Season 2 "))
        .anySatisfy(line -> assertThat(line).startsWith("Season 3 "));
    assertThat(run("/season records"))
        .contains("Distance travelled: 18,000 blocks by Alex, Season 3");
    List<String> recap = run("/season recap 3 Alex");
    assertThat(recap)
        .contains(
            "Distance travelled: 18,000 blocks, 2 times Season 2's 9,000 blocks.",
            "Server record: 18,000 blocks distance travelled, the most in any season.");
  }

  @Test
  void anUpgradeWritesEveryFinishedSeasonsSummary() throws IOException {
    PlayerRef alex = playSeasonTwo()[0];
    Path summaries = dir.resolve("world/seasons/data/summaries");
    try (Stream<Path> files = Files.list(summaries)) {
      for (Path f : files.toList()) {
        Files.delete(f);
      }
    }
    int books = fake.player(alex).books.size();
    restart();
    assertThat(summaries.resolve("s2.json")).exists();
    assertThat(run("/season summary rebuild 2"))
        .contains("Season 2's summary was written again: 2 players.");
    assertThat(run("/season summary rebuild 9"))
        .contains("Season 9 hasn't ended, so it has no summary yet.");
    // A summary written after the fact opens nobody's book.
    assertThat(fake.player(alex).books).hasSize(books);
  }

  @Test
  void aBundleHoldsTheSeasonsFilesAndVerifies() throws IOException {
    playSeasonTwo();
    List<String> wrote = run("/season export 2");
    assertThat(wrote)
        .anySatisfy(
            line -> assertThat(line).startsWith("Wrote plugins/Seasons/exports/seasons-s2-"));
    Path exports = dir.resolve("plugins/Seasons/exports");
    Path bundle;
    try (Stream<Path> files = Files.list(exports)) {
      bundle = files.filter(f -> f.toString().endsWith(".zip")).findFirst().orElseThrow();
    }
    try (ZipFile zip = new ZipFile(bundle.toFile())) {
      List<String> names = zip.stream().map(ZipEntry::getName).toList();
      assertThat(names)
          .contains("manifest.json", "files/data/summaries/s2.json", "files/data/season.json")
          .anyMatch(n -> n.startsWith("files/data/archives/s2/"))
          .anyMatch(n -> n.startsWith("files/data/players/"))
          .noneMatch(n -> n.startsWith("files/backups/"));
    }
    String name = bundle.getFileName().toString();
    assertThat(run("/season export verify " + name))
        .anySatisfy(line -> assertThat(line).contains("is whole"));

    // A changed byte fails.
    Path broken = exports.resolve("broken.zip");
    try (ZipFile zip = new ZipFile(bundle.toFile());
        OutputStream out = Files.newOutputStream(broken);
        ZipOutputStream copy = new ZipOutputStream(out)) {
      for (ZipEntry entry : zip.stream().toList()) {
        byte[] data = zip.getInputStream(entry).readAllBytes();
        if (entry.getName().equals("files/data/summaries/s2.json")) {
          data[10] ^= 1;
        }
        copy.putNextEntry(new ZipEntry(entry.getName()));
        copy.write(data);
        copy.closeEntry();
      }
    }
    assertThat(Bundles.verify(broken).problems())
        .containsExactly("data/summaries/s2.json has changed");
    assertThat(run("/season export verify broken"))
        .anySatisfy(line -> assertThat(line).contains("fails its checks"));
    assertThat(run("/season export verify ../../etc"))
        .anySatisfy(line -> assertThat(line).contains("no bundle"));
    assertThat(Set.of(run("/season export 7").getFirst()))
        .contains("Season 7 has nothing to export.");
  }
}
