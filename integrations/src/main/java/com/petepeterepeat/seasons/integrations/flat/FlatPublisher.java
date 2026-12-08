// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.integrations.flat;

import com.petepeterepeat.seasons.core.map.FlatMap;
import com.petepeterepeat.seasons.core.map.MapModel;
import com.petepeterepeat.seasons.core.map.MapPublisher;
import com.petepeterepeat.seasons.core.map.PickerLayer;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A 2D web map's publisher (M15), shaped as BlueMap's: the server thread hands over the latest
 * model and returns at once; one thread of its own draws it as {@link FlatMap} shapes, and draws it
 * again every 30 seconds if the map has dropped it (a reload of the map plugin does).
 */
public abstract class FlatPublisher implements MapPublisher {
  private static final Logger LOG = LoggerFactory.getLogger("Seasons");

  private final ScheduledExecutorService thread;
  private volatile @Nullable MapModel model;
  private volatile Optional<PickerLayer> picker = Optional.empty();
  private volatile Status status = new Status.Waiting();

  protected FlatPublisher(String name) {
    this.thread =
        Executors.newSingleThreadScheduledExecutor(r -> {
          Thread t = new Thread(r, "Seasons " + name + " markers");
          t.setDaemon(true);
          return t;
        });
    var _ = thread.scheduleWithFixedDelay(this::again, 30, 30, TimeUnit.SECONDS);
  }

  /**
   * Draws every shape, replacing what was drawn before; on this publisher's thread.
   *
   * @return how many of the map's worlds hold Seasons' markers now; 0 if the map isn't ready
   */
  protected abstract int draw(List<FlatMap.Shape> shapes);

  /** Whether what was drawn is still there; on this publisher's thread. */
  protected abstract boolean shown();

  /** Takes everything down; on this publisher's thread. */
  protected abstract void clear();

  @Override
  public void publish(MapModel next) {
    model = next;
    thread.execute(this::drawNow);
  }

  @Override
  public void picker(Optional<PickerLayer> layer) {
    picker = layer;
    thread.execute(this::drawNow);
  }

  @Override
  public Status status() {
    return status;
  }

  @Override
  public void close() {
    thread.execute(() -> {
      try {
        clear();
      } catch (RuntimeException | LinkageError e) {
        LOG.debug("Couldn't take down {}'s markers", name(), e);
      }
    });
    thread.shutdown();
    try {
      thread.awaitTermination(5, TimeUnit.SECONDS);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }

  private void again() {
    if (model != null && !(status instanceof Status.Published p && p.maps() > 0 && shown())) {
      drawNow();
    }
  }

  private void drawNow() {
    MapModel shownModel = model;
    if (shownModel == null) {
      return;
    }
    try {
      List<FlatMap.Shape> shapes = FlatMap.of(shownModel, picker);
      int maps = draw(shapes);
      status = maps > 0 ? new Status.Published(shapes.size(), maps) : new Status.Waiting();
    } catch (RuntimeException | LinkageError e) {
      status = new Status.Waiting();
      LOG.warn("Couldn't publish Seasons' markers to {}", name(), e);
    }
  }

  /** Text a map shows as HTML, escaped. */
  protected static String escape(String text) {
    StringBuilder out = new StringBuilder(text.length());
    for (int i = 0; i < text.length(); i++) {
      char c = text.charAt(i);
      switch (c) {
        case '<' -> out.append("&lt;");
        case '>' -> out.append("&gt;");
        case '&' -> out.append("&amp;");
        case '"' -> out.append("&quot;");
        case '\'' -> out.append("&#39;");
        default -> out.append(c);
      }
    }
    return out.toString();
  }
}
