// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.map;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Every web map installed, as one (M15): Seasons publishes to each, so an admin moving from one map
 * plugin to another can run both for a while. Its name lists theirs; its status adds theirs up.
 */
public final class MapPublishers implements MapPublisher {
  private final List<MapPublisher> maps;

  private MapPublishers(List<MapPublisher> maps) {
    this.maps = List.copyOf(maps);
  }

  /** {@link #NONE} for no maps, the map itself for one, and all of them for more. */
  public static MapPublisher of(List<MapPublisher> maps) {
    return switch (maps.size()) {
      case 0 -> NONE;
      case 1 -> maps.getFirst();
      default -> new MapPublishers(maps);
    };
  }

  @Override
  public void publish(MapModel model) {
    maps.forEach(m -> m.publish(model));
  }

  @Override
  public void picker(Optional<PickerLayer> layer) {
    maps.forEach(m -> m.picker(layer));
  }

  @Override
  public void addon(Optional<String> dashboardOrigin) {
    maps.forEach(m -> m.addon(dashboardOrigin));
  }

  @Override
  public void redraw(String dimension, List<Bounds> areas) {
    maps.forEach(m -> m.redraw(dimension, areas));
  }

  @Override
  public String name() {
    return maps.stream().map(MapPublisher::name).collect(Collectors.joining(", "));
  }

  @Override
  public Status status() {
    int markers = 0;
    int shown = 0;
    boolean waiting = false;
    for (MapPublisher map : maps) {
      switch (map.status()) {
        case Status.Published p -> {
          markers += p.markers();
          shown += p.maps();
        }
        case Status.Waiting w -> waiting = true;
        case Status.NotInstalled n -> {}
      }
    }
    if (shown > 0) {
      return new Status.Published(markers, shown);
    }
    return waiting ? new Status.Waiting() : new Status.NotInstalled();
  }

  @Override
  public void close() {
    maps.forEach(MapPublisher::close);
  }
}
