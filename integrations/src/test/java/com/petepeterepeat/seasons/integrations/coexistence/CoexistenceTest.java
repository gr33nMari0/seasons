// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.integrations.coexistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import org.junit.jupiter.api.Test;

class CoexistenceTest {
  @Test
  void eachKnownPluginInstalledHasItsAdvisory() {
    assertThat(Coexistence.advisories(Set.of("CoreProtect", "WorldGuard", "Essentials")::contains))
        .containsExactly("coreprotect", "worldguard");
    assertThat(Coexistence.advisories(name -> false)).isEmpty();
  }
}
