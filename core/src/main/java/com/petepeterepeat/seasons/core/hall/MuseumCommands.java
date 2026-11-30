// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.hall;

import com.petepeterepeat.seasons.core.command.ArgumentType;
import com.petepeterepeat.seasons.core.command.Arguments;
import com.petepeterepeat.seasons.core.command.CommandNode;
import com.petepeterepeat.seasons.core.command.CommandSource;
import com.petepeterepeat.seasons.core.command.Positions;
import com.petepeterepeat.seasons.core.command.Words;
import com.petepeterepeat.seasons.core.config.ConfigHolder;
import com.petepeterepeat.seasons.core.message.Messages;
import com.petepeterepeat.seasons.core.port.Platform;
import com.petepeterepeat.seasons.core.port.Position;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.regex.Pattern;

/**
 * Setting up museums by command (M11 plan, M1 and M3; questions 392 and 393): {@code /hof museum
 * create}, plinths and egg plinths at a block, a tour of floating links from plinth to plinth, a
 * board of a season's firsts and awards, and {@code /hof gallery kind}. Merged into the {@code
 * /hof} tree.
 */
public final class MuseumCommands {
  private static final String OVERWORLD = "minecraft:overworld";
  private static final String OFF = "off";
  private static final String NONE = "none";

  /** How far away a looked-at block can be. */
  private static final int REACH = 6;

  /** How high over a plinth's own block its cell reaches, for the item and its plaque. */
  private static final int PLINTH_HEIGHT = 2;

  /** How far a board's cell reaches around its block, for the text to fit in. */
  private static final int BOARD_REACH = 2;

  private final Platform platform;
  private final ConfigHolder config;
  private final HallService hall;
  private final CellEdits edits;
  private final Reconciler reconciler;

  public MuseumCommands(
      Platform platform,
      ConfigHolder config,
      HallService hall,
      CellEdits edits,
      Reconciler reconciler) {
    this.platform = platform;
    this.config = config;
    this.hall = hall;
    this.edits = edits;
    this.reconciler = reconciler;
  }

  public CommandNode root() {
    return CommandNode.literal("hof")
        .then(
            CommandNode.literal("gallery")
                .permission(HallCommands.PERMISSION_ADMIN)
                .then(
                    CommandNode.literal("kind")
                        .then(
                            CommandNode.argument("gallery", ArgumentType.word())
                                .then(
                                    CommandNode.argument("kind", ArgumentType.word())
                                        .suggests((s, t) -> List.of("season", "museum", "legacy"))
                                        .executes(this::kind)
                                        .then(
                                            CommandNode.argument(
                                                    "season",
                                                    ArgumentType.integer(1, Integer.MAX_VALUE))
                                                .executes(this::kind))))))
        .then(
            CommandNode.literal("museum")
                .permission(HallCommands.PERMISSION_ADMIN)
                .then(
                    CommandNode.literal("create")
                        .then(
                            CommandNode.argument("museum", ArgumentType.word())
                                .executes(this::create)))
                .then(
                    CommandNode.literal("plinth")
                        .then(
                            CommandNode.literal("add")
                                .then(
                                    CommandNode.argument("museum", ArgumentType.word())
                                        .executes(this::plinth)
                                        .then(
                                            CommandNode.argument("at", ArgumentType.greedy())
                                                .executes(this::plinth))))
                        .then(
                            CommandNode.literal("egg")
                                .then(
                                    CommandNode.argument("museum", ArgumentType.word())
                                        .then(
                                            CommandNode.argument(
                                                    "season",
                                                    ArgumentType.integer(1, Integer.MAX_VALUE))
                                                .executes(this::egg)
                                                .then(
                                                    CommandNode.argument(
                                                            "at", ArgumentType.greedy())
                                                        .executes(this::egg))))))
                .then(
                    CommandNode.literal("board")
                        .then(
                            CommandNode.argument("museum", ArgumentType.word())
                                .then(
                                    CommandNode.argument(
                                            "season", ArgumentType.integer(1, Integer.MAX_VALUE))
                                        .executes(this::board)
                                        .then(
                                            CommandNode.argument("at", ArgumentType.greedy())
                                                .executes(this::board)))))
                .then(
                    CommandNode.literal("tour")
                        .then(
                            CommandNode.argument("museum", ArgumentType.word())
                                .executes(this::tour)
                                .then(
                                    CommandNode.argument("plinths", ArgumentType.greedy())
                                        .suggests((s, t) -> List.of(OFF))
                                        .executes(this::tour)))))
        .build();
  }

