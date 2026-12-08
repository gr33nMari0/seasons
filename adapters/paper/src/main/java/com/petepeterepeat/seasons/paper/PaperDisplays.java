// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.paper;

import com.destroystokyo.paper.profile.ProfileProperty;
import com.petepeterepeat.seasons.core.message.Message;
import com.petepeterepeat.seasons.core.port.Displays;
import com.petepeterepeat.seasons.core.port.Figure;
import com.petepeterepeat.seasons.core.port.NeutralItem;
import com.petepeterepeat.seasons.core.port.Position;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Pose;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.BoundingBox;

/**
 * Seasons' own entities: text and item displays, and mannequin or armour-stand figures. Each
 * carries its tag under {@code seasons:display}, so redraws find it and {@link PaperEvents} cancels
 * every interaction with it. Items they show are throwaway copies tagged {@code seasons:archived}.
 */
final class PaperDisplays implements Displays {
  private static final List<EquipmentSlot> FIGURE_SLOTS =
      List.of(
          EquipmentSlot.HEAD,
          EquipmentSlot.CHEST,
          EquipmentSlot.LEGS,
          EquipmentSlot.FEET,
          EquipmentSlot.HAND,
          EquipmentSlot.OFF_HAND);

  /** A name a profile accepts: at most 16 characters. */
  private static final int PROFILE_NAME = 16;

  private final Server server;
  private final PaperText text;
  private final PaperItemCodec codec;
  private final NamespacedKey tagKey;
  private final NamespacedKey archivedKey;
  private final ArchivedTag archivedTag;

  PaperDisplays(
      Server server,
      PaperText text,
      PaperItemCodec codec,
      NamespacedKey tagKey,
      NamespacedKey archivedKey) {
    this.server = server;
    this.text = text;
    this.codec = codec;
    this.tagKey = tagKey;
    this.archivedKey = archivedKey;
    this.archivedTag = new ArchivedTag(archivedKey);
  }

  private @org.jspecify.annotations.Nullable PaperOutlines outlines;

  /** Whether an entity is an outline or a preview, seen by one player alone. */
  boolean isOutline(Entity entity) {
    return outlines != null && outlines.isOurs(entity);
  }

  /** Where outlines are drawn (questions 276). */
  void bindOutlines(PaperOutlines next) {
    this.outlines = next;
  }

  @Override
  public void outline(
      com.petepeterepeat.seasons.core.port.PlayerId viewer, List<Displays.Outline> boxes) {
    if (outlines != null) {
      outlines.outline(viewer, boxes);
    }
  }

  @Override
  public UUID spawnText(Position position, Message message, String tag) {
    return spawnText(position, message, tag, 1.0);
  }

  @Override
  public java.util.Optional<UUID> spawnTextFor(
      com.petepeterepeat.seasons.core.port.PlayerId viewer,
      Position position,
      Message message,
      String tag) {
    return spawnTextFor(viewer, position, message, tag, 1.0, false);
  }

  @Override
  public java.util.Optional<UUID> spawnTextFor(
      com.petepeterepeat.seasons.core.port.PlayerId viewer,
      Position position,
      Message message,
      String tag,
      double scale,
      boolean fixed) {
    if (outlines == null) {
      return java.util.Optional.empty();
    }
    return outlines.textFor(
        viewer,
        PaperPositions.toLocation(position),
        spawned -> {
          spawned.text(text.render(message).compact());
          spawned.setBillboard(fixed ? Display.Billboard.FIXED : Display.Billboard.CENTER);
          scale(spawned, scale);
          tag(spawned, tag);
        });
  }

  @Override
  public UUID spawnText(Position position, Message message, String tag, double scale) {
    return spawnText(position, message, tag, scale, false);
  }

  @Override
  public UUID spawnText(
      Position position, Message message, String tag, double scale, boolean fixed) {
    Location location = PaperPositions.toLocation(position);
    TextDisplay display =
        location
            .getWorld()
            .spawn(
                location,
                TextDisplay.class,
                spawned -> {
                  // Compact, so /data and clients see one text component, not a split one.
                  spawned.text(text.render(message).compact());
                  spawned.setBillboard(fixed ? Display.Billboard.FIXED : Display.Billboard.CENTER);
                  scale(spawned, scale);
                  tag(spawned, tag);
                });
    return display.getUniqueId();
  }

