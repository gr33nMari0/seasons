// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.hall;

import com.petepeterepeat.seasons.core.audit.AuditLog;
import com.petepeterepeat.seasons.core.command.Arguments;
import com.petepeterepeat.seasons.core.command.CommandNode;
import com.petepeterepeat.seasons.core.command.CommandSource;
import com.petepeterepeat.seasons.core.config.ConfigHolder;
import com.petepeterepeat.seasons.core.event.Decision;
import com.petepeterepeat.seasons.core.event.Intent;
import com.petepeterepeat.seasons.core.message.Message;
import com.petepeterepeat.seasons.core.message.Messages;
import com.petepeterepeat.seasons.core.port.Displays.Outline;
import com.petepeterepeat.seasons.core.port.Figure;
import com.petepeterepeat.seasons.core.port.InventorySnapshot;
import com.petepeterepeat.seasons.core.port.Menus;
import com.petepeterepeat.seasons.core.port.NeutralItem;
import com.petepeterepeat.seasons.core.port.Platform;
import com.petepeterepeat.seasons.core.port.PlayerId;
import com.petepeterepeat.seasons.core.port.PlayerRef;
import com.petepeterepeat.seasons.core.port.Position;
import com.petepeterepeat.seasons.core.port.ScheduledTask;
import com.petepeterepeat.seasons.core.season.Decorating;
import com.petepeterepeat.seasons.core.season.Phase;
import com.petepeterepeat.seasons.core.season.SeasonState;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * The cell kit (M11 plan, H5; questions 390): while they decorate, an owner's {@code /hof kit} is a
 * wand for their own cell alone. It shows the cell's anchors and a preview of their figure in what
 * they wear, and moves the figure, plaque, archive and entry, or places one that isn't there yet.
 * It never removes an anchor, leaves the cell or touches its gate, and it moves displays, never
 * items. The kit is taken back when its owner leaves the cell or it locks. Server thread only.
 */
public final class CellKit {
  /** {@code /hof kit}. */
  public static final String PERMISSION = "seasons.hof.kit";

  /** How long before a cell locks its owner is reminded of what is missing. */
  static final Duration LAST_CALL = Duration.ofMinutes(5);

  private static final Duration TICK = Duration.ofSeconds(1);

  private static final List<AnchorType> PLACEABLE =
      List.of(
          AnchorType.FIGURE,
          AnchorType.PLAQUE,
          AnchorType.ARCHIVE,
          AnchorType.ENTRY,
          AnchorType.TROPHY);

  private static final Map<AnchorType, String> ICONS =
      Map.of(
          AnchorType.FIGURE, "minecraft:armor_stand",
          AnchorType.ARCHIVE, "minecraft:chest",
          AnchorType.PLAQUE, "minecraft:lectern",
          AnchorType.TROPHY, "minecraft:item_frame",
          AnchorType.ENTRY, "minecraft:oak_door");

  private final Platform platform;
  private final ConfigHolder config;
  private final HallService hall;
  private final CellEdits edits;
  private final AnchorDrag drag;
  private final AuditLog audit;
  private final Clock clock;

  /** Players who may carry a kit: given one, or just joined. */
  private final Set<PlayerId> carrying = new HashSet<>();

  /** Who was told the window is open, and which opening of it. */
  private final Map<PlayerId, Instant> told = new HashMap<>();

  /** Who was reminded that their cell locks, and when it locks. */
  private final Map<PlayerId, Instant> reminded = new HashMap<>();

  private final Set<PlayerId> previewing = new HashSet<>();
  private @Nullable ScheduledTask ticker;

  public CellKit(
      Platform platform,
      ConfigHolder config,
      HallService hall,
      CellEdits edits,
      AnchorDrag drag,
      AuditLog audit,
      Clock clock) {
    this.platform = platform;
    this.config = config;
    this.hall = hall;
    this.edits = edits;
    this.drag = drag;
    this.audit = audit;
    this.clock = clock;
  }

  public void start() {
    ticker = platform.scheduler().runGlobalRepeating(TICK, this::tick);
  }

  public void stop() {
    if (ticker != null) {
      ticker.cancel();
      ticker = null;
    }
    for (PlayerId player : Set.copyOf(previewing)) {
      unpreview(player);
    }
  }

  public CommandNode root() {
    return CommandNode.literal("hof")
        .then(CommandNode.literal("kit").permission(PERMISSION).executes(this::give))
        .build();
  }

