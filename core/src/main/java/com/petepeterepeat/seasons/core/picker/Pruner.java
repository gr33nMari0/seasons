// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.picker;

import com.petepeterepeat.seasons.core.announce.Announcer;
import com.petepeterepeat.seasons.core.audit.AuditLog;
import com.petepeterepeat.seasons.core.command.ArgumentType;
import com.petepeterepeat.seasons.core.command.Arguments;
import com.petepeterepeat.seasons.core.command.CommandNode;
import com.petepeterepeat.seasons.core.command.CommandSource;
import com.petepeterepeat.seasons.core.command.Words;
import com.petepeterepeat.seasons.core.config.ConfigHolder;
import com.petepeterepeat.seasons.core.config.ConfigSnapshot;
import com.petepeterepeat.seasons.core.config.SeasonFile;
import com.petepeterepeat.seasons.core.config.SeasonsConfig;
import com.petepeterepeat.seasons.core.log.SeasonsLog;
import com.petepeterepeat.seasons.core.map.MapPublisher;
import com.petepeterepeat.seasons.core.message.Message;
import com.petepeterepeat.seasons.core.message.Messages;
import com.petepeterepeat.seasons.core.port.Platform;
import com.petepeterepeat.seasons.core.port.Position;
import com.petepeterepeat.seasons.core.zone.Zone;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/**
 * Pruning candidates' land nobody chose (M13): {@code /season prune}. A plan is worked out off the
 * server thread from the region files: Seasons' own previews of losing pins, the areas around past
 * spawn candidates on record, or an area an admin names. A chunk is kept if it is in a zone, the
 * Hall, a season's spawn area or the winner's; if players spent time there; if anything a player
 * made is in it; or if it is next to one kept. The plan is shown first, on BlueMap too; an admin
 * confirms; it is carried out at the next start, before any world loads ({@link PruneRunner}), with
 * a backup. It only ever removes land, so it generates again when someone goes there.
 */
public final class Pruner {
  private static final Logger LOG = SeasonsLog.get();

  /** The y the Hall is looked for at, through a column. */
  private static final int HALL_STEP = 16;

  /** How long a dry run's plan may be confirmed. */
  static final Duration CONFIRM_WITHIN = Duration.ofMinutes(15);

  /** Where a chunk stands in a plan, for drawing it on the map. */
  public enum Mark {
    GOING,
    KEPT
  }

  /** A chunk drawn on the map while a plan is shown. */
  public record Shown(int x, int z, Mark mark) {}

  private final Platform platform;
  private final ConfigHolder config;
  private final Clock clock;
  private final AuditLog audit;
  private final Announcer announcer;
  private final PickerService picker;
  private final MapPublisher maps;
  private final Path seasons;
  private final String permission;
  private final List<Runnable> changed = new ArrayList<>();
  private @Nullable PrunePlan pending;
  private Instant pendingAt = Instant.EPOCH;
  private List<Shown> shown = List.of();
  private boolean scanning;

  /**
   * @param seasons {@code <world>/seasons}
   */
  public Pruner(
      Platform platform,
      ConfigHolder config,
      Clock clock,
      AuditLog audit,
      Announcer announcer,
      PickerService picker,
      MapPublisher maps,
      Path seasons,
      String permission) {
    this.platform = platform;
    this.config = config;
    this.clock = clock;
    this.audit = audit;
    this.announcer = announcer;
    this.picker = picker;
    this.maps = maps;
    this.seasons = seasons;
    this.permission = permission;
  }

  private Messages messages() {
    return config.get().messages();
  }

  private Path planFile() {
    return seasons.resolve("data/prune.json");
  }

  /** Called when the plan on the map changes. */
  public void onChanged(Runnable listener) {
    changed.add(listener);
  }

  /** The chunks of the plan being shown, going in grey and kept in yellow. */
  public List<Shown> shown() {
    return shown;
  }

