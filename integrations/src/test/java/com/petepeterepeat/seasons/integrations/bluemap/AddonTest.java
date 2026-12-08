// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.integrations.bluemap;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** The season picker's BlueMap addon (M13): who it talks to, and the design's colours. */
class AddonTest {
  @Test
  void itTalksToTheDashboardsAddressOnlyAndToNobodyWithoutOne() {
    String script = Addon.script(Optional.of("https://seasons.example.com/some/path"));
    assertThat(script).contains("var ORIGIN = 'https://seasons.example.com'");
    assertThat(script).doesNotContain("'*'");
    assertThat(Addon.script(Optional.empty())).contains("var ORIGIN = ''");
    assertThat(Addon.script(Optional.of("javascript:alert(1)"))).contains("var ORIGIN = ''");
    assertThat(Addon.script(Optional.of("https://x.example';alert(1);'")))
        .contains("var ORIGIN = ''");
  }

  /** Every colour the addon draws with is one of the design's (design/tokens.css). */
  @Test
  void itsColoursAreTheDesignsTokens() throws Exception {
    String tokens =
        Files.readString(Path.of("..", "design", "tokens.css")).toLowerCase(Locale.ROOT);
    Matcher hex =
        Pattern.compile("#[0-9a-fA-F]{6}\\b")
            .matcher(Addon.script(Optional.empty()) + Addon.style());
    int seen = 0;
    while (hex.find()) {
      assertThat(tokens).as(hex.group()).contains(hex.group().toLowerCase(Locale.ROOT));
      seen++;
    }
    assertThat(seen).isGreaterThan(10);
  }
}
