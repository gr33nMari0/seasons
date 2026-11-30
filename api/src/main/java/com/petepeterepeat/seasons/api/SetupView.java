// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.api;

import java.util.List;

/**
 * How setting the server up is going (since 1.6): the wizard's steps and every check, read-only.
 *
 * @param setup whether the server is in its Setup phase
 */
public record SetupView(boolean setup, List<Step> steps, List<Check> checks) {
  /** Nothing to tell: Seasons hasn't started. */
  public static final SetupView NONE = new SetupView(false, List.of(), List.of());

  public SetupView {
    steps = List.copyOf(steps);
    checks = List.copyOf(checks);
  }

  /**
   * A step of the wizard.
   *
   * @param state {@code done}, {@code skipped} or {@code to-do}
   */
  public record Step(String id, String title, String state) {}

  /**
   * A check.
   *
   * @param level {@code pass}, {@code warn} or {@code fail}
   * @param area what it is about: season, hall, museum, zones, spawn, files or integrations
   * @param text what it found, and what to run
   */
  public record Check(String level, String area, String text) {}
}
