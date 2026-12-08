// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.web;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigInteger;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPoint;
import java.security.spec.ECPublicKeySpec;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/**
 * Web Push notifications (M13), with the JDK only (docs/adr/0009): VAPID keys made once and kept in
 * {@code plugins/SeasonsWeb/secrets.yml}, each player's subscriptions in {@code
 * <world>/seasons-web/push.json}, and each message encrypted for its subscription as RFC 8291 says
 * and signed as RFC 8292 says. A player turns notifications on from the dashboard and off as
 * easily; a subscription the push service says is gone is forgotten.
 */
final class Push {
  /** How many devices one player may have notifications on. */
  static final int PER_PLAYER = 5;

  /** How long a push service keeps a message for a device that's off. */
  static final Duration TTL = Duration.ofHours(6);

  private static final Base64.Encoder B64 = Base64.getUrlEncoder().withoutPadding();
  private static final Base64.Decoder UNB64 = Base64.getUrlDecoder();
  private static final SecureRandom RANDOM = new SecureRandom();

  /** A device a player turned notifications on for. */
  record Subscription(UUID player, String endpoint, String p256dh, String auth, Instant since) {}

  /** A notification: a title, a line, and the dashboard page it opens. */
  record Note(String title, String body, String url) {}

  private final Path secrets;
  private final Path file;
  private final FileWriter writer;
  private final Clock clock;
  private final Logger log;
  private final List<Subscription> subscriptions = new CopyOnWriteArrayList<>();
  private final ExecutorService sender =
      Executors.newThreadPerTaskExecutor(Thread.ofVirtual().name("SeasonsWeb-push-", 0).factory());
  private final HttpClient http =
      HttpClient.newBuilder()
          .connectTimeout(Duration.ofSeconds(5))
          .followRedirects(HttpClient.Redirect.NEVER)
          .build();
  private volatile @Nullable KeyPair keys;
  private volatile boolean enabled;
  private volatile String contact = "";
  private volatile java.util.function.Function<String, Optional<Note>> notes =
      type -> Optional.empty();

  Push(Path secrets, Path file, FileWriter writer, Clock clock, Logger log) {
    this.secrets = secrets;
    this.file = file;
    this.writer = writer;
    this.clock = clock;
    this.log = log;
  }

  /** What notification an event of a type makes, if any. */
  void notes(java.util.function.Function<String, Optional<Note>> next) {
    this.notes = next;
  }

  /**
   * Applies web.yml: on with an https public-url, with the contact or the public-url as who push
   * services may reach; the keys are made the first time.
   */
  synchronized void configure(boolean on, Optional<URI> publicUrl, String configured) {
    enabled = on && publicUrl.isPresent();
    contact = configured.isBlank() ? publicUrl.map(URI::toString).orElse("") : configured.strip();
    if (enabled && keys == null) {
      keys = loadOrMake();
    }
  }

  boolean enabled() {
    return enabled && keys != null;
  }

  /** The public key browsers subscribe with, raw and base64url-encoded. */
  Optional<String> publicKey() {
    KeyPair k = keys;
    return enabled && k != null
        ? Optional.of(B64.encodeToString(raw((ECPublicKey) k.getPublic())))
        : Optional.empty();
  }

  void load() {
    if (!Files.exists(file)) {
      return;
    }
    try {
      JsonObject o = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
      for (JsonElement e : o.getAsJsonArray("subscriptions")) {
        JsonObject s = e.getAsJsonObject();
        if (!validEndpoint(s.get("endpoint").getAsString())) {
          // Saved before 1.10.1, when any public https address was taken: forgotten.
          continue;
        }
        subscriptions.add(
            new Subscription(
                UUID.fromString(s.get("player").getAsString()),
                s.get("endpoint").getAsString(),
                s.get("p256dh").getAsString(),
                s.get("auth").getAsString(),
                Instant.parse(s.get("since").getAsString())));
      }
    } catch (IOException | RuntimeException e) {
      log.warn("Can't read {}: {}", file, e.getMessage());
    }
  }

  private void save() {
    JsonObject o = new JsonObject();
    o.addProperty("version", 1);
    JsonArray list = new JsonArray();
    for (Subscription s : subscriptions) {
      JsonObject so = new JsonObject();
      so.addProperty("player", s.player().toString());
      so.addProperty("endpoint", s.endpoint());
      so.addProperty("p256dh", s.p256dh());
      so.addProperty("auth", s.auth());
      so.addProperty("since", s.since().toString());
      list.add(so);
    }
    o.add("subscriptions", list);
    writer.replace(file, o.toString());
  }

