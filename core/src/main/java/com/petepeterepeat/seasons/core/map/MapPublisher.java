// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.map;

/**
 * Publishes the map to a web map such as BlueMap. Implementations take the latest model on the
 * server thread and publish it on their own thread, again whenever the web map reloads, and never
 * stall the tick. Seasons runs with {@link #NONE} when no web map is installed.
 */
public interface MapPublisher extends AutoCloseable {
  /** No web map installed: nothing is published. */
  MapPublisher NONE =
      new MapPublisher() {
        @Override
        public void publish(MapModel model) {}

        @Override
        public Status status() {
          return new Status.NotInstalled();
        }

        @Override
        public String name() {
          return "none";
        }

        @Override
        public void close() {}
      };

  /** Replaces what is published with this model. On the server thread; returns at once. */
  void publish(MapModel model);

  /**
   * Shows the season picker's layer, or takes it down (M13). On the server thread; returns at once.
   */
  default void picker(java.util.Optional<PickerLayer> layer) {}

  /**
   * The dashboard's address, which the picker's web addon may talk to (M13); empty for none. The
   * addon posts clicks only there and takes messages only from there.
   */
  default void addon(java.util.Optional<String> dashboardOrigin) {}

  /**
   * Asks the web map to draw areas of a dimension again, after Seasons changed the world's files
   * itself, such as a prune at startup (1.10.1). How is the web map's own business: BlueMap
   * schedules an update of those regions. On the server thread; returns at once. A web map that
   * redraws by itself, or none, does nothing.
   */
  default void redraw(String dimension, java.util.List<Bounds> areas) {}

  /** A rectangle of blocks to draw again, its edges included. */
  record Bounds(int minX, int minZ, int maxX, int maxZ) {}

  /**
   * The web map's name as admins read it, such as {@code BlueMap} or {@code squaremap} (M15, debt
   * D4), for {@code /season status} and the startup summary.
   */
  String name();

  /** What is published now, for {@code /season status}. */
  Status status();

  /** Stops publishing and takes down what was published. */
  @Override
  void close();

  /** Where publishing stands. */
  sealed interface Status {
    /** No web map is installed. */
    record NotInstalled() implements Status {}

    /** The web map is installed but hasn't started, or is reloading. */
    record Waiting() implements Status {}

    /** Published: so many markers, over so many of the web map's maps. */
    record Published(int markers, int maps) implements Status {}
  }
}