  public void create(CommandSource source, Arguments arguments) {
    String id = arguments.string("museum");
    if (!GalleryFiles.ID.matcher(id).matches()) {
      source.reply(messages().get("hof.bad-id"));
      return;
    }
    if (hall.gallery(id).isPresent()) {
      source.reply(messages().get("hof.gallery.exists", "gallery", id));
      return;
    }
    if (config.get().galleriesLeftOut().containsKey(id)) {
      source.reply(messages().get("hof.gallery.left-out", "gallery", id));
      return;
    }
    String dimension =
        source.player().map(p -> platform.players().position(p).dimension()).orElse(OVERWORLD);
    edits.saved(
        source,
        hall.save(Gallery.create(id, 0, dimension).withKind(Gallery.Kind.MUSEUM)),
        messages().get("hof.museum.created", "museum", id),
        () -> edits.hint(source, "hof.museum.create", "museum", id));
  }

  /** {@code /hof gallery kind}: refused while the gallery has owned cells. */
  void kind(CommandSource source, Arguments arguments) {
    Optional<Gallery> found = gallery(source, arguments.string("gallery"));
    if (found.isEmpty()) {
      return;
    }
    Gallery gallery = found.get();
    String name = arguments.string("kind");
    Gallery.Kind kind;
    switch (name) {
      case "season" -> kind = Gallery.Kind.SEASON;
      case "museum" -> kind = Gallery.Kind.MUSEUM;
      case "legacy" -> kind = Gallery.Kind.LEGACY;
      default -> {
        source.reply(messages().get("hof.gallery.bad-kind", "kind", name));
        return;
      }
    }
    if (edits.held(source, gallery)) {
      return;
    }
    Optional<Cell> owned = gallery.cells().stream().filter(c -> !c.owners().isEmpty()).findFirst();
    if (owned.isPresent()) {
      source.reply(
          messages()
              .get(
                  "hof.gallery.kind-owned",
                  "gallery",
                  gallery.id(),
                  "cell",
                  gallery.id() + ":" + owned.get().id()));
      return;
    }
    boolean eggs =
        gallery.cells().stream()
            .anyMatch(c ->
                c.board().isPresent() || c.anchors().stream().anyMatch(a -> a.egg().isPresent()));
    if (kind != Gallery.Kind.MUSEUM && eggs) {
      source.reply(messages().get("hof.gallery.kind-eggs", "gallery", gallery.id()));
      return;
    }
    int season =
        arguments.values().containsKey("season")
            ? arguments.integer("season")
            : kind == Gallery.Kind.MUSEUM ? 0 : gallery.season();
    if (kind != Gallery.Kind.MUSEUM && season < 1) {
      source.reply(
          messages().get("hof.gallery.kind-season", "gallery", gallery.id(), "kind", name));
      return;
    }
    edits.saved(
        source,
        hall.save(gallery.withKind(kind).withSeason(season)),
        messages()
            .get(
                kind == Gallery.Kind.MUSEUM ? "hof.gallery.kind-museum" : "hof.gallery.kind-set",
                "gallery",
                gallery.id(),
                "kind",
                name,
                "season",
                Integer.toString(season)));
  }

  /** {@code /hof museum plinth add}: a plinth on the block looked at, or at a typed position. */
  void plinth(CommandSource source, Arguments arguments) {
    museum(source, arguments)
        .ifPresent(museum -> {
          Optional<Position> top = top(source, arguments, museum);
          if (top.isPresent()) {
            place(source, museum, nextId(museum, "p"), top.get(), OptionalInt.empty());
          }
        });
  }

  /** {@code /hof museum plinth egg}: a season's egg plinth. */
  void egg(CommandSource source, Arguments arguments) {
    int season = arguments.integer("season");
    museum(source, arguments)
        .ifPresent(museum -> {
          if (Museum.hasEggPlinth(hall.galleries(), season)) {
            source.reply(
                messages().get("hof.museum.egg-exists", "season", Integer.toString(season)));
            return;
          }
          Optional<Position> top = top(source, arguments, museum);
          if (top.isPresent()) {
            place(
                source,
                museum,
                freeId(museum, "egg-s" + season),
                top.get(),
                OptionalInt.of(season));
          }
        });
  }