  /** The scoreboard tag on link texts and hitboxes, so selectors can find them (M8). */
  static final String LINK_TEXT = "seasons-link-text";

  @Override
  public UUID spawnLinkText(Position position, Message message, String tag, LinkLook look) {
    Location location = PaperPositions.toLocation(position);
    TextDisplay display =
        location
            .getWorld()
            .spawn(
                location,
                TextDisplay.class,
                spawned -> {
                  spawned.text(text.render(message).compact());
                  spawned.setBillboard(
                      switch (look.billboard()) {
                        case "fixed" -> Display.Billboard.FIXED;
                        case "vertical" -> Display.Billboard.VERTICAL;
                        default -> Display.Billboard.CENTER;
                      });
                  spawned.setBackgroundColor(org.bukkit.Color.fromARGB(look.background()));
                  spawned.setShadowed(look.shadow());
                  if (look.fullBright()) {
                    spawned.setBrightness(new Display.Brightness(15, 15));
                  }
                  scale(spawned, look.scale());
                  tag(spawned, tag);
                  spawned.setPersistent(false);
                  spawned.addScoreboardTag(LINK_TEXT);
                });
    return display.getUniqueId();
  }

  @Override
  public void preview(
      com.petepeterepeat.seasons.core.port.PlayerId viewer, Optional<Figure> figure) {
    if (outlines != null) {
      outlines.preview(viewer, figure, this::previewed);
    }
  }

  /** A preview figure, dressed in copies as a drawn one is. */
  private void previewed(Mannequin spawned, Figure figure) {
    profile(figure).ifPresent(spawned::setProfile);
    spawned.customName(text.render(figure.name()).compact());
    spawned.setCustomNameVisible(true);
    spawned.setImmovable(true);
    spawned.setInvulnerable(true);
    spawned.setGravity(false);
    spawned.setAI(false);
    spawned.setCollidable(false);
    spawned.setGlowing(true);
    spawned.setPose(pose(figure.pose()), true);
    for (int i = 0; i < FIGURE_SLOTS.size() && i < figure.equipment().size(); i++) {
      spawned.getEquipment().setItem(FIGURE_SLOTS.get(i), copy(figure.equipment().get(i)));
    }
  }

  @Override
  public UUID spawnHitbox(Position position, double width, double height, String tag) {
    Location location = PaperPositions.toLocation(position);
    org.bukkit.entity.Interaction box =
        location
            .getWorld()
            .spawn(
                location,
                org.bukkit.entity.Interaction.class,
                spawned -> {
                  spawned.setInteractionWidth((float) width);
                  spawned.setInteractionHeight((float) height);
                  spawned.setResponsive(true);
                  tag(spawned, tag);
                  spawned.setPersistent(false);
                  spawned.addScoreboardTag(LINK_TEXT);
                });
    return box.getUniqueId();
  }

  @Override
  public boolean scaleText(UUID id, double scale) {
    if (server.getEntity(id) instanceof TextDisplay display) {
      scale(display, scale);
      return true;
    }
    return false;
  }

  private static void scale(Display display, double scale) {
    org.bukkit.util.Transformation now = display.getTransformation();
    float s = (float) scale;
    display.setTransformation(
        new org.bukkit.util.Transformation(
            now.getTranslation(),
            now.getLeftRotation(),
            new org.joml.Vector3f(s, s, s),
            now.getRightRotation()));
  }

