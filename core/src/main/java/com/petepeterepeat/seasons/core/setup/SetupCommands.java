// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.setup;

import com.petepeterepeat.seasons.core.audit.AuditLog;
import com.petepeterepeat.seasons.core.command.ArgumentType;
import com.petepeterepeat.seasons.core.command.Arguments;
import com.petepeterepeat.seasons.core.command.CommandNode;
import com.petepeterepeat.seasons.core.command.CommandSource;
import com.petepeterepeat.seasons.core.command.Words;
import com.petepeterepeat.seasons.core.config.ConfigHolder;
import com.petepeterepeat.seasons.core.message.Message;
import com.petepeterepeat.seasons.core.message.Messages;
import com.petepeterepeat.seasons.core.player.PlayerRecord;
import com.petepeterepeat.seasons.core.player.PlayerStore;
import com.petepeterepeat.seasons.core.port.Menus;
import com.petepeterepeat.seasons.core.port.Platform;
import com.petepeterepeat.seasons.core.port.PlayerId;
import com.petepeterepeat.seasons.core.port.Position;
import com.petepeterepeat.seasons.core.season.SeasonState;
import com.petepeterepeat.seasons.core.setup.SetupWizard.Choice;
import com.petepeterepeat.seasons.core.setup.SetupWizard.Step;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * {@code /season setup} (M11 plan, S1 to S3 and S5): the wizard as a dialog in game and numbered
 * lines anywhere, the checks, checkpoints and rollback, and finishing or reopening setup.
 */
public final class SetupCommands {
  private static final String PERMISSION = "seasons.admin.season";
  private static final String DRY_RUN = "--dry-run";
  private static final String CONFIRM = "confirm";
  private static final Pattern NAME = Pattern.compile("[a-z0-9][a-z0-9-]{0,31}");
  private static final Duration TO_CONFIRM = Duration.ofMinutes(1);

  /** The most conflicting blocks listed. */
  private static final int SHOWN = 10;

  private final Platform platform;
  private final ConfigHolder config;
  private final Setup setup;
  private final Supplier<Optional<SeasonState>> season;
  private final PlayerStore players;
  private final Supplier<List<SetupChecks.Line>> checks;
  private final AuditLog audit;
  private final Clock clock;
  private final Actions actions;

  /** Rollbacks shown and not yet confirmed, by who asked (empty for the console). */
  private final Map<Optional<PlayerId>, Pending> pending = new HashMap<>();

  private record Pending(String name, Instant expires) {}

  /** What the wizard's choices do elsewhere in Seasons. */
  public interface Actions {
    void init(CommandSource source, int number);

    void preset(CommandSource source, String name, Runnable done);

    void set(CommandSource source, String path, String value);

    void museum(CommandSource source);

    void suggestZone(CommandSource source, String mode);

    void hallCheck(CommandSource source);

    /** Whether a web map and Seasons Web are here, in words. */
    List<Message> integrations();
  }

  public SetupCommands(
      Platform platform,
      ConfigHolder config,
      Setup setup,
      Supplier<Optional<SeasonState>> season,
      PlayerStore players,
      Supplier<List<SetupChecks.Line>> checks,
      AuditLog audit,
      Clock clock,
      Actions actions) {
    this.platform = platform;
    this.config = config;
    this.setup = setup;
    this.season = season;
    this.players = players;
    this.checks = checks;
    this.audit = audit;
    this.clock = clock;
    this.actions = actions;
  }

