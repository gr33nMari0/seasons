// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.map;

import java.util.List;

/**
 * The season picker's layer on a web map (M13), shown only while a picker is open, or while a
 * prune's plan is shown: past seasons' land and the zones in red, good land in green, the
 * strongholds, every pin with its verdict and votes, and a prune's chunks going in grey and kept in
 * yellow. Overworld only.
 *
 * @param label the marker set's name, such as "Season picker"
 */
public record PickerLayer(String label, List<Patch> patches, List<Ring> lands, List<Mark> marks) {
  public PickerLayer {
    patches = List.copyOf(patches);
    lands = List.copyOf(lands);
    marks = List.copyOf(marks);
  }

  /** What a patch of the map is. */
  public enum Kind {
    RED,
    NEAR,
    FAR,
    GOOD,
    PRUNE_GOING,
    PRUNE_KEPT
  }

  /** A rectangle of one kind, in blocks. */
  public record Patch(Kind kind, double minX, double minZ, double maxX, double maxZ) {}

  /** A past season's land: a circle around its spawn. */
  public record Ring(String id, String label, double x, double z, double radius) {}

  /** A point: a stronghold or a pin. */
  public record Mark(String id, String label, double x, double z, boolean pin) {}
}
