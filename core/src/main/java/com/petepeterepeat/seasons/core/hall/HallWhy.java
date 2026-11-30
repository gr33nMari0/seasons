// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.hall;

import com.petepeterepeat.seasons.core.archive.ArchiveFiles;
import com.petepeterepeat.seasons.core.command.ArgumentType;
import com.petepeterepeat.seasons.core.command.Arguments;
import com.petepeterepeat.seasons.core.command.CommandNode;
import com.petepeterepeat.seasons.core.command.CommandSource;
import com.petepeterepeat.seasons.core.config.ConfigHolder;
import com.petepeterepeat.seasons.core.message.Message;
import com.petepeterepeat.seasons.core.message.Messages;
import com.petepeterepeat.seasons.core.player.PlayerLookup;
import com.petepeterepeat.seasons.core.player.PlayerRecord;
import com.petepeterepeat.seasons.core.player.PlayerStore;
import com.petepeterepeat.seasons.core.port.BlockInfo;
import com.petepeterepeat.seasons.core.port.Displays;
import com.petepeterepeat.seasons.core.port.Platform;
import com.petepeterepeat.seasons.core.port.PlayerId;
import com.petepeterepeat.seasons.core.port.Position;
import com.petepeterepeat.seasons.core.store.SerialWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/**
 * Why a cell looks as it does (M11 plan, H2): {@code /hof why <cell|player>} goes through what
 * drawing a cell needs, step by step, and says which step is missing and what to run; {@code /hof
 * player <name>} lists a player's cells, archives and figures across seasons. Merged into the
 * {@code /hof} tree; changes nothing.
 */
public final class HallWhy {
  private final Platform platform;
  private final ConfigHolder config;
  private final HallService hall;
  private final HallRenderer renderer;
  private final ArchiveFiles archives;
  private final SerialWriter writer;
  private final PlayerStore players;
  private final Executor serverThread;

  public HallWhy(
      Platform platform,
      ConfigHolder config,
      HallService hall,
      HallRenderer renderer,
      ArchiveFiles archives,
      SerialWriter writer,
      PlayerStore players) {
    this.platform = platform;
    this.config = config;
    this.hall = hall;
    this.renderer = renderer;
    this.archives = archives;
    this.writer = writer;
    this.players = players;
    this.serverThread = platform.scheduler()::runGlobal;
  }

  public CommandNode root() {
    return CommandNode.literal("hof")
        .then(
            CommandNode.literal("why")
                .permission(HallCommands.PERMISSION_ADMIN)
                .then(CommandNode.argument("subject", ArgumentType.id()).executes(this::why)))
        .then(
            CommandNode.literal("player")
                .permission(HallCommands.PERMISSION_ADMIN)
                .then(CommandNode.argument("player", ArgumentType.word()).executes(this::player)))
        .build();
  }

  /** {@code /hof why <cell|player>}. */
  void why(CommandSource source, Arguments arguments) {
    String what = arguments.string("subject");
    switch (hall.resolve(what)) {
      case HallService.Resolved.Found found -> explain(source, found.ref());
      case HallService.Resolved.Ambiguous ambiguous ->
          source.reply(messages().get("hof.ambiguous-cell", "cell", what));
      case HallService.Resolved.NotFound notFound -> {
        Optional<PlayerId> player = find(what);
        if (player.isEmpty()) {
          source.reply(messages().get("hof.why.unknown", "what", what));
          return;
        }
        List<HallService.CellRef> cells = cells(player.get());
        cells.forEach(ref -> explain(source, ref));
        missing(player.get()).forEach(source::reply);
        if (cells.isEmpty() && missing(player.get()).isEmpty()) {
          source.reply(messages().get("hof.why.no-seasons", "name", hall.nameOf(player.get())));
        }
      }
    }
  }