  private void place(
      CommandSource source, Gallery museum, String id, Position top, OptionalInt egg) {
    Bounds bounds =
        Bounds.between(
            top.dimension(),
            top.blockX(),
            top.blockY(),
            top.blockZ(),
            top.blockX(),
            top.blockY() + PLINTH_HEIGHT,
            top.blockZ());
    Anchor trophy = new Anchor(AnchorType.TROPHY, top, OptionalInt.empty(), egg);
    Cell cell = Cell.create(id).withBounds(bounds).withAnchor(trophy);
    if (!fits(source, museum, cell)) {
      return;
    }
    Gallery next = museum.withCell(cell);
    edits.saved(
        source,
        hall.save(next),
        messages()
            .get(
                egg.isPresent() ? "hof.museum.egg-added" : "hof.museum.plinth-added",
                CellEdits.with(
                    CellEdits.place("plinth", museum.id() + ":" + id, top),
                    "season",
                    egg.isPresent() ? Integer.toString(egg.getAsInt()) : "")),
        () -> {
          draw(new HallService.CellRef(next, cell));
          edits.hint(source, "hof.museum.plinth", "plinth", museum.id() + ":" + id);
        });
  }

  /** {@code /hof museum board}: a season's firsts and awards as text, on the block looked at. */
  void board(CommandSource source, Arguments arguments) {
    int season = arguments.integer("season");
    Optional<Gallery> found = museum(source, arguments);
    if (found.isEmpty()) {
      return;
    }
    Gallery museum = found.get();
    if (arguments.optionalString("at").map(String::trim).filter(NONE::equals).isPresent()) {
      removeBoards(source, museum, season);
      return;
    }
    Optional<Position> at = block(source, arguments, museum);
    if (at.isEmpty()) {
      return;
    }
    Position block = at.get();
    Bounds wide =
        Bounds.between(
            block.dimension(),
            block.blockX() - BOARD_REACH,
            block.blockY() - 1,
            block.blockZ() - BOARD_REACH,
            block.blockX() + BOARD_REACH,
            block.blockY() + BOARD_REACH,
            block.blockZ() + BOARD_REACH);
    // As much room as there is: a board on a wall near a plinth still has its own block.
    Bounds own = wide;
    for (int reach = BOARD_REACH; reach >= 0; reach--) {
      own =
          Bounds.between(
              block.dimension(),
              block.blockX() - reach,
              block.blockY() - (reach == 0 ? 0 : 1),
              block.blockZ() - reach,
              block.blockX() + reach,
              block.blockY() + reach,
              block.blockZ() + reach);
      Bounds tried = own;
      if (museum.bounds().map(g -> g.contains(tried)).orElse(false)
          && museum.cells().stream()
              .noneMatch(c -> c.bounds().map(b -> b.overlaps(tried)).orElse(false))) {
        break;
      }
    }
    String id = freeId(museum, "board-s" + season);
    Cell cell =
        Cell.create(id)
            .withBounds(own)
            .withAnchor(Anchor.of(AnchorType.PLAQUE, block))
            .withBoard(OptionalInt.of(season));
    if (!fits(source, museum, cell)) {
      return;
    }
    Gallery next = museum.withCell(cell);
    edits.saved(
        source,
        hall.save(next),
        messages()
            .get(
                "hof.museum.board-added",
                CellEdits.with(
                    CellEdits.place("board", museum.id() + ":" + id, block),
                    "season",
                    Integer.toString(season))),
        () -> draw(new HallService.CellRef(next, cell)));
  }

  private void removeBoards(CommandSource source, Gallery museum, int season) {
    Gallery next = museum;
    for (Cell cell : museum.cells()) {
      if (cell.board().equals(OptionalInt.of(season))) {
        clear(museum, cell);
        next = next.withoutCell(cell.id());
      }
    }
    if (next.cells().size() == museum.cells().size()) {
      source.reply(
          messages()
              .get(
                  "hof.museum.no-board",
                  "museum",
                  museum.id(),
                  "season",
                  Integer.toString(season)));
      return;
    }
    edits.saved(
        source,
        hall.save(next),
        messages()
            .get(
                "hof.museum.board-removed",
                "museum",
                museum.id(),
                "season",
                Integer.toString(season)));
  }

