// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.config;

import com.petepeterepeat.seasons.core.hall.AnchorType;
import com.petepeterepeat.seasons.core.log.DebugArea;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.spongepowered.configurate.objectmapping.ConfigSerializable;
import org.spongepowered.configurate.objectmapping.meta.Comment;

/**
 * {@code plugins/Seasons/config.yml}: human-owned settings. The bundled file holds every default
 * and documents each key; a server's file only needs the keys it changes.
 */
@ConfigSerializable
public record SeasonsConfig(
    @Comment("When the season ends and how players are reminded.") Schedule schedule,
    @Comment("Launching the next season.") Launch launch,
    @Comment("Archiving at season end.") Archive archive,
    @Comment("What archiving resets for the new season.") Resets resets,
    @Comment("Hall of Fame cells: who gets one, and how visitors get in.") Cells cells,
    @Comment("The decorating window, when owners arrange their cells.") Decorating decorating,
    @Comment("Pets that travel with their owner to the new spawn at launch (/pet add).") Pets pets,
    @Comment("Season firsts: the first player each season to do or find something.") Firsts firsts,
    @Comment("Visiting the Hall of Fame with /hof.") Hof hof,
    @Comment(
            "Hall links (/hof link): blocks, areas and floating text that take players to the Hall, a season's spawn, a named point or another link. The links themselves live in links.yml.")
        HallLinks links,
    @Comment(
            "Zones over the old world. The zones themselves live in each season's file and are drawn with /season zone.")
        Zones zones,
    @Comment("The ender dragon and its egg.") Dragon dragon,
    @Comment("The deaths display.") Deaths deaths,
    @Comment(
            "Curation (/hof curate): every action, museum, return, take or destroy, is audited, posted to the admin webhook and told to the owner.")
        Curate curate,
    @Comment("The Hall admins' wand (/hof wand).") Wand wand,
    @Comment("Admin conveniences.") Admin admin,
    @Comment("What Seasons writes to the server log.") Logging logging,
    @Comment(
            "What Seasons API offers other plugins, such as Seasons Web's dashboard: snapshots of who's online, refreshed on the server thread.")
        Api api,
    @Comment(
            "Season recaps (M12): each player's season in a few cards, from the summary written when the season's awards are worked out. Players see theirs with /season recap and on the dashboard; /web recap private keeps theirs to themselves.")
        Recaps recaps,
    @Comment(
            "The season picker (M13): choosing the next season's spawn together on a shared map, drawn on the server so the seed never leaves it. Warnings explain; they never stop a pin or a vote. /season pick opens it.")
        Picker picker,
    @Comment(
            "Votes (M13): /season vote. A passed vote offers its command to an admin; it never runs it.")
        Votes votes,
    @Comment(
            "Scheduled announcements (M13), by id: a message in chat (and on Discord) at a time, again every so often if repeat is set, with reminders before it as the season's end has.")
        Map<String, Announcement> announcements,
    @Comment(
            "Awards, worked out when the season ends and announced at the Intermission. Each winner gets a trophy (item) on a free trophy anchor in their cell; ties share the award, and an award whose best is 0 goes to nobody. measure is one of deaths, travelled, play-time, diamonds, dragon, furthest-builder (from the season spawn), advancements, or any General-tab statistic id such as minecraft:jump; off turns an award off. A new id adds an award, named in messages.yml under awards.names, or after its id.")
        Map<String, Award> awards,
    @Comment(
            "PlaceholderAPI (M15): what %seasons_...% placeholders may show, when PlaceholderAPI is installed. Placeholders never show where anyone is, and players hidden with /web privacy are left out of ranks and tops.")
        Placeholders placeholders,
    @Comment(
            "Messages (M15): the language each player sees Seasons in. Translations live in lang/<locale>.yml beside messages.yml; a line changed in messages.yml is shown as written to everyone.")
        Language messages) {
  public SeasonsConfig {
    awards = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(awards));
    announcements = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(announcements));
  }

  /**
   * When the season ends and how players are reminded.
   *
   * @param autoEnd whether the countdown starts by itself at the planned end
   * @param reminders how long before the planned end each reminder goes out
   * @param endCountdown the boss-bar countdown {@code /season end} starts
   */
  @ConfigSerializable
  public record Schedule(
      @Comment(
              "false: the season ends only when an admin runs /season end, whatever the planned end says. true: the end countdown starts by itself at the planned end (or 5 minutes after the next start, if the server was down then).")
          boolean autoEnd,
      @Comment("How long before the planned end each reminder goes out, in chat and on Discord.")
          List<Duration> reminders,
      @Comment("The boss-bar countdown /season end starts. /season end --now skips it.")
          Duration endCountdown) {
    public Schedule {
      reminders = List.copyOf(reminders);
    }
  }

  /**
   * Launching the next season.
   *
   * @param requireManual only {@code /season launch} or the launch button launches
   * @param setWorldSpawn whether launch moves the world spawn to the new season's spawn; false
   *     keeps it where it is, such as at the Hall spawn (questions 258)
   */
  @ConfigSerializable
  public record Launch(
      @Comment("The next season starts only with /season launch or the launch button in the Hall.")
          boolean requireManual,
      @Comment(
              "true: launch moves the world spawn to the new season's spawn. false: it stays where it is, such as at the Hall spawn, so first-time joiners and bedless respawns arrive in the hub.")
          boolean setWorldSpawn) {}

  /**
   * Archiving at season end.
   *
   * @param arrival where archiving sends everyone: their cell, or the Hall spawn (questions 257)
   */
  @ConfigSerializable
  public record Archive(
      @Comment(
              "Where archiving sends everyone at season end: cell (their own cell) or hub (the Hall spawn).")
          Arrival arrival) {}

  @ConfigSerializable
  public record Resets(
      @Comment("Experience: reset to zero, or kept.") ResetMode xp,
      @Comment(
              "The ender chest: vault (moved to the player's ender vault, which they can take from), archive (archived with the rest of their gear) or keep.")
          EnderChestPolicy enderChest,
      @Comment("The bed or anchor a player respawns at: cleared, or kept.") ClearMode respawnPoint,
      @Comment("Potion effects: cleared, or kept.") ClearMode effects,
      @Comment(
              "Advancements: archived (the plaque shows the count) and reset, or kept. Recipe unlocks are never archived.")
          AdvancementPolicy advancements,
      @Comment("Recipe unlocks: kept, or reset.") KeepMode recipes,
      @Comment(
              "The end credits: reset, so each season's first trip home from the End plays them again, or kept, so only a player's first trip ever does.")
          ResetMode credits) {}

  @ConfigSerializable
  public record Cells(
      @Comment(
              "How cells are given out when the decorating window opens: random (a random free cell each), claim (players pick one with /hof claim), ordered (the free cells in the order they were tagged), ranked (the best on the rankBy leaderboard gets the cell nearest the hub, and so on down) or manual (admins assign with /hof cell assign).")
          CellAssignment assignment,
      @Comment(
              "With assignment: ranked, what players are ranked by in the season, highest first: play-time, deaths, travelled, mob-kills, or any General-tab statistic id such as minecraft:jump. Ties go to whoever played the season first.")
          String rankBy,
      @Comment("Play time a player needs in the season to get a cell.") Duration minPlaytime,
      @Comment(
              "How visitors get into a cell: open (walk in), bounds (refused at its edge while locked) or gate (a gate fills the doorway).")
          CellAccess access,
      @Comment(
              "Containers owners may place in their cell during decorating; view-only after the lock.")
          List<String> containers,
      @Comment(
              "With access: gate, what a cell's gate plane is while it is shut; air while it is open.")
          String gateBlock,
      @Comment(
              "open: a gate is open unless an admin (/hof cell gate, /hof gallery gate) or its owner (/hof gate) shut it. auto: shut whenever its cell is locked, open while its owner decorates.")
          GateMode gates,
      @Comment(
              "false: nobody is ever moved out of a cell; a shutting gate waits until the cell is empty, and a bounds cell only refuses entry at its edge. true: they are moved to the gallery's entry.")
          boolean moveOut,
      @Comment(
              "true: where a cell's bounds take in its walls, floor or roof (selected from outside rather than inside), its owner can't break them while decorating; only builders can.")
          boolean protectShell,
      @Comment(
              "true: once a season has ended, the cell of a player who isn't archived yet shows a figure in their skin with no gear, saying they are arriving soon; their login archives them and draws the real one.")
          boolean placeholder,
      @Comment(
              "What an owned cell shows while its season is played, before its owner is archived into it: live (their figure as they are now, in their skin and current gear, a plaque saying whether they're online and what they've done this season, and a view of their inventory, as hof.live allows), skin (their figure in their skin, with no gear, and a plaque saying the season is in progress) or none (nothing until they are archived). A gallery file may set its own.")
          InProgressFigure inProgressFigure,
      @Comment(
              "What a cell is brought up to just before it is dealt: auto (every anchor but the gate, placed from the cell's size and doorway, the figure in the middle facing the doorway), a template's name such as alcove (stamped when it fits the cell, else auto), or none (a cell without a figure anchor isn't dealt). A cell nobody has ever owned and with no anchors is cleared first; otherwise its blocks are kept and only missing anchors are added.")
          String defaultLayout,
      @Comment(
              "Who sees the ender chest sealed with an archive, view-only and as it was when it was archived, as an extra page of its cell's archive view: never, owner (and curators) or everyone. The items stay in the owner's vault.")
          ShowVault showVault,
      @Comment(
              "What every cell should have before it locks: figure, archive, plaque or entry. Owners are reminded of what's missing (/hof kit places it), and a trophy anchor too once they have an award or a first. Anything in the cell already, from a template or placed by an admin, counts.")
          List<AnchorType> requiredAnchors,
      @Comment(
              "The item /hof kit gives owners while they decorate, taken back when they leave their cell.")
          String kitItem,
      @Comment(
              "When cells are dealt: window (when the decorating window opens, by the assignment) or first-join (each player gets a cell when they first play the season, so a live gallery fills as the season goes; with ranked, cells go out as players arrive and the gallery is ordered by rank when the window opens). A gallery file may set its own.")
          DealAt dealAt,
      @Comment(
              "true: moving a cell's contents (/hof cell contents, /hof gallery shift and order) takes the decoration entities inside with it: item frames and their items, armour stands and their gear, paintings, cushions, items lying there. false: a cell holding any is refused.")
          boolean moveEntities,
      @Comment(
              "When a gallery with order: rank is put in rank order by itself, once a day, as HH:MM in the server's time zone.")
          String orderAt,
      @Comment(
              "false: galleries are never ordered by themselves while the decorating window is open, so nobody's work moves under them (only when it opens and when it closes). true: they are, skipping any cell its owner is in.")
          boolean orderWhileOpen) {
    public Cells {
      containers = List.copyOf(containers);
      requiredAnchors = List.copyOf(requiredAnchors);
    }
  }

  @ConfigSerializable
  public record Decorating(
      @Comment(
              "When the decorating window opens by itself: before-end (opensBefore before the planned end), homecoming (the moment Homecoming happens) or manual (only /season decorate open, which always works).")
          DecoratingOpens opens,
      @Comment("With opens: before-end, how long before the planned end the window opens.")
          Duration opensBefore,
      @Comment(
              "A player who first plays after the window opened: dealt a cell at their next login (login), or not until final decorating starts (final), so a long season's free play hands out no cells.")
          LateCells lateCells,
      @Comment(
              "Final decorating, which deals a cell to everyone still without one, late players too: none, or before-end (finalBefore before the planned end; nothing until an end is planned).")
          FinalStarts finalStarts,
      @Comment(
              "With finalStarts: before-end, how long before the planned end final decorating starts.")
          Duration finalBefore,
      @Comment(
              "Owners stop decorating once their cell locks: afterArchive after their archive, or at launch if that is sooner.")
          boolean lockAtEnd,
      @Comment(
              "Time owners get to arrange their cell once archived; then it locks. 0 turns it off.")
          Duration afterArchive) {}

  @ConfigSerializable
  public record Pets(
      @Comment("Whether players can register pets with /pet add to travel with them at launch.")
          boolean enabled,
      @Comment("How many pets each player may register, 0 to 10.") int maxPerPlayer) {}

  @ConfigSerializable
  public record Firsts(
      @Comment("Items whose first pickup each season is a season first.") List<String> rareItems) {
    public Firsts {
      rareItems = List.copyOf(rareItems);
    }
  }

  /**
   * Visiting the Hall.
   *
   * @param sealed what leaving the Hall's bounds does (questions 245)
   * @param leaveWithoutSpot what {@code /hof leave} does with no saved spot (questions 246)
   * @param links taking links (questions 249)
   * @param creativeBuilds whether players in creative mode build in the Hall as bypass holders do
   *     (questions 252)
   */
  @ConfigSerializable
  public record Hof(
      @Comment(
              "Where and when /hof works. Holders of seasons.hof.anywhere (ops by default) skip every check but rateLimit.")
          Entry entry,
      @Comment("Where /hof leave puts a player when their saved spot is unsafe.")
          ReturnSafety returnSafety,
      @Comment("Damage immunity after every Seasons teleport.") Duration arrivalImmunity,
      @Comment(
              "What leaving the Hall by walking, falling or another plugin's teleport does. intermission: just leave, except during the Intermission, when everyone goes back to the Hall spawn. always: back to where they came from. never: just leave.")
          Sealing sealed,
      @Comment(
              "/hof leave with no saved spot (after a respawn or a first join in the hub): season-spawn takes them to the season's spawn, refuse refuses.")
          LeaveWithoutSpot leaveWithoutSpot,
      @Comment("Links between the Hall and each season's spawn.") Links links,
      @Comment(
              "Players in creative mode build anywhere in the Hall, as holders of seasons.hof.bypass do.")
          boolean creativeBuilds,
      @Comment(
              "Players dropping and picking up items in the hub, to trade: never, after-homecoming or always. Never in a gallery or a cell, and never from the end countdown to launch; what is left on the hub's floor goes back to whoever dropped it.")
          Exchange exchange,
      @Comment(
              "Harmless interactions in the Hall: where players may do each kind, any of hub, hallways (a wing outside its cells), own-cell (their own, locked or not), others-cells (someone else's that can be decorated now), locked-cells (someone else's, locked or with no owner) and museum. Builders, and an owner decorating their own cell, do as they like. Whatever would move an item (jukeboxes, bookshelves, pots, stands and frames) and whatever sets a respawn point is never allowed.")
          Interactions interactions,
      @Comment(
              "Live cells: who sees what in them, and how often they redraw. Each player can turn their own down with /hof privacy, never up.")
          Live live,
      @Comment("Live displays in the Hall (/hof display): how often they may redraw.")
          Displays displays) {
    /** Who may see a live cell's part. */
    public enum Audience {
      /** Everyone. */
      EVERYONE,
      /** Players who played the season, and admins. */
      PLAYERS,
      /** The owner and admins. */
      OWNER,
      /** Nobody. */
      NOBODY
    }

    /** Live cells (M14). */
    @ConfigSerializable
    public record Live(
        @Comment(
                "Who sees the gear a live figure wears: everyone, or nobody (the figure wears their skin only). A figure is seen by everyone who walks by, so players is read as nobody for the figure; the live view still follows inventory.")
            Audience figure,
        @Comment(
                "Who may open a live cell's view of its owner's inventory and armour (never the ender chest or vault): everyone, players (who played the season), owner (and admins) or nobody.")
            Audience inventory,
        @Comment(
                "Who sees whether a live cell's owner is online or when they were last seen: everyone or nobody.")
            Audience online,
        @Comment(
                "At most how often a live cell redraws, and only when what it shows changed and someone is near.")
            Duration every,
        @Comment("How near, in blocks, someone must be for a live cell or a display to redraw.")
            int radius,
        @Comment(
                "How often online players' live snapshots are saved, so their cells show them as they were after a crash.")
            Duration saveEvery) {}

    /** Live displays (M14). */
    @ConfigSerializable
    public record Displays(
        @Comment(
                "At most how often a display redraws, and only when its numbers changed and someone is near.")
            Duration every) {}

    /** Where in the Hall something is. */
    public enum Place {
      HUB,
      HALLWAYS,
      OWN_CELL,
      OTHERS_CELLS,
      LOCKED_CELLS,
      MUSEUM
    }

    /** The interaction policy: a rule for each kind of harmless interaction. */
    @ConfigSerializable
    public record Interactions(
        @Comment("Ring bells and play note blocks (left-click); never tune them.")
            List<Place> sound,
        @Comment(
                "Ride a boat or minecart a builder placed. It can't be broken or taken out of the Hall.")
            List<Place> ride,
        @Comment("Read the book on a lectern; never take it.") List<Place> read,
        @Comment("Press buttons and pull levers.") List<Place> redstone,
        @Comment("Open doors, trapdoors and fence gates.") List<Place> doors,
        @Comment("Sit on cushions.") List<Place> sit,
        @Comment("Use a crafting table, stonecutter or loom with one's own items.")
            List<Place> craft) {
      public Interactions {
        sound = List.copyOf(sound);
        ride = List.copyOf(ride);
        read = List.copyOf(read);
        redstone = List.copyOf(redstone);
        doors = List.copyOf(doors);
        sit = List.copyOf(sit);
        craft = List.copyOf(craft);
      }
    }

    /**
     * Links.
     *
     * @param returnToLink whether {@code /hof leave} after taking a link to the Hall goes back to
     *     it
     */
    @ConfigSerializable
    public record Links(
        @Comment("/hof leave after a link to the Hall goes back to that link.")
            boolean returnToLink,
        @Comment(
                "Ops, and holders of seasons.link.anytime, take any link whatever its when (such as after-homecoming), unless the link's when is --strict. Who may take it still applies, and so do locked zones.")
            boolean opsSkipWhen) {}

    /**
     * Where and when /hof works.
     *
     * @param anywhere when everyone skips the checks but the rate limit (1.8.2)
     * @param requireBed whether /hof needs a bed near at all (questions 261)
     * @param bedDistance how near a bed a player must stand
     * @param anyBed any bed of any kind, or only their own respawn bed
     * @param noHostiles refused with monsters near, as vanilla refuses sleep
     * @param noDamageFor refused for this long after taking damage
     * @param onGround refused while riding, gliding, falling or swimming
     * @param noHazards refused in lava, fire or powder snow, or while burning
     * @param cooldown between visits
     * @param rateLimit between attempts
     */
    @ConfigSerializable
    public record Entry(
        @Comment(
                "When everyone skips the checks below but rateLimit, as holders of seasons.hof.anywhere do: never, after-homecoming or always.")
            Anywhere anywhere,
        @Comment("Whether /hof needs a bed near at all.") boolean requireBed,
        @Comment("How near a bed a player must stand, 0 to 16 blocks.") int bedDistance,
        @Comment("true: any bed of any kind. false: only their own respawn bed.") boolean anyBed,
        @Comment("Refused with monsters near, as the game refuses sleep.") boolean noHostiles,
        @Comment("Refused for this long after taking damage.") Duration noDamageFor,
        @Comment("Refused while riding, gliding, falling or swimming.") boolean onGround,
        @Comment("Refused in lava, fire or powder snow, or while burning.") boolean noHazards,
        @Comment("The least time between visits.") Duration cooldown,
        @Comment("The least time between attempts.") Duration rateLimit) {}

    @ConfigSerializable
    public record ReturnSafety(
        @Comment("A saved spot with monsters within this many blocks is unsafe.") int hostileRadius,
        @Comment(
                "Where to go instead, in order: bed (their respawn bed), nearby (the nearest safe block) or spawn (the season's spawn).")
            List<ReturnFallback> fallbacks) {
      public ReturnSafety {
        fallbacks = List.copyOf(fallbacks);
      }
    }
  }

  /**
   * Zones over the old world; the zones themselves live in each season's file.
   *
   * @param announceToDiscord whether announce-mode entries are posted to Discord too
   * @param frontierBorder whether players inside a locked {@code outside} circle see a world border
   *     of their own around it, visual only
   */
  @ConfigSerializable
  public record Zones(
      @Comment(
              "Also post announce-mode entries (\"Peter entered the market\") to the Discord webhook.")
          boolean announceToDiscord,
      @Comment(
              "Draw a locked `outside` circle zone as a world border each player inside it sees: the square around the circle. Visual only: the zone does the locking, and the world's own border is never changed. Players in the Hall, in another dimension or holding seasons.zone.bypass see none.")
          boolean frontierBorder,
      @Comment(
              "How long before a zone or Homecoming unlocks by itself (a date, a time after launch or after the dragon) everyone sees a boss-bar countdown to it, the last 10 seconds as titles. 0s shows none. Countdowns started with /season unlock --countdown always show.")
          Duration countdownBar) {}

  @ConfigSerializable
  public record Dragon(
      @Comment(
              "Launch clears the End's previously-killed flag, so each season's first dragon kill drops a new egg.")
          boolean newEggEachSeason,
      @Comment(
              "Where that egg goes: slayer (to the player who killed the dragon, with a fanfare, or to their vault's Returned page if they can't take it) or portal (it stays on the exit portal, as in the game).")
          EggTo eggTo) {}

  /**
   * Curation.
   *
   * @param requireReason whether every curation action needs a reason typed in chat
   */
  @ConfigSerializable
  public record Curate(
      @Comment(
              "The curator types a reason in chat for each action, which nobody else sees; without it, \"no reason given\" is recorded.")
          boolean requireReason) {}

  /**
   * The Hall admins' wand (questions 226).
   *
   * @param item the item {@code /hof wand} gives, marked as Seasons' own
   * @param outlines how far and how many of the Hall's outlines an admin sees (questions 276)
   */
  @ConfigSerializable
  public record Wand(
      @Comment("The item /hof wand gives, marked as Seasons' own, so a plain one does nothing.")
          String item,
      @Comment(
              "The Hall's parts outlined for an admin alone while they hold the wand, or after /hof show on.")
          Outlines outlines,
      @Comment(
              "Moving a face of a box with the wand: left-click a box to take it with the face clicked; sneak and scroll moves that face by a step; drop (Q) cycles the steps.")
          Nudge nudge,
      @Comment("Anchors drawn with the wand.") Anchors anchors) {
    /**
     * Nudging a box's faces.
     *
     * @param steps the steps drop (Q) cycles through
     * @param swapHandsApplies whether swap-hands (F) applies an edited box
     */
    @ConfigSerializable
    public record Nudge(
        @Comment("The steps drop (Q) cycles through, in blocks.") List<Integer> steps,
        @Comment("Swap-hands (F) applies an edited box, as /hof sel apply does.")
            boolean swapHandsApplies) {
      public Nudge {
        steps = List.copyOf(steps);
      }
    }

    /**
     * Anchor markers.
     *
     * @param markers whether every anchor gets a marker and label
     * @param labelRange how near a marker's label is shown
     */
    @ConfigSerializable
    public record Anchors(
        @Comment("Every anchor gets a coloured marker and a label while the wand is held.")
            boolean markers,
        @Comment("How near, in blocks, an anchor's label is shown.") int labelRange) {}

    /**
     * The outlines.
     *
     * @param range how far away a box is still drawn, in blocks
     * @param max how many boxes at most, nearest first
     */
    @ConfigSerializable
    public record Outlines(
        @Comment("How far away a box is still drawn, in blocks.") int range,
        @Comment("How many boxes at most, nearest first.") int max) {}
  }

  /**
   * Hall links (M8).
   *
   * @param arrivalGrace how long after arriving step and area triggers stay off
   * @param access who may take a new link, by where it leads
   * @param upgrade how 1.1's links are copied into links.yml
   * @param editor the link editor
   * @param item the sign {@code /hof link item} gives
   * @param text floating text triggers' defaults
   * @param commandBlocks {@code /hof link send} from command blocks
   * @param styleTags the MiniMessage tags link text may use
   */
  @ConfigSerializable
  public record HallLinks(
      @Comment(
              "After arriving by a link or /hof, step and area triggers wait this long. The trigger a player lands in never fires until they leave it, so 0s (off) is usually enough.")
          Duration arrivalGrace,
      @Comment(
              "Who may take a new link, by where it leads: everyone, op, or permission (seasons.link.use.<id>). /hof link access changes one link.")
          Access access,
      @Comment("Copying 1.1's links from hall.yml into links.yml, once, at the first start.")
          Upgrade upgrade,
      @Comment("The link editor: sneak-right-click a trigger as a link admin.") Editor editor,
      @Comment("The sign /hof link item gives.") Item item,
      @Comment("Floating text triggers' defaults.") Text text,
      @Comment("/hof link send <targets> <link> from command blocks.") CommandBlocks commandBlocks,
      @Comment(
              "The MiniMessage tags sign and floating text may use; every other tag, click and hover included, is stripped.")
          List<String> styleTags) {
    public HallLinks {
      styleTags = List.copyOf(styleTags);
    }

    /** Who may take a new link, by where it leads. */
    @ConfigSerializable
    public record Access(
        @Comment("Links to the Hall spawn.") String hall,
        @Comment("Links to a season's spawn.") String seasonSpawn,
        @Comment("Every other link.") String other) {}

    /** The upgrade from 1.1. */
    @ConfigSerializable
    public record Upgrade(
        @Comment(
                "Which copied block links keep firing when stood on: non-interactive (plates and plain blocks; buttons, signs and doors become click-only), plates-only, or all.")
            String keepStepping) {}

    /** The editor. */
    @ConfigSerializable
    public record Editor(
        @Comment("Sneak-right-clicking a trigger opens the editor for link admins.")
            boolean sneakClick,
        @Comment("dialog, or menu for a chest menu with typed answers.") String ui) {}

    /** The link sign. */
    @ConfigSerializable
    public record Item(
        @Comment("The item given: a sign of any wood.") String material,
        @Comment("Its name, MiniMessage.") String name,
        @Comment("The four lines written on it when placed, MiniMessage.") List<String> lines,
        @Comment("Whether the lines glow.") boolean glowing) {
      public Item {
        lines = List.copyOf(lines);
      }
    }

    /** Floating text. */
    @ConfigSerializable
    public record Text(
        @Comment("Text size, 0.25 to 4.") double scale,
        @Comment(
                "center turns to face each viewer, vertical turns about the up axis, fixed doesn't.")
            String billboard,
        @Comment("Background colour, #AARRGGBB.") String background,
        @Comment("A shadow under the letters.") boolean shadow,
        @Comment("Lit at full brightness, so it shows at night.") boolean fullBright) {}

    /** Command blocks. */
    @ConfigSerializable
    public record CommandBlocks(
        @Comment("Command blocks may run /hof link send.") boolean enabled,
        @Comment(
                "Which checks /hof link send applies by default: none (only locked land and the Intermission), entry (the link's access and /hof's checks but the bed), or full.")
            String checks,
        @Comment("Only players are moved; other entities a selector picks are left.")
            boolean playersOnly) {}
  }

  /**
   * Admin conveniences.
   *
   * @param hints whether a setup step suggests the commands that usually come next (questions 268)
   */
  @ConfigSerializable
  public record Admin(
      @Comment("After a setup step, suggest the commands that usually come next.") boolean hints) {}

  /**
   * What Seasons writes to the server log (questions 295).
   *
   * @param startupSummary whether startup writes a short summary of the season, Hall and hooks
   * @param debug the areas whose debug lines are written, for chasing a problem
   */
  @ConfigSerializable
  public record Logging(
      @Comment(
              "At startup, write a few lines saying what Seasons found: the season, the Hall, the journal, Discord and BlueMap, and whether setup needs attention.")
          boolean startupSummary,
      @Comment(
              "Extra lines for chasing a problem, per area: hall, archive, zones, discord, maps or commands. Leave empty normally; they can be many.")
          List<DebugArea> debug) {
    public Logging {
      debug = List.copyOf(debug);
    }
  }

  /**
   * What Seasons API offers other plugins.
   *
   * @param refresh how often the server thread refreshes the snapshot of who's online, besides at
   *     every join and leave
   * @param afkAfter how long a player may be idle before the snapshot calls them AFK
   */
  @ConfigSerializable
  public record Api(
      @Comment(
              "How often who's online (dimension, area, AFK) is refreshed, besides at every join and leave.")
          Duration refresh,
      @Comment("How long a player may be idle before they show as AFK.") Duration afkAfter) {}

  /**
   * Season recaps (M12).
   *
   * @param openBook whether each player's recap opens as a book when the Intermission's summary is
   *     written, or at their first login during it
   * @param announce whether the summary's arrival is told in chat and posted to Discord
   */
  @ConfigSerializable
  public record Recaps(
      @Comment(
              "Open each player's recap as a book when the season's recaps are ready, or when they first log in during the Intermission. Nothing is given: it's a book to read, never an item.")
          boolean openBook,
      @Comment(
              "Say in chat, and post to Discord, that the season's recaps are ready. Names no player and no figure.")
          boolean announce) {}

  /**
   * The season picker (M13).
   *
   * @param ring how far from 0, 0 good land lies, nearest then furthest
   * @param strongholdReach good land is within this many blocks of a stronghold
   * @param oldSeasonMargin how far good land keeps from past seasons' land
   * @param seasonRadius how far a past spawn's land is drawn when no zone covers it
   * @param who who may pin and vote: players, played, or a permission node
   * @param resolution blocks per pixel of the biome tiles
   * @param previewBudget the most chunks previews may generate for one picker
   * @param prepareAt a time of day to prepare suggestions' previews by itself, or empty
   */
  @ConfigSerializable
  public record Picker(
      @Comment(
              "How far from 0, 0 good land lies, in blocks: the nearest, then the furthest. Spawns 16,000 to 24,000 out keep strongholds and the End in reach.")
          List<Integer> ring,
      @Comment("Good land is within this many blocks of a stronghold.") int strongholdReach,
      @Comment("How far good land keeps from past seasons' land and the locked zones, in blocks.")
          int oldSeasonMargin,
      @Comment(
              "How far around each past season's spawn its land is drawn when no zone covers it, in blocks.")
          int seasonRadius,
      @Comment(
              "Who may pin and vote: players (anyone logged in), played (played a past season or this one), or a permission node such as seasons.picker.vote.")
          String who,
      @Comment("How many pins each player may have at once.") int pinsPerPlayer,
      @Comment(
              "Blocks per pixel of the biome map, computed from the generator without generating land. Coarser tells less about the seed.")
          int resolution,
      @Comment(
              "Show biomes on the picker's map. false shows only the red and green areas and the strongholds.")
          boolean biomes,
      @Comment(
              "Which strongholds the map shows: all within the map, or nearest-only (only the distance to the nearest, in a spot's verdict).")
          StrongholdsShown strongholds,
      @Comment("How many good starts Seasons suggests before the picker night.") int suggestions,
      @Comment(
              "The side of the square around a suggestion or shortlisted pin that is pre-generated for its 3D preview, in blocks.")
          int preview,
      @Comment("The most chunks previews may generate for one picker; a moderator can raise it.")
          int previewBudget,
      @Comment(
              "A time of day, such as 04:00, when Seasons prepares the suggestions' previews by itself while the server is quiet; empty: only by hand.")
          String prepareAt,
      @Comment("How long a round of voting lasts when started without a time.") Duration round,
      @Comment("How many pins a shortlist round keeps for the final.") int shortlist,
      @Comment(
              "Past spawn candidates' land within this many blocks of each is offered for pruning, for land generated by hand before Seasons recorded previews.")
          int candidateRadius,
      @Comment(
              "Offer to prune candidates' land nobody chose. Only untouched chunks, only on an admin's confirmation, at the next start, with a backup. false turns it off.")
          boolean prune,
      @Comment("A chunk players spent longer than this in is never pruned.")
          Duration pruneInhabited,
      @Comment(
              "Chunks kept around anything kept, so nothing is cut off at the edge of something used.")
          int pruneMargin,
      @Comment("How long a prune's backup is kept before Seasons removes it.") Duration pruneKeep) {
    public Picker {
      ring = List.copyOf(ring);
    }

    /** The ring's nearest edge. */
    public int ringFrom() {
      return ring.isEmpty() ? 16_000 : ring.getFirst();
    }

    /** The ring's furthest edge. */
    public int ringTo() {
      return ring.size() < 2 ? 24_000 : ring.get(1);
    }
  }

  /** Which strongholds the picker's map shows. */
  public enum StrongholdsShown {
    ALL,
    NEAREST_ONLY
  }

  /**
   * Votes (M13).
   *
   * @param quorum how many ballots a vote needs to pass
   * @param deadline how long a vote stays open when started without a time
   * @param anonymous whether ballots are secret unless a vote says otherwise
   */
  @ConfigSerializable
  public record Votes(
      @Comment("How many ballots a vote needs to count; fewer and it doesn't pass.") int quorum,
      @Comment("How long a vote stays open when started without a deadline.") Duration deadline,
      @Comment(
              "true: nobody sees who voted for what, only the counts. false: ballots are open. A vote can say otherwise with --open or --anonymous.")
          boolean anonymous) {}

  /**
   * PlaceholderAPI (M15).
   *
   * @param measures the measures {@code %seasons_stat_...%}, {@code rank} and {@code top} may name,
   *     besides any a Hall display, showcase or {@code cells.rankBy} uses
   * @param playerZone whether {@code %seasons_zone%} names the zone a player stands in
   */
  @ConfigSerializable
  public record Placeholders(
      @Comment(
              "The measures %seasons_stat_<measure>%, %seasons_rank_<measure>% and %seasons_top_<measure>_<n>_name% may name, as Hall displays write them (play-time, deaths, mined:diamond_ore...), besides any a display, showcase or cells.rankBy already uses. Others show nothing.")
          List<String> measures,
      @Comment(
              "Whether %seasons_zone% names the zone a player is in. Off by default: on a tab list it would tell everyone roughly where each player is.")
          boolean playerZone) {
    public Placeholders {
      measures = List.copyOf(measures);
    }
  }

  /**
   * The language players see (M15).
   *
   * @param locale {@code client}: each player's own language where a translation has it; {@code
   *     server}: everyone sees messages.yml
   */
  @ConfigSerializable
  public record Language(
      @Comment(
              "client: each player sees Seasons in their game's language, where lang/ has a translation, and English otherwise. server: everyone sees messages.yml, as before 1.12.")
          LocaleMode locale) {}

  /** Whose language a player sees. */
  public enum LocaleMode {
    CLIENT,
    SERVER
  }

  /**
   * A scheduled announcement (M13).
   *
   * @param at when it goes out first, an ISO time with a time zone
   * @param repeat how often it goes out again after that, or zero for once
   * @param before reminders before each time, as the season's end has
   */
  @ConfigSerializable
  public record Announcement(
      @Comment("When it goes out, such as 2026-12-20T19:00+11:00.") String at,
      @Comment("How often it goes out again, such as 7d; 0s for once.") Duration repeat,
      @Comment("Reminders before each time, such as [1h, 10m].") List<Duration> before,
      @Comment("What it says, as plain text.") String text,
      @Comment("Post it on Discord too.") boolean discord) {
    public Announcement {
      before = List.copyOf(before);
    }
  }

  /**
   * The deaths display.
   *
   * @param display the scoreboard slot each season's deaths objective is shown in
   */
  @ConfigSerializable
  public record Deaths(
      @Comment(
              "Where each season's deaths objective (seasons_deaths_s3) is shown: list (the tab list), sidebar, below_name or none. A new objective is made at each launch; earlier ones are kept.")
          String display) {
    /** The slots {@code display} may name. */
    public static final List<String> SLOTS = List.of("list", "sidebar", "below_name", "none");
  }

  /**
   * One award (see Stats, season cards and awards in the spec), by its id in the {@code awards}
   * section, in the order the section lists them.
   *
   * @param measure what it counts, as {@link AwardMeasure} reads it
   * @param item the item each winner's trophy shows
   */
  @ConfigSerializable
  public record Award(
      @Comment("What the award counts; off turns it off.") @Nullable String measure,
      @Comment("The item each winner's trophy shows.") @Nullable String item) {
    /** The measure, if it is one Seasons knows. */
    public Optional<AwardMeasure> parsed() {
      return Optional.ofNullable(measure).flatMap(AwardMeasure::parse);
    }

    /** Whether the award is given at all. */
    public boolean on() {
      return parsed().filter(m -> m != AwardMeasure.Named.OFF).isPresent();
    }
  }

  public enum ResetMode {
    RESET,
    KEEP
  }

  public enum KeepMode {
    KEEP,
    RESET
  }

  public enum ClearMode {
    CLEAR,
    KEEP
  }

  public enum EnderChestPolicy {
    VAULT,
    ARCHIVE,
    KEEP
  }

  public enum AdvancementPolicy {
    ARCHIVE_AND_RESET,
    KEEP
  }

  public enum CellAssignment {
    RANDOM,
    CLAIM,
    ORDERED,
    RANKED,
    MANUAL
  }

  /** When a player who first plays after the window opened is dealt a cell (1.8.4). */
  public enum LateCells {
    LOGIN,
    FINAL
  }

  /** When final decorating starts by itself (1.8.4). */
  public enum FinalStarts {
    NONE,
    BEFORE_END
  }

  /** When the decorating window opens by itself. */
  public enum DecoratingOpens {
    BEFORE_END,
    HOMECOMING,
    MANUAL
  }

  public enum CellAccess {
    OPEN,
    BOUNDS,
    GATE
  }

  /** How a cell's gate is set in a {@code gate} gallery (questions 250). */
  public enum GateMode {
    /** Open unless an admin or the owner shut it. */
    OPEN,
    /** Shut whenever its cell is locked, open while its owner may decorate it. */
    AUTO
  }

  /** Who sees the ender chest sealed with an archive, in its cell (questions 410). */
  public enum ShowVault {
    /** Nobody; its owner has {@code /vault}. */
    NEVER,
    /** Its owner, from any of their linked accounts, and curators. */
    OWNER,
    /** Every visitor. */
    EVERYONE
  }

  /** When cells are dealt (M14). */
  public enum DealAt {
    /** When the decorating window opens, as before M14. */
    WINDOW,
    /** When each player first plays the season. */
    FIRST_JOIN
  }

  /** What an owned cell shows while its season is played (1.8.2). */
  public enum InProgressFigure {
    /** The owner as they are now: live figure, plaque and inventory view (M14). */
    LIVE,
    /** The owner's figure in their skin, with no gear, and an "in progress" plaque. */
    SKIN,
    /** Nothing until the owner is archived. */
    NONE
  }

  /** When everyone skips {@code /hof}'s entry checks (1.8.2). */
  public enum Anywhere {
    NEVER,
    AFTER_HOMECOMING,
    ALWAYS
  }

  /** What leaving the Hall's bounds does (questions 245). */
  public enum Sealing {
    /** Just leave, except during the Intermission, when everyone goes back to the Hall spawn. */
    INTERMISSION,
    /** Back to the saved spot, or the Hall spawn. */
    ALWAYS,
    /** Just leave. */
    NEVER
  }

  /** When players may drop and pick up items in the hub (M11 plan, H3). */
  public enum Exchange {
    NEVER,
    AFTER_HOMECOMING,
    ALWAYS
  }

  /** What {@code /hof leave} does with no saved spot (questions 246). */
  public enum LeaveWithoutSpot {
    SEASON_SPAWN,
    REFUSE
  }

  /** Where archiving sends everyone at season end (questions 257). */
  public enum Arrival {
    CELL,
    HUB
  }

  public enum ReturnFallback {
    BED,
    NEARBY,
    SPAWN
  }

  public enum EggTo {
    SLAYER,
    PORTAL
  }
}