  @Override
  public UUID spawnFigure(Figure figure) {
    Location location = PaperPositions.toLocation(figure.at());
    if (figure.kind() == Figure.Kind.ARMOUR_STAND) {
      return spawnStand(location, figure);
    }
    Mannequin mannequin =
        location
            .getWorld()
            .spawn(
                location,
                Mannequin.class,
                spawned -> {
                  profile(figure).ifPresent(spawned::setProfile);
                  if (figure.named()) {
                    spawned.customName(text.render(figure.name()).compact());
                    spawned.setCustomNameVisible(true);
                  } else {
                    // Nothing over its head, not even the game's "NPC" label (1.12.1): a
                    // podium's own text names it.
                    spawned.setCustomNameVisible(false);
                    spawned.setDescription(null);
                  }
                  spawned.setImmovable(true);
                  spawned.setInvulnerable(true);
                  spawned.setGravity(false);
                  spawned.setSilent(true);
                  spawned.setAI(false);
                  spawned.setCollidable(false);
                  spawned.setPose(pose(figure.pose()), true);
                  EntityEquipment equipment = spawned.getEquipment();
                  for (int i = 0; i < FIGURE_SLOTS.size() && i < figure.equipment().size(); i++) {
                    EquipmentSlot slot = FIGURE_SLOTS.get(i);
                    equipment.setItem(slot, copy(figure.equipment().get(i)));
                  }
                  tag(spawned, figure.tag());
                });
    return mannequin.getUniqueId();
  }

  /**
   * The fallback figure: an armour stand with arms, every slot locked, wearing a player head in the
   * archived skin (questions 170).
   */
  private UUID spawnStand(Location location, Figure figure) {
    ArmorStand stand =
        location
            .getWorld()
            .spawn(
                location,
                ArmorStand.class,
                spawned -> {
                  if (figure.named()) {
                    spawned.customName(text.render(figure.name()).compact());
                    spawned.setCustomNameVisible(true);
                  }
                  spawned.setArms(true);
                  spawned.setInvulnerable(true);
                  spawned.setGravity(false);
                  spawned.setSilent(true);
                  for (EquipmentSlot slot : FIGURE_SLOTS) {
                    for (ArmorStand.LockType lock : ArmorStand.LockType.values()) {
                      spawned.addEquipmentLock(slot, lock);
                    }
                  }
                  EntityEquipment equipment = spawned.getEquipment();
                  for (int i = 1; i < FIGURE_SLOTS.size() && i < figure.equipment().size(); i++) {
                    equipment.setItem(FIGURE_SLOTS.get(i), copy(figure.equipment().get(i)));
                  }
                  equipment.setItem(EquipmentSlot.HEAD, head(figure));
                  tag(spawned, figure.tag());
                });
    return stand.getUniqueId();
  }

  /** A player head in the figure's skin, tagged like an archived copy. */
  private ItemStack head(Figure figure) {
    ItemStack head = ItemStack.of(Material.PLAYER_HEAD);
    profile(figure).ifPresent(profile -> head.setData(DataComponentTypes.PROFILE, profile));
    head.editPersistentDataContainer(
        data -> data.set(archivedKey, PersistentDataType.BOOLEAN, true));
    return head;
  }

  /** A pose by its name in gallery files: empty is standing, {@code crouching} is sneaking. */
  private static Pose pose(Optional<String> name) {
    return switch (name.orElse("standing")) {
      case "crouching" -> Pose.SNEAKING;
      case "swimming" -> Pose.SWIMMING;
      case "fall-flying" -> Pose.FALL_FLYING;
      case "sleeping" -> Pose.SLEEPING;
      default -> Pose.STANDING;
    };
  }

  @Override
  public boolean drawnAs(UUID figure, Figure.Kind kind, Optional<String> pose) {
    return switch (server.getEntity(figure)) {
      case ArmorStand _ -> kind == Figure.Kind.ARMOUR_STAND;
      case Mannequin mannequin ->
          kind == Figure.Kind.MANNEQUIN && mannequin.getPose() == pose(pose);
      case null, default -> false;
    };
  }

  /** The figure's frozen skin, or else the player's own now, which the game looks up. */
  private static Optional<ResolvableProfile> profile(Figure figure) {
    if (figure.skin().isPresent()) {
      return Optional.of(profile(figure, figure.skin().get()));
    }
    return figure
        .profile()
        .map(id -> ResolvableProfile.resolvableProfile().uuid(id.uuid()).build());
  }