  public CommandNode node() {
    return CommandNode.literal("setup")
        .permission(PERMISSION)
        .executes(this::open)
        .then(CommandNode.literal("next").executes(this::next))
        .then(
            CommandNode.literal("step")
                .then(
                    CommandNode.argument("step", ArgumentType.word())
                        .suggests((s, t) -> steps())
                        .executes(this::step)))
        .then(
            CommandNode.literal("choose")
                .then(
                    CommandNode.argument("choice", ArgumentType.word())
                        .executes(this::choose)
                        .then(
                            CommandNode.argument("answer", ArgumentType.greedy())
                                .executes(this::choose))))
        .then(CommandNode.literal("skip").executes(this::skip))
        .then(CommandNode.literal("check").executes(this::check))
        .then(
            CommandNode.literal("checkpoint")
                .executes(this::checkpoint)
                .then(CommandNode.argument("name", ArgumentType.word()).executes(this::checkpoint)))
        .then(
            CommandNode.literal("rollback")
                .executes(this::rollback)
                .then(
                    CommandNode.argument("options", ArgumentType.greedy())
                        .suggests((s, t) -> checkpoints())
                        .executes(this::rollback)))
        .then(
            CommandNode.literal("enforce")
                .then(CommandNode.literal("on").executes((s, a) -> enforce(s, true)))
                .then(CommandNode.literal("off").executes((s, a) -> enforce(s, false))))
        .then(
            CommandNode.literal("past")
                .then(
                    CommandNode.argument("season", ArgumentType.integer(1, Integer.MAX_VALUE))
                        .then(
                            CommandNode.argument("players", ArgumentType.greedy())
                                .executes(this::past))))
        .then(
            CommandNode.literal("finish")
                .executes(this::finish)
                .then(CommandNode.literal(CONFIRM).executes(this::finish)))
        .then(CommandNode.literal("reopen").executes(this::reopen))
        .build();
  }

  private static List<String> steps() {
    return Step.ALL.stream().map(Step::id).toList();
  }

  private List<String> checkpoints() {
    List<String> names =
        new ArrayList<>(setup.state().checkpoints().stream().map(c -> c.name()).toList());
    names.add(DRY_RUN);
    return names;
  }

  // The wizard

  /** {@code /season setup}: the wizard where it stopped, or the checklist once set up. */
  void open(CommandSource source, Arguments arguments) {
    show(source, SetupWizard.current(setup.state()));
  }

  void step(CommandSource source, Arguments arguments) {
    Optional<Step> step = Step.of(arguments.string("step"));
    if (step.isEmpty()) {
      source.reply(messages().get("setup.no-step", "steps", String.join(", ", steps())));
      return;
    }
    show(source, step.get());
  }

  /** {@code /season setup next}: the single next thing to do. */
  void next(CommandSource source, Arguments arguments) {
    if (!setup.active()) {
      source.reply(messages().get("setup.not-active"));
      return;
    }
    Step step = SetupWizard.current(setup.state());
    source.reply(
        messages()
            .get(
                "setup.next",
                "step",
                title(step),
                "n",
                Integer.toString(step.number()),
                "of",
                Integer.toString(Step.ALL.size())));
  }

  /** Where each source's wizard is, so a choice is of the step it was shown. */
  private final Map<Optional<PlayerId>, Step> at = new HashMap<>();

  private void show(CommandSource source, Step step) {
    at.put(source.player(), step);
    if (source.player().isPresent() && form(source, source.player().get(), step)) {
      return;
    }
    lines(source, step);
  }

  private boolean form(CommandSource source, PlayerId player, Step step) {
    List<Message> body = new ArrayList<>(body(step));
    List<Menus.Field> fields =
        step == Step.SEASON
            ? List.of(
                new Menus.Field.Text("answer", messages().get("setup.step.season.field"), "1", 6))
            : List.of();
    List<Menus.Button> buttons = new ArrayList<>();
    for (Choice choice : step.choices()) {
      buttons.add(new Menus.Button("choose " + choice.id(), label(step, choice)));
    }
    if (step.number() > 1) {
      buttons.add(
          new Menus.Button(
              "step " + Step.ALL.get(step.number() - 2).id(), messages().get("setup.back")));
    }
    if (step != Step.REVIEW) {
      buttons.add(new Menus.Button("skip", messages().get("setup.skip")));
    }
    buttons.add(new Menus.Button("close", messages().get("setup.close")));
    Menus.Form form =
        new Menus.Form(
            messages()
                .get(
                    "setup.title",
                    "step",
                    title(step),
                    "n",
                    Integer.toString(step.number()),
                    "of",
                    Integer.toString(Step.ALL.size())),
            body,
            fields,
            buttons);
    return platform
        .menus()
        .openForm(
            player,
            form,
            (button, values) -> {
              if (!platform.permissions().has(player, PERMISSION)) {
                return;
              }
              if (button.startsWith("choose ")) {
                step.choice(button.substring("choose ".length()))
                    .ifPresent(choice ->
                        choose(source, step, choice, Optional.ofNullable(values.get("answer"))));
              } else if (button.startsWith("step ")) {
                Step.of(button.substring("step ".length())).ifPresent(to -> show(source, to));
              } else if (button.equals("skip")) {
                skip(source, step);
              }
            });
  }