  /**
   * The push services browsers use, by host: Chrome and the other Chromium browsers (Google's),
   * Firefox (Mozilla's), Safari (Apple's) and Edge (Microsoft's). A host is one of these or a
   * subdomain of one. Seasons Web posts only to these, so a subscription can't aim it at an address
   * on the server's own network (1.10.1).
   */
  static final List<String> PUSH_SERVICES =
      List.of(
          "fcm.googleapis.com",
          "android.googleapis.com",
          "push.services.mozilla.com",
          "push.apple.com",
          "notify.windows.com");

  /**
   * Whether an endpoint is one a browser's push service gives: https on the usual port, no user
   * name, on a host of {@link #PUSH_SERVICES}.
   */
  static boolean validEndpoint(String endpoint) {
    if (endpoint.length() > 1024) {
      return false;
    }
    try {
      URI uri = new URI(endpoint);
      String host = uri.getHost();
      if (!"https".equals(uri.getScheme())
          || host == null
          || uri.getRawUserInfo() != null
          || (uri.getPort() != -1 && uri.getPort() != 443)) {
        return false;
      }
      String h = host.toLowerCase(java.util.Locale.ROOT);
      return PUSH_SERVICES.stream().anyMatch(s -> h.equals(s) || h.endsWith("." + s));
    } catch (java.net.URISyntaxException e) {
      return false;
    }
  }

  /** Turns notifications on for a player's device; false if it can't be. */
  boolean subscribe(UUID player, String endpoint, String p256dh, String auth) {
    if (!enabled() || !validEndpoint(endpoint)) {
      return false;
    }
    byte[] key;
    byte[] secret;
    try {
      key = UNB64.decode(p256dh);
      secret = UNB64.decode(auth);
    } catch (IllegalArgumentException e) {
      return false;
    }
    if (key.length != 65 || key[0] != 4 || secret.length != 16) {
      return false;
    }
    subscriptions.removeIf(s -> s.endpoint().equals(endpoint));
    List<Subscription> mine =
        subscriptions.stream().filter(s -> s.player().equals(player)).toList();
    for (int i = 0; i <= mine.size() - PER_PLAYER; i++) {
      subscriptions.remove(mine.get(i));
    }
    subscriptions.add(new Subscription(player, endpoint, p256dh, auth, clock.instant()));
    save();
    return true;
  }

  /** Turns notifications off for a device, or every device of a player with no endpoint. */
  void unsubscribe(UUID player, Optional<String> endpoint) {
    subscriptions.removeIf(s ->
        s.player().equals(player) && (endpoint.isEmpty() || s.endpoint().equals(endpoint.get())));
    save();
  }

  /** How many devices a player has notifications on. */
  int devices(UUID player) {
    return (int) subscriptions.stream().filter(s -> s.player().equals(player)).count();
  }

  /** An event from Seasons: its notification, if it makes one, to everyone subscribed. */
  void event(String type, JsonObject data) {
    if (!enabled()) {
      return;
    }
    notes.apply(type).ifPresent(this::send);
  }

  /** Sends a notification to every subscribed device, off the caller's thread. */
  void send(Note note) {
    if (!enabled()) {
      return;
    }
    KeyPair k = keys;
    if (k == null) {
      return;
    }
    JsonObject payload = new JsonObject();
    payload.addProperty("title", note.title());
    payload.addProperty("body", note.body());
    payload.addProperty("url", note.url());
    byte[] plain = payload.toString().getBytes(StandardCharsets.UTF_8);
    for (Subscription s : List.copyOf(subscriptions)) {
      var _ = sender.submit(() -> deliver(s, plain, k));
    }
  }

