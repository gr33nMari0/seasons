// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.archive;

import static org.assertj.core.api.Assertions.assertThat;

import com.petepeterepeat.seasons.core.FakeItems;
import com.petepeterepeat.seasons.core.config.SeasonsConfig.EnderChestPolicy;
import com.petepeterepeat.seasons.core.message.Messages;
import com.petepeterepeat.seasons.core.port.AdvancementSnapshot;
import com.petepeterepeat.seasons.core.port.Experience;
import com.petepeterepeat.seasons.core.port.NeutralItem;
import com.petepeterepeat.seasons.core.port.PagedView;
import com.petepeterepeat.seasons.core.port.PlayerId;
import com.petepeterepeat.seasons.core.port.Position;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ArchivePagesTest {
  private static ArchiveRecord archive(
      EnderChestPolicy policy, List<Optional<NeutralItem>> overflow) {
    return new ArchiveRecord(
        new PlayerId(UUID.randomUUID()),
        "Viewer",
        2,
        Instant.EPOCH,
        FakeItems.gear(),
        overflow,
        policy,
        new AdvancementSnapshot(Map.of(), 0, 0),
        Experience.NONE,
        Map.of(),
        Optional.empty(),
        Position.of("minecraft:overworld", 0, 0, 0),
        Optional.empty(),
        "hash");
  }

  @Test
  void pageOneIsThePlayerAsTheyStood() {
    List<Optional<NeutralItem>> page =
        ArchivePages.pages(archive(EnderChestPolicy.VAULT, List.of())).getFirst();

    assertThat(page).hasSize(PagedView.PAGE_SIZE);
    assertThat(page.get(0)).contains(FakeItems.item("minecraft:iron_helmet", 1));
    assertThat(page.get(4)).contains(FakeItems.item("minecraft:shield", 1));
    assertThat(page.get(9 + 13 - 9)).contains(FakeItems.item("minecraft:torch", 32));
    assertThat(page.get(36)).contains(FakeItems.item("minecraft:diamond_sword", 1));
    assertThat(page.get(37)).contains(FakeItems.item("minecraft:dirt", 64));
  }

  @Test
  void overflowAndAnArchivedEnderChestGetPagesOfTheirOwn() {
    Optional<NeutralItem> stone = Optional.of(FakeItems.item("minecraft:stone", 1));

    assertThat(ArchivePages.pages(archive(EnderChestPolicy.VAULT, List.of()))).hasSize(1);
    assertThat(ArchivePages.pages(archive(EnderChestPolicy.ARCHIVE, List.of()))).hasSize(2);
    assertThat(ArchivePages.pages(archive(EnderChestPolicy.ARCHIVE, List.of(stone))))
        .hasSize(3)
        .element(1)
        .isEqualTo(List.of(stone));
  }

  @Test
  void aSealedEnderChestAndAnAltsArchiveFollowForThoseWhoMaySeeThem() {
    ArchiveRecord mine = archive(EnderChestPolicy.VAULT, List.of());
    ArchiveRecord alt = archive(EnderChestPolicy.VAULT, List.of());
    Messages messages = Messages.defaults();

    assertThat(ArchivePages.view(List.of(mine), one -> false, messages).pages()).hasSize(1);
    PagedView both =
        ArchivePages.view(List.of(mine, alt), one -> one.player().equals(mine.player()), messages);

    assertThat(both.pages()).hasSize(3);
    assertThat(both.pages().get(1)).isEqualTo(mine.inventory().enderChest());
    assertThat(both.pageLabels().stream().map(Messages::plain).toList())
        .satisfiesExactly(
            first -> assertThat(first).isEqualTo("Page 1 of 3"),
            ender -> assertThat(ender).contains("Page 2 of 3", "Viewer's ender chest"),
            other -> assertThat(other).contains("Page 3 of 3", "other account"));
    // Kept, it is in the owner's own ender chest; archived, it has its page already.
    assertThat(
            ArchivePages.view(
                    List.of(archive(EnderChestPolicy.KEEP, List.of())), one -> true, messages)
                .pages())
        .hasSize(1);
    assertThat(
            ArchivePages.view(
                    List.of(archive(EnderChestPolicy.ARCHIVE, List.of())), one -> true, messages)
                .pages())
        .hasSize(2);
  }

  @Test
  void eachShownItemKnowsItsSlotInTheRecord() {
    ArchiveRecord record = archive(EnderChestPolicy.ARCHIVE, List.of());
    List<List<Optional<ArchiveSlot>>> slots = ArchivePages.slots(record);
    List<List<Optional<NeutralItem>>> pages = ArchivePages.pages(record);

    assertThat(slots).hasSameSizeAs(pages);
    for (int page = 0; page < pages.size(); page++) {
      for (int i = 0; i < pages.get(page).size(); i++) {
        assertThat(slots.get(page).get(i).flatMap(record::item)).isEqualTo(pages.get(page).get(i));
      }
    }
    assertThat(slots.getFirst().get(0)).contains(ArchiveSlot.of(ArchiveSlot.ARMOUR, 3));
    assertThat(slots.getFirst().get(4)).contains(ArchiveSlot.of(ArchiveSlot.OFFHAND, 0));
    assertThat(slots.getFirst().get(36)).contains(ArchiveSlot.of(ArchiveSlot.STORAGE, 0));
    assertThat(slots.get(1).getFirst()).contains(ArchiveSlot.of(ArchiveSlot.ENDER, 0));
  }

  @Test
  void changingASlotChangesTheHashAsArchivingWould() {
    ArchiveRecord record = archive(EnderChestPolicy.VAULT, List.of());
    ArchiveSlot helmet = ArchiveSlot.of(ArchiveSlot.ARMOUR, 3);

    ArchiveRecord changed = record.with(helmet, Optional.empty());

    assertThat(changed.item(helmet)).isEmpty();
    assertThat(changed.contentHash()).isEqualTo(ArchiveHash.of(changed.inventory(), true));
    assertThat(changed.with(helmet, record.item(helmet)).contentHash())
        .isEqualTo(ArchiveHash.of(record.inventory(), true));
    assertThat(changed.figureEquipment().getFirst()).isEmpty();
  }

  @Test
  void slotKeysReadBack() {
    for (ArchiveSlot slot :
        List.of(
            ArchiveSlot.of(ArchiveSlot.STORAGE, 13),
            ArchiveSlot.of(ArchiveSlot.OFFHAND, 0),
            new ArchiveSlot(ArchiveSlot.CONTAINER, 1, 4))) {
      assertThat(ArchiveSlot.parse(slot.key())).contains(slot);
    }
    assertThat(ArchiveSlot.parse("pocket.1")).isEmpty();
    assertThat(ArchiveSlot.parse("storage")).isEmpty();
    assertThat(ArchiveSlot.parse("container.1")).isEmpty();
  }
}