  private void lines(CommandSource source, Step step) {
    source.reply(
        messages()
            .get(
                "setup.heading",
                "step",
                title(step),
                "n",
                Integer.toString(step.number()),
                "of",
                Integer.toString(Step.ALL.size())));
    body(step).forEach(source::reply);
    for (int i = 0; i < step.choices().size(); i++) {
      Choice choice = step.choices().get(i);
      source.reply(
          messages()
              .get(
                  "setup.choice",
                  "n",
                  Integer.toString(i + 1),
                  "label",
                  Messages.plain(label(step, choice)),
                  "choice",
                  choice.id()));
    }
    source.reply(messages().get(step == Step.REVIEW ? "setup.how-last" : "setup.how"));
  }

  /** What a step explains, with what was already answered or decided. */
  private List<Message> body(Step step) {
    List<Message> body = new ArrayList<>();
    body.add(messages().get("setup.step." + step.id() + ".body"));
    if (step == Step.SEASON) {
      season
          .get()
          .ifPresent(s ->
              body.add(
                  messages()
                      .get("setup.step.season.recorded", "season", Integer.toString(s.season()))));
    }
    String answer = setup.state().answers().get(step.id());
    if (answer != null) {
      body.add(messages().get("setup.answered", "answer", answer));
    }
    return body;
  }

  private Message label(Step step, Choice choice) {
    return messages()
        .get(
            "setup.choice-label",
            "label",
            messages().text("setup.step." + step.id() + ".choices." + choice.id()),
            "tag",
            messages().text("setup.tag." + choice.tag().id()));
  }

  private String title(Step step) {
    return messages().text("setup.step." + step.id() + ".title");
  }

  void choose(CommandSource source, Arguments arguments) {
    Step step = at.computeIfAbsent(source.player(), who -> SetupWizard.current(setup.state()));
    Optional<Choice> choice = step.choice(arguments.string("choice"));
    if (choice.isEmpty()) {
      source.reply(messages().get("setup.no-choice", "choice", arguments.string("choice")));
      return;
    }
    choose(source, step, choice.get(), arguments.optionalString("answer"));
  }

  void skip(CommandSource source, Arguments arguments) {
    skip(source, at.computeIfAbsent(source.player(), who -> SetupWizard.current(setup.state())));
  }

  private void skip(CommandSource source, Step step) {
    if (step == Step.REVIEW) {
      source.reply(messages().get("setup.how-last"));
      return;
    }
    if (!setup.state().steps().containsKey(step.id())) {
      setup.update(setup.state().withStep(step.id(), "skipped"));
    }
    step.next().ifPresent(next -> show(source, next));
  }

  /** A choice, with a checkpoint taken first the first time anything is chosen at its step. */
  private void choose(CommandSource source, Step step, Choice choice, Optional<String> answer) {
    boolean first =
        setup.active() && setup.state().checkpoint(step.id()).isEmpty() && step != Step.REVIEW;
    if (!first) {
      act(source, step, choice, answer);
      return;
    }
    var _ =
        setup
            .checkpoint(step.id())
            .whenCompleteAsync(
                (done, failure) -> {
                  if (failure != null) {
                    source.reply(
                        messages()
                            .get(
                                "setup.checkpoint.failed",
                                "error",
                                String.valueOf(failure.getMessage())));
                    return;
                  }
                  act(source, step, choice, answer);
                },
                platform.scheduler()::runGlobal);
  }