  /**
   * {@code /hof museum tour}: numbered floating links from each plinth to the next and the one
   * before, in the order given or the order they were made. They are ordinary links, named after
   * the museum, so making the tour again replaces them and {@code off} removes them.
   */
  void tour(CommandSource source, Arguments arguments) {
    Optional<Gallery> found = museum(source, arguments);
    if (found.isEmpty()) {
      return;
    }
    Gallery museum = found.get();
    if (hall.hallLeftOut()) {
      source.reply(messages().get("hof.museum.links-left-out"));
      return;
    }
    List<String> words = Words.of(arguments.optionalString("plinths").orElse(""));
    HallLayout bare = withoutTour(museum);
    if (words.equals(List.of(OFF))) {
      edits.saved(
          source,
          hall.saveHall(bare),
          messages().get("hof.museum.tour-off", "museum", museum.id()));
      return;
    }
    List<Cell> stops = new ArrayList<>();
    for (String word : words) {
      String id =
          word.startsWith(museum.id() + ":") ? word.substring(museum.id().length() + 1) : word;
      Optional<Cell> cell = museum.cell(id).filter(c -> c.anchor(AnchorType.TROPHY).isPresent());
      if (cell.isEmpty()) {
        source.reply(messages().get("museum.unknown", "anchor", word));
        return;
      }
      stops.add(cell.get());
    }
    if (stops.isEmpty()) {
      museum.cells().stream()
          .filter(c -> c.anchor(AnchorType.TROPHY).isPresent())
          .forEach(stops::add);
    }
    if (stops.size() < 2) {
      source.reply(messages().get("hof.museum.tour-short", "museum", museum.id()));
      return;
    }
    HallLayout next = bare;
    for (int i = 0; i < stops.size(); i++) {
      String number = (i + 1) + "/" + stops.size();
      Cell here = stops.get(i);
      if (i > 0) {
        next =
            next.withLink(
                stop(
                    museum,
                    here,
                    tourId(museum, i + 1, "back"),
                    stops.get(i - 1),
                    messages().text("hof.museum.tour-back", "n", number),
                    -1));
      }
      if (i < stops.size() - 1) {
        next =
            next.withLink(
                stop(
                    museum,
                    here,
                    tourId(museum, i + 1, "on"),
                    stops.get(i + 1),
                    messages().text("hof.museum.tour-on", "n", number),
                    1));
      }
    }
    edits.saved(
        source,
        hall.saveHall(next),
        messages()
            .get(
                "hof.museum.tour-set",
                "museum",
                museum.id(),
                "count",
                Integer.toString(stops.size())));
  }

  private HallLayout.Link stop(
      Gallery museum, Cell here, String id, Cell to, String text, int side) {
    Position trophy = here.anchor(AnchorType.TROPHY).orElseThrow().at();
    Position stand = inFront(museum, here);
    double dx = trophy.blockX() - stand.blockX();
    double dz = trophy.blockZ() - stand.blockZ();
    double length = Math.max(1, Math.hypot(dx, dz));
    // To the left and right of the plinth as seen from where a visitor stands.
    Position label =
        Position.of(
            trophy.dimension(),
            trophy.blockX() + 0.5 - side * dz / length * 0.9,
            trophy.blockY() + 0.2,
            trophy.blockZ() + 0.5 + side * dx / length * 0.9);
    return HallLayout.Link.of(
        id,
        Optional.of(new HallLayout.Target.At(inFront(museum, to))),
        List.of(new HallLayout.Trigger.Text(label, List.of(text), 0.6, "center", 0, true)),
        HallLayout.Access.EVERYONE);
  }

  /** Where a visitor stands to look at a plinth: the free floor two blocks off, facing it. */
  private Position inFront(Gallery museum, Cell cell) {
    Position trophy = cell.anchor(AnchorType.TROPHY).orElseThrow().at();
    int[][] sides = {{0, 2}, {0, -2}, {2, 0}, {-2, 0}, {0, 1}, {0, -1}, {1, 0}, {-1, 0}};
    Position fallback = null;
    for (int[] side : sides) {
      for (int dy = 0; dy >= -2; dy--) {
        Position spot =
            Position.of(
                trophy.dimension(),
                trophy.blockX() + side[0],
                trophy.blockY() + dy,
                trophy.blockZ() + side[1]);
        if (!museum.contains(spot)) {
          continue;
        }
        Position facing =
            new Position(
                spot.dimension(),
                spot.blockX(),
                spot.blockY(),
                spot.blockZ(),
                yaw(side[0], side[1]),
                0f);
        if (fallback == null) {
          fallback = facing;
        }
        if (platform.world().block(spot).passable()
            && platform
                .world()
                .block(
                    Position.of(spot.dimension(), spot.blockX(), spot.blockY() + 1, spot.blockZ()))
                .passable()
            && platform
                .world()
                .block(
                    Position.of(spot.dimension(), spot.blockX(), spot.blockY() - 1, spot.blockZ()))
                .solid()) {
          return facing;
        }
      }
    }
    return fallback == null ? trophy : fallback;
  }

  /** The yaw that looks back along an offset: from the south (z +2) a visitor looks north. */
  private static float yaw(int dx, int dz) {
    if (dz != 0) {
      return dz > 0 ? 180f : 0f;
    }
    return dx > 0 ? 90f : -90f;
  }

  private static String tourId(Gallery museum, int n, String way) {
    return tourPrefix(museum) + n + "-" + way;
  }

