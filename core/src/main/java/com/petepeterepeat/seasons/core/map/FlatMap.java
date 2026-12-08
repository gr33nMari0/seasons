// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.map;

import com.petepeterepeat.seasons.core.map.MapModel.Outline;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Seasons' map as flat shapes (M15), for 2D web maps such as squaremap and Pl3xMap: every point,
 * area and waypoint, and the season picker's patches, rings and pins, each a ring of corners with
 * holes, a colour and a label. Circles become polygons. Each map's publisher only turns these into
 * its own markers.
 */
public final class FlatMap {
  private FlatMap() {}

  /** A corner, in block coordinates. */
  public record Corner(double x, double z) {}

  /**
   * One thing to draw.
   *
   * @param id unique within its layer
   * @param layer {@code seasons}, {@code seasons-picker}, or a waypoint set's id
   * @param layerLabel the layer's name as the map shows it
   * @param dimension such as {@code minecraft:overworld}
   * @param point where a point is; empty for a shape
   * @param outline a shape's outer edge; empty for a point
   * @param holes a shape's holes
   * @param rgb its colour, as {@code 0xRRGGBB}
   * @param label its name, plain text: the map escapes it
   */
  public record Shape(
      String id,
      String layer,
      String layerLabel,
      String dimension,
      Optional<Corner> point,
      List<Corner> outline,
      List<List<Corner>> holes,
      int rgb,
      String label) {
    public Shape {
      outline = List.copyOf(outline);
      holes = holes.stream().map(List::copyOf).toList();
    }
  }

  /** The layer every Seasons marker but the picker's and waypoints' goes in. */
  public static final String LAYER = "seasons";

  public static final String PICKER = "seasons-picker";

  /** Everything a model and the picker's layer (if open) show, as flat shapes. */
  public static List<Shape> of(MapModel model, Optional<PickerLayer> picker) {
    List<Shape> out = new ArrayList<>();
    for (MapModel.Point p : model.points()) {
      out.add(
          point(
              p.id(),
              LAYER,
              model.label(),
              p.at().dimension(),
              p.at().x(),
              p.at().z(),
              0x3c78d8,
              p.label()));
    }
    for (MapModel.Area a : model.areas()) {
      List<Corner> outer;
      List<List<Corner>> holes = new ArrayList<>();
      if (a.outline() instanceof Outline.Beyond beyond) {
        outer = ring(beyond.outer());
        holes.add(ring(beyond.inside()));
      } else {
        outer = ring(a.outline());
      }
      a.holes().forEach(h -> holes.add(ring(h)));
      out.add(
          new Shape(
              a.id(),
              LAYER,
              model.label(),
              a.dimension(),
              Optional.empty(),
              outer,
              holes,
              colour(a.style()),
              a.label()));
    }
    for (MapModel.WaypointSet set : model.waypointSets()) {
      for (MapModel.Point p : set.points()) {
        out.add(
            point(
                p.id(),
                set.id(),
                set.label(),
                p.at().dimension(),
                p.at().x(),
                p.at().z(),
                0x9b59b6,
                p.label()));
      }
    }
    picker.ifPresent(layer -> {
      String overworld = "minecraft:overworld";
      int n = 0;
      for (PickerLayer.Patch patch : layer.patches()) {
        out.add(
            new Shape(
                "patch-" + n++,
                PICKER,
                layer.label(),
                overworld,
                Optional.empty(),
                ring(new Outline.Rectangle(patch.minX(), patch.minZ(), patch.maxX(), patch.maxZ())),
                List.of(),
                colour(patch.kind()),
                ""));
      }
      for (PickerLayer.Ring land : layer.lands()) {
        out.add(
            new Shape(
                "land-" + land.id(),
                PICKER,
                layer.label(),
                overworld,
                Optional.empty(),
                ring(new Outline.Circle(land.x(), land.z(), land.radius())),
                List.of(),
                0xdc3232,
                land.label()));
      }
      for (PickerLayer.Mark mark : layer.marks()) {
        out.add(
            point(
                "mark-" + mark.id(),
                PICKER,
                layer.label(),
                overworld,
                mark.x(),
                mark.z(),
                mark.pin() ? 0x46be50 : 0x969696,
                mark.label()));
      }
    });
    return out;
  }

  private static Shape point(
      String id,
      String layer,
      String layerLabel,
      String dimension,
      double x,
      double z,
      int rgb,
      String label) {
    return new Shape(
        id,
        layer,
        layerLabel,
        dimension,
        Optional.of(new Corner(x, z)),
        List.of(),
        List.of(),
        rgb,
        label);
  }

  /** An outline's edge as corners; a circle as a polygon fine enough to look round. */
  public static List<Corner> ring(Outline outline) {
    return switch (outline) {
      case Outline.Rectangle r ->
          List.of(
              new Corner(r.minX(), r.minZ()),
              new Corner(r.maxX(), r.minZ()),
              new Corner(r.maxX(), r.maxZ()),
              new Corner(r.minX(), r.maxZ()));
      case Outline.Circle c -> {
        int n = (int) Math.max(16, Math.min(96, c.radius() / 4));
        List<Corner> corners = new ArrayList<>();
        for (int i = 0; i < n; i++) {
          double a = 2 * Math.PI * i / n;
          corners.add(
              new Corner(
                  c.centerX() + c.radius() * Math.cos(a), c.centerZ() + c.radius() * Math.sin(a)));
        }
        yield corners;
      }
      case Outline.Polygon p -> p.corners().stream().map(k -> new Corner(k.x(), k.z())).toList();
      case Outline.Beyond b -> ring(b.outer());
    };
  }

  /** The colours BlueMap's markers use, so every map reads the same. */
  static int colour(MapModel.Style style) {
    return switch (style) {
      case LOCKED -> 0xdc3232;
      case NO_BUILD -> 0xeb961e;
      case ANNOUNCE -> 0xe6d23c;
      case DRAFT -> 0x5aa0ff;
    };
  }

  static int colour(PickerLayer.Kind kind) {
    return switch (kind) {
      case RED -> 0xdc3232;
      case NEAR -> 0xeb961e;
      case FAR -> 0x9696a0;
      case GOOD -> 0x46be50;
      case PRUNE_GOING -> 0x787878;
      case PRUNE_KEPT -> 0xe6d23c;
    };
  }
}
