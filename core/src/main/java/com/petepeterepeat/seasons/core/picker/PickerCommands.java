// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.picker;

import com.petepeterepeat.seasons.core.command.ArgumentType;
import com.petepeterepeat.seasons.core.command.Arguments;
import com.petepeterepeat.seasons.core.command.CommandNode;
import com.petepeterepeat.seasons.core.command.CommandSource;
import com.petepeterepeat.seasons.core.command.Words;
import com.petepeterepeat.seasons.core.config.ConfigHolder;
import com.petepeterepeat.seasons.core.message.Message;
import com.petepeterepeat.seasons.core.message.Messages;
import com.petepeterepeat.seasons.core.port.Platform;
import com.petepeterepeat.seasons.core.port.PlayerId;
import com.petepeterepeat.seasons.core.port.Position;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.BiConsumer;

/**
 * {@code /season pick} (M13): the picker in game, for players who'd rather stay in Minecraft, and
 * the moderators' controls. Every action is the same one the dashboard's views take.
 */
public final class PickerCommands {
  private final Platform platform;
  private final ConfigHolder config;
  private final PickerService picker;
  private final String adminPermission;
  private final BiConsumer<PlayerId, Position> go;

  /**
   * @param go an admin's own teleport, with no entry checks, as {@code /season tp} takes
   */
  public PickerCommands(
      Platform platform,
      ConfigHolder config,
      PickerService picker,
      String adminPermission,
      BiConsumer<PlayerId, Position> go) {
    this.platform = platform;
    this.config = config;
    this.picker = picker;
    this.adminPermission = adminPermission;
    this.go = go;
  }

  private Messages messages() {
    return config.get().messages();
  }

  private List<String> pinIds(CommandSource source, String typed) {
    return picker
        .state()
        .map(s -> s.standing().stream().map(PickerState.Pin::id).toList())
        .orElse(List.of());
  }