  private void act(CommandSource source, Step step, Choice choice, Optional<String> answer) {
    audit.record(actor(source), "setup", step.id(), choice.id(), answer.orElse(""));
    String path = "setup.step." + step.id() + ".";
    switch (step) {
      case PRESET -> {
        actions.preset(source, choice.id(), () -> done(source, step, choice));
        return;
      }
      case SEASON -> {
        int number;
        try {
          number = Integer.parseInt(answer.orElse("").strip());
        } catch (NumberFormatException e) {
          number = 0;
        }
        if (number < 1) {
          source.reply(messages().get("setup.step.season.number"));
          return;
        }
        if (season.get().isEmpty()) {
          actions.init(source, number);
          if (season.get().isEmpty()) {
            return;
          }
        }
      }
      case MUSEUM -> {
        if (choice.id().equals("create")) {
          actions.museum(source);
          source.reply(messages().get(path + "how"));
        }
      }
      case OLD_WORLD -> {
        if (!choice.done()) {
          actions.suggestZone(source, choice.id());
          source.reply(messages().get(path + "how"));
        }
      }
      case STUFF -> {
        switch (choice.id()) {
          case "ender-vault" -> actions.set(source, "resets.enderChest", "vault");
          case "ender-archive" -> actions.set(source, "resets.enderChest", "archive");
          case "ender-keep" -> actions.set(source, "resets.enderChest", "keep");
          case "pets-on" -> actions.set(source, "pets.enabled", "true");
          case "pets-off" -> actions.set(source, "pets.enabled", "false");
          case "egg-on" -> actions.set(source, "dragon.newEggEachSeason", "true");
          case "egg-off" -> actions.set(source, "dragon.newEggEachSeason", "false");
          default -> {}
        }
      }
      case INTEGRATIONS -> {
        if (!choice.done()) {
          actions.integrations().forEach(source::reply);
        }
      }
      case HALL -> {
        if (choice.id().equals("check")) {
          actions.hallCheck(source);
        } else if (!choice.done()) {
          source.reply(messages().get(path + "how-" + choice.id()));
        }
      }
      case PAST, SPAWN -> {
        if (!choice.done()) {
          source.reply(messages().get(path + "how-" + choice.id()));
        }
      }
      case REVIEW -> {
        if (choice.id().equals("check")) {
          check(source, Arguments.NONE);
        } else {
          finish(source, Arguments.NONE);
        }
        return;
      }
      case WELCOME -> {}
    }
    if (choice.done()) {
      done(source, step, choice);
    }
  }

  private void done(CommandSource source, Step step, Choice choice) {
    setup.update(setup.state().withStep(step.id(), "done").withAnswer(step.id(), choice.id()));
    source.reply(messages().get("setup.done-step", "step", title(step)));
    step.next().ifPresent(next -> show(source, next));
  }

  // Checks

  void check(CommandSource source, Arguments arguments) {
    List<SetupChecks.Line> lines = checks.get();
    for (SetupChecks.Line line : lines) {
      source.reply(
          messages()
              .get(
                  switch (line.level()) {
                    case PASS -> "setup.check.pass";
                    case WARN -> "setup.check.warn";
                    case FAIL -> "setup.check.fail";
                  },
                  "area",
                  messages().text("setup.check.area." + line.area()),
                  "what",
                  Messages.plain(line.message())));
    }
    source.reply(
        messages()
            .get(
                "setup.check.total",
                "fails",
                count(lines, SetupChecks.Level.FAIL),
                "warnings",
                count(lines, SetupChecks.Level.WARN)));
  }

  private static String count(List<SetupChecks.Line> lines, SetupChecks.Level level) {
    return Long.toString(lines.stream().filter(l -> l.level() == level).count());
  }

  // Finishing

  /** {@code /season setup finish}: refused while a check fails; warnings ask first. */
  void finish(CommandSource source, Arguments arguments) {
    if (!setup.active()) {
      source.reply(messages().get("setup.not-active"));
      return;
    }
    List<SetupChecks.Line> lines = checks.get();
    boolean fails = lines.stream().anyMatch(l -> l.level() == SetupChecks.Level.FAIL);
    boolean warns = lines.stream().anyMatch(l -> l.level() == SetupChecks.Level.WARN);
    Pending asked = pending.get(source.player());
    boolean confirmed =
        asked != null && asked.name().equals(CONFIRM) && clock.instant().isBefore(asked.expires());
    if (fails || (warns && !confirmed)) {
      for (SetupChecks.Line line : lines) {
        if (line.level() != SetupChecks.Level.PASS) {
          source.reply(
              messages()
                  .get(
                      line.level() == SetupChecks.Level.FAIL
                          ? "setup.check.fail"
                          : "setup.check.warn",
                      "area",
                      messages().text("setup.check.area." + line.area()),
                      "what",
                      Messages.plain(line.message())));
        }
      }
      if (fails) {
        source.reply(messages().get("setup.finish.fails"));
        return;
      }
      pending.put(source.player(), new Pending(CONFIRM, clock.instant().plus(TO_CONFIRM)));
      source.reply(messages().get("setup.finish.confirm"));
      return;
    }
    pending.remove(source.player());
    setup.finish();
    audit.record(
        actor(source), "setup", "finish", "ok", count(lines, SetupChecks.Level.WARN) + " warnings");
    source.reply(messages().get("setup.finish.done"));
  }

