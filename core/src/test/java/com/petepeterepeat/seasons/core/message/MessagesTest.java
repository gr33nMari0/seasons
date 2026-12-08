// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.message;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MessagesTest {
  @TempDir Path dir;

  @Test
  void writesTheDefaultsOnFirstLoad() throws Exception {
    Messages messages = Messages.load(dir);

    assertThat(dir.resolve("messages.yml")).exists();
    assertThat(messages.get("status.header", "version", "1.0.0", "platform", "Paper").in("en_us"))
        .isEqualTo(
            new Message(
                Messages.defaults().get("status.header").template(),
                java.util.Map.of("version", "1.0.0", "platform", "Paper")));
  }

  @Test
  void theServerCopyOverridesAndDefaultsFillTheRest() throws Exception {
    Files.writeString(dir.resolve("messages.yml"), "status:\n  header: \"Hello <version>\"\n");

    Messages messages = Messages.load(dir);

    assertThat(messages.get("status.header").template()).isEqualTo("Hello <version>");
    assertThat(messages.get("status.no-season").template())
        .isEqualTo(Messages.defaults().get("status.no-season").template());
  }

  @Test
  void aMissingKeyNamesItself() {
    Message message = Messages.defaults().get("no.such.key");

    assertThat(message.placeholders()).containsEntry("key", "no.such.key");
  }

  /** A key written twice loses one of its values, and the YAML parser logs it at every start. */
  @Test
  void noKeyOfTheBundledMessagesIsWrittenTwice() throws java.io.IOException {
    java.util.List<String> twice = new java.util.ArrayList<>();
    java.util.Set<String> seen = new java.util.HashSet<>();
    java.util.ArrayDeque<String> path = new java.util.ArrayDeque<>();
    java.util.ArrayDeque<Integer> depths = new java.util.ArrayDeque<>();
    java.util.regex.Pattern key = java.util.regex.Pattern.compile("^( *)([\\w.\"-]+):.*");
    try (var in =
        Messages.class.getResourceAsStream("/com/petepeterepeat/seasons/core/messages.yml")) {
      for (String line :
          new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).lines().toList()) {
        java.util.regex.Matcher m = key.matcher(line);
        if (!m.matches()) {
          continue;
        }
        int depth = m.group(1).length();
        while (!depths.isEmpty() && depths.peek() >= depth) {
          depths.pop();
          path.pop();
        }
        depths.push(depth);
        path.push(m.group(2));
        if (!seen.add(String.join("/", path.reversed()))) {
          twice.add(String.join("/", path.reversed()));
        }
      }
    }
    assertThat(twice).isEmpty();
  }
}
