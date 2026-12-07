// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.core.history;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * Seasons bundles (M12): a zip of Seasons' own files for one season or all of them, as a backup of
 * record, with a manifest giving each file's SHA-256. It never holds world data, and writing one
 * changes nothing. Importing one waits for M18; until then a bundle is restored by hand.
 *
 * <p>Layout: {@code manifest.json}, then every file under {@code files/}, at its path under the
 * world's {@code seasons} folder.
 */
public final class Bundles {
  /** The bundle format; M18's import reads it. */
  public static final int FORMAT_VERSION = 1;

  public static final String MANIFEST = "manifest.json";
  private static final String FILES = "files/";

  /** Files kept with every season's bundle: records, state, vaults and the Hall's definitions. */
  private static final List<String> SHARED =
      List.of(
          "data/players",
          "data/vaults",
          "data/season.json",
          "data/roster.json",
          "hall.yml",
          "museum.yml",
          "links.yml");

  private static final Pattern SAFE_NAME = Pattern.compile("[A-Za-z0-9._-]+\\.zip");

  private Bundles() {}

  /** What a bundle was written with. */
  public record Written(Path file, int files, long bytes) {}

  /**
   * Writes a bundle. On the writer, so no archive is written meanwhile.
   *
   * @param root the world's Seasons data folder
   * @param season one season, or every season when empty
   * @param galleries each gallery file's path under {@code root}, by its season
   */
  public static Written write(
      Path root,
      Path out,
      OptionalInt season,
      Map<String, Integer> galleries,
      String version,
      Instant now)
      throws IOException {
    List<String> files = new ArrayList<>();
    if (season.isEmpty()) {
      collect(root, root, files);
    } else {
      int n = season.getAsInt();
      for (String shared : SHARED) {
        collect(root, root.resolve(shared), files);
      }
      collect(root, root.resolve("data/archives/s" + n), files);
      collect(root, root.resolve("data/summaries/s" + n + ".json"), files);
      collect(root, root.resolve("seasons/" + n + ".yml"), files);
      galleries.forEach((path, s) -> {
        if (s == n) {
          try {
            collect(root, root.resolve(path), files);
          } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
          }
        }
      });
    }
    files.sort(null);
    Files.createDirectories(out.getParent());
    Path temp = out.resolveSibling(out.getFileName() + ".part");
    JsonArray listed = new JsonArray();
    try (OutputStream file = Files.newOutputStream(temp);
        ZipOutputStream zip = new ZipOutputStream(file)) {
      for (String path : files) {
        byte[] data = Files.readAllBytes(root.resolve(path));
        zip.putNextEntry(new ZipEntry(FILES + path));
        zip.write(data);
        zip.closeEntry();
        JsonObject entry = new JsonObject();
        entry.addProperty("path", path);
        entry.addProperty("size", data.length);
        entry.addProperty("sha256", sha256(data));
        listed.add(entry);
      }
      JsonObject manifest = new JsonObject();
      manifest.addProperty("format", "seasons-bundle");
      manifest.addProperty("format-version", FORMAT_VERSION);
      manifest.addProperty("seasons-version", version);
      manifest.addProperty("created", now.toString());
      if (season.isPresent()) {
        manifest.addProperty("season", season.getAsInt());
      } else {
        manifest.addProperty("season", "all");
      }
      manifest.add("files", listed);
      zip.putNextEntry(new ZipEntry(MANIFEST));
      zip.write(
          new GsonBuilder()
              .setPrettyPrinting()
              .create()
              .toJson(manifest)
              .getBytes(StandardCharsets.UTF_8));
      zip.closeEntry();
    } catch (java.io.UncheckedIOException e) {
      Files.deleteIfExists(temp);
      throw e.getCause();
    }
    Files.move(
        temp,
        out,
        java.nio.file.StandardCopyOption.REPLACE_EXISTING,
        java.nio.file.StandardCopyOption.ATOMIC_MOVE);
    return new Written(out, files.size(), Files.size(out));
  }

  /** What checking a bundle found: the files it lists, and every problem. */
  public record Check(int files, List<String> problems) {
    public boolean whole() {
      return problems.isEmpty();
    }
  }

  /** Checks every file a bundle lists against its checksum, and that nothing else is in it. */
  public static Check verify(Path bundle) throws IOException {
    List<String> problems = new ArrayList<>();
    try (ZipFile zip = new ZipFile(bundle.toFile())) {
      ZipEntry manifestEntry = zip.getEntry(MANIFEST);
      if (manifestEntry == null) {
        return new Check(0, List.of("no manifest.json"));
      }
      JsonObject manifest;
      try (InputStream in = zip.getInputStream(manifestEntry)) {
        manifest =
            JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8))
                .getAsJsonObject();
      }
      if (!"seasons-bundle".equals(string(manifest, "format"))) {
        return new Check(0, List.of("not a Seasons bundle"));
      }
      Map<String, String> listed = new LinkedHashMap<>();
      for (JsonElement e : manifest.getAsJsonArray("files")) {
        JsonObject o = e.getAsJsonObject();
        listed.put(o.get("path").getAsString(), o.get("sha256").getAsString());
      }
      for (Map.Entry<String, String> file : listed.entrySet()) {
        ZipEntry entry = zip.getEntry(FILES + file.getKey());
        if (entry == null) {
          problems.add(file.getKey() + " is missing");
          continue;
        }
        try (InputStream in = zip.getInputStream(entry)) {
          if (!sha256(in.readAllBytes()).equals(file.getValue())) {
            problems.add(file.getKey() + " has changed");
          }
        }
      }
      zip.stream()
          .map(ZipEntry::getName)
          .filter(n -> n.startsWith(FILES) && !n.endsWith("/"))
          .map(n -> n.substring(FILES.length()))
          .filter(n -> !listed.containsKey(n))
          .forEach(n -> problems.add(n + " isn't in the manifest"));
      return new Check(listed.size(), problems);
    } catch (java.util.zip.ZipException | IllegalStateException e) {
      return new Check(0, List.of("not a readable zip: " + e.getMessage()));
    }
  }

  /** A bundle's file in the exports folder, if its name is a plain zip name. */
  public static Optional<Path> named(Path exports, String name) {
    String file = name.endsWith(".zip") ? name : name + ".zip";
    if (!SAFE_NAME.matcher(file).matches()) {
      return Optional.empty();
    }
    Path path = exports.resolve(file);
    return Files.isRegularFile(path) ? Optional.of(path) : Optional.empty();
  }

  private static void collect(Path root, Path from, List<String> into) throws IOException {
    if (Files.isRegularFile(from)) {
      add(root, from, into);
      return;
    }
    if (!Files.isDirectory(from)) {
      return;
    }
    try (Stream<Path> walk = Files.walk(from)) {
      for (Path p : (Iterable<Path>) walk::iterator) {
        if (Files.isRegularFile(p)) {
          add(root, p, into);
        }
      }
    }
  }

  private static void add(Path root, Path file, List<String> into) {
    String relative = root.relativize(file).toString().replace('\\', '/');
    // Backups are copies of what's here; a temporary file is half-written.
    if (relative.startsWith("backups/")
        || relative.endsWith(".tmp")
        || relative.endsWith(".part")) {
      return;
    }
    if (!into.contains(relative)) {
      into.add(relative);
    }
  }

  private static String string(JsonObject o, String key) {
    JsonElement e = o.get(key);
    return e == null || !e.isJsonPrimitive() ? "" : e.getAsString();
  }

  static String sha256(byte[] data) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
