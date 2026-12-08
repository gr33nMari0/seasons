// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.hall;

import com.petepeterepeat.seasons.core.message.Message;
import com.petepeterepeat.seasons.core.message.Messages;
import com.petepeterepeat.seasons.core.port.Platform;
import com.petepeterepeat.seasons.core.port.PlayerId;
import com.petepeterepeat.seasons.core.port.PlayerRef;
import com.petepeterepeat.seasons.core.port.Position;
import com.petepeterepeat.seasons.core.snapshot.Measures;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiFunction;

/**
 * A viewer's own line on a Hall leaderboard (M15, M14's review N2), seen by them alone: "You're
 * number 2" when they're in the board's top, "12. You · 3 hours" below it, and their number without
 * a rank when they hide from the leaderboards. Shown while they stand within {@code
 * hof.live.radius}, under the board, and taken away when they leave, quit or the board goes.
 *
 * <p>Everyone else sees the shared board unchanged. One text display per viewer and board, not
 * saved with the world. Runs on the server thread.
 */
final class ViewerLines {
  /** The tag of a viewer's line: not under {@link HallDisplays#TAG}, which a redraw clears. */
  static final String TAG = "hall-viewer/";

  /**
   * At most this many lines drawn in one tick, so a crowd arriving at a board is drawn over a few
   * seconds rather than in one tick (A43's 5 ms for drawing).
   */
  static final int PER_TICK = 3;

  /** How far under the board's text its viewer's own line stands. */
  static final double BELOW = 1.15;

  private record Board(
      Position at,
      int top,
      Measures.Board standings,
      BiFunction<Long, Messages, String> number,
      double scale,
      boolean fixed)
      implements BoardView {}

  private record Line(UUID entity, String text) {}

  private final Platform platform;
  private final Map<String, Board> boards = new HashMap<>();
  private final Map<String, Map<PlayerId, Line>> shown = new HashMap<>();

  ViewerLines(Platform platform) {
    this.platform = platform;
  }

  /** A leaderboard's latest standings, as worked out for its shared text. */
  void standings(
      String display,
      Position at,
      int top,
      Measures.Board standings,
      BiFunction<Long, Messages, String> number,
      double scale,
      boolean fixed) {
    boards.put(display, new Board(at, top, standings, number, scale, fixed));
  }

  /** A display was removed or isn't a leaderboard any more: its viewers' lines go. */
  void forget(String display) {
    boards.remove(display);
    Map<PlayerId, Line> lines = shown.remove(display);
    if (lines != null) {
      lines.values().forEach(line -> platform.displays().remove(line.entity()));
    }
  }

  /** Everything goes, as when the Hall's displays are drawn again from nothing. */
  void clear() {
    for (Map<PlayerId, Line> lines : shown.values()) {
      lines.values().forEach(line -> platform.displays().remove(line.entity()));
    }
    shown.clear();
    boards.clear();
  }

  /** Each second: every viewer near a leaderboard gets their line, changed only when it changes. */
  void tick(Messages messages, int radius) {
    java.util.Collection<PlayerRef> online = platform.players().online();
    int budget = PER_TICK;
    for (Map.Entry<String, Board> entry : boards.entrySet()) {
      String display = entry.getKey();
      Board board = entry.getValue();
      Map<PlayerId, Line> lines = shown.computeIfAbsent(display, d -> new HashMap<>());
      Set<PlayerId> keep = new HashSet<>();
      for (PlayerRef viewer : online) {
        Position where = platform.players().position(viewer.id());
        if (!near(where, board.at(), radius)) {
          continue;
        }
        Optional<Message> text = line(viewer.id(), board, messages);
        if (text.isEmpty()) {
          continue;
        }
        keep.add(viewer.id());
        String plain = Messages.plain(text.get());
        Line was = lines.get(viewer.id());
        if (was != null && was.text().equals(plain)) {
          continue;
        }
        if (budget <= 0) {
          // Drawn in a later tick; an old line stays until then.
          continue;
        }
        budget--;
        if (was != null) {
          platform.displays().remove(was.entity());
        }
        Position at = board.at();
        Position under =
            new Position(
                at.dimension(),
                at.blockX() + 0.5,
                // A smaller board's line stands closer under it (1.12.1).
                at.blockY() + 1 + 1.5 - BELOW * Math.min(1.0, board.scale()),
                at.blockZ() + 0.5,
                at.yaw(),
                0);
        Optional<UUID> drawn =
            platform
                .displays()
                .spawnTextFor(
                    viewer.id(), under, text.get(), TAG + display, board.scale(), board.fixed());
        if (drawn.isPresent()) {
          lines.put(viewer.id(), new Line(drawn.get(), plain));
        } else {
          lines.remove(viewer.id());
        }
      }
      lines
          .entrySet()
          .removeIf(e -> {
            if (keep.contains(e.getKey())) {
              return false;
            }
            platform.displays().remove(e.getValue().entity());
            return true;
          });
    }
  }

  /** What a viewer's own line says, or nothing if they aren't on the board. */
  static Optional<Message> line(PlayerId viewer, BoardView board, Messages messages) {
    List<Measures.Standing> standings = board.standings().standings();
    Optional<Measures.Standing> mine =
        standings.stream().filter(s -> s.id().equals(viewer)).findFirst();
    if (mine.isEmpty()) {
      return Optional.empty();
    }
    String value = board.number().apply(mine.get().value(), messages);
    if (mine.get().hidden()) {
      return Optional.of(messages.get("hof.display.you-hidden", "value", value));
    }
    int rank = board.standings().shown().indexOf(mine.get()) + 1;
    if (rank <= board.top()) {
      return Optional.of(
          messages.get("hof.display.you-top", "rank", Integer.toString(rank), "value", value));
    }
    return Optional.of(
        messages.get("hof.display.you", "rank", Integer.toString(rank), "value", value));
  }

  /** What {@link #line} needs of a board. */
  interface BoardView {
    int top();

    Measures.Board standings();

    BiFunction<Long, Messages, String> number();
  }

  private static boolean near(Position viewer, Position at, int radius) {
    return viewer.dimension().equals(at.dimension())
        && Math.hypot(Math.hypot(viewer.x() - at.x(), viewer.z() - at.z()), viewer.y() - at.y())
            <= radius;
  }
}