  /** {@code /hof kit}: gives the kit to an owner standing in the cell they may decorate. */
  void give(CommandSource source, Arguments arguments) {
    if (source.player().isEmpty()) {
      source.reply(messages().get("hof.player-only"));
      return;
    }
    PlayerId player = source.player().get();
    Optional<HallService.CellRef> here = ownCellHere(player);
    if (here.isEmpty()) {
      source.reply(messages().get("hof.kit.not-here"));
      return;
    }
    if (platform.inventories().carriesKit(player)) {
      source.reply(messages().get("hof.kit.have"));
      return;
    }
    String item = config.get().config().cells().kitItem();
    boolean given =
        platform
            .inventories()
            .giveKit(
                player,
                item.indexOf(':') < 0 ? "minecraft:" + item : item,
                messages().get("hof.kit.name"),
                messages().get("hof.kit.lore"));
    if (!given) {
      source.reply(messages().get("hof.wand.full"));
      return;
    }
    carrying.add(player);
    source.reply(messages().get("hof.kit.given"));
    List<AnchorType> missing = missing(player, here.get());
    if (!missing.isEmpty()) {
      source.reply(messages().get("hof.kit.missing", "what", words(missing)));
    }
  }

  /** A player joined: a kit they left with is taken back, before anything of theirs is archived. */
  public void joined(PlayerId player) {
    carrying.add(player);
    takeUnlessHere(player);
  }

  /** Forgets a player who left. */
  public void left(PlayerId player) {
    drag.drop(player);
    carrying.remove(player);
    unpreview(player);
  }

  /** The season is over: every kit is taken back before anyone is archived. */
  public void lockAll() {
    for (PlayerRef online : platform.players().online()) {
      take(online.id());
    }
  }

  /**
   * The kit's say on a wand click: an owner's, in the cell they may decorate. Anyone else's, or
   * anywhere else, is the admins' wand's.
   */
  public Optional<Decision> decide(Intent intent) {
    if (!(intent instanceof Intent.UseWand use) || admin(use.player())) {
      return Optional.empty();
    }
    PlayerId player = use.player();
    Position block = block(use.block());
    Position front = Wand.offset(block, use.face());
    Optional<HallService.CellRef> ref = ownCell(player, block).or(() -> ownCell(player, front));
    if (ref.isEmpty()) {
      if (drag.holding(player)) {
        drag.cancel(player);
        return Optional.of(Decision.deny(messages().get("hof.kit.not-here")));
      }
      return ownCellHere(player).isPresent()
          ? Optional.of(Decision.deny(messages().get("hof.kit.only-yours")))
          : Optional.empty();
    }
    if (drag.holding(player)) {
      boolean theirs = drag.heldCell(player).equals(Optional.of(ref.get().key()));
      if (use.left() || !theirs) {
        drag.cancel(player);
      } else {
        drag.place(player, block, use.face());
      }
      return Optional.of(new Decision.Deny(Optional.empty()));
    }
    if (use.left()) {
      pickUpAt(player, ref.get(), block, front);
    } else {
      menu(player, ref.get(), block, front, use.face());
    }
    return Optional.of(new Decision.Deny(Optional.empty()));
  }

  private void pickUpAt(PlayerId player, HallService.CellRef ref, Position block, Position front) {
    ref.cell().anchors().stream()
        .filter(a -> PLACEABLE.contains(a.type()) && (a.isAt(block) || a.isAt(front)))
        .findFirst()
        .ifPresentOrElse(
            anchor -> drag.pickUp(player, ref, anchor),
            () -> platform.players().sendMessage(player, messages().get("hof.kit.nothing-here")));
  }

  /** What can go on the block clicked: each anchor, moved here or placed. */
  private void menu(
      PlayerId player, HallService.CellRef ref, Position block, Position front, String face) {
    List<Menus.Choice> choices = new ArrayList<>();
    List<Runnable> actions = new ArrayList<>();
    float yaw = Wand.facing(platform.players().position(player).yaw() + 180f);
    for (AnchorType type : PLACEABLE) {
      List<Anchor> there = ref.cell().anchors(type);
      if (there.size() > 1 || (type == AnchorType.TROPHY && !honoured(player, ref))) {
        // Several archives or trophies: each is picked up where it is.
        continue;
      }
      choices.add(
          new Menus.Choice(
              ICONS.getOrDefault(type, "minecraft:stone"),
              messages()
                  .get(there.isEmpty() ? "hof.kit.place" : "hof.kit.move", "type", name(type))));
      Position spot = type == AnchorType.ARCHIVE || type == AnchorType.PLAQUE ? block : front;
      actions.add(() -> put(player, ref.key(), type, spot, yaw, face));
    }
    ref.cell().anchors().stream()
        .filter(a -> PLACEABLE.contains(a.type()) && (a.isAt(block) || a.isAt(front)))
        .findFirst()
        .ifPresent(anchor -> {
          choices.add(
              new Menus.Choice(
                  "minecraft:piston",
                  messages().get("hof.kit.pick-up", "type", name(anchor.type()))));
          actions.add(() -> drag.pickUp(player, ref, anchor));
        });
    platform
        .menus()
        .openChoice(
            player,
            messages().get("hof.kit.menu"),
            choices,
            index -> {
              platform.menus().close(player);
              if (index >= 0 && index < actions.size()) {
                actions.get(index).run();
              }
            });
  }

