# Changelog

All notable changes to **KinPin** are documented in this file.

## 0.4.0-alpha.9 (2027-01-02)

- Fixed Calls tab showing `"KinPin Contact"` instead of a contact's real name by resolving `callLogs` reactively against `contacts`, `pinRequests`, and `chats`.

## 0.4.0-alpha.8 (2027-01-02)

- Fixed double top/bottom system-bar padding ("black bars") by setting `contentWindowInsets = WindowInsets(0, 0, 0, 0)` on `Scaffold` and adding `navigationBarsPadding()` to `SnackbarHost`.
- Updated `app/google-services.json` with `com.yuvraj.messaging.kinpin` OAuth clients and Play signing fingerprints.

## 0.4.0-alpha.7 (2027-01-01)

- Removed in-app GitHub APK OTA updater, `REQUEST_INSTALL_PACKAGES` permission, and `FileProvider` (updates are handled by Google Play).
- Changed Android package name (`applicationId`, `namespace`, Kotlin source packages, ProGuard rules, and Firebase client config) from `com.kinpin.messenger` to `com.yuvraj.messaging.kinpin`.
- Updated `compileSdk` and `targetSdk` to API 36 for Google Play compliance.
- Added `keystore.properties` local signing fallback alongside CI `SIGNING_*` environment variables.
- Added Firebase Cloud Messaging (FCM) push notifications via Cloud Run relay.

## 0.4.0-alpha.6 (2027-01-01)

- Open directly to conversations using cached session without re-showing Google Sign-In.

## 0.4.0-alpha.5 (2027-01-01)

- Added live WebRTC audio/video calling and `CallStyle` full-screen incoming call notifications.

## 0.4.0-alpha.4 (2027-01-01)

- Real-time full-screen calls with timer starting only on answer.

## 0.4.0-alpha.3 (2027-01-01)

- Fixed Updates `+` button overlapping bottom navigation bar and added empty state.

## 0.4.0-alpha.2 (2027-01-01)

- Handled Android back gesture across routes, tabs, and search/composer states.

## 0.4.0-alpha.1 (2027-01-01)

- Added notifications for messages, PINGs, reactions, requests, calls, status notes, and updates.

## 0.3.0-alpha.9 (2027-01-01)

- Fixed messages not appearing: optimistic send, clock-skew buffer, and surfaced listener errors.

## 0.3.0-alpha.8 (2027-01-01)

- Fixed `PERMISSION_DENIED` on first-time chat open (null-resource get rules and instant chat seed).

## 0.3.0-alpha.7 (2027-01-01)

- Removed group chats and enabled instant 1:1 message requests on PIN/QR add.

## 0.3.0-alpha.6 (2027-01-01)

- Added Guava Android dependency for CameraX `ListenableFuture`.

## 0.3.0-alpha.5 (2027-01-01)

- Added expandable bright QR dialog, live CameraX QR scanner, and upfront permissions prompt.

## 0.3.0-alpha.4 (2027-01-01)

- Removed chats pencil FAB and added disabled/saving/saved states on profile save.

## 0.3.0-alpha.3 (2027-01-01)

- Fixed missing `graphicsLayer` import in `QrScannerSheet`.

## 0.3.0-alpha.2 (2027-01-01)

- Smoother animations: shipped signed R8 release APK and moved animations to GPU `graphicsLayer`.

## 0.3.0-alpha.1 (2027-01-01)

- Removed demo mode and technical jargon; clarified PIN is identity and Google is private backup.

## 0.2.0-alpha.4 (2026-12-31)

- Fixed Google Sign-In: registered SHA-1/SHA-256, added persistent CI signing keystore, and surfaced Credential Manager errors.

## 0.2.0-alpha.3 (2026-12-31)

- Added in-app OTA updater (Stable/Alpha channels, `FileProvider` install, CI auto-versioning).

## 0.2.0-alpha.2 (2026-12-31)

- Signal-inspired UI: crisp Ultramarine Blue, docked navigation bar, minimal welcome screen, clean inbox and bubbles.

## 0.2.0-alpha.1 (2026-12-31)

- Redesigned UI to minimal matte Material 3 and fixed Google Sign-In picker flow.

## 0.1.0-alpha.2 (2026-12-31)

- Fixed `WaveformPlayer` `shownSec` `Long` conversion.

## 0.1.0-alpha.1 (2026-12-31)

- Initial release: KinPin Material 3 messaging app with BBM-style permanent PINs, E2EE, Firebase backend, and tag-build CI.
