// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.picker;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.petepeterepeat.seasons.api.PlayerName;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.UnaryOperator;

/**
 * The season picker at one moment (M13), kept in {@code <world>/seasons/data/picker.json}: its
 * pins, its rounds and their ballots, and the winner once there is one. Pins and ballots are the
 * players' own choices: nothing here changes the world.
 *
 * @param season the season the picker chooses a spawn for
 * @param pinning whether players may add pins now
 * @param rounds every round, the latest last
 * @param winner the pin a moderator picked, or the last round's winner
 * @param accepted when an admin made the winner the next spawn in game
 * @param previewBudget the most chunks previews may generate for this picker
 * @param confirmedVersion the game version a moderator confirmed previews are generated on
 */
public record PickerState(
    int season,
    Instant opened,
    String openedBy,
    boolean pinning,
    List<Pin> pins,
    List<Round> rounds,
    Optional<Decision> winner,
    Optional<Instant> accepted,
    int previewBudget,
    Optional<Instant> closed,
    Optional<String> confirmedVersion) {
  public PickerState {
    pins = List.copyOf(pins);
    rounds = List.copyOf(rounds);
  }

  /** A new picker, with pinning open. */
  public static PickerState open(int season, Instant at, String by, int budget) {
    return new PickerState(
        season,
        at,
        by,
        true,
        List.of(),
        List.of(),
        Optional.empty(),
        Optional.empty(),
        budget,
        Optional.empty(),
        Optional.empty());
  }

  /** Whether the picker is running: opened and not closed. */
  public boolean running() {
    return closed.isEmpty();
  }

  /** The pins that stand: not merged into another nor removed. */
  public List<Pin> standing() {
    return pins.stream().filter(p -> p.mergedInto().isEmpty() && !p.removed()).toList();
  }

  public Optional<Pin> pin(String id) {
    return pins.stream().filter(p -> p.id().equals(id)).findFirst();
  }

  /** The round being voted in, if any is open. */
  public Optional<Round> voting() {
    return rounds.isEmpty() || rounds.getLast().closed().isPresent()
        ? Optional.empty()
        : Optional.of(rounds.getLast());
  }

  public Optional<Round> lastRound() {
    return rounds.isEmpty() ? Optional.empty() : Optional.of(rounds.getLast());
  }

  /** The next pin id: {@code p1}, {@code p2}, and so on, never reused. */
  public String nextPinId() {
    int most = 0;
    for (Pin pin : pins) {
      try {
        most = Math.max(most, Integer.parseInt(pin.id().substring(1)));
      } catch (NumberFormatException e) {
        // A suggestion: s1, s2...
      }
    }
    return "p" + (most + 1);
  }

  /** The next suggestion id: {@code s1}, {@code s2}. */
  public String nextSuggestionId() {
    long count = pins.stream().filter(Pin::suggested).count();
    String id;
    do {
      count++;
      id = "s" + count;
    } while (pin(id).isPresent());
    return id;
  }

  public PickerState withPins(List<Pin> next) {
    return new PickerState(
        season,
        opened,
        openedBy,
        pinning,
        next,
        rounds,
        winner,
        accepted,
        previewBudget,
        closed,
        confirmedVersion);
  }

  public PickerState withPin(Pin pin) {
    List<Pin> next = new ArrayList<>();
    boolean found = false;
    for (Pin p : pins) {
      if (p.id().equals(pin.id())) {
        next.add(pin);
        found = true;
      } else {
        next.add(p);
      }
    }
    if (!found) {
      next.add(pin);
    }
    return withPins(next);
  }

  public PickerState mapPin(String id, UnaryOperator<Pin> change) {
    return pin(id).map(p -> withPin(change.apply(p))).orElse(this);
  }

  public PickerState withPinning(boolean open) {
    return new PickerState(
        season,
        opened,
        openedBy,
        open,
        pins,
        rounds,
        winner,
        accepted,
        previewBudget,
        closed,
        confirmedVersion);
  }

  public PickerState withRounds(List<Round> next) {
    return new PickerState(
        season,
        opened,
        openedBy,
        pinning,
        pins,
        next,
        winner,
        accepted,
        previewBudget,
        closed,
        confirmedVersion);
  }

  public PickerState withRound(Round round) {
    List<Round> next = new ArrayList<>(rounds);
    if (!next.isEmpty() && next.getLast().number() == round.number()) {
      next.set(next.size() - 1, round);
    } else {
      next.add(round);
    }
    return withRounds(next);
  }

  public PickerState withWinner(Optional<Decision> next) {
    return new PickerState(
        season,
        opened,
        openedBy,
        pinning,
        pins,
        rounds,
        next,
        accepted,
        previewBudget,
        closed,
        confirmedVersion);
  }

  public PickerState withAccepted(Instant at) {
    return new PickerState(
        season,
        opened,
        openedBy,
        pinning,
        pins,
        rounds,
        winner,
        Optional.of(at),
        previewBudget,
        closed,
        confirmedVersion);
  }

  public PickerState withBudget(int chunks) {
    return new PickerState(
        season,
        opened,
        openedBy,
        pinning,
        pins,
        rounds,
        winner,
        accepted,
        chunks,
        closed,
        confirmedVersion);
  }

  public PickerState withConfirmedVersion(String version) {
    return new PickerState(
        season,
        opened,
        openedBy,
        pinning,
        pins,
        rounds,
        winner,
        accepted,
        previewBudget,
        closed,
        Optional.of(version));
  }

  public PickerState withClosed(Instant at) {
    return new PickerState(
        season,
        opened,
        openedBy,
        false,
        pins,
        rounds,
        winner,
        accepted,
        previewBudget,
        Optional.of(at),
        confirmedVersion);
  }

  /**
   * A pin: a spot on the map someone put forward, or one Seasons suggested.
   *
   * @param id {@code p<n>} for players' pins, {@code s<n>} for suggestions
   * @param owner who pinned it; empty for a suggestion
   * @param bypass a moderator's "bypass warnings", with the reason
   * @param mergedInto the pin a moderator merged this one into
   */
  public record Pin(
      String id,
      String name,
      int x,
      int z,
      Optional<PlayerName> owner,
      boolean suggested,
      Instant at,
      Optional<Bypass> bypass,
      Optional<String> mergedInto,
      boolean removed,
      Preview preview) {
    public Pin withName(String next) {
      return new Pin(id, next, x, z, owner, suggested, at, bypass, mergedInto, removed, preview);
    }

    public Pin withBypass(Optional<Bypass> next) {
      return new Pin(id, name, x, z, owner, suggested, at, next, mergedInto, removed, preview);
    }

    public Pin mergedInto(String other) {
      return new Pin(
          id, name, x, z, owner, suggested, at, bypass, Optional.of(other), removed, preview);
    }

    public Pin asRemoved() {
      return new Pin(id, name, x, z, owner, suggested, at, bypass, mergedInto, true, preview);
    }

    public Pin withPreview(Preview next) {
      return new Pin(id, name, x, z, owner, suggested, at, bypass, mergedInto, removed, next);
    }

    /** What the pin is called in lists: its name, or its place. */
    public String label() {
      return name.isBlank() ? x + ", " + z : name;
    }
  }

  /** A moderator's bypass of a pin's warnings, with the reason, audited. */
  public record Bypass(String reason, String by, Instant at) {}

  /** Where a pin's 3D preview stands. */
  public enum PreviewState {
    NONE,
    QUEUED,
    RENDERING,
    READY,
    /** The budget is spent: the pin stays on the overview. */
    NO_BUDGET;

    public String id() {
      return name().toLowerCase(java.util.Locale.ROOT).replace('_', '-');
    }
  }

  /**
   * A pin's preview.
   *
   * @param done chunks generated so far
   * @param total chunks it needs
   * @param version the game version it was generated on
   */
  public record Preview(PreviewState state, int done, int total, Optional<String> version) {
    public static final Preview NONE = new Preview(PreviewState.NONE, 0, 0, Optional.empty());
  }

  /** What a round is for. */
  public enum RoundKind {
    /** The only round: its winner wins. */
    SINGLE,
    /** A first round whose best go through to a final. */
    SHORTLIST,
    /** The round after a shortlist, or a runoff after a tie. */
    FINAL;

    public String id() {
      return name().toLowerCase(java.util.Locale.ROOT);
    }
  }

  /**
   * A ballot: a player's choices, best first, changeable until the round ends.
   *
   * @param byModerator entered by a moderator from a Discord-chat tally, and marked so
   */
  public record Ballot(
      UUID player, String name, List<String> choices, Optional<String> byModerator, Instant at) {
    public Ballot {
      choices = List.copyOf(choices);
    }
  }

  /**
   * A round of voting.
   *
   * @param candidates the pins on the ballot
   * @param through how many a shortlist keeps
   * @param endsAt when it closes by itself, if timed
   * @param ballots by voter (alts vote through their main account)
   * @param outcome the count once closed
   */
  public record Round(
      int number,
      RoundKind kind,
      Tally.Method method,
      List<String> candidates,
      int through,
      Instant started,
      Optional<Instant> endsAt,
      Optional<Instant> closed,
      Map<UUID, Ballot> ballots,
      Optional<Tally.Outcome> outcome) {
    public Round {
      candidates = List.copyOf(candidates);
      ballots = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(ballots));
    }

    public Round withBallot(Ballot ballot) {
      Map<UUID, Ballot> next = new LinkedHashMap<>(ballots);
      next.put(ballot.player(), ballot);
      return new Round(
          number, kind, method, candidates, through, started, endsAt, closed, next, outcome);
    }

    public Round withEndsAt(Optional<Instant> at) {
      return new Round(
          number, kind, method, candidates, through, started, at, closed, ballots, outcome);
    }

    public Round closedAt(Instant at, Tally.Outcome counted) {
      return new Round(
          number,
          kind,
          method,
          candidates,
          through,
          started,
          endsAt,
          Optional.of(at),
          ballots,
          Optional.of(counted));
    }

    /** Counts the ballots as they stand. */
    public Tally.Outcome count() {
      return Tally.count(
          method, candidates, ballots.values().stream().map(Ballot::choices).toList());
    }
  }

  /**
   * How the winner was decided.
   *
   * @param how {@code vote}, {@code tie-break} or {@code moderator}
   */
  public record Decision(String pin, String how, String by, Instant at) {}

  // JSON

  public JsonObject toJson() {
    JsonObject o = new JsonObject();
    o.addProperty("version", 1);
    o.addProperty("season", season);
    o.addProperty("opened", opened.toString());
    o.addProperty("openedBy", openedBy);
    o.addProperty("pinning", pinning);
    o.addProperty("previewBudget", previewBudget);
    JsonArray ps = new JsonArray();
    for (Pin p : pins) {
      JsonObject po = new JsonObject();
      po.addProperty("id", p.id());
      po.addProperty("name", p.name());
      po.addProperty("x", p.x());
      po.addProperty("z", p.z());
      p.owner().ifPresent(owner -> po.add("owner", player(owner)));
      po.addProperty("suggested", p.suggested());
      po.addProperty("at", p.at().toString());
      p.bypass()
          .ifPresent(b -> {
            JsonObject bo = new JsonObject();
            bo.addProperty("reason", b.reason());
            bo.addProperty("by", b.by());
            bo.addProperty("at", b.at().toString());
            po.add("bypass", bo);
          });
      p.mergedInto().ifPresent(m -> po.addProperty("mergedInto", m));
      if (p.removed()) {
        po.addProperty("removed", true);
      }
      JsonObject pv = new JsonObject();
      pv.addProperty("state", p.preview().state().id());
      pv.addProperty("done", p.preview().done());
      pv.addProperty("total", p.preview().total());
      p.preview().version().ifPresent(v -> pv.addProperty("version", v));
      po.add("preview", pv);
      ps.add(po);
    }
    o.add("pins", ps);
    JsonArray rs = new JsonArray();
    for (Round r : rounds) {
      JsonObject ro = new JsonObject();
      ro.addProperty("number", r.number());
      ro.addProperty("kind", r.kind().id());
      ro.addProperty("method", r.method().id());
      JsonArray cs = new JsonArray();
      r.candidates().forEach(cs::add);
      ro.add("candidates", cs);
      ro.addProperty("through", r.through());
      ro.addProperty("started", r.started().toString());
      r.endsAt().ifPresent(e -> ro.addProperty("endsAt", e.toString()));
      r.closed().ifPresent(e -> ro.addProperty("closed", e.toString()));
      JsonArray bs = new JsonArray();
      for (Ballot b : r.ballots().values()) {
        JsonObject bo = new JsonObject();
        bo.addProperty("player", b.player().toString());
        bo.addProperty("name", b.name());
        JsonArray ch = new JsonArray();
        b.choices().forEach(ch::add);
        bo.add("choices", ch);
        b.byModerator().ifPresent(m -> bo.addProperty("byModerator", m));
        bo.addProperty("at", b.at().toString());
        bs.add(bo);
      }
      ro.add("ballots", bs);
      rs.add(ro);
    }
    o.add("rounds", rs);
    winner.ifPresent(w -> {
      JsonObject wo = new JsonObject();
      wo.addProperty("pin", w.pin());
      wo.addProperty("how", w.how());
      wo.addProperty("by", w.by());
      wo.addProperty("at", w.at().toString());
      o.add("winner", wo);
    });
    accepted.ifPresent(a -> o.addProperty("accepted", a.toString()));
    closed.ifPresent(c -> o.addProperty("closed", c.toString()));
    confirmedVersion.ifPresent(v -> o.addProperty("confirmedVersion", v));
    return o;
  }

  private static JsonObject player(PlayerName p) {
    JsonObject o = new JsonObject();
    o.addProperty("id", p.id().toString());
    o.addProperty("name", p.name());
    return o;
  }

  private static String string(JsonObject o, String key, String fallback) {
    JsonElement e = o.get(key);
    return e == null || e.isJsonNull() ? fallback : e.getAsString();
  }

  private static Optional<String> optional(JsonObject o, String key) {
    JsonElement e = o.get(key);
    return e == null || e.isJsonNull() ? Optional.empty() : Optional.of(e.getAsString());
  }

  private static Optional<Instant> instant(JsonObject o, String key) {
    return optional(o, key).map(Instant::parse);
  }

  public static PickerState fromJson(JsonObject o) {
    List<Pin> pins = new ArrayList<>();
    for (JsonElement e : o.getAsJsonArray("pins")) {
      JsonObject p = e.getAsJsonObject();
      Optional<PlayerName> owner =
          p.has("owner")
              ? Optional.of(
                  new PlayerName(
                      UUID.fromString(p.getAsJsonObject("owner").get("id").getAsString()),
                      p.getAsJsonObject("owner").get("name").getAsString()))
              : Optional.empty();
      Optional<Bypass> bypass =
          p.has("bypass")
              ? Optional.of(
                  new Bypass(
                      p.getAsJsonObject("bypass").get("reason").getAsString(),
                      p.getAsJsonObject("bypass").get("by").getAsString(),
                      Instant.parse(p.getAsJsonObject("bypass").get("at").getAsString())))
              : Optional.empty();
      JsonObject pv = p.has("preview") ? p.getAsJsonObject("preview") : new JsonObject();
      PreviewState state = PreviewState.NONE;
      for (PreviewState s : PreviewState.values()) {
        if (s.id().equals(string(pv, "state", "none"))) {
          state = s;
        }
      }
      Preview preview =
          new Preview(
              state,
              pv.has("done") ? pv.get("done").getAsInt() : 0,
              pv.has("total") ? pv.get("total").getAsInt() : 0,
              optional(pv, "version"));
      pins.add(
          new Pin(
              p.get("id").getAsString(),
              string(p, "name", ""),
              p.get("x").getAsInt(),
              p.get("z").getAsInt(),
              owner,
              p.has("suggested") && p.get("suggested").getAsBoolean(),
              Instant.parse(p.get("at").getAsString()),
              bypass,
              optional(p, "mergedInto"),
              p.has("removed") && p.get("removed").getAsBoolean(),
              preview));
    }
    List<Round> rounds = new ArrayList<>();
    for (JsonElement e : o.getAsJsonArray("rounds")) {
      JsonObject r = e.getAsJsonObject();
      List<String> candidates = new ArrayList<>();
      r.getAsJsonArray("candidates").forEach(c -> candidates.add(c.getAsString()));
      Map<UUID, Ballot> ballots = new LinkedHashMap<>();
      for (JsonElement b : r.getAsJsonArray("ballots")) {
        JsonObject bo = b.getAsJsonObject();
        List<String> choices = new ArrayList<>();
        bo.getAsJsonArray("choices").forEach(c -> choices.add(c.getAsString()));
        UUID player = UUID.fromString(bo.get("player").getAsString());
        ballots.put(
            player,
            new Ballot(
                player,
                string(bo, "name", ""),
                choices,
                optional(bo, "byModerator"),
                Instant.parse(bo.get("at").getAsString())));
      }
      RoundKind kind = RoundKind.SINGLE;
      for (RoundKind k : RoundKind.values()) {
        if (k.id().equals(string(r, "kind", "single"))) {
          kind = k;
        }
      }
      Round round =
          new Round(
              r.get("number").getAsInt(),
              kind,
              Tally.Method.of(string(r, "method", "one-vote")).orElse(Tally.Method.ONE_VOTE),
              candidates,
              r.has("through") ? r.get("through").getAsInt() : 1,
              Instant.parse(r.get("started").getAsString()),
              instant(r, "endsAt"),
              Optional.empty(),
              ballots,
              Optional.empty());
      Optional<Instant> closed = instant(r, "closed");
      rounds.add(closed.map(at -> round.closedAt(at, round.count())).orElse(round));
    }
    Optional<Decision> winner = Optional.empty();
    if (o.has("winner")) {
      JsonObject w = o.getAsJsonObject("winner");
      winner =
          Optional.of(
              new Decision(
                  w.get("pin").getAsString(),
                  string(w, "how", "vote"),
                  string(w, "by", ""),
                  Instant.parse(w.get("at").getAsString())));
    }
    return new PickerState(
        o.get("season").getAsInt(),
        Instant.parse(o.get("opened").getAsString()),
        string(o, "openedBy", ""),
        o.has("pinning") && o.get("pinning").getAsBoolean(),
        pins,
        rounds,
        winner,
        instant(o, "accepted"),
        o.has("previewBudget") ? o.get("previewBudget").getAsInt() : 0,
        instant(o, "closed"),
        optional(o, "confirmedVersion"));
  }
}
