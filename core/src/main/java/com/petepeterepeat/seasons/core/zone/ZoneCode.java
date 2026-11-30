// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.zone;

import static java.nio.charset.StandardCharsets.UTF_8;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.util.Base64;
import java.util.Locale;
import java.util.Optional;
import java.util.zip.CRC32;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;
import org.spongepowered.configurate.ConfigurateException;
import org.spongepowered.configurate.ConfigurationNode;
import org.spongepowered.configurate.yaml.NodeStyle;
import org.spongepowered.configurate.yaml.YamlConfigurationLoader;

/**
 * A zone's dimension and shape as a code to paste (M11 plan, Z3): {@code SZ1.<data>.<check>}, the
 * shape as a season file writes it, deflated, with a checksum so a code cut short is refused rather
 * than read as another shape.
 */
public final class ZoneCode {
  private static final String VERSION = "SZ1";

  /** The most a code may unpack to: far more than 64 corners need. */
  private static final int MAX_BYTES = 16 * 1024;

  private ZoneCode() {}

  /** What a code holds. */
  public record Contents(String dimension, ZoneShape shape) {}

  /** A dimension and shape as a code. */
  public static String write(String dimension, ZoneShape shape) {
    try {
      ConfigurationNode node = YamlConfigurationLoader.builder().build().createNode();
      node.node("dimension").set(dimension);
      ZoneFiles.writeShape(node.node("shape"), shape);
      StringWriter out = new StringWriter();
      YamlConfigurationLoader.builder()
          .nodeStyle(NodeStyle.FLOW)
          .sink(() -> new BufferedWriter(out))
          .build()
          .save(node);
      byte[] data = deflate(out.toString().getBytes(UTF_8));
      return VERSION
          + "."
          + Base64.getUrlEncoder().withoutPadding().encodeToString(data)
          + "."
          + check(data);
    } catch (ConfigurateException e) {
      throw new IllegalStateException("A shape can't be written", e);
    }
  }

  /** What a code holds; empty if it isn't one, is damaged or was cut short. */
  public static Optional<Contents> read(String code) {
    String[] parts = code.strip().split("\\.", -1);
    if (parts.length != 3 || !parts[0].equals(VERSION)) {
      return Optional.empty();
    }
    try {
      byte[] data = Base64.getUrlDecoder().decode(parts[1]);
      if (!check(data).equals(parts[2].toLowerCase(Locale.ROOT))) {
        return Optional.empty();
      }
      String text = new String(inflate(data), UTF_8);
      ConfigurationNode node =
          YamlConfigurationLoader.builder()
              .source(() -> new BufferedReader(new StringReader(text)))
              .build()
              .load();
      String dimension = node.node("dimension").getString("");
      if (!dimension.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) {
        return Optional.empty();
      }
      return Optional.of(new Contents(dimension, ZoneFiles.readShape(node.node("shape"))));
    } catch (IllegalArgumentException | DataFormatException | IOException | ZoneFiles.Invalid e) {
      return Optional.empty();
    }
  }

  private static String check(byte[] data) {
    CRC32 crc = new CRC32();
    crc.update(data);
    return String.format(Locale.ROOT, "%08x", crc.getValue());
  }

  private static byte[] deflate(byte[] text) {
    try (Deflater deflater = new Deflater(Deflater.BEST_COMPRESSION)) {
      deflater.setInput(text);
      deflater.finish();
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      byte[] buffer = new byte[1024];
      while (!deflater.finished()) {
        out.write(buffer, 0, deflater.deflate(buffer));
      }
      return out.toByteArray();
    }
  }

  private static byte[] inflate(byte[] data) throws DataFormatException {
    try (Inflater inflater = new Inflater()) {
      inflater.setInput(data);
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      byte[] buffer = new byte[1024];
      while (!inflater.finished()) {
        int read = inflater.inflate(buffer);
        if (read == 0) {
          throw new DataFormatException("cut short");
        }
        out.write(buffer, 0, read);
        if (out.size() > MAX_BYTES) {
          throw new DataFormatException("too long");
        }
      }
      return out.toByteArray();
    }
  }
}