  /** {@code /season pick}. */
  public CommandNode node() {
    String mod = PickerService.PERMISSION_MODERATE;
    return CommandNode.literal("pick")
        .permission(PickerService.PERMISSION_PICK)
        .executes(this::list)
        .then(
            CommandNode.literal("vote")
                .then(
                    CommandNode.argument("pins", ArgumentType.greedy())
                        .suggests(this::pinIds)
                        .executes(this::vote)))
        .then(
            CommandNode.literal("here")
                .executes(this::here)
                .then(CommandNode.argument("name", ArgumentType.greedy()).executes(this::here)))
        .then(
            CommandNode.literal("unpin")
                .then(
                    CommandNode.argument("pin", ArgumentType.word())
                        .suggests(this::pinIds)
                        .executes(this::unpin)))
        .then(
            CommandNode.literal("info")
                .then(
                    CommandNode.argument("pin", ArgumentType.word())
                        .suggests(this::pinIds)
                        .executes(this::info)))
        .then(
            CommandNode.literal("tp")
                .permission(adminPermission)
                .then(
                    CommandNode.argument("pin", ArgumentType.word())
                        .suggests(this::pinIds)
                        .executes(this::tp)))
        .then(
            CommandNode.literal("open")
                .permission(mod)
                .executes(this::open)
                .then(CommandNode.argument("options", ArgumentType.greedy()).executes(this::open)))
        .then(CommandNode.literal("close").permission(mod).executes(this::close))
        .then(CommandNode.literal("status").permission(mod).executes(this::status))
        .then(
            CommandNode.literal("pinning")
                .permission(mod)
                .then(
                    CommandNode.argument("state", ArgumentType.word())
                        .suggests((s, t) -> List.of("on", "off"))
                        .executes(this::pinning)))
        .then(
            CommandNode.literal("rename")
                .permission(mod)
                .then(
                    CommandNode.argument("pin", ArgumentType.word())
                        .suggests(this::pinIds)
                        .then(
                            CommandNode.argument("name", ArgumentType.greedy())
                                .executes(this::rename))))
        .then(
            CommandNode.literal("remove")
                .permission(mod)
                .then(
                    CommandNode.argument("pin", ArgumentType.word())
                        .suggests(this::pinIds)
                        .executes(this::remove)))
        .then(
            CommandNode.literal("merge")
                .permission(mod)
                .then(
                    CommandNode.argument("pin", ArgumentType.word())
                        .suggests(this::pinIds)
                        .then(
                            CommandNode.argument("into", ArgumentType.word())
                                .suggests(this::pinIds)
                                .executes(this::merge))))
        .then(
            CommandNode.literal("bypass")
                .permission(mod)
                .then(
                    CommandNode.argument("pin", ArgumentType.word())
                        .suggests(this::pinIds)
                        .then(
                            CommandNode.argument("reason", ArgumentType.greedy())
                                .executes(this::bypass))))
        .then(
            CommandNode.literal("start")
                .permission(mod)
                .executes(this::start)
                .then(
                    CommandNode.argument("options", ArgumentType.greedy())
                        .suggests((s, t) ->
                            List.of(
                                "single",
                                "shortlist",
                                "final",
                                "--ranked",
                                "--time",
                                "--through",
                                "--anyway"))
                        .executes(this::start)))
        .then(
            CommandNode.literal("extend")
                .permission(mod)
                .then(CommandNode.argument("time", ArgumentType.word()).executes(this::extend)))
        .then(CommandNode.literal("end").permission(mod).executes(this::end))
        .then(
            CommandNode.literal("tie")
                .permission(mod)
                .then(
                    CommandNode.argument("pin", ArgumentType.word())
                        .suggests(this::pinIds)
                        .executes(this::tie)))
        .then(
            CommandNode.literal("winner")
                .permission(mod)
                .then(
                    CommandNode.argument("pin", ArgumentType.word())
                        .suggests(this::pinIds)
                        .executes(this::winner)))
        .then(
            CommandNode.literal("tally")
                .permission(mod)
                .then(
                    CommandNode.argument("pin", ArgumentType.word())
                        .suggests(this::pinIds)
                        .then(
                            CommandNode.argument("count", ArgumentType.integer(1, 1000))
                                .executes(this::tally))))
        .then(
            CommandNode.literal("suggest")
                .permission(mod)
                .executes(this::suggest)
                .then(
                    CommandNode.literal("drop")
                        .then(
                            CommandNode.argument("pin", ArgumentType.word())
                                .suggests(this::pinIds)
                                .executes(this::drop)))
                .then(
                    CommandNode.literal("add")
                        .then(
                            CommandNode.argument("x", ArgumentType.integer(-30_000_000, 30_000_000))
                                .then(
                                    CommandNode.argument(
                                            "z", ArgumentType.integer(-30_000_000, 30_000_000))
                                        .executes(this::add)
                                        .then(
                                            CommandNode.argument("name", ArgumentType.greedy())
                                                .executes(this::add))))))
        .then(
            CommandNode.literal("prepare")
                .permission(mod)
                .executes(this::prepare)
                .then(CommandNode.literal("--confirm").executes(this::prepareConfirmed)))
        .then(
            CommandNode.literal("focus")
                .permission(mod)
                .then(
                    CommandNode.argument("pin", ArgumentType.word())
                        .suggests((s, t) -> {
                          List<String> out = new ArrayList<>(pinIds(s, t));
                          out.add("none");
                          return out;
                        })
                        .executes(this::focus)))
        .then(
            CommandNode.literal("present")
                .permission(mod)
                .then(
                    CommandNode.argument("view", ArgumentType.word())
                        .suggests((s, t) -> List.of("flat", "perspective"))
                        .executes(this::present)))
        .then(
            CommandNode.literal("budget")
                .permission(mod)
                .then(
                    CommandNode.argument("chunks", ArgumentType.integer(0, 1_000_000))
                        .executes(this::budget)))
        .then(
            CommandNode.literal("accept")
                .permission(adminPermission)
                .executes(this::accept)
                .then(
                    CommandNode.argument("options", ArgumentType.greedy())
                        .suggests((s, t) -> List.of("--confirm", "--bypass"))
                        .executes(this::accept)))
        .then(
            CommandNode.literal("pregen")
                .permission(adminPermission)
                .executes(this::pregen)
                .then(
                    CommandNode.argument("radius", ArgumentType.integer(16, 100_000))
                        .executes(this::pregen)))
        .build();
  }

  private void reply(CommandSource source, PickerService.Reply reply) {
    source.reply(reply.message());
  }

  // Players

