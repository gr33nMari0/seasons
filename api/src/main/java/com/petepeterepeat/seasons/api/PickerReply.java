// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.api;

import java.util.Optional;

/**
 * What a pin, a ballot or a moderator's action came to (since 1.10).
 *
 * @param ok whether it was done
 * @param message what happened, or why not, as plain text for the person who asked
 * @param id the pin made, for a new pin
 */
public record PickerReply(boolean ok, String message, Optional<String> id) {
  public static PickerReply done(String message) {
    return new PickerReply(true, message, Optional.empty());
  }

  public static PickerReply refused(String message) {
    return new PickerReply(false, message, Optional.empty());
  }
}
