// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.hall;

import com.petepeterepeat.seasons.core.command.CommandSource;
import com.petepeterepeat.seasons.core.config.ConfigHolder;
import com.petepeterepeat.seasons.core.hall.HallDisplays.Display;
import com.petepeterepeat.seasons.core.message.Message;
import com.petepeterepeat.seasons.core.message.Messages;
import com.petepeterepeat.seasons.core.port.Displays;
import com.petepeterepeat.seasons.core.port.Platform;
import com.petepeterepeat.seasons.core.port.PlayerId;
import com.petepeterepeat.seasons.core.port.Position;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Moving Hall displays with the wand (1.12.1), as {@link AnchorDrag} moves anchors: the wand's Hall
 * menu on a display picks it up; sneak and scroll turn it a quarter a step; a right-click stands it
 * on the block clicked, as one change {@code /hof undo} takes back; a left-click puts it back.
 * While held, an outline shows where it would stand. Runs on the server thread.
 */
public final class DisplayDrag {
  private final Platform platform;
  private final ConfigHolder config;
  private final HallDisplays displays;

  /** The display each admin holds, by id, and how many quarters it is turned. */
  private final Map<PlayerId, Held> held = new HashMap<>();

  private record Held(String id, int quarters) {}

  public DisplayDrag(Platform platform, ConfigHolder config, HallDisplays displays) {
    this.platform = platform;
    this.config = config;
    this.displays = displays;
  }

  /** The display standing on or beside a block, for the wand's menu there. */
  public Optional<String> displayNear(Position block) {
    return displays.standingNear(block).map(Display::id);
  }

  /** Whether an admin holds a display. */
  public boolean holding(PlayerId player) {
    return held.containsKey(player);
  }

  /** Picks a display up. */
  public void pickUp(PlayerId player, String id) {
    if (displays.find(id).isEmpty()) {
      return;
    }
    held.put(player, new Held(id, 0));
    tell(player, messages().get("hof.display.holding", "id", id));
  }

  /** Turns the held display a quarter a step. */
  public void turn(PlayerId player, int steps) {
    Held now = held.get(player);
    if (now == null) {
      return;
    }
    Held next = new Held(now.id(), now.quarters() + steps);
    held.put(player, next);
    float yaw = yaw(next).orElse(0f);
    platform
        .players()
        .actionBar(
            player,
            messages()
                .get(
                    "hof.display.held-turned", "id", now.id(), "yaw", Integer.toString((int) yaw)));
  }

  /** Turns a display a quarter where it stands, as {@code /hof display turn} does. */
  public void turnNow(CommandSource source, String id) {
    displays.turn(source, id);
  }

  /** Puts the held display back where it was. */
  public void cancel(PlayerId player) {
    Held now = held.remove(player);
    if (now != null) {
      tell(player, messages().get("hof.display.back", "id", now.id()));
    }
  }

  /** Forgets what a player holds, without a word: it is where it was. */
  public void drop(PlayerId player) {
    held.remove(player);
  }

  /** Stands the held display on the block clicked. */
  public void place(PlayerId player, Position block) {
    Held now = held.get(player);
    if (now == null) {
      return;
    }
    Optional<Float> yaw = yaw(now);
    if (yaw.isEmpty()) {
      held.remove(player);
      tell(player, messages().get("hof.display.no-such", "id", now.id()));
      return;
    }
    if (displays.relocate(source(player), now.id(), block, yaw.get())) {
      held.remove(player);
    }
  }

  /** Where the held display would stand now, as a ghost: white where it may, red where not. */
  public List<Displays.Outline> outlines(PlayerId player) {
    Held now = held.get(player);
    if (now == null) {
      return List.of();
    }
    Optional<Position> looked = platform.players().targetBlock(player, 8);
    if (looked.isEmpty()) {
      return List.of();
    }
    Position block = looked.get();
    boolean fits = displays.refused(block).isEmpty();
    Position above =
        Position.of(block.dimension(), block.blockX(), block.blockY() + 1, block.blockZ());
    Position top =
        Position.of(block.dimension(), block.blockX(), block.blockY() + 2, block.blockZ());
    return List.of(new Displays.Outline(above, top, fits ? "ghost" : "bad", Optional.of(now.id())));
  }

  /** The held display's yaw with its turns; empty if it has gone. */
  private Optional<Float> yaw(Held now) {
    return displays
        .find(now.id())
        .map(d -> HallDisplays.quarter(d.at().yaw() + 90f * now.quarters()));
  }

  private CommandSource source(PlayerId player) {
    return new CommandSource() {
      @Override
      public Optional<PlayerId> player() {
        return Optional.of(player);
      }

      @Override
      public void reply(Message message) {
        tell(player, message);
      }
    };
  }

  private void tell(PlayerId player, Message message) {
    platform.players().sendMessage(player, message);
  }

  private Messages messages() {
    return config.get().messages();
  }
}
