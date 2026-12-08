// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.store;

import java.util.Optional;

/**
 * A multi-step change the journal brackets with a start and a finish entry. A start with no finish
 * after it is an open operation that crash recovery picks up.
 */
public enum Operation {
  /** Archiving one player for one season; {@code VAULT_SEALED} is its middle step. */
  ARCHIVE(JournalKind.ARCHIVE_STARTED, JournalKind.ARCHIVE_DONE),
  /** {@code /season unarchive}: one archive restored to its player. */
  UNARCHIVE(JournalKind.UNARCHIVE_STARTED, JournalKind.UNARCHIVE_DONE),
  /**
   * A curator's change to one archive: one item out of it, or back from the recycle bin. The player
   * is the curator and the season the archive's.
   */
  CURATE(JournalKind.CURATE_STARTED, JournalKind.CURATE_DONE),
  /** {@code /hof import}: one Season 1 cell turned into its owner's record. */
  IMPORT(JournalKind.IMPORT_STARTED, JournalKind.IMPORT_DONE),
  /** {@code /hof import undo}: one imported cell's items put back where they were. */
  IMPORT_UNDO(JournalKind.IMPORT_UNDO_STARTED, JournalKind.IMPORT_UNDO_DONE),
  /**
   * One item taken out of an ender vault: removed from the vault file, then given; the season is
   * the vault page's, 0 for the Returned page.
   */
  VAULT_WITHDRAW(JournalKind.VAULT_WITHDRAW, JournalKind.VAULT_WITHDRAW_DONE),
  /**
   * {@code /museum add} or {@code remove}: an item moved between an op and a museum plinth; the
   * season is the one being played then.
   */
  MUSEUM(JournalKind.MUSEUM_STARTED, JournalKind.MUSEUM_DONE),
  /**
   * {@code /hof stamp}: copies of a template placed and their cells written (questions 234). The
   * player is who stamped, if a player did; the season the one being played then, or 0.
   */
  STAMP(JournalKind.STAMP_STARTED, JournalKind.STAMP_DONE),
  /**
   * A cell's blocks laid out, cleared or put back (1.8.2): snapshotted, then changed. Rolled back
   * from the snapshot if it didn't finish. The player is who asked, if a player did.
   */
  CELL_CLEAR(JournalKind.CELL_CLEAR_STARTED, JournalKind.CELL_CLEAR_DONE),
  /**
   * Two cells' contents swapped, or one's moved into an empty cell (M14): both snapshotted, then
   * written. Rolled back from both snapshots if it didn't finish. The player is who asked, if any.
   */
  CELL_MOVE(JournalKind.CELL_MOVE_STARTED, JournalKind.CELL_MOVE_DONE);

  /**
   * What tells two of this operation for the same player and season apart: a vault withdrawal's,
   * museum change's, curation's, stamp's or cell change's id, the start of each of its entries'
   * payload, since a player makes many of them; empty for the rest, which run once per player and
   * season.
   */
  public String instance(JournalEntry entry) {
    return this == VAULT_WITHDRAW
            || this == MUSEUM
            || this == CURATE
            || this == STAMP
            || this == CELL_CLEAR
            || this == CELL_MOVE
        ? entry.payloadHash().split("/", 2)[0]
        : "";
  }

  private final JournalKind started;
  private final JournalKind finished;

  Operation(JournalKind started, JournalKind finished) {
    this.started = started;
    this.finished = finished;
  }

  public JournalKind started() {
    return started;
  }

  public JournalKind finished() {
    return finished;
  }

  /** Whether an entry of this kind closes the operation: its finish, or an archive put back. */
  public boolean closes(JournalKind kind) {
    return kind == finished || (this == ARCHIVE && kind == JournalKind.ARCHIVE_ABORTED);
  }

  /**
   * The operation an entry belongs to; single-entry kinds such as {@code EGG_DELIVERED} have none.
   */
  public static Optional<Operation> of(JournalKind kind) {
    return switch (kind) {
      case ARCHIVE_STARTED, VAULT_SEALED, ARCHIVE_CLEARING, ARCHIVE_DONE, ARCHIVE_ABORTED ->
          Optional.of(ARCHIVE);
      case UNARCHIVE_STARTED, UNARCHIVE_DONE -> Optional.of(UNARCHIVE);
      case CURATE_STARTED, CURATE_DONE -> Optional.of(CURATE);
      case IMPORT_STARTED, IMPORT_DONE -> Optional.of(IMPORT);
      case IMPORT_UNDO_STARTED, IMPORT_UNDO_DONE -> Optional.of(IMPORT_UNDO);
      case VAULT_WITHDRAW, VAULT_WITHDRAW_DONE -> Optional.of(VAULT_WITHDRAW);
      case MUSEUM_STARTED, MUSEUM_DONE -> Optional.of(MUSEUM);
      case STAMP_STARTED, STAMP_DONE -> Optional.of(STAMP);
      case CELL_CLEAR_STARTED, CELL_CLEAR_DONE -> Optional.of(CELL_CLEAR);
      case CELL_MOVE_STARTED, CELL_MOVE_DONE -> Optional.of(CELL_MOVE);
      case EGG_DELIVERED, PET_TRAVELLED, GATE_SET, RESET_STARTED -> Optional.empty();
    };
  }
}