  /** {@code /season setup reopen}: operators only, while nothing has been archived. */
  void reopen(CommandSource source, Arguments arguments) {
    if (!source.player().map(p -> platform.permissions().isOperator(p)).orElse(true)) {
      source.reply(messages().get("setup.reopen.operators"));
      return;
    }
    if (setup.active()) {
      source.reply(messages().get("setup.reopen.already"));
      return;
    }
    Optional<String> refusal = setup.refusal();
    if (refusal.isPresent()) {
      source.reply(messages().get(refusal.get()));
      return;
    }
    setup.reopen();
    audit.record(actor(source), "setup", "reopen", "ok", "");
    source.reply(messages().get("setup.reopen.done"));
  }

  private void enforce(CommandSource source, boolean on) {
    if (!setup.active()) {
      source.reply(messages().get("setup.not-active"));
      return;
    }
    setup.update(setup.state().withEnforce(on));
    source.reply(messages().get(on ? "setup.enforce.on" : "setup.enforce.off"));
  }

  /** {@code /season setup past <season> <players>}: who played a season before Seasons. */
  void past(CommandSource source, Arguments arguments) {
    int number = arguments.integer("season");
    if (season.get().isEmpty() || number >= season.get().get().season()) {
      source.reply(messages().get("setup.past.not-past", "season", Integer.toString(number)));
      return;
    }
    Set<String> unknown = new HashSet<>();
    Set<String> waiting = new HashSet<>();
    int added = 0;
    for (String name : Words.of(arguments.string("players").replace(',', ' '))) {
      Optional<PlayerRecord> record =
          players.all().stream().filter(r -> r.lastName().equalsIgnoreCase(name)).findFirst();
      if (record.isEmpty()) {
        unknown.add(name);
      } else if (record.get().seasons().keySet().stream()
          .anyMatch(s -> s > record.get().archivedThrough() && s <= number)) {
        // What they carry is of a season they played and aren't archived into yet: that comes
        // first.
        waiting.add(record.get().lastName());
      } else if (!record.get().played(number)) {
        // Marked archived into it too: there is nothing of it left on them to archive.
        players.put(record.get().withPast(number, clock.instant()));
        added++;
      }
    }
    if (!unknown.isEmpty()) {
      source.reply(messages().get("setup.past.unknown", "names", String.join(", ", unknown)));
    }
    if (!waiting.isEmpty()) {
      source.reply(messages().get("setup.past.waiting", "names", String.join(", ", waiting)));
    }
    audit.record(
        actor(source), "setup", "past", "ok", "Season " + number + ": " + added + " players");
    source.reply(
        messages()
            .get(
                added == 1 ? "setup.past.added-one" : "setup.past.added",
                "count",
                Integer.toString(added),
                "season",
                Integer.toString(number)));
  }

  // Checkpoints

  void checkpoint(CommandSource source, Arguments arguments) {
    Optional<String> typed = arguments.optionalString("name");
    if (typed.isEmpty() && !setup.state().checkpoints().isEmpty()) {
      source.reply(messages().get("setup.checkpoint.list"));
      for (SetupState.Checkpoint c : setup.state().checkpoints()) {
        source.reply(
            messages()
                .get(
                    "setup.checkpoint.line",
                    "name",
                    c.name(),
                    "time",
                    com.petepeterepeat.seasons.core.season.HumanTime.time(
                        c.at().atZone(java.time.ZoneId.systemDefault()))));
      }
      source.reply(messages().get("setup.checkpoint.how"));
      return;
    }
    String name = typed.orElse("manual");
    if (!NAME.matcher(name).matches() || name.equals(Setup.BEFORE)) {
      source.reply(messages().get("setup.checkpoint.bad-name"));
      return;
    }
    if (!setup.active()) {
      source.reply(messages().get("setup.not-active"));
      return;
    }
    var _ =
        setup
            .checkpoint(name)
            .whenCompleteAsync(
                (done, failure) ->
                    source.reply(
                        failure == null
                            ? messages().get("setup.checkpoint.taken", "name", name)
                            : messages()
                                .get(
                                    "setup.checkpoint.failed",
                                    "error",
                                    String.valueOf(failure.getMessage()))),
                platform.scheduler()::runGlobal);
  }

