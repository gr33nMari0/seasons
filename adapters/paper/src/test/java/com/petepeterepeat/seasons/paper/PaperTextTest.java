// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.paper;

import static org.assertj.core.api.Assertions.assertThat;

import com.petepeterepeat.seasons.core.message.Message;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import org.junit.jupiter.api.Test;

/** Clicks take their placeholders' values, and only harmless ones. */
class PaperTextTest {
  private static final String TEMPLATE =
      "<click:run_command:'/hof tp cell <cell>'>Go to <cell></click>";

  @Test
  void aClickRunsWithItsPlaceholdersFilledIn() {
    Component text = new PaperText().render(new Message(TEMPLATE, Map.of("cell", "season-2:c1")));
    assertThat(text.clickEvent()).isEqualTo(ClickEvent.runCommand("/hof tp cell season-2:c1"));
  }

  @Test
  void aValueThatCouldEndTheTagRunsNothing() {
    Component text =
        new PaperText()
            .render(new Message(TEMPLATE, Map.of("cell", "x'><click:run_command:'/op Alex'>")));
    assertThat(text.clickEvent()).isEqualTo(ClickEvent.suggestCommand(""));
  }
}
