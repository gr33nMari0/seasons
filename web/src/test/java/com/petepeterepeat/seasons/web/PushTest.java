// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
package com.petepeterepeat.seasons.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.Signature;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;

/** Web Push with the JDK only (M13): a message a browser can decrypt, and a token it can check. */
class PushTest {
  private static byte[] hmac(byte[] key, byte[] data) throws Exception {
    Mac mac = Mac.getInstance("HmacSHA256");
    mac.init(new SecretKeySpec(key, "HmacSHA256"));
    return mac.doFinal(data);
  }

  private static byte[] concat(byte[]... parts) {
    int length = Arrays.stream(parts).mapToInt(p -> p.length).sum();
    ByteBuffer out = ByteBuffer.allocate(length);
    for (byte[] p : parts) {
      out.put(p);
    }
    return out.array();
  }

  /** Decrypts as the browser does (RFC 8291). */
  private static byte[] decrypt(byte[] body, KeyPair ua, byte[] auth) throws Exception {
    ByteBuffer in = ByteBuffer.wrap(body);
    byte[] salt = new byte[16];
    in.get(salt);
    assertThat(in.getInt()).isEqualTo(4096);
    byte[] asPublic = new byte[in.get()];
    in.get(asPublic);
    byte[] sealed = new byte[in.remaining()];
    in.get(sealed);
    KeyAgreement agreement = KeyAgreement.getInstance("ECDH");
    agreement.init(ua.getPrivate());
    agreement.doPhase(Push.publicKey(asPublic), true);
    byte[] uaPublic = Push.raw((ECPublicKey) ua.getPublic());
    byte[] prkKey = hmac(auth, agreement.generateSecret());
    byte[] ikm =
        Arrays.copyOf(
            hmac(
                prkKey,
                concat(
                    "WebPush: info\0".getBytes(StandardCharsets.US_ASCII),
                    uaPublic,
                    asPublic,
                    new byte[] {1})),
            32);
    byte[] prk = hmac(salt, ikm);
    byte[] cek =
        Arrays.copyOf(
            hmac(
                prk,
                concat(
                    "Content-Encoding: aes128gcm\0".getBytes(StandardCharsets.US_ASCII),
                    new byte[] {1})),
            16);
    byte[] nonce =
        Arrays.copyOf(
            hmac(
                prk,
                concat(
                    "Content-Encoding: nonce\0".getBytes(StandardCharsets.US_ASCII),
                    new byte[] {1})),
            12);
    Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
    cipher.init(
        Cipher.DECRYPT_MODE, new SecretKeySpec(cek, "AES"), new GCMParameterSpec(128, nonce));
    byte[] padded = cipher.doFinal(sealed);
    assertThat(padded[padded.length - 1]).isEqualTo((byte) 2);
    return Arrays.copyOf(padded, padded.length - 1);
  }

  @Test
  void aMessageDecryptsForItsSubscriptionAsTheStandardSays() throws Exception {
    KeyPair ua = Push.generate();
    byte[] auth = new byte[16];
    new java.security.SecureRandom().nextBytes(auth);
    byte[] plain = "{\"title\":\"Season picker\"}".getBytes(StandardCharsets.UTF_8);
    byte[] body = Push.encrypt(plain, Push.raw((ECPublicKey) ua.getPublic()), auth);
    assertThat(decrypt(body, ua, auth)).isEqualTo(plain);
  }

  @Test
  void theVapidTokenIsSignedForThePushServicesAddress() throws Exception {
    KeyPair keys = Push.generate();
    String jwt =
        Push.jwt(
            "https://push.example.net",
            "mailto:admin@example.com",
            Instant.parse("2026-12-08T12:00:00Z"),
            (ECPrivateKey) keys.getPrivate());
    String[] parts = jwt.split("\\.", -1);
    assertThat(parts).hasSize(3);
    String claims = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
    assertThat(claims)
        .contains("\"aud\":\"https://push.example.net\"")
        .contains("\"exp\":1796731200");
    Signature verify = Signature.getInstance("SHA256withECDSAinP1363Format");
    verify.initVerify(keys.getPublic());
    verify.update((parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII));
    assertThat(verify.verify(Base64.getUrlDecoder().decode(parts[2]))).isTrue();
  }