  void list(CommandSource source, Arguments arguments) {
    Messages m = messages();
    Optional<PickerState> running = picker.running();
    if (running.isEmpty()) {
      source.reply(m.get("picker.not-open"));
      return;
    }
    PickerState now = running.get();
    Map<String, Integer> counts = new java.util.HashMap<>();
    now.lastRound()
        .ifPresent(r -> r.count().counts().forEach(c -> counts.put(c.choice(), c.votes())));
    source.reply(
        m.get(
            "picker.list-header",
            "season",
            Integer.toString(now.season()),
            "count",
            Integer.toString(now.standing().size())));
    for (PickerState.Pin pin : PickerService.sorted(now.standing())) {
      PickerMap.Verdict v = picker.verdict(pin.x(), pin.z());
      source.reply(
          m.get(
              pin.suggested() ? "picker.list-line-suggested" : "picker.list-line",
              "pin",
              pin.id(),
              "name",
              picker.seed().scrub(pin.label()),
              "by",
              pin.owner().map(o -> o.name()).orElse(""),
              "verdict",
              Messages.plain(v.headline(m)),
              "votes",
              Integer.toString(counts.getOrDefault(pin.id(), 0)),
              "x",
              Integer.toString(pin.x()),
              "z",
              Integer.toString(pin.z())));
    }
    now.voting()
        .ifPresentOrElse(
            r ->
                source.reply(
                    m.get(
                        r.method() == Tally.Method.RANKED
                            ? "picker.list-ranked"
                            : "picker.list-vote",
                        "round",
                        Integer.toString(r.number()))),
            () -> {
              if (now.pinning()) {
                source.reply(m.get("picker.list-pin"));
              }
            });
  }

  void vote(CommandSource source, Arguments arguments) {
    Optional<PlayerId> player = source.player();
    if (player.isEmpty()) {
      source.reply(messages().get("picker.player-only"));
      return;
    }
    reply(source, picker.vote(player.get(), Words.of(arguments.string("pins"))));
  }

  void here(CommandSource source, Arguments arguments) {
    Optional<PlayerId> player = source.player();
    if (player.isEmpty()) {
      source.reply(messages().get("picker.player-only"));
      return;
    }
    Position at = platform.players().position(player.get());
    if (!at.dimension().equals(PickerMap.OVERWORLD)) {
      source.reply(messages().get("picker.overworld-only"));
      return;
    }
    reply(
        source,
        picker.pin(
            player.get(), at.blockX(), at.blockZ(), arguments.optionalString("name").orElse("")));
  }

  void unpin(CommandSource source, Arguments arguments) {
    Optional<PlayerId> player = source.player();
    boolean moderator =
        player
            .map(p -> platform.permissions().has(p, PickerService.PERMISSION_MODERATE))
            .orElse(true);
    reply(
        source,
        picker.unpin(
            player.orElse(new PlayerId(new java.util.UUID(0, 0))), pin(arguments), moderator));
  }

  void info(CommandSource source, Arguments arguments) {
    Messages m = messages();
    Optional<PickerState.Pin> found = picker.state().flatMap(s -> s.pin(pin(arguments)));
    if (found.isEmpty()) {
      source.reply(m.get("picker.no-pin", "pin", pin(arguments)));
      return;
    }
    PickerState.Pin pin = found.get();
    PickerMap.Verdict v = picker.verdict(pin.x(), pin.z());
    source.reply(
        m.get(
            "picker.info",
            "pin",
            pin.id(),
            "name",
            picker.seed().scrub(pin.label()),
            "x",
            Integer.toString(pin.x()),
            "z",
            Integer.toString(pin.z()),
            "biome",
            v.biome().map(PickerService::biomeName).orElse("?"),
            "origin",
            PickerMap.blocks(v.fromOrigin())));
    v.strongholdDistance()
        .ifPresent(
            d -> source.reply(m.get("picker.info-stronghold", "distance", PickerMap.blocks(d))));
    v.nearest()
        .ifPresent(l ->
            source.reply(
                m.get(
                    "picker.info-nearest",
                    "season",
                    Integer.toString(l.season()),
                    "distance",
                    PickerMap.blocks(v.nearestDistance().orElse(0)))));
    if (v.good()) {
      source.reply(m.get("picker.verdict.good-line"));
    }
    v.warnings()
        .forEach(w -> source.reply(m.get("picker.warning-line", "warning", Messages.plain(w))));
    v.notes().forEach(w -> source.reply(m.get("picker.note-line", "note", Messages.plain(w))));
    pin.bypass()
        .ifPresent(
            b -> source.reply(m.get("picker.info-bypass", "reason", b.reason(), "by", b.by())));
    if (pin.preview().state() != PickerState.PreviewState.NONE) {
      source.reply(
          m.get(
              "picker.info-preview",
              "state",
              m.text("picker.preview." + pin.preview().state().id()),
              "done",
              Integer.toString(pin.preview().done()),
              "total",
              Integer.toString(pin.preview().total()),
              "version",
              pin.preview().version().orElse("?")));
    }
  }