  /** {@code /hof player <name>}. */
  void player(CommandSource source, Arguments arguments) {
    String name = arguments.string("player");
    Optional<PlayerId> found = find(name);
    if (found.isEmpty()) {
      source.reply(messages().get("hof.unknown-player", "name", name));
      return;
    }
    PlayerId player = found.get();
    Map<Integer, Optional<HallService.CellRef>> seasons = new TreeMap<>();
    players
        .find(player)
        .ifPresent(r -> r.seasons().keySet().forEach(s -> seasons.put(s, Optional.empty())));
    cells(player).forEach(ref -> seasons.put(ref.gallery().season(), Optional.of(ref)));
    if (seasons.isEmpty()) {
      source.reply(messages().get("hof.why.no-seasons", "name", hall.nameOf(player)));
      return;
    }
    var _ =
        writer
            .submit(() -> {
              TreeSet<Integer> archived = new TreeSet<>();
              for (int season : seasons.keySet()) {
                if (archives.exists(player, season)) {
                  archived.add(season);
                }
              }
              return archived;
            })
            .whenCompleteAsync(
                (archived, failure) -> {
                  if (failure != null) {
                    source.reply(messages().get("hof.why.unreadable", "name", name));
                    return;
                  }
                  source.reply(messages().get("hof.player.head", "name", hall.nameOf(player)));
                  seasons.forEach((season, ref) ->
                      source.reply(
                          messages()
                              .get(
                                  "hof.player.line",
                                  "season",
                                  Integer.toString(season),
                                  "cell",
                                  ref.map(HallService.CellRef::key)
                                      .orElseGet(() -> messages().text("hof.player.no-cell")),
                                  "archive",
                                  messages()
                                      .text(
                                          archived.contains(season)
                                              ? "hof.player.archived"
                                              : "hof.player.not-archived"),
                                  "figure",
                                  ref.map(this::figure)
                                      .orElseGet(() -> messages().text("hof.player.nothing")))));
                },
                serverThread);
  }

  /** What stands at a cell's figure anchor, in words. */
  private String figure(HallService.CellRef ref) {
    if (ref.cell().bounds().isEmpty() || !loaded(ref.cell().bounds().get())) {
      return messages().text("hof.player.not-loaded");
    }
    List<String> kinds = shown(ref);
    if (kinds.contains(DisplayTag.FIGURE)) {
      return messages().text("hof.player.drawn");
    }
    return messages()
        .text(
            kinds.contains(DisplayTag.PLACEHOLDER)
                ? "hof.player.placeholder"
                : "hof.player.nothing");
  }

  private void explain(CommandSource source, HallService.CellRef ref) {
    int season = ref.gallery().season();
    Optional<PlayerId> owner = ref.cell().owner(season);
    CompletableFuture<Boolean> archived =
        owner.isEmpty()
            ? CompletableFuture.completedFuture(false)
            : writer.submit(() -> archives.read(owner.get(), season).isPresent());
    var _ =
        archived.whenCompleteAsync(
            (there, failure) -> {
              List<Message> steps =
                  failure == null
                      ? steps(ref, there)
                      : List.of(messages().get("hof.why.unreadable", "name", ref.key()));
              source.reply(messages().get("hof.why.head", "cell", ref.key()));
              steps.forEach(source::reply);
            },
            serverThread);
  }

  /** Each step drawing a cell needs, the missing ones with what to do; server thread. */
  List<Message> steps(HallService.CellRef ref, boolean archived) {
    List<Message> out = new ArrayList<>();
    String key = ref.key();
    Gallery gallery = ref.gallery();
    Cell cell = ref.cell();
    int season = gallery.season();
    String seasonText = Integer.toString(season);
    if (gallery.kind() == Gallery.Kind.LEGACY) {
      return List.of(messages().get("hof.why.legacy", "cell", key));
    }
    if (hall.heldForStamp(gallery.id())) {
      out.add(messages().get("hof.why.stamping", "gallery", gallery.id()));
    }
    if (cell.bounds().isEmpty()) {
      out.add(messages().get("hof.why.no-bounds", "cell", key));
      return out;
    }
    out.add(messages().get("hof.why.has-bounds"));
    boolean museum = gallery.kind() == Gallery.Kind.MUSEUM;
    Optional<PlayerId> owner = cell.owner(season);
    if (!museum) {
      if (owner.isEmpty()) {
        out.add(messages().get("hof.why.no-owner", "cell", key, "season", seasonText));
        return out;
      }
      String name = hall.nameOf(owner.get());
      out.add(messages().get("hof.why.owner", "name", name, "season", seasonText));
      if (archived) {
        out.add(messages().get("hof.why.archived", "name", name, "season", seasonText));
      } else if (!hall.ended(season)) {
        out.add(messages().get("hof.why.playing", "season", seasonText));
      } else {
        out.add(
            messages()
                .get(
                    hall.placeholderShown(ref) ? "hof.why.waiting" : "hof.why.waiting-empty",
                    "name",
                    name,
                    "season",
                    seasonText));
      }
      if (!archived && !hall.placeholderShown(ref)) {
        return out;
      }
    }
    AnchorType main = museum ? AnchorType.TROPHY : AnchorType.FIGURE;
    Optional<Anchor> anchor = cell.anchor(main);
    if (anchor.isEmpty()) {
      out.add(messages().get("hof.why.no-anchor", "cell", key, "type", main.id()));
      return out;
    }
    if (!loaded(cell.bounds().get())) {
      out.add(messages().get("hof.why.not-loaded", "cell", key));
      return out;
    }
    Position at = anchor.get().at();
    BlockInfo block = platform.world().block(at);
    if (!museum && block.solid()) {
      out.add(
          messages()
              .get(
                  "hof.why.blocked",
                  "cell",
                  key,
                  "block",
                  block.type(),
                  "x",
                  Integer.toString(at.blockX()),
                  "y",
                  Integer.toString(at.blockY()),
                  "z",
                  Integer.toString(at.blockZ())));
    }
    hall.plaqueFit(key)
        .filter(fit -> !fit.fits())
        .ifPresent(fit -> out.add(messages().get("hof.check.plaque-no-room", "cell", key)));
    if (renderer.drawing(ref)) {
      out.add(messages().get("hof.why.drawing"));
      return out;
    }
    List<String> kinds = shown(ref);
    boolean figure =
        museum
            ? kinds.contains(DisplayTag.TROPHY)
            : kinds.contains(archived ? DisplayTag.FIGURE : DisplayTag.PLACEHOLDER);
    boolean plaque =
        museum
            || cell.anchor(AnchorType.PLAQUE).isEmpty()
            || kinds.contains(archived ? DisplayTag.PLAQUE : DisplayTag.PLACEHOLDER_PLAQUE);
    if (museum && !figure) {
      out.add(messages().get("hof.why.empty-plinth", "cell", key));
    } else if (figure && plaque) {
      out.add(messages().get("hof.why.drawn"));
    } else {
      out.add(messages().get("hof.why.not-drawn", "cell", key));
    }
    if (!museum && cell.anchor(AnchorType.PLAQUE).isEmpty()) {
      out.add(messages().get("hof.why.no-plaque", "cell", key));
    }
    return out;
  }

