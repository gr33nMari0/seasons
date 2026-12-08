// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.integrations.bluemap;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * The season picker's BlueMap web addon (M13): a script and a stylesheet Seasons writes into
 * BlueMap's web root. The script draws the season picker in BlueMap's own scene, flat or 3D, and
 * talks only to the dashboard's address: through the dashboard's page when framed there (the
 * bridge, {@code bridge.mjs}), or to its API with a picker-only login when opened on its own.
 * Without Seasons Web, or with no picker open, it shows nothing and BlueMap keeps the marker set.
 */
final class Addon {
  /** The format's version, sent with every message. */
  static final int VERSION = 2;

  /** Where the dashboard's address goes in the script. */
  static final String ORIGIN_MARK = "__SEASONS_DASHBOARD_ORIGIN__";

  /** An address the addon may talk to: https, or http on this machine, with no path. */
  private static final Pattern ORIGIN =
      Pattern.compile(
          "(https://[A-Za-z0-9.-]+(:[0-9]{1,5})?|http://(localhost|127\\.0\\.0\\.1)(:[0-9]{1,5})?)");

  private Addon() {}

  /** The script, set to talk to the dashboard's address, or to nobody without one. */
  static String script(Optional<String> origin) {
    String allowed = origin.map(Addon::origin).filter(o -> ORIGIN.matcher(o).matches()).orElse("");
    return resource("seasons-picker.js").replace(ORIGIN_MARK, allowed);
  }

  static String style() {
    return resource("seasons-picker.css");
  }

  /** An address without its path, such as {@code https://seasons.example.com}. */
  static String origin(String url) {
    int scheme = url.indexOf("://");
    if (scheme < 0) {
      return "";
    }
    int path = url.indexOf('/', scheme + 3);
    return path < 0 ? url : url.substring(0, path);
  }

  private static String resource(String name) {
    try (InputStream in = Addon.class.getResourceAsStream(name)) {
      if (in == null) {
        throw new IllegalStateException(name + " is missing from the jar");
      }
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