  /**
   * At startup, after the bootstrap ran a plan: tells admins and the audit log, asks the web map to
   * redraw the regions, and removes backups older than {@code picker.pruneKeep}.
   */
  public void started() {
    try {
      Optional<PrunePlan> plan = PrunePlan.read(planFile());
      if (plan.isPresent() && plan.get().result().filter(r -> !r.reported()).isPresent()) {
        PrunePlan.Result r = plan.get().result().get();
        audit.record(
            "Seasons",
            "prune",
            r.pruned() + " chunks",
            "done",
            "skipped " + r.skipped().size() + ", backup " + r.backup());
        announcer.admins(
            permission,
            "prune.done",
            "count",
            Integer.toString(r.pruned()),
            "skipped",
            Integer.toString(r.skipped().size()),
            "backup",
            r.backup());
        redrawMap(plan.get());
        plan.get()
            .withResult(
                new PrunePlan.Result(
                    r.at(), r.pruned(), r.skipped(), r.backup(), r.emptied(), true))
            .write(planFile());
      }
    } catch (IOException | RuntimeException e) {
      LOG.warn("Can't read the prune's result: {}", e.getMessage());
    }
    removeOldBackups(config.get().config().picker().pruneKeep());
  }

  /** Asks the web map, if any, to draw each pruned region again. */
  private void redrawMap(PrunePlan plan) {
    Set<Long> regions = new LinkedHashSet<>();
    for (PrunePlan.Chunk c : plan.chunks()) {
      regions.add(key(c.x() >> 5, c.z() >> 5));
    }
    List<MapPublisher.Bounds> areas = new ArrayList<>();
    for (long region : regions) {
      // A region is 512 blocks a side.
      int minX = x(region) * 512;
      int minZ = z(region) * 512;
      areas.add(new MapPublisher.Bounds(minX, minZ, minX + 511, minZ + 511));
    }
    maps.redraw(PickerMap.OVERWORLD, areas);
  }

  private void removeOldBackups(Duration keep) {
    Path backups = seasons.resolve("backups");
    if (!Files.isDirectory(backups)) {
      return;
    }
    Instant before = clock.instant().minus(keep);
    try (Stream<Path> list = Files.list(backups)) {
      for (Path dir : list.filter(p -> p.getFileName().toString().startsWith("prune-")).toList()) {
        if (Files.getLastModifiedTime(dir).toInstant().isBefore(before)) {
          deleteTree(dir);
          LOG.info("Removed the prune backup {}, kept {}", dir.getFileName(), keep);
        }
      }
    } catch (IOException e) {
      LOG.warn("Can't tidy the prune backups: {}", e.getMessage());
    }
  }

  private static void deleteTree(Path root) throws IOException {
    try (Stream<Path> files = Files.walk(root)) {
      for (Path p : files.sorted(Comparator.reverseOrder()).toList()) {
        Files.delete(p);
      }
    }
  }

  // Commands

  /** {@code /season prune}. */
  public CommandNode node() {
    return CommandNode.literal("prune")
        .permission(permission)
        .then(
            CommandNode.literal("candidates")
                .executes(this::candidates)
                .then(CommandNode.literal("--dry-run").executes(this::candidatesDry)))
        .then(
            CommandNode.literal("area")
                .then(
                    CommandNode.argument("x", ArgumentType.integer(-30_000_000, 30_000_000))
                        .then(
                            CommandNode.argument("z", ArgumentType.integer(-30_000_000, 30_000_000))
                                .then(
                                    CommandNode.argument("radius", ArgumentType.integer(16, 5000))
                                        .executes(this::area)
                                        .then(
                                            CommandNode.literal("--dry-run")
                                                .executes(this::areaDry))))))
        .then(CommandNode.literal("confirm").executes(this::confirm))
        .then(CommandNode.literal("cancel").executes(this::cancel))
        .then(CommandNode.literal("status").executes(this::status))
        .then(CommandNode.literal("clean").executes(this::clean))
        .build();
  }

  void candidates(CommandSource source, Arguments arguments) {
    plan(source, Optional.empty(), false);
  }

  void candidatesDry(CommandSource source, Arguments arguments) {
    plan(source, Optional.empty(), true);
  }

  void area(CommandSource source, Arguments arguments) {
    plan(
        source,
        Optional.of(
            new int[] {
              arguments.integer("x"), arguments.integer("z"), arguments.integer("radius")
            }),
        false);
  }

  void areaDry(CommandSource source, Arguments arguments) {
    plan(
        source,
        Optional.of(
            new int[] {
              arguments.integer("x"), arguments.integer("z"), arguments.integer("radius")
            }),
        true);
  }