  void tp(CommandSource source, Arguments arguments) {
    Optional<PlayerId> player = source.player();
    if (player.isEmpty()) {
      source.reply(messages().get("picker.player-only"));
      return;
    }
    Optional<PickerState.Pin> found = picker.state().flatMap(s -> s.pin(pin(arguments)));
    if (found.isEmpty()) {
      source.reply(messages().get("picker.no-pin", "pin", pin(arguments)));
      return;
    }
    PickerState.Pin pin = found.get();
    var _ =
        platform
            .world()
            .surface(PickerMap.OVERWORLD, pin.x(), pin.z())
            .thenAccept(y ->
                platform
                    .scheduler()
                    .runGlobal(() -> {
                      go.accept(
                          player.get(),
                          new Position(PickerMap.OVERWORLD, pin.x() + 0.5, y, pin.z() + 0.5, 0, 0));
                      source.reply(
                          messages().get("picker.tp", "pin", pin.id(), "name", pin.label()));
                    }));
  }

  // Moderators

  private static String pin(Arguments arguments) {
    return arguments.string("pin").strip().toLowerCase(Locale.ROOT);
  }

  void open(CommandSource source, Arguments arguments) {
    List<String> words = Words.of(arguments.optionalString("options").orElse(""));
    OptionalInt budget = OptionalInt.empty();
    int at = words.indexOf("--budget");
    if (at >= 0 && at + 1 < words.size()) {
      try {
        budget = OptionalInt.of(Integer.parseInt(words.get(at + 1)));
      } catch (NumberFormatException e) {
        source.reply(messages().get("picker.open-usage"));
        return;
      }
    }
    reply(source, picker.open(picker.by(source), budget));
  }

  void close(CommandSource source, Arguments arguments) {
    reply(source, picker.close(picker.by(source)));
  }

  void status(CommandSource source, Arguments arguments) {
    Messages m = messages();
    Optional<PickerState> state = picker.state();
    Survey survey = picker.survey();
    source.reply(
        m.get(
            "picker.status-survey",
            "state",
            survey.running()
                ? m.text(
                    "picker.surveying-now", "progress", Math.round(survey.progress() * 100) + "%")
                : survey
                    .result()
                    .map(r ->
                        m.text(
                            "picker.surveyed",
                            "strongholds",
                            Integer.toString(r.strongholds().size()),
                            "version",
                            r.version()))
                    .orElse(m.text("picker.not-surveyed"))));
    if (state.isEmpty()) {
      source.reply(m.get("picker.not-open"));
      return;
    }
    PickerState now = state.get();
    source.reply(
        m.get(
            now.running() ? "picker.status-open" : "picker.status-closed",
            "season",
            Integer.toString(now.season()),
            "pins",
            Integer.toString(now.standing().size()),
            "pinning",
            m.text(now.pinning() ? "picker.state-open" : "picker.state-shut")));
    source.reply(
        m.get(
            "picker.status-previews",
            "used",
            Integer.toString(picker.previews().used()),
            "budget",
            Integer.toString(now.previewBudget()),
            "version",
            now.confirmedVersion().orElse(m.text("picker.unconfirmed"))));
    picker.versionWarnings().forEach(source::reply);
  }

  void pinning(CommandSource source, Arguments arguments) {
    String state = arguments.string("state").toLowerCase(Locale.ROOT);
    if (!state.equals("on") && !state.equals("off")) {
      source.reply(messages().get("picker.pinning-usage"));
      return;
    }
    reply(source, picker.pinning(state.equals("on"), picker.by(source)));
  }

