// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.paper;

import com.petepeterepeat.seasons.core.message.Message;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;

/** Renders core messages as Adventure components. */
final class PaperText {
  private final MiniMessage miniMessage = MiniMessage.miniMessage();

  /**
   * A message as a player reads it (M15): in their game's language where a translation has it. Text
   * everyone sees in the world, Discord and the console stay in the server's language.
   */
  Component render(Message message, org.bukkit.command.CommandSender reader) {
    if (reader instanceof org.bukkit.entity.Player player) {
      return render(message.in(player.locale().toString()));
    }
    return render(message);
  }

  /** Placeholders are inserted unparsed, so player text is always a plain literal. */
  Component render(Message message) {
    TagResolver.Builder resolvers = TagResolver.builder();
    message
        .placeholders()
        .forEach((name, value) -> resolvers.resolver(Placeholder.unparsed(name, value)));
    return miniMessage.deserialize(clicks(message), resolvers.build());
  }

  /** A click's action and what it runs, suggests or copies. */
  private static final Pattern CLICK = Pattern.compile("<click:([a-z_]+):'([^']*)'>");

  /** What may stand in a click: ids, positions and codes, and nothing that could end the tag. */
  private static final Pattern SAFE = Pattern.compile("[A-Za-z0-9_:./,~ =-]{0,512}");

  /**
   * A template with the placeholders inside its clicks filled in, which MiniMessage leaves as they
   * are. A value that isn't an id, a position or a code makes the click one that runs nothing.
   */
  static String clicks(Message message) {
    Matcher click = CLICK.matcher(message.template());
    StringBuilder out = new StringBuilder();
    while (click.find()) {
      String argument = click.group(2);
      boolean safe = true;
      for (Map.Entry<String, String> value : message.placeholders().entrySet()) {
        String mark = "<" + value.getKey() + ">";
        if (argument.contains(mark)) {
          safe = safe && SAFE.matcher(value.getValue()).matches();
          argument = argument.replace(mark, value.getValue());
        }
      }
      click.appendReplacement(
          out,
          Matcher.quoteReplacement(
              safe
                  ? "<click:" + click.group(1) + ":'" + argument + "'>"
                  : "<click:suggest_command:''>"));
    }
    return click.appendTail(out).toString();
  }
}