  /** The chunks to look at: losing previews and past candidates, or an admin's area. */
  private Set<Long> wanted(ConfigSnapshot snapshot, Optional<int[]> area) {
    Set<Long> chunks = new LinkedHashSet<>();
    if (area.isPresent()) {
      addCircle(chunks, area.get()[0], area.get()[1], area.get()[2]);
      return chunks;
    }
    Set<String> losing = picker.losingPins();
    for (Previews.Chunk c : picker.previews().generated()) {
      if (losing.contains(c.pin())) {
        chunks.add(key(c.x(), c.z()));
      }
    }
    int radius = snapshot.config().picker().candidateRadius();
    for (SeasonFile file : snapshot.seasons().values()) {
      for (Map.Entry<String, Position> candidate : file.spawnCandidates().entrySet()) {
        Position at = candidate.getValue();
        if (!at.dimension().equals(PickerMap.OVERWORLD)) {
          continue;
        }
        boolean isSpawn =
            snapshot.seasons().values().stream()
                .flatMap(f -> f.spawn().stream())
                .anyMatch(s -> s.blockX() == at.blockX() && s.blockZ() == at.blockZ());
        if (!isSpawn) {
          addCircle(chunks, at.blockX(), at.blockZ(), radius);
        }
      }
    }
    return chunks;
  }

  private static void addCircle(Set<Long> chunks, int x, int z, int radius) {
    for (int cx = (x - radius) >> 4; cx <= (x + radius) >> 4; cx++) {
      for (int cz = (z - radius) >> 4; cz <= (z + radius) >> 4; cz++) {
        if (Math.hypot(cx * 16 + 8 - x, cz * 16 + 8 - z) <= radius + 8) {
          chunks.add(key(cx, cz));
        }
      }
    }
  }

  static long key(int x, int z) {
    return ((long) x << 32) | (z & 0xffffffffL);
  }

  static int x(long key) {
    return (int) (key >> 32);
  }

  static int z(long key) {
    return (int) key;
  }

  /** Why a chunk is kept whatever the files say: a zone, the Hall, a spawn area, the winner. */
  private Optional<String> protectedBy(ConfigSnapshot snapshot, int cx, int cz) {
    int x = cx * 16 + 8;
    int z = cz * 16 + 8;
    SeasonsConfig.Picker settings = snapshot.config().picker();
    for (SeasonFile file : snapshot.seasons().values()) {
      for (Zone zone : file.zones().values()) {
        if (zone.dimension().equals(PickerMap.OVERWORLD)
            && (zone.shape().contains(x, 64, z) || corners(zone, cx, cz))) {
          return Optional.of("zone");
        }
      }
      Optional<Position> spawn =
          file.spawn().filter(s -> s.dimension().equals(PickerMap.OVERWORLD));
      if (spawn.isPresent()
          && Math.hypot(x - spawn.get().blockX(), z - spawn.get().blockZ())
              <= settings.seasonRadius()) {
        return Optional.of("spawn");
      }
    }
    Optional<int[]> winner = picker.winningSpot();
    if (winner.isPresent()
        && Math.hypot(x - winner.get()[0], z - winner.get()[1])
            <= Math.max(settings.candidateRadius(), settings.preview())) {
      return Optional.of("winner");
    }
    for (int y = -64; y < 320; y += HALL_STEP) {
      if (snapshot.inHall(new Position(PickerMap.OVERWORLD, x, y, z, 0, 0))) {
        return Optional.of("hall");
      }
    }
    return Optional.empty();
  }

  private static boolean corners(Zone zone, int cx, int cz) {
    int x0 = cx * 16;
    int z0 = cz * 16;
    return zone.shape().contains(x0, 64, z0)
        || zone.shape().contains(x0 + 15, 64, z0)
        || zone.shape().contains(x0, 64, z0 + 15)
        || zone.shape().contains(x0 + 15, 64, z0 + 15);
  }