  /** Moves the cell's one anchor of a type to a spot, or places it there. */
  private void put(
      PlayerId player, String key, AnchorType type, Position spot, float yaw, String face) {
    Optional<HallService.CellRef> ref = mine(player, key);
    if (ref.isEmpty()) {
      platform.players().sendMessage(player, messages().get("hof.kit.locked"));
      return;
    }
    List<Anchor> there = ref.get().cell().anchors(type);
    CommandSource source = source(player);
    if (!there.isEmpty()) {
      var _ = drag.move(source, key, there.getFirst(), spot, yaw);
    } else {
      Position at =
          new Position(
              spot.dimension(), spot.blockX(), spot.blockY(), spot.blockZ(), Wand.facing(yaw), 0f);
      Anchor anchor = Anchor.of(type, at);
      edits.anchor(
          source,
          ref.get(),
          type == AnchorType.PLAQUE ? anchor.withFacing(PlaqueFit.Facing.of(face)) : anchor);
    }
    audit.record(hall.nameOf(player), "cell-kit", key, "placed", type.id());
  }

  /** Once a second: reminders, the preview, and kits taken back. */
  void tick() {
    Optional<SeasonState> state = hall.seasonState();
    for (PlayerRef online : platform.players().online()) {
      PlayerId player = online.id();
      boolean admin = admin(player);
      if (carrying.contains(player)) {
        takeUnlessHere(player);
      }
      if (state.isEmpty()) {
        continue;
      }
      Optional<HallService.CellRef> cell = hall.cellOf(player, state.get().season());
      if (cell.isEmpty() || !hall.canDecorate(player, cell.get())) {
        unpreview(player);
        continue;
      }
      List<AnchorType> missing = missing(player, cell.get());
      tellOpen(player, state.get(), missing);
      lastCall(player, state.get(), cell.get(), missing);
      boolean here = cell.get().cell().contains(platform.players().position(player));
      boolean holding = here && platform.inventories().holdsWand(player);
      if (here && !missing.isEmpty() && !admin) {
        platform
            .players()
            .actionBar(player, messages().get("hof.kit.still", "what", words(missing)));
      }
      if (holding) {
        preview(player, cell.get());
      } else {
        unpreview(player);
      }
    }
  }

  private void tellOpen(PlayerId player, SeasonState state, List<AnchorType> missing) {
    Optional<Instant> opened = state.decorating().openedAt();
    if (!state.decorating().open()
        || opened.isEmpty()
        || Objects.equals(told.put(player, opened.get()), opened.get())) {
      return;
    }
    platform.players().sendMessage(player, messages().get("hof.kit.opened"));
    if (!missing.isEmpty()) {
      platform
          .players()
          .sendMessage(player, messages().get("hof.kit.missing", "what", words(missing)));
    }
  }

  /** One reminder, five minutes before a cell locks, of what it still lacks. */
  private void lastCall(
      PlayerId player, SeasonState state, HallService.CellRef cell, List<AnchorType> missing) {
    Optional<Instant> locks = locksAt(player, state, cell);
    Instant now = clock.instant();
    if (missing.isEmpty()
        || locks.isEmpty()
        || !now.isBefore(locks.get())
        || now.isBefore(locks.get().minus(LAST_CALL))
        || Objects.equals(reminded.put(player, locks.get()), locks.get())) {
      return;
    }
    platform
        .players()
        .sendMessage(player, messages().get("hof.kit.last-call", "what", words(missing)));
  }

  /** When a cell locks, if that is known: at the countdown's end, or after its owner's archive. */
  private Optional<Instant> locksAt(PlayerId player, SeasonState state, HallService.CellRef cell) {
    Decorating window = state.decorating();
    if (state.phase() instanceof Phase.Countdown countdown
        && cell.gallery().lockAtEnd(config.get().config())) {
      return Optional.of(countdown.endsAt());
    }
    return Optional.ofNullable(window.lockAt().get(player));
  }

  /** The required anchors a cell still lacks; a trophy too, for an owner with something to show. */
  public List<AnchorType> missing(PlayerId owner, HallService.CellRef ref) {
    List<AnchorType> wanted = new ArrayList<>(config.get().config().cells().requiredAnchors());
    if (honoured(owner, ref) && !wanted.contains(AnchorType.TROPHY)) {
      wanted.add(AnchorType.TROPHY);
    }
    wanted.removeIf(type -> ref.cell().anchor(type).isPresent());
    return wanted;
  }

  private boolean honoured(PlayerId owner, HallService.CellRef ref) {
    int season = ref.gallery().season();
    return hall.seasonState()
        .map(s ->
            s.firsts(season).stream().anyMatch(first -> first.player().equals(owner))
                || s.awards(season).map(a -> !a.wonBy(owner).isEmpty()).orElse(false))
        .orElse(false);
  }