  void rename(CommandSource source, Arguments arguments) {
    reply(source, picker.rename(pin(arguments), arguments.string("name"), picker.by(source)));
  }

  void remove(CommandSource source, Arguments arguments) {
    reply(
        source,
        picker.unpin(
            source.player().orElse(new PlayerId(new java.util.UUID(0, 0))), pin(arguments), true));
  }

  void merge(CommandSource source, Arguments arguments) {
    reply(
        source,
        picker.merge(
            pin(arguments),
            arguments.string("into").strip().toLowerCase(Locale.ROOT),
            picker.by(source)));
  }

  void bypass(CommandSource source, Arguments arguments) {
    reply(source, picker.bypass(pin(arguments), arguments.string("reason"), picker.by(source)));
  }

  void start(CommandSource source, Arguments arguments) {
    List<String> words = new ArrayList<>(Words.of(arguments.optionalString("options").orElse("")));
    PickerState.RoundKind kind = PickerState.RoundKind.SINGLE;
    for (PickerState.RoundKind k : PickerState.RoundKind.values()) {
      if (words.remove(k.id())) {
        kind = k;
      }
    }
    Optional<Tally.Method> method = Optional.empty();
    if (words.remove("--ranked")) {
      method = Optional.of(Tally.Method.RANKED);
    }
    boolean anyway = words.remove("--anyway");
    Optional<Duration> time = Optional.empty();
    int at = words.indexOf("--time");
    if (at >= 0 && at + 1 < words.size()) {
      time = PickerService.time(words.get(at + 1));
      if (time.isEmpty()) {
        source.reply(messages().get("picker.start-usage"));
        return;
      }
      words.remove(at + 1);
      words.remove(at);
    }
    OptionalInt through = OptionalInt.empty();
    at = words.indexOf("--through");
    if (at >= 0 && at + 1 < words.size()) {
      try {
        through = OptionalInt.of(Math.max(2, Integer.parseInt(words.get(at + 1))));
      } catch (NumberFormatException e) {
        source.reply(messages().get("picker.start-usage"));
        return;
      }
      words.remove(at + 1);
      words.remove(at);
    }
    if (!words.isEmpty()) {
      source.reply(messages().get("picker.start-usage"));
      return;
    }
    reply(source, picker.startRound(kind, method, time, through, anyway, picker.by(source)));
  }

  void extend(CommandSource source, Arguments arguments) {
    Optional<Duration> time = PickerService.time(arguments.string("time"));
    if (time.isEmpty()) {
      source.reply(messages().get("picker.start-usage"));
      return;
    }
    reply(source, picker.extend(time.get(), picker.by(source)));
  }

  void end(CommandSource source, Arguments arguments) {
    reply(source, picker.endRound(picker.by(source)));
  }

  void tie(CommandSource source, Arguments arguments) {
    reply(source, picker.breakTie(pin(arguments), picker.by(source)));
  }

  void winner(CommandSource source, Arguments arguments) {
    reply(source, picker.pickWinner(pin(arguments), picker.by(source)));
  }

  void tally(CommandSource source, Arguments arguments) {
    reply(source, picker.tally(pin(arguments), arguments.integer("count"), picker.by(source)));
  }

  void suggest(CommandSource source, Arguments arguments) {
    reply(source, picker.suggest(picker.by(source)));
  }

  void drop(CommandSource source, Arguments arguments) {
    reply(source, picker.dropSuggestion(pin(arguments), picker.by(source)));
  }

  void add(CommandSource source, Arguments arguments) {
    reply(
        source,
        picker.addSuggestion(
            arguments.integer("x"),
            arguments.integer("z"),
            arguments.optionalString("name").orElse(""),
            picker.by(source)));
  }

  void prepare(CommandSource source, Arguments arguments) {
    reply(source, picker.prepare(false, picker.by(source)));
  }

  void prepareConfirmed(CommandSource source, Arguments arguments) {
    reply(source, picker.prepare(true, picker.by(source)));
  }

  void focus(CommandSource source, Arguments arguments) {
    String pin = pin(arguments);
    reply(
        source,
        picker.focus(pin.equals("none") ? Optional.empty() : Optional.of(pin), picker.by(source)));
  }

  void present(CommandSource source, Arguments arguments) {
    reply(
        source,
        picker.present(
            arguments.string("view").strip().toLowerCase(Locale.ROOT), picker.by(source)));
  }