  /** A museum's tour links' ids start so; a long museum id is cut short and told apart. */
  private static String tourPrefix(Gallery museum) {
    String id = museum.id();
    if (id.length() > 18) {
      id = id.substring(0, 9) + String.format(Locale.ROOT, "%08x", id.hashCode());
    }
    return "tour-" + id + "-";
  }

  /** Whether a link is a stop of a museum's tour, and not of another whose id begins the same. */
  private static boolean isTour(Gallery museum, String link) {
    String prefix = tourPrefix(museum);
    return link.startsWith(prefix) && TOUR_STOP.matcher(link.substring(prefix.length())).matches();
  }

  private static final Pattern TOUR_STOP = Pattern.compile("\\d+-(on|back)");

  private HallLayout withoutTour(Gallery museum) {
    HallLayout layout = hall.layout();
    for (String id : List.copyOf(layout.links().keySet())) {
      if (isTour(museum, id)) {
        layout = layout.withoutLink(id);
      }
    }
    return layout;
  }

  private boolean fits(CommandSource source, Gallery museum, Cell cell) {
    if (museum.bounds().isEmpty()) {
      source.reply(messages().get("hof.museum.no-bounds", "museum", museum.id()));
      return false;
    }
    if (!museum.bounds().get().contains(cell.bounds().orElseThrow())) {
      source.reply(messages().get("hof.museum.outside", "museum", museum.id()));
      return false;
    }
    Optional<Cell> over =
        museum.cells().stream()
            .filter(c -> c.bounds().map(b -> b.overlaps(cell.bounds().orElseThrow())).orElse(false))
            .findFirst();
    if (over.isPresent()) {
      source.reply(
          messages()
              .get(
                  "hof.cell.overlaps",
                  "cell",
                  museum.id() + ":" + cell.id(),
                  "other",
                  museum.id() + ":" + over.get().id()));
      return false;
    }
    return true;
  }

  /** The block above the one looked at, or a typed position. */
  private Optional<Position> top(CommandSource source, Arguments arguments, Gallery museum) {
    boolean typed = arguments.optionalString("at").filter(a -> !a.isBlank()).isPresent();
    return block(source, arguments, museum)
        .map(b -> typed ? b : Position.of(b.dimension(), b.blockX(), b.blockY() + 1, b.blockZ()));
  }

  private Optional<Position> block(CommandSource source, Arguments arguments, Gallery museum) {
    if (edits.held(source, museum)) {
      return Optional.empty();
    }
    Optional<String> typed = arguments.optionalString("at").filter(a -> !a.isBlank());
    if (typed.isEmpty()) {
      Optional<Position> looked =
          source.player().flatMap(p -> platform.players().targetBlock(p, REACH));
      if (looked.isEmpty()) {
        source.reply(messages().get("hof.museum.look"));
      }
      return looked;
    }
    Positions.Read read =
        Positions.typed(
            typed.get(),
            source.player().map(p -> platform.players().position(p)),
            museum.dimension(),
            0f);
    if (read instanceof Positions.Read.Block found) {
      return Optional.of(found.block());
    }
    source.reply(messages().get(((Positions.Read.Failed) read).messageKey()));
    return Optional.empty();
  }

  private static String nextId(Gallery museum, String prefix) {
    for (int i = 1; ; i++) {
      if (museum.cell(prefix + i).isEmpty()) {
        return prefix + i;
      }
    }
  }

  private static String freeId(Gallery museum, String id) {
    return museum.cell(id).isEmpty() ? id : nextId(museum, id + "-");
  }

  private void draw(HallService.CellRef ref) {
    var _ = reconciler.reconcile(ref);
  }

  /** Takes a removed board's text away. */
  private void clear(Gallery museum, Cell cell) {
    Bounds bounds = cell.bounds().orElseThrow();
    platform
        .displays()
        .removeTagged(bounds.min(), bounds.max(), museum.id() + "/" + cell.id() + "/");
  }

  private Optional<Gallery> museum(CommandSource source, Arguments arguments) {
    Optional<Gallery> found = gallery(source, arguments.string("museum"));
    if (found.isPresent() && found.get().kind() != Gallery.Kind.MUSEUM) {
      source.reply(messages().get("hof.museum.not-museum", "gallery", found.get().id()));
      return Optional.empty();
    }
    return found;
  }

  private Optional<Gallery> gallery(CommandSource source, String id) {
    Optional<Gallery> found = hall.gallery(id);
    if (found.isEmpty()) {
      source.reply(messages().get("hof.no-gallery", "gallery", id));
    }
    return found;
  }

  private Messages messages() {
    return config.get().messages();
  }
}
