# 13. Web Push signed and encrypted with the JDK only

Date: 2026-12-08 · Status: accepted

## Context

M13 lets players turn on notifications from the installable dashboard: the season picker opening, a vote about to close, Homecoming, the calendar's events. Browsers deliver them through their own push services, which accept a message only signed with VAPID (RFC 8292, an ES256 JWT) and encrypted for the subscription (RFC 8291, ECDH on P-256, HKDF and AES-128-GCM). Libraries exist for both (web-push-java with Bouncy Castle), but the spec allows no dependency beyond its list without a record, and Seasons Web carries none for cryptography.

## Decision

- Seasons Web does it with `java.security` and `javax.crypto` only (`Push`): `KeyPairGenerator` on `secp256r1`, `KeyAgreement` ECDH, `Mac` HmacSHA256 for HKDF, `Cipher` AES/GCM/NoPadding, `Signature` SHA256withECDSA with the DER signature turned into JOSE's 64 bytes. `java.net.http.HttpClient` sends the message.
- The VAPID key pair is made once and kept in `plugins/SeasonsWeb/secrets.yml`, never in web.yml, a log or a response but for the public key browsers subscribe with.
- A test decrypts a message as a browser does and verifies the token's signature (`PushTest`).

## Consequences

- No new dependency; about 300 lines to keep, checked against the RFCs' steps by the round-trip test.
- Notifications need an https public-url, as browsers require; without one they are simply off.
- Alternatives rejected: web-push-java and Bouncy Castle (two dependencies, one large, for what the JDK already does); a third-party push service (it would see every player's subscription and message).
