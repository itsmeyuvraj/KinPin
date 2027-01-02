# KinPin — Private Circle Material 3 Messenger

A modern native Android messaging app built with **Kotlin**, **Jetpack Compose**, **Material 3 (Material You + True AMOLED Dark)**, and **Firebase** (Google Sign-In + Firestore Enterprise named DB `kinpin-db`).

Inspired by **BlackBerry Messenger (BBM)**, KinPin is strictly for close people — there is no public phone directory or global user listing. Every user gets a **permanent 8-character PIN** (e.g. `KP7F-29M4`) bound 1:1 to their verified Google account server-side so it **never changes, even after uninstalling and reinstalling the app**.

## Key Features

- **Permanent BBM-style PIN System**: Atomic onboarding across `pin_directory/{pin}`, `users_private/{uid}`, and `users/{uid}`. Exact-lookup-only PIN directory prevents scraping.
- **QR Code Sharing & Scanner**: Shimmering holographic PIN card with live ZXing QR generation, copy/share actions, and animated scanner sheet.
- **Close-Circle Invites & Groups**: Canonical sorted UID-pair `pin_requests` handshakes and close-circle group chats (3–8 verified contacts).
- **Classic BBM Soul**:
  - `D` (Delivered) / `R` (Read) badges inside message bubbles
  - Animated typing indicator dots & online presence rings
  - Classic **`PING!!!`** haptic nudge with radar ripple overlay & spring screen-shake animation
  - Ephemeral 24-hour BBM-style **Updates / Notes** feed with mood emojis, card glow colors, likes, and chat replies
- **Modern Messaging**:
  - Swipe-to-reply gesture with haptic detent
  - Long-press emoji reaction bar (`❤️ 😂 😮 😢 🔥 👍`), Reply, Copy, Star, Pin to chat, Edit, Unsend
  - Collapsible pinned message banner & in-chat search with jump-to-highlight
  - Disappearing message timers (`Off`, `30s`, `5m`, `1h`, `24h`, `7d`) with `expiresAt` enforced on both `get` and `list` in Firestore rules
  - Voice notes with live animated recording waveform & interactive seekable playback waveform
  - Photo/video/file picker, full-screen pinch-to-zoom lightbox viewer, and automatic rich link preview cards
  - Starred Messages screen
- **Real End-to-End Encryption (E2EE)**:
  - Device-generated **ECDH (P-256 / secp256r1)** identity keypair + **AES-256-GCM** message encryption
  - IV rotation enforced on every encrypted edit
  - 60-digit symmetric **Safety Number** verification screen + QR code
- **Voice & Video Calls UI**: Full-screen animated call screen with pulsing rings, timer, mute/speaker/camera controls, and call history.
- **Material You + AMOLED Dark**: Dynamic colors on Android 12+, refined emerald-teal fallback palette, Light/Dark/System modes, and True AMOLED `#000000` toggle.

## Firebase Backend

- **Project ID**: `elliptical-ally-84flp`
- **Android App**: `com.yuvraj.messaging.kinpin` (`app/google-services.json` included)
- **Firestore Database**: `kinpin-db` (Enterprise, `asia-southeast1`, real-time enabled)
- **Security Rules**: Audited to **4/5** and released to `cloud.firestore/kinpin-db` (source at `../firestore.rules`)

### Enabling Native Google Sign-In on Your Own Device
1. Print your debug (or release) SHA-1 fingerprint:
   ```bash
   keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android -keypass android
   ```
2. Add the SHA-1 fingerprint under **Firebase Console → Project Settings → Your apps → KinPin (`com.yuvraj.messaging.kinpin`)**.
3. Re-download `google-services.json` if updated and rebuild.

You can also tap **Explore Interactive Demo** on the sign-in screen to test every UI flow and animation immediately offline.

## Building

### Locally
```bash
cd KinPin
gradle assembleDebug
```
The output APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.

### GitHub Actions (Automatic on Tag Push)
This repository has two branches: `main` (stable) and `alpha` (active development).
Every time you push a Git tag (e.g. `git tag v0.1.0-alpha.1 && git push origin v0.1.0-alpha.1`), `.github/workflows/build-apk.yml` automatically:
1. Compiles `app-debug.apk` on `ubuntu-latest` with JDK 17 + Gradle 8.8
2. Uploads it as a downloadable Actions artifact (`KinPin-debug-apk`)
3. Creates a GitHub Release with the APK attached (marked as prerelease when the tag contains `alpha` or `beta`)