  private void deliver(Subscription s, byte[] plain, KeyPair k) {
    if (!validEndpoint(s.endpoint())) {
      return;
    }
    try {
      byte[] body = encrypt(plain, UNB64.decode(s.p256dh()), UNB64.decode(s.auth()));
      URI endpoint = new URI(s.endpoint());
      String audience = endpoint.getScheme() + "://" + endpoint.getRawAuthority();
      String jwt =
          jwt(
              audience,
              contact,
              clock.instant().plus(Duration.ofHours(12)),
              (ECPrivateKey) k.getPrivate());
      HttpRequest request =
          HttpRequest.newBuilder(endpoint)
              .timeout(Duration.ofSeconds(10))
              .header("Content-Encoding", "aes128gcm")
              .header("Content-Type", "application/octet-stream")
              .header("TTL", Long.toString(TTL.toSeconds()))
              .header("Urgency", "normal")
              .header(
                  "Authorization",
                  "vapid t=" + jwt + ", k=" + B64.encodeToString(raw((ECPublicKey) k.getPublic())))
              .POST(HttpRequest.BodyPublishers.ofByteArray(body))
              .build();
      HttpResponse<Void> response = http.send(request, HttpResponse.BodyHandlers.discarding());
      if (response.statusCode() == 404 || response.statusCode() == 410) {
        subscriptions.remove(s);
        save();
      } else if (response.statusCode() >= 400) {
        log.debug("A push service answered {}", response.statusCode());
      }
    } catch (IOException
        | GeneralSecurityException
        | java.net.URISyntaxException
        | RuntimeException e) {
      log.debug("A notification couldn't be sent: {}", e.getMessage());
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }

  void close() {
    sender.shutdownNow();
  }

  // Keys

  private KeyPair loadOrMake() {
    try {
      if (Files.exists(secrets)) {
        String text = Files.readString(secrets);
        Optional<String> pub = value(text, "vapid-public-key");
        Optional<String> priv = value(text, "vapid-private-key");
        if (pub.isPresent() && priv.isPresent()) {
          return new KeyPair(
              publicKey(UNB64.decode(pub.get())), privateKey(UNB64.decode(priv.get())));
        }
      }
      KeyPair made = generate();
      String text = Files.exists(secrets) ? Files.readString(secrets) : SECRETS_HEADER;
      text =
          text
              + (text.endsWith("\n") ? "" : "\n")
              + "vapid-public-key: \""
              + B64.encodeToString(raw((ECPublicKey) made.getPublic()))
              + "\"\nvapid-private-key: \""
              + B64.encodeToString(made.getPrivate().getEncoded())
              + "\"\n";
      Files.createDirectories(secrets.getParent());
      Files.writeString(secrets, text);
      ownerOnly(secrets);
      log.info("Made the notification keys, kept in {}", secrets.getFileName());
      return made;
    } catch (IOException | GeneralSecurityException | RuntimeException e) {
      log.error("Notifications are off: the keys can't be read or made: {}", e.getMessage());
      enabled = false;
      throw new IllegalStateException("No notification keys", e);
    }
  }

  /** Makes a file readable by its owner only, where the file system has POSIX permissions. */
  static void ownerOnly(Path file) {
    try {
      Files.setPosixFilePermissions(
          file, java.nio.file.attribute.PosixFilePermissions.fromString("rw-------"));
    } catch (UnsupportedOperationException | IOException e) {
      // Windows, or a file system without POSIX permissions: left as the server's user made it.
    }
  }

  private static final String SECRETS_HEADER =
      "# Seasons Web secrets. Never paste this file anywhere, and keep it out of version control.\n"
          + "# The notification keys below are made once; changing them turns everyone's"
          + " notifications off.\n";

  private static Optional<String> value(String yaml, String key) {
    for (String line : yaml.lines().toList()) {
      String t = line.strip();
      if (t.startsWith(key + ":")) {
        String v = t.substring(key.length() + 1).strip();
        if (v.startsWith("\"") && v.endsWith("\"") && v.length() >= 2) {
          v = v.substring(1, v.length() - 1);
        }
        return v.isEmpty() ? Optional.empty() : Optional.of(v);
      }
    }
    return Optional.empty();
  }

  static KeyPair generate() throws GeneralSecurityException {
    KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
    generator.initialize(new ECGenParameterSpec("secp256r1"), RANDOM);
    return generator.generateKeyPair();
  }

  /** A P-256 public key as 65 bytes: 4, x, y. */
  static byte[] raw(ECPublicKey key) {
    byte[] out = new byte[65];
    out[0] = 4;
    copy32(key.getW().getAffineX(), out, 1);
    copy32(key.getW().getAffineY(), out, 33);
    return out;
  }

  private static void copy32(BigInteger value, byte[] out, int at) {
    byte[] bytes = value.toByteArray();
    int from = Math.max(0, bytes.length - 32);
    int length = bytes.length - from;
    System.arraycopy(bytes, from, out, at + 32 - length, length);
  }

  static ECPublicKey publicKey(byte[] raw) throws GeneralSecurityException {
    if (raw.length != 65 || raw[0] != 4) {
      throw new GeneralSecurityException("not an uncompressed P-256 point");
    }
    BigInteger x = new BigInteger(1, java.util.Arrays.copyOfRange(raw, 1, 33));
    BigInteger y = new BigInteger(1, java.util.Arrays.copyOfRange(raw, 33, 65));
    KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
    generator.initialize(new ECGenParameterSpec("secp256r1"));
    ECParameterSpec params = ((ECPublicKey) generator.generateKeyPair().getPublic()).getParams();
    return (ECPublicKey)
        KeyFactory.getInstance("EC").generatePublic(new ECPublicKeySpec(new ECPoint(x, y), params));
  }

  private static ECPrivateKey privateKey(byte[] pkcs8) throws GeneralSecurityException {
    return (ECPrivateKey)
        KeyFactory.getInstance("EC").generatePrivate(new PKCS8EncodedKeySpec(pkcs8));
  }

  // RFC 8292: the VAPID token

  static String jwt(String audience, String subject, Instant expires, ECPrivateKey key)
      throws GeneralSecurityException {
    JsonObject header = new JsonObject();
    header.addProperty("typ", "JWT");
    header.addProperty("alg", "ES256");
    JsonObject claims = new JsonObject();
    claims.addProperty("aud", audience);
    claims.addProperty("exp", expires.getEpochSecond());
    if (!subject.isBlank()) {
      claims.addProperty("sub", subject);
    }
    String signing =
        B64.encodeToString(header.toString().getBytes(StandardCharsets.UTF_8))
            + "."
            + B64.encodeToString(claims.toString().getBytes(StandardCharsets.UTF_8));
    Signature signer = Signature.getInstance("SHA256withECDSA");
    signer.initSign(key);
    signer.update(signing.getBytes(StandardCharsets.US_ASCII));
    return signing + "." + B64.encodeToString(joseSignature(signer.sign()));
  }

  /** A DER ECDSA signature as JOSE wants it: r and s, 32 bytes each. */
  static byte[] joseSignature(byte[] der) {
    ByteBuffer in = ByteBuffer.wrap(der);
    in.get();
    int length = in.get() & 0xff;
    if (length == 0x81) {
      in.get();
    }
    byte[] out = new byte[64];
    for (int part = 0; part < 2; part++) {
      in.get();
      int size = in.get() & 0xff;
      byte[] value = new byte[size];
      in.get(value);
      copy32(new BigInteger(1, value), out, part * 32);
    }
    return out;
  }

  // RFC 8291: the message, encrypted for one subscription

  static byte[] encrypt(byte[] plain, byte[] uaPublic, byte[] authSecret)
      throws GeneralSecurityException {
    return encrypt(plain, uaPublic, authSecret, generate(), randomSalt());
  }

  private static byte[] randomSalt() {
    byte[] salt = new byte[16];
    RANDOM.nextBytes(salt);
    return salt;
  }

  static byte[] encrypt(
      byte[] plain, byte[] uaPublic, byte[] authSecret, KeyPair server, byte[] salt)
      throws GeneralSecurityException {
    byte[] asPublic = raw((ECPublicKey) server.getPublic());
    KeyAgreement agreement = KeyAgreement.getInstance("ECDH");
    agreement.init(server.getPrivate());
    agreement.doPhase(publicKey(uaPublic), true);
    byte[] shared = agreement.generateSecret();
    byte[] prkKey = hmac(authSecret, shared);
    ByteArrayOutputStream keyInfo = new ByteArrayOutputStream();
    keyInfo.writeBytes("WebPush: info\0".getBytes(StandardCharsets.US_ASCII));
    keyInfo.writeBytes(uaPublic);
    keyInfo.writeBytes(asPublic);
    keyInfo.write(1);
    byte[] ikm = java.util.Arrays.copyOf(hmac(prkKey, keyInfo.toByteArray()), 32);
    byte[] prk = hmac(salt, ikm);
    byte[] cek = java.util.Arrays.copyOf(hmac(prk, info("Content-Encoding: aes128gcm\0")), 16);
    byte[] nonce = java.util.Arrays.copyOf(hmac(prk, info("Content-Encoding: nonce\0")), 12);
    byte[] padded = java.util.Arrays.copyOf(plain, plain.length + 1);
    padded[plain.length] = 2;
    Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
    cipher.init(
        Cipher.ENCRYPT_MODE, new SecretKeySpec(cek, "AES"), new GCMParameterSpec(128, nonce));
    byte[] sealed = cipher.doFinal(padded);
    ByteBuffer out = ByteBuffer.allocate(16 + 4 + 1 + asPublic.length + sealed.length);
    out.put(salt).putInt(4096).put((byte) asPublic.length).put(asPublic).put(sealed);
    return out.array();
  }

  private static byte[] info(String label) {
    byte[] text = label.getBytes(StandardCharsets.US_ASCII);
    byte[] out = java.util.Arrays.copyOf(text, text.length + 1);
    out[text.length] = 1;
    return out;
  }

  private static byte[] hmac(byte[] key, byte[] data) throws GeneralSecurityException {
    Mac mac = Mac.getInstance("HmacSHA256");
    mac.init(new SecretKeySpec(key, "HmacSHA256"));
    return mac.doFinal(data);
  }

  /** Who is subscribed, for tests. */
  List<Subscription> subscriptions() {
    return new ArrayList<>(subscriptions);
  }
}
