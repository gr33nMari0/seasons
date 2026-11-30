// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.port;

import java.nio.file.Path;

/** Where Seasons keeps its files. */
public interface Storage {
  /** Human-owned settings: config.yml, messages.yml, secrets.yml. */
  Path configDirectory();

  /** World-specific files, inside the main world folder so a world backup carries them. */
  Path worldDataDirectory();

  /** The folder of a dimension's region files, if it has one; server thread only. */
  default java.util.Optional<Path> regionFolder(String dimension) {
    return java.util.Optional.empty();
  }

  /** Stops Seasons on this server, as {@code /season reset} does once its files are gone. */
  default void stopSeasons() {}
}