  private void plan(CommandSource source, Optional<int[]> area, boolean dry) {
    Messages m = messages();
    ConfigSnapshot snapshot = config.get();
    if (!snapshot.config().picker().prune()) {
      source.reply(m.get("prune.off"));
      return;
    }
    Optional<Path> regions = platform.storage().regionFolder(PickerMap.OVERWORLD);
    if (regions.isEmpty()) {
      source.reply(m.get("prune.no-world"));
      return;
    }
    if (scanning) {
      source.reply(m.get("prune.busy"));
      return;
    }
    Set<Long> wanted = wanted(snapshot, area);
    if (wanted.isEmpty()) {
      source.reply(m.get("prune.nothing"));
      return;
    }
    Map<Long, String> protectedChunks = new LinkedHashMap<>();
    for (long k : wanted) {
      protectedBy(snapshot, x(k), z(k)).ifPresent(why -> protectedChunks.put(k, why));
    }
    scanning = true;
    source.reply(m.get("prune.scanning", "count", Integer.toString(wanted.size())));
    Path folder = java.util.Objects.requireNonNullElse(regions.get().getParent(), regions.get());
    long inhabited = snapshot.config().picker().pruneInhabited().toSeconds() * 20;
    int margin = snapshot.config().picker().pruneMargin();
    String by =
        source
            .player()
            .flatMap(p -> platform.players().find(p))
            .map(p -> p.name())
            .orElse("console");
    platform
        .scheduler()
        .runAsync(() -> {
          try {
            PrunePlan made = scan(folder, wanted, protectedChunks, inhabited, margin, by);
            platform.scheduler().runGlobal(() -> planned(source, made, dry));
          } catch (IOException | RuntimeException e) {
            platform
                .scheduler()
                .runGlobal(() -> {
                  scanning = false;
                  source.reply(m.get("prune.failed", "error", String.valueOf(e.getMessage())));
                });
          }
        });
  }

  /** Reads each wanted chunk and judges it; off the server thread. */
  PrunePlan scan(
      Path folder,
      Set<Long> wanted,
      Map<Long, String> protectedChunks,
      long inhabited,
      int margin,
      String by)
      throws IOException {
    Map<String, Integer> kept = new LinkedHashMap<>();
    Set<Long> keep = new HashSet<>();
    Map<Long, PrunePlan.Chunk> candidates = new LinkedHashMap<>();
    for (long k : wanted) {
      int cx = x(k);
      int cz = z(k);
      Optional<byte[]> region = RegionFiles.raw(folder.resolve("region"), cx, cz);
      if (region.isEmpty()) {
        continue;
      }
      String reason = protectedChunks.get(k);
      Optional<byte[]> entities = RegionFiles.raw(folder.resolve("entities"), cx, cz);
      Optional<String> why =
          reason != null ? Optional.of(reason) : PrunePlan.keep(region, entities, inhabited);
      if (why.isPresent()) {
        keep.add(k);
        kept.merge(why.get(), 1, Integer::sum);
        continue;
      }
      candidates.put(
          k,
          new PrunePlan.Chunk(
              cx,
              cz,
              RegionFiles.hash(region),
              RegionFiles.hash(entities),
              RegionFiles.hash(RegionFiles.raw(folder.resolve("poi"), cx, cz))));
    }
    // Anything kept, players' land beyond the wanted area included, keeps a margin around it.
    // The margin is measured from what is kept for a reason of its own, never from the margin.
    List<PrunePlan.Chunk> going = new ArrayList<>();
    for (Map.Entry<Long, PrunePlan.Chunk> c : candidates.entrySet()) {
      if (nearKept(c.getValue(), keep, folder, inhabited, margin, wanted)) {
        kept.merge("margin", 1, Integer::sum);
      } else {
        going.add(c.getValue());
      }
    }
    return new PrunePlan(
        clock.instant(),
        by,
        folder.toAbsolutePath().toString(),
        going,
        kept,
        false,
        Optional.empty());
  }

  /** Whether a chunk is within the margin of one kept, in the plan or players' land outside it. */
  private static boolean nearKept(
      PrunePlan.Chunk c, Set<Long> keep, Path folder, long inhabited, int margin, Set<Long> wanted)
      throws IOException {
    for (int dx = -margin; dx <= margin; dx++) {
      for (int dz = -margin; dz <= margin; dz++) {
        if (dx == 0 && dz == 0) {
          continue;
        }
        long k = key(c.x() + dx, c.z() + dz);
        if (keep.contains(k)) {
          return true;
        }
        if (!wanted.contains(k)) {
          Optional<byte[]> region =
              RegionFiles.raw(folder.resolve("region"), c.x() + dx, c.z() + dz);
          if (region.isPresent()
              && PrunePlan.keep(
                      region,
                      RegionFiles.raw(folder.resolve("entities"), c.x() + dx, c.z() + dz),
                      inhabited)
                  .isPresent()) {
            return true;
          }
        }
      }
    }
    return false;
  }