  @Test
  void onlyAPushServicesHttpsAddressIsTaken() {
    assertThat(Push.validEndpoint("https://fcm.googleapis.com/fcm/send/abc")).isTrue();
    assertThat(Push.validEndpoint("http://fcm.googleapis.com/x")).isFalse();
    assertThat(Push.validEndpoint("https://localhost/x")).isFalse();
    assertThat(Push.validEndpoint("https://127.0.0.1/x")).isFalse();
    assertThat(Push.validEndpoint("https://[::1]/x")).isFalse();
    // Each browser's push service.
    assertThat(Push.validEndpoint("https://updates.push.services.mozilla.com/wpush/v2/abc"))
        .isTrue();
    assertThat(Push.validEndpoint("https://web.push.apple.com/QGx")).isTrue();
    assertThat(Push.validEndpoint("https://wns2-par02p.notify.windows.com/w/?token=x")).isTrue();
    // Anything else, even public and https, could aim Seasons Web at the server's own network.
    assertThat(Push.validEndpoint("https://127.0.0.1.nip.io/x")).isFalse();
    assertThat(Push.validEndpoint("https://internal.example.com/x")).isFalse();
    assertThat(Push.validEndpoint("https://fcm.googleapis.com.example.com/x")).isFalse();
    assertThat(Push.validEndpoint("https://evilfcm.googleapis.com.attacker.net/x")).isFalse();
    assertThat(Push.validEndpoint("https://fcm.googleapis.com:8443/x")).isFalse();
    assertThat(Push.validEndpoint("https://user@fcm.googleapis.com/x")).isFalse();
    assertThat(Push.validEndpoint("https://notfcm.googleapis.com/x")).isFalse();
  }

  @Test
  void aSavedSubscriptionToAnythingButAPushServiceIsForgotten(
      @org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
    java.nio.file.Path file = dir.resolve("push.json");
    java.nio.file.Files.writeString(
        file,
        """
        {"version":1,"subscriptions":[
          {"player":"00000000-0000-0000-0000-000000000001","endpoint":"https://fcm.googleapis.com/fcm/send/a",
           "p256dh":"x","auth":"y","since":"2026-12-08T00:00:00Z"},
          {"player":"00000000-0000-0000-0000-000000000001","endpoint":"https://metadata.internal.example.com/x",
           "p256dh":"x","auth":"y","since":"2026-12-08T00:00:00Z"}]}
        """);
    Logger log = org.slf4j.helpers.NOPLogger.NOP_LOGGER;
    try (FileWriter writer = new FileWriter(log)) {
      Push push =
          new Push(dir.resolve("secrets.yml"), file, writer, java.time.Clock.systemUTC(), log);
      push.load();
      assertThat(push.subscriptions())
          .extracting(Push.Subscription::endpoint)
          .containsExactly("https://fcm.googleapis.com/fcm/send/a");
    }
  }

  @Test
  void theNotificationKeysAreReadableByTheirOwnerOnly(
      @org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
    org.junit.jupiter.api.Assumptions.assumeTrue(
        dir.getFileSystem().supportedFileAttributeViews().contains("posix"));
    Logger log = org.slf4j.helpers.NOPLogger.NOP_LOGGER;
    try (FileWriter writer = new FileWriter(log)) {
      Push push =
          new Push(
              dir.resolve("secrets.yml"),
              dir.resolve("push.json"),
              writer,
              java.time.Clock.systemUTC(),
              log);
      push.configure(
          true, java.util.Optional.of(java.net.URI.create("https://play.example.com")), "");
      assertThat(java.nio.file.Files.getPosixFilePermissions(dir.resolve("secrets.yml")))
          .containsExactlyInAnyOrder(
              java.nio.file.attribute.PosixFilePermission.OWNER_READ,
              java.nio.file.attribute.PosixFilePermission.OWNER_WRITE);
    }
  }

  @Test
  void theCalendarIsAnIcsFeedWithItsRemindersAndTextEscaped() {
    List<Calendar.Event> events =
        Calendar.events(
            List.of(
                new WebSettings.Event(
                    "Picker night; bring ideas, please",
                    "2026-12-19T19:00+11:00",
                    null,
                    "Line one\nLine two",
                    List.of(java.time.Duration.ofHours(1))),
                new WebSettings.Event("No time", "soon", null, null, List.of())));
    assertThat(events).hasSize(1);
    String ics = Calendar.ics(events, "Example SMP", "seasons.example.com");
    assertThat(ics)
        .contains("BEGIN:VCALENDAR\r\n")
        .contains("DTSTART:20261219T080000Z")
        .contains("DTEND:20261219T090000Z")
        .contains("SUMMARY:Picker night\\; bring ideas\\, please")
        .contains("DESCRIPTION:Line one\\nLine two")
        .contains("TRIGGER:-PT60M");
    for (String line : ics.split("\r\n", -1)) {
      assertThat(line.getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(75);
    }
    Calendar calendar = Calendar.create();
    Instant reminder = Instant.parse("2026-12-19T07:00:30Z");
    assertThat(calendar.due(events, reminder)).hasSize(1);
    assertThat(calendar.due(events, reminder)).isEmpty();
  }

  @Test
  void aCsrfTokenBelongsToItsSession() {
    assertThat(Routes.csrf("a")).isEqualTo(Routes.csrf("a")).isNotEqualTo(Routes.csrf("b"));
  }
}
