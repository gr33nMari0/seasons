// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.setup;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * The wizard's steps and what each asks (M11 plan, S3). The same tree is a dialog in game and
 * numbered lines in the console; what a choice does is in {@link SetupCommands}.
 */
public final class SetupWizard {
  /** How far a choice can be taken back. */
  public enum Tag {
    SAFE,
    UNDOABLE,
    PERMANENT;

    String id() {
      return name().toLowerCase(Locale.ROOT);
    }
  }

  /**
   * One thing to choose at a step.
   *
   * @param done whether choosing it finishes the step
   */
  public record Choice(String id, Tag tag, boolean done) {}

  /** The steps, in order. */
  public enum Step {
    WELCOME(
        List.of(
            new Choice("new", Tag.SAFE, true),
            new Choice("mid-season", Tag.SAFE, true),
            new Choice("ran-before", Tag.SAFE, true))),
    PRESET(
        List.of(
            new Choice("friendly", Tag.UNDOABLE, true),
            new Choice("strict", Tag.UNDOABLE, true),
            new Choice("minimal", Tag.UNDOABLE, true))),
    SEASON(List.of(new Choice("init", Tag.UNDOABLE, true))),
    PAST(
        List.of(
            new Choice("import", Tag.UNDOABLE, false),
            new Choice("legacy", Tag.UNDOABLE, false),
            new Choice("spawns", Tag.SAFE, false),
            new Choice("none", Tag.SAFE, true))),
    HALL(
        List.of(
            new Choice("build", Tag.UNDOABLE, false),
            new Choice("stamp", Tag.UNDOABLE, false),
            new Choice("tag", Tag.UNDOABLE, false),
            new Choice("check", Tag.SAFE, false),
            new Choice("done", Tag.SAFE, true))),
    MUSEUM(List.of(new Choice("create", Tag.UNDOABLE, true), new Choice("none", Tag.SAFE, true))),
    OLD_WORLD(
        List.of(
            new Choice("block", Tag.UNDOABLE, false),
            new Choice("no-build", Tag.UNDOABLE, false),
            new Choice("announce", Tag.UNDOABLE, false),
            new Choice("none", Tag.SAFE, true),
            new Choice("done", Tag.SAFE, true))),
    SPAWN(
        List.of(
            new Choice("candidates", Tag.SAFE, false),
            new Choice("later", Tag.SAFE, true),
            new Choice("done", Tag.SAFE, true))),
    STUFF(
        List.of(
            new Choice("ender-vault", Tag.UNDOABLE, false),
            new Choice("ender-archive", Tag.UNDOABLE, false),
            new Choice("ender-keep", Tag.UNDOABLE, false),
            new Choice("pets-on", Tag.UNDOABLE, false),
            new Choice("pets-off", Tag.UNDOABLE, false),
            new Choice("egg-on", Tag.UNDOABLE, false),
            new Choice("egg-off", Tag.UNDOABLE, false),
            new Choice("done", Tag.SAFE, true))),
    INTEGRATIONS(List.of(new Choice("show", Tag.SAFE, false), new Choice("done", Tag.SAFE, true))),
    REVIEW(List.of(new Choice("check", Tag.SAFE, false), new Choice("finish", Tag.SAFE, true)));

    /** Every step, in order. */
    public static final List<Step> ALL = List.of(values());

    @SuppressWarnings("ImmutableEnumChecker") // Made from List.copyOf, which is.
    private final List<Choice> choices;

    Step(List<Choice> choices) {
      this.choices = List.copyOf(choices);
    }

    public List<Choice> choices() {
      return choices;
    }

    /** Its id in messages, setup.json and commands, such as {@code old-world}. */
    public String id() {
      return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    /** A choice by its id or its number, from 1. */
    Optional<Choice> choice(String word) {
      for (int i = 0; i < choices.size(); i++) {
        if (choices.get(i).id().equals(word) || Integer.toString(i + 1).equals(word)) {
          return Optional.of(choices.get(i));
        }
      }
      return Optional.empty();
    }

    /** Which step it is, from 1. */
    int number() {
      return ALL.indexOf(this) + 1;
    }

    Optional<Step> next() {
      return number() < ALL.size() ? Optional.of(ALL.get(number())) : Optional.empty();
    }

    public static Optional<Step> of(String id) {
      for (Step step : ALL) {
        if (step.id().equals(id)) {
          return Optional.of(step);
        }
      }
      return Optional.empty();
    }
  }

  private SetupWizard() {}

  /** The first step neither done nor skipped; the review, once all are. */
  public static Step current(SetupState state) {
    for (Step step : Step.ALL) {
      if (!state.steps().containsKey(step.id())) {
        return step;
      }
    }
    return Step.REVIEW;
  }
}