  void budget(CommandSource source, Arguments arguments) {
    reply(source, picker.budget(arguments.integer("chunks"), picker.by(source)));
  }

  void accept(CommandSource source, Arguments arguments) {
    List<String> words = new ArrayList<>(Words.of(arguments.optionalString("options").orElse("")));
    boolean confirm = words.remove("--confirm");
    Optional<String> reason = Optional.empty();
    int at = words.indexOf("--bypass");
    if (at >= 0) {
      List<String> rest = words.subList(at + 1, words.size());
      reason = Optional.of(String.join(" ", rest));
      words = new ArrayList<>(words.subList(0, at));
    }
    if (!words.isEmpty()) {
      source.reply(messages().get("picker.accept-usage"));
      return;
    }
    picker.accept(source, confirm, reason);
  }

  void pregen(CommandSource source, Arguments arguments) {
    int radius = arguments.values().containsKey("radius") ? arguments.integer("radius") : 1000;
    reply(source, picker.pregenerate(radius, picker.by(source)));
  }

  /**
   * A moderator's action from the dashboard, as the command would run it, with its replies
   * gathered: the action's name, and its arguments in order (the last takes the rest).
   */
  public Optional<Message> moderate(CommandSource source, String action, List<String> args) {
    Map<String, List<String>> shapes =
        Map.ofEntries(
            Map.entry("open", List.of("*options")),
            Map.entry("close", List.of()),
            Map.entry("pinning", List.of("state")),
            Map.entry("rename", List.of("pin", "*name")),
            Map.entry("remove", List.of("pin")),
            Map.entry("merge", List.of("pin", "into")),
            Map.entry("bypass", List.of("pin", "*reason")),
            Map.entry("start", List.of("*options")),
            Map.entry("extend", List.of("time")),
            Map.entry("end", List.of()),
            Map.entry("tie", List.of("pin")),
            Map.entry("winner", List.of("pin")),
            Map.entry("tally", List.of("pin", "#count")),
            Map.entry("suggest", List.of()),
            Map.entry("drop", List.of("pin")),
            Map.entry("prepare", List.of()),
            Map.entry("prepare-confirm", List.of()),
            Map.entry("budget", List.of("#chunks")),
            Map.entry("focus", List.of("pin")),
            Map.entry("present", List.of("view")));
    List<String> shape = shapes.get(action);
    if (shape == null) {
      return Optional.of(messages().get("picker.unknown-action", "action", action));
    }
    Map<String, Object> values = new java.util.HashMap<>();
    for (int i = 0; i < shape.size(); i++) {
      String name = shape.get(i);
      boolean rest = name.startsWith("*");
      boolean number = name.startsWith("#");
      String key = rest || number ? name.substring(1) : name;
      if (i >= args.size()) {
        if (rest) {
          break;
        }
        return Optional.of(messages().get("picker.unknown-action", "action", action));
      }
      String value = rest ? String.join(" ", args.subList(i, args.size())) : args.get(i);
      if (number) {
        try {
          values.put(key, Integer.parseInt(value.strip()));
        } catch (NumberFormatException e) {
          return Optional.of(messages().get("picker.unknown-action", "action", action));
        }
      } else {
        values.put(key, value);
      }
    }
    Arguments a = new Arguments(values);
    switch (action) {
      case "open" -> open(source, a);
      case "close" -> close(source, a);
      case "pinning" -> pinning(source, a);
      case "rename" -> rename(source, a);
      case "remove" -> remove(source, a);
      case "merge" -> merge(source, a);
      case "bypass" -> bypass(source, a);
      case "start" -> start(source, a);
      case "extend" -> extend(source, a);
      case "end" -> end(source, a);
      case "tie" -> tie(source, a);
      case "winner" -> winner(source, a);
      case "tally" -> tally(source, a);
      case "suggest" -> suggest(source, a);
      case "drop" -> drop(source, a);
      case "prepare" -> prepare(source, a);
      case "prepare-confirm" -> prepareConfirmed(source, a);
      case "budget" -> budget(source, a);
      case "focus" -> focus(source, a);
      case "present" -> present(source, a);
      default -> {
        return Optional.of(messages().get("picker.unknown-action", "action", action));
      }
    }
    return Optional.empty();
  }
}