  /** {@code /season setup rollback [name] [--dry-run|confirm]}. */
  void rollback(CommandSource source, Arguments arguments) {
    List<String> words = new ArrayList<>(Words.of(arguments.optionalString("options").orElse("")));
    boolean dryRun = words.remove(DRY_RUN);
    boolean confirm = words.remove(CONFIRM);
    Optional<String> refusal = setup.refusal();
    if (refusal.isPresent()) {
      source.reply(messages().get(refusal.get()));
      return;
    }
    List<SetupState.Checkpoint> all = setup.state().checkpoints();
    Pending asked = pending.get(source.player());
    if (confirm
        && (asked == null
            || asked.name().equals(CONFIRM)
            || !clock.instant().isBefore(asked.expires()))) {
      source.reply(messages().get("setup.rollback.nothing"));
      return;
    }
    String name =
        confirm && asked != null
            ? asked.name()
            : words.isEmpty() ? (all.isEmpty() ? "" : all.getLast().name()) : words.getFirst();
    Optional<SetupState.Checkpoint> to = setup.state().checkpoint(name);
    if (to.isEmpty()) {
      source.reply(
          messages()
              .get(all.isEmpty() ? "setup.rollback.none" : "setup.rollback.unknown", "name", name));
      return;
    }
    var _ =
        setup
            .plan(to.get())
            .whenCompleteAsync(
                (plan, failure) -> {
                  if (failure != null) {
                    source.reply(
                        messages()
                            .get(
                                "setup.rollback.failed",
                                "error",
                                String.valueOf(failure.getMessage())));
                    return;
                  }
                  planned(source, plan, dryRun, confirm);
                },
                platform.scheduler()::runGlobal);
  }

  private void planned(CommandSource source, Setup.Plan plan, boolean dryRun, boolean confirm) {
    String name = plan.to().name();
    if (!confirm) {
      source.reply(
          messages()
              .get(
                  "setup.rollback.would",
                  "name",
                  name,
                  "files",
                  Integer.toString(plan.files().size()),
                  "blocks",
                  Integer.toString(plan.blocks().size())));
      plan.files().forEach(f -> source.reply(messages().get("setup.rollback.file", "file", f)));
      plan.imports().forEach(c -> source.reply(messages().get("setup.rollback.import", "cell", c)));
    }
    if (plan.conflicts()) {
      pending.remove(source.player());
      source.reply(
          messages()
              .get("setup.rollback.conflicts", "count", Integer.toString(plan.touched().size())));
      for (Position at : plan.touched().subList(0, Math.min(SHOWN, plan.touched().size()))) {
        source.reply(
            messages()
                .get(
                    "setup.rollback.conflict",
                    "x",
                    Integer.toString(at.blockX()),
                    "y",
                    Integer.toString(at.blockY()),
                    "z",
                    Integer.toString(at.blockZ()),
                    "dimension",
                    at.dimension()));
      }
      return;
    }
    if (dryRun) {
      source.reply(messages().get("setup.rollback.dry"));
      return;
    }
    if (!confirm) {
      pending.put(source.player(), new Pending(name, clock.instant().plus(TO_CONFIRM)));
      source.reply(messages().get("setup.rollback.confirm"));
      return;
    }
    pending.remove(source.player());
    var _ =
        setup
            .rollback(plan, actor(source))
            .whenCompleteAsync(
                (wrong, failure) -> {
                  Optional<String> why =
                      failure != null ? Optional.of(String.valueOf(failure.getMessage())) : wrong;
                  audit.record(
                      actor(source),
                      "setup",
                      "rollback " + name,
                      why.isEmpty() ? "ok" : "failed",
                      why.orElse(plan.files().size() + " files"));
                  source.reply(
                      why.isEmpty()
                          ? messages().get("setup.rollback.done", "name", name)
                          : messages().get("setup.rollback.failed", "error", why.get()));
                },
                platform.scheduler()::runGlobal);
  }

  /** Forgets a player who left. */
  public void left(PlayerId player) {
    pending.remove(Optional.of(player));
    at.remove(Optional.of(player));
  }

  private String actor(CommandSource source) {
    return source
        .player()
        .flatMap(id -> platform.players().find(id))
        .map(p -> p.name())
        .orElseGet(() -> messages().text("config.console-name"));
  }

  private Messages messages() {
    return config.get().messages();
  }
}