  private static ResolvableProfile profile(
      Figure figure, com.petepeterepeat.seasons.core.port.Skin skin) {
    String name = figure.tag().replaceAll("[^A-Za-z0-9_]", "_");
    return ResolvableProfile.resolvableProfile()
        .name(name.substring(0, Math.min(PROFILE_NAME, name.length())))
        .uuid(
            UUID.nameUUIDFromBytes(figure.tag().getBytes(java.nio.charset.StandardCharsets.UTF_8)))
        .addProperty(new ProfileProperty("textures", skin.value(), skin.signature().orElse(null)))
        .build();
  }

  @Override
  public UUID spawnItem(Position position, NeutralItem item, String tag) {
    Location location = PaperPositions.toLocation(position);
    ItemDisplay display =
        location
            .getWorld()
            .spawn(
                location,
                ItemDisplay.class,
                spawned -> {
                  spawned.setItemStack(copy(Optional.of(item)));
                  spawned.setBillboard(Display.Billboard.VERTICAL);
                  tag(spawned, tag);
                });
    return display.getUniqueId();
  }

  @Override
  public void remove(UUID id) {
    Optional.ofNullable(server.getEntity(id))
        .filter(entity -> entity.getPersistentDataContainer().has(tagKey))
        .ifPresent(Entity::remove);
  }

  @Override
  public int removeTagged(Position min, Position max, String tagPrefix) {
    Optional<World> world = PaperPositions.world(min.dimension());
    if (world.isEmpty()) {
      return 0;
    }
    int removed = 0;
    for (Entity entity : world.get().getNearbyEntities(box(min, max))) {
      String tag = entity.getPersistentDataContainer().get(tagKey, PersistentDataType.STRING);
      if (tag != null && tag.startsWith(tagPrefix)) {
        entity.remove();
        removed++;
      }
    }
    return removed;
  }

  @Override
  public List<Shown> tagged(Position min, Position max) {
    Optional<World> world = PaperPositions.world(min.dimension());
    if (world.isEmpty()) {
      return List.of();
    }
    List<Shown> shown = new ArrayList<>();
    for (Entity entity : world.get().getNearbyEntities(box(min, max))) {
      tagOf(entity)
          .ifPresent(tag ->
              shown.add(
                  new Shown(
                      entity.getUniqueId(), tag, PaperPositions.toPosition(entity.getLocation()))));
    }
    return shown;
  }

  @Override
  public boolean wears(UUID figure, List<Optional<NeutralItem>> equipment) {
    if (!(server.getEntity(figure) instanceof LivingEntity living)) {
      return false;
    }
    EntityEquipment worn = living.getEquipment();
    if (worn == null) {
      return false;
    }
    for (int i = 0; i < FIGURE_SLOTS.size(); i++) {
      if (living instanceof ArmorStand && FIGURE_SLOTS.get(i) == EquipmentSlot.HEAD) {
        // Its own player head, made from the skin, not archived gear.
        continue;
      }
      ItemStack expected = copy(i < equipment.size() ? equipment.get(i) : Optional.empty());
      ItemStack actual = worn.getItem(FIGURE_SLOTS.get(i));
      if (expected.isEmpty() != actual.isEmpty()
          || (!expected.isEmpty()
              && (!expected.isSimilar(actual) || expected.getAmount() != actual.getAmount()))) {
        return false;
      }
    }
    return true;
  }

  /** The tag a display was spawned with, if it is one of Seasons' own. */
  Optional<String> tagOf(Entity entity) {
    return Optional.ofNullable(
        entity.getPersistentDataContainer().get(tagKey, PersistentDataType.STRING));
  }

  /** The box of whole blocks between two corners. */
  private static BoundingBox box(Position min, Position max) {
    return new BoundingBox(
        min.blockX(),
        min.blockY(),
        min.blockZ(),
        max.blockX() + 1,
        max.blockY() + 1,
        max.blockZ() + 1);
  }

  private void tag(Entity entity, String tag) {
    entity.setPersistent(true);
    entity.getPersistentDataContainer().set(tagKey, PersistentDataType.STRING, tag);
  }

  /** A throwaway copy of an archived item, tagged so the tripwire knows it anywhere else. */
  private ItemStack copy(Optional<NeutralItem> item) {
    return archivedTag.tag(codec.decode(item));
  }
}
