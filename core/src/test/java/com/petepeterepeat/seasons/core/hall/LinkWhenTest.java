// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.hall;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

/** A link's when, with 1.8.1's --strict, as commands and links.yml write and read it. */
class LinkWhenTest {
  @Test
  void strictRoundTripsAndPlainStaysAsItWas() {
    HallLayout.When plain = HallLayout.When.parse("after-homecoming").orElseThrow();
    assertThat(plain.strict()).isFalse();
    assertThat(plain.text()).isEqualTo("after-homecoming");

    HallLayout.When strict = HallLayout.When.parse("played 2 --strict").orElseThrow();
    assertThat(strict)
        .isEqualTo(new HallLayout.When("played", OptionalInt.of(2), Optional.empty(), true));
    assertThat(strict.text()).isEqualTo("played 2 --strict");
    assertThat(HallLayout.When.parse(strict.text())).contains(strict);
    assertThat(HallLayout.When.parse("--strict stage open").map(HallLayout.When::strict))
        .contains(true);
    assertThat(HallLayout.When.parse("--strict")).isEmpty();
    assertThat(HallLayout.When.ALWAYS.strict()).isFalse();
  }
}