  private void planned(CommandSource source, PrunePlan made, boolean dry) {
    scanning = false;
    Messages m = messages();
    pending = made;
    pendingAt = clock.instant();
    List<Shown> marks = new ArrayList<>();
    made.chunks().forEach(c -> marks.add(new Shown(c.x(), c.z(), Mark.GOING)));
    shown = marks;
    changed.forEach(Runnable::run);
    source.reply(
        m.get(
            "prune.plan",
            "going",
            Integer.toString(made.chunks().size()),
            "kept",
            Integer.toString(made.kept().values().stream().mapToInt(Integer::intValue).sum())));
    made.kept()
        .forEach((why, count) ->
            source.reply(
                m.get(
                    "prune.kept-line",
                    "why",
                    m.text("prune.why." + why),
                    "count",
                    Integer.toString(count))));
    if (made.chunks().isEmpty()) {
      source.reply(m.get("prune.nothing-to-go"));
      return;
    }
    source.reply(m.get(dry ? "prune.dry-done" : "prune.confirm-offer"));
  }

  void confirm(CommandSource source, Arguments arguments) {
    Messages m = messages();
    PrunePlan plan = pending;
    if (plan == null
        || plan.chunks().isEmpty()
        || clock.instant().isAfter(pendingAt.plus(CONFIRM_WITHIN))) {
      source.reply(m.get("prune.no-plan"));
      return;
    }
    PrunePlan confirmed = plan.confirmedNow();
    try {
      confirmed.write(planFile());
    } catch (IOException e) {
      source.reply(m.get("prune.failed", "error", String.valueOf(e.getMessage())));
      return;
    }
    pending = null;
    String by =
        source
            .player()
            .flatMap(p -> platform.players().find(p))
            .map(p -> p.name())
            .orElse("console");
    audit.record(by, "prune", plan.chunks().size() + " chunks", "confirmed", "at the next start");
    source.reply(m.get("prune.confirmed", "count", Integer.toString(plan.chunks().size())));
  }

  void cancel(CommandSource source, Arguments arguments) {
    Messages m = messages();
    pending = null;
    shown = List.of();
    changed.forEach(Runnable::run);
    try {
      Optional<PrunePlan> plan = PrunePlan.read(planFile());
      if (plan.isPresent() && plan.get().confirmed() && plan.get().result().isEmpty()) {
        Files.delete(planFile());
        source.reply(m.get("prune.cancelled"));
        return;
      }
    } catch (IOException e) {
      source.reply(m.get("prune.failed", "error", String.valueOf(e.getMessage())));
      return;
    }
    source.reply(m.get("prune.cleared"));
  }

  void status(CommandSource source, Arguments arguments) {
    source.reply(statusLine());
  }

  /** How pruning stands, for {@code /season status} too. */
  public Message statusLine() {
    Messages m = messages();
    try {
      Optional<PrunePlan> plan = PrunePlan.read(planFile());
      if (plan.isEmpty()) {
        return m.get("prune.status-none");
      }
      if (plan.get().result().isPresent()) {
        PrunePlan.Result r = plan.get().result().get();
        return m.get(
            "prune.status-done",
            "count",
            Integer.toString(r.pruned()),
            "skipped",
            Integer.toString(r.skipped().size()),
            "backup",
            r.backup());
      }
      return plan.get().confirmed()
          ? m.get("prune.status-waiting", "count", Integer.toString(plan.get().chunks().size()))
          : m.get("prune.status-none");
    } catch (IOException | RuntimeException e) {
      return m.get("prune.failed", "error", String.valueOf(e.getMessage()));
    }
  }

  void clean(CommandSource source, Arguments arguments) {
    Messages m = messages();
    Path backups = seasons.resolve("backups");
    int removed = 0;
    if (Files.isDirectory(backups)) {
      try (Stream<Path> list = Files.list(backups)) {
        for (Path dir :
            list.filter(p -> p.getFileName().toString().startsWith("prune-")).toList()) {
          deleteTree(dir);
          removed++;
        }
      } catch (IOException e) {
        source.reply(m.get("prune.failed", "error", String.valueOf(e.getMessage())));
        return;
      }
    }
    String by =
        source
            .player()
            .flatMap(p -> platform.players().find(p))
            .map(p -> p.name())
            .orElse("console");
    audit.record(by, "prune", "backups", "removed", Integer.toString(removed));
    source.reply(m.get("prune.cleaned", "count", Integer.toString(removed)));
  }

  /** Words of a command, for tests. */
  static List<String> words(String text) {
    return Words.of(text);
  }

  /** For a consumer that reports the plan's progress, such as the moderator panel. */
  static void report(Consumer<String> to, PrunePlan plan) {
    to.accept(plan.chunks().size() + " going");
  }
}