  /** What an owner holding the kit sees of their cell; empty for anyone else. */
  public Optional<List<Outline>> outlines(PlayerId player) {
    Optional<HallService.CellRef> here = ownCellHere(player);
    if (here.isEmpty() || !platform.inventories().holdsWand(player)) {
      return Optional.empty();
    }
    List<Outline> boxes = new ArrayList<>();
    Cell cell = here.get().cell();
    cell.bounds()
        .ifPresent(b -> boxes.add(new Outline(b.min(), b.max(), "focus", Optional.empty())));
    for (Anchor anchor : cell.anchors()) {
      if (PLACEABLE.contains(anchor.type())) {
        Position at = block(anchor.at());
        boxes.add(new Outline(at, at, anchor.type().id(), Optional.of(anchor.type().id())));
      }
    }
    boxes.addAll(drag.outlines(player));
    return Optional.of(boxes);
  }

  /** Their figure as it will stand, in what they wear now, seen by them alone. */
  private void preview(PlayerId player, HallService.CellRef ref) {
    Optional<Anchor> anchor = ref.cell().anchor(AnchorType.FIGURE);
    if (anchor.isEmpty() || drawn(ref)) {
      unpreview(player);
      return;
    }
    InventorySnapshot carried = platform.inventories().snapshot(player);
    List<Optional<NeutralItem>> worn = carried.armour();
    // Armour comes feet first; a figure's equipment goes head first.
    List<Optional<NeutralItem>> equipment = new ArrayList<>();
    for (int i = worn.size() - 1; i >= 0; i--) {
      equipment.add(worn.get(i));
    }
    equipment.add(Optional.empty());
    equipment.add(carried.offHand());
    previewing.add(player);
    platform
        .displays()
        .preview(
            player,
            Optional.of(
                new Figure(
                    HallService.standOn(anchor.get().at()),
                    messages().get("hof.kit.preview"),
                    platform.players().skin(player),
                    equipment,
                    "kit-preview",
                    Figure.Kind.MANNEQUIN,
                    ref.cell().pose())));
  }

  /** Whether the cell's real figure stands already, as after its owner's archive. */
  private boolean drawn(HallService.CellRef ref) {
    Bounds bounds = ref.cell().bounds().orElseThrow();
    return platform.displays().tagged(bounds.min(), bounds.max()).stream()
        .anyMatch(shown ->
            DisplayTag.parse(shown.tag())
                .filter(tag -> tag.kind().equals(DisplayTag.FIGURE))
                .isPresent());
  }

  private void unpreview(PlayerId player) {
    if (previewing.remove(player)) {
      platform.displays().preview(player, Optional.empty());
    }
  }

  private void takeUnlessHere(PlayerId player) {
    if (ownCellHere(player).isEmpty()) {
      take(player);
      carrying.remove(player);
    }
  }

  private void take(PlayerId player) {
    drag.drop(player);
    unpreview(player);
    if (platform.inventories().takeKits(player) > 0) {
      platform.players().sendMessage(player, messages().get("hof.kit.taken"));
    }
  }

  private Optional<HallService.CellRef> ownCellHere(PlayerId player) {
    return ownCell(player, platform.players().position(player));
  }

  private Optional<HallService.CellRef> ownCell(PlayerId player, Position at) {
    return hall.cellAt(at).filter(ref -> hall.canDecorate(player, ref));
  }

  private Optional<HallService.CellRef> mine(PlayerId player, String key) {
    return hall.resolve(key) instanceof HallService.Resolved.Found found
            && hall.canDecorate(player, found.ref())
        ? Optional.of(found.ref())
        : Optional.empty();
  }

  /** Anyone the admins' wand belongs to: theirs is never taken, and works as it always did. */
  private boolean admin(PlayerId player) {
    return platform.permissions().has(player, HallCommands.PERMISSION_ADMIN)
        || platform.permissions().has(player, LinkService.PERMISSION_ADMIN)
        || platform.permissions().has(player, Wand.PERMISSION_ZONES);
  }

  private String words(List<AnchorType> types) {
    return String.join(", ", types.stream().map(this::name).toList());
  }

  private String name(AnchorType type) {
    return messages().text("hof.kit.types." + type.id());
  }

  private static Position block(Position at) {
    return Position.of(at.dimension(), at.blockX(), at.blockY(), at.blockZ());
  }

  private CommandSource source(PlayerId player) {
    return new CommandSource() {
      @Override
      public Optional<PlayerId> player() {
        return Optional.of(player);
      }

      @Override
      public void reply(Message message) {
        platform.players().sendMessage(player, message);
      }
    };
  }

  private Messages messages() {
    return config.get().messages();
  }
}
