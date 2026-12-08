// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.hall;

import com.petepeterepeat.seasons.core.command.ArgumentType;
import com.petepeterepeat.seasons.core.command.CommandNode;
import com.petepeterepeat.seasons.core.hall.HallDisplays.Kind;
import java.util.List;

/**
 * The command tree of Hall displays, display areas and showcases (M14; split out of {@link
 * HallDisplays} in M15, debt D7): {@code /hof display add|move|turn|set|remove|list|info}, {@code
 * /hof area add|remove|list} and {@code /hof gallery showcase}. What each does is in {@link
 * HallDisplays}.
 */
final class HallDisplayCommands {
  private HallDisplayCommands() {}

  static CommandNode root(HallDisplays displays) {
    return CommandNode.literal("hof")
        .then(
            CommandNode.literal("display")
                .permission(HallCommands.PERMISSION_ADMIN)
                .then(
                    CommandNode.literal("add")
                        .then(
                            CommandNode.argument("id", ArgumentType.id())
                                .then(
                                    CommandNode.argument("kind", ArgumentType.word())
                                        .suggests((s, t) ->
                                            java.util.Arrays.stream(Kind.values())
                                                .map(Kind::id)
                                                .toList())
                                        .executes(displays::add)
                                        .then(
                                            CommandNode.argument("options", ArgumentType.greedy())
                                                .executes(displays::add)))))
                .then(
                    CommandNode.literal("move")
                        .then(
                            CommandNode.argument("id", ArgumentType.id())
                                .executes(displays::move)
                                .then(
                                    CommandNode.argument("position", ArgumentType.greedy())
                                        .executes(displays::move))))
                .then(
                    CommandNode.literal("turn")
                        .then(
                            CommandNode.argument("id", ArgumentType.id()).executes(displays::turn)))
                .then(
                    CommandNode.literal("set")
                        .then(
                            CommandNode.argument("id", ArgumentType.id())
                                .then(
                                    CommandNode.argument("what", ArgumentType.word())
                                        .suggests((s, t) -> List.of("facing", "scale"))
                                        .then(
                                            CommandNode.argument("value", ArgumentType.word())
                                                .suggests((s, t) ->
                                                    List.of(
                                                        HallDisplays.VIEWER,
                                                        HallDisplays.FIXED,
                                                        "0.5",
                                                        "1",
                                                        "2"))
                                                .executes(displays::set)))))
                .then(
                    CommandNode.literal("remove")
                        .then(
                            CommandNode.argument("id", ArgumentType.id())
                                .executes(displays::remove)))
                .then(CommandNode.literal("list").executes(displays::list))
                .then(
                    CommandNode.literal("info")
                        .then(
                            CommandNode.argument("id", ArgumentType.id())
                                .executes(displays::info))))
        .then(
            CommandNode.literal("area")
                .permission(HallCommands.PERMISSION_ADMIN)
                .then(
                    CommandNode.literal("add")
                        .then(
                            CommandNode.argument("id", ArgumentType.id())
                                .executes(displays::areaAdd)))
                .then(
                    CommandNode.literal("remove")
                        .then(
                            CommandNode.argument("id", ArgumentType.id())
                                .executes(displays::areaRemove)))
                .then(CommandNode.literal("list").executes(displays::areaList)))
        .then(
            CommandNode.literal("gallery")
                .permission(HallCommands.PERMISSION_ADMIN)
                .then(
                    CommandNode.literal("showcase")
                        .then(
                            CommandNode.argument("gallery", ArgumentType.id())
                                .then(
                                    CommandNode.argument("measure", ArgumentType.word())
                                        .suggests((s, t) ->
                                            List.of("off", "play-time", "deaths", "travelled"))
                                        .executes(displays::showcaseSet)))))
        .build();
  }
}