  /** For each season a player played and has no cell in, why not. */
  private List<Message> missing(PlayerId player) {
    List<Message> out = new ArrayList<>();
    Optional<PlayerRecord> record = players.find(player);
    if (record.isEmpty()) {
      return out;
    }
    for (int season : new TreeSet<>(record.get().seasons().keySet())) {
      if (hall.cellOf(player, season).isPresent()) {
        continue;
      }
      String key;
      if (hall.seasonGalleries(season).isEmpty()) {
        key = "hof.why.no-gallery";
      } else if (hall.isAlt(player)) {
        key = "hof.why.alt";
      } else if (!hall.earnsCell(record.get(), season)) {
        key = "hof.why.short";
      } else if (hall.lacksFigures(season)) {
        key = "hof.why.no-figures";
      } else if (hall.freeCells(season).isEmpty()) {
        key = "hof.why.none-free";
      } else if (hall.ended(season) && record.get().archivedThrough() < season) {
        key = "hof.why.at-login";
      } else {
        key = "hof.why.not-assigned";
      }
      out.add(
          messages()
              .get(
                  key,
                  "name",
                  hall.nameOf(player),
                  "season",
                  Integer.toString(season),
                  "main",
                  hall.mainOf(player).map(hall::nameOf).orElse("")));
    }
    return out;
  }

  private List<HallService.CellRef> cells(PlayerId player) {
    List<HallService.CellRef> found = new ArrayList<>();
    for (Gallery gallery : hall.galleries()) {
      if (gallery.kind() == Gallery.Kind.SEASON) {
        gallery.cellOf(player).ifPresent(cell -> found.add(new HallService.CellRef(gallery, cell)));
      }
    }
    found.sort(java.util.Comparator.comparingInt(ref -> ref.gallery().season()));
    return found;
  }

  private List<String> shown(HallService.CellRef ref) {
    Bounds bounds = ref.cell().bounds().orElseThrow();
    List<String> kinds = new ArrayList<>();
    for (Displays.Shown display : platform.displays().tagged(bounds.min(), bounds.max())) {
      DisplayTag.parse(display.tag())
          .filter(t -> t.gallery().equals(ref.gallery().id()) && t.cell().equals(ref.cell().id()))
          .ifPresent(t -> kinds.add(t.kind()));
    }
    return kinds;
  }

  private boolean loaded(Bounds bounds) {
    for (int x = bounds.minX() >> 4; x <= bounds.maxX() >> 4; x++) {
      for (int z = bounds.minZ() >> 4; z <= bounds.maxZ() >> 4; z++) {
        if (!platform
            .world()
            .isLoaded(Position.of(bounds.dimension(), x * 16.0, bounds.minY(), z * 16.0))) {
          return false;
        }
      }
    }
    return true;
  }

  private Optional<PlayerId> find(String name) {
    return new PlayerLookup(platform, players).find(name);
  }

  private Messages messages() {
    return config.get().messages();
  }
}
