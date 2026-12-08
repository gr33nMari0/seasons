// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.picker;

import com.petepeterepeat.seasons.core.store.nbt.Nbt;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.zip.GZIPInputStream;
import java.util.zip.InflaterInputStream;

/**
 * The game's region files (M13), as far as pruning needs them: a chunk's stored bytes, its data,
 * and clearing a chunk's entry so the game generates it again. Each file starts with a table of
 * 1024 locations (a 3-byte offset and a 1-byte length, in 4 KiB sectors) and 1024 timestamps; a
 * chunk whose location is zero isn't there. Never used on a file the server has open for writing:
 * reading is for plans, clearing only at startup, before any world loads.
 */
public final class RegionFiles {
  static final int SECTOR = 4096;
  static final int CHUNKS = 1024;

  private RegionFiles() {}

  /** A region file's name, such as {@code r.-3.12.mca}. */
  public static String name(int regionX, int regionZ) {
    return "r." + regionX + "." + regionZ + ".mca";
  }

  /** A chunk's index in its region's tables. */
  static int index(int chunkX, int chunkZ) {
    return (chunkX & 31) + (chunkZ & 31) * 32;
  }

  /** The region file holding a chunk, in a folder of them. */
  public static Path file(Path folder, int chunkX, int chunkZ) {
    return folder.resolve(name(chunkX >> 5, chunkZ >> 5));
  }

  /** A chunk's stored bytes: its length, compression and data, as on disk; empty if absent. */
  public static Optional<byte[]> raw(Path folder, int chunkX, int chunkZ) throws IOException {
    Path file = file(folder, chunkX, chunkZ);
    if (!Files.isRegularFile(file) || Files.size(file) < 2 * SECTOR) {
      return Optional.empty();
    }
    try (RandomAccessFile in = new RandomAccessFile(file.toFile(), "r")) {
      in.seek(4L * index(chunkX, chunkZ));
      int location = in.readInt();
      if (location == 0) {
        return Optional.empty();
      }
      long offset = (long) (location >>> 8) * SECTOR;
      if (offset + 5 > in.length()) {
        return Optional.empty();
      }
      in.seek(offset);
      int length = in.readInt();
      if (length <= 0 || offset + 4 + length > in.length()) {
        return Optional.empty();
      }
      byte[] out = new byte[4 + length];
      ByteBuffer.wrap(out).putInt(length);
      in.readFully(out, 4, length);
      return Optional.of(out);
    }
  }

  /** A chunk's data from its stored bytes; empty if compressed in a way Seasons can't read. */
  public static Optional<Map<String, Object>> data(byte[] raw) throws IOException {
    if (raw.length < 5) {
      return Optional.empty();
    }
    int compression = raw[4] & 0x7f;
    if ((raw[4] & 0x80) != 0) {
      // Stored in its own .mcc file: too big to judge here; kept.
      return Optional.empty();
    }
    InputStream body = new ByteArrayInputStream(raw, 5, raw.length - 5);
    InputStream in =
        switch (compression) {
          case 1 -> new GZIPInputStream(body);
          case 2 -> new InflaterInputStream(body);
          case 3 -> body;
          default -> null;
        };
    if (in == null) {
      return Optional.empty();
    }
    try (in) {
      return Optional.of(Nbt.read(in.readAllBytes()));
    }
  }

  /** The SHA-256 of a chunk's stored bytes, or of nothing for a chunk that isn't there. */
  public static String hash(Optional<byte[]> raw) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      return HexFormat.of().formatHex(digest.digest(raw.orElse(new byte[0])));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 is missing", e);
    }
  }

  /**
   * Clears chunks' entries in a region file, location and timestamp, so the game generates them
   * again. Their sectors stay in the file until the game next rewrites it.
   */
  public static void clear(Path file, List<int[]> chunks) throws IOException {
    if (!Files.isRegularFile(file) || Files.size(file) < 2 * SECTOR) {
      return;
    }
    try (RandomAccessFile out = new RandomAccessFile(file.toFile(), "rw")) {
      for (int[] c : chunks) {
        int i = index(c[0], c[1]);
        out.seek(4L * i);
        out.writeInt(0);
        out.seek(SECTOR + 4L * i);
        out.writeInt(0);
      }
      out.getFD().sync();
    }
  }

  /** Whether a region file holds no chunk at all. */
  public static boolean empty(Path file) throws IOException {
    if (!Files.isRegularFile(file) || Files.size(file) < SECTOR) {
      return true;
    }
    try (RandomAccessFile in = new RandomAccessFile(file.toFile(), "r")) {
      for (int i = 0; i < CHUNKS; i++) {
        if (in.readInt() != 0) {
          return false;
        }
      }
    }
    return true;
  }
}
