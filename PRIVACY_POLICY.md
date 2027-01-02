# Privacy Policy for KinPin

**Effective Date:** January 1, 2027  
**App Name:** KinPin  
**Package Name:** `com.yuvraj.messaging.kinpin`  
**Developer Contact:** `yuvrajpixel6a@gmail.com`

KinPin is a private 1:1 messaging and calling app built with privacy-first defaults. There is no phone number requirement, no public user directory, no ads, and no analytics or tracking SDKs.

## 1. Information We Collect

When you use KinPin, we process only the information needed to provide the service:

- **Account & Identity (Google Sign-In / Firebase Authentication):** Your verified Google account UID and email address. Your email is stored in a private, owner-only record so your permanent KinPin PIN stays linked across reinstalls — it is **never shown to other users**.
- **Profile & PIN:** A randomly assigned permanent 8-character PIN (exact lookup only; not browsable in a global list), your display name, optional profile photo URL (from your Google account), bio, status text/emoji, online presence, and your device-generated E2EE public key.
- **Contacts & Invites:** Accepted contact relationships and pending/completed PIN invite requests.
- **Messages & Status Updates:** 1:1 messages (supporting client-side end-to-end encryption using ECDH P-256 and AES-256-GCM), reactions, replies, delivery/read receipts, starred markers, optional disappearing message expiration timestamps, media attachments you choose to share, and 24-hour status notes visible only to your selected contacts.
- **Voice & Video Calls:** Call signaling metadata and call history (caller/callee IDs, call type, status, timestamps, and duration). Audio and video streams are transmitted directly peer-to-peer via WebRTC rather than stored on our servers.
- **Local Device Storage:** Your device locally stores session cache (display name, photo URL, PIN), app settings, and cryptographic identity keys.

## 2. Device Permissions

KinPin requests only permissions needed for its features:

- **Camera:** Scanning friend QR codes and video calls.
- **Microphone & Audio Settings:** Voice notes and audio/video calls.
- **Notifications, Full-Screen Intent & Vibration:** Delivering message, PING, reaction, invite, status, and incoming call alerts.
- **Internet & Network State:** Connecting to Firebase, push notifications, and peer-to-peer WebRTC calls.

## 3. Third-Party Services & Infrastructure

KinPin relies on the following services to operate:

- **Google Firebase (Authentication, Cloud Firestore & Cloud Messaging):** Hosts user authentication, database storage (Firestore database in `asia-southeast1`), and push notification delivery via a per-device FCM token. See [Google's Privacy Policy](https://policies.google.com/privacy).
- **KinPin Push Relay (Google Cloud Run):** Authenticated push-trigger service (`asia-southeast1`) that verifies your Firebase Auth ID token and chat/call participation in Firestore before forwarding push alerts through Firebase Cloud Messaging.
- **WebRTC & Google STUN Servers:** Live calls connect peer-to-peer using Google public STUN servers (`stun.l.google.com:19302`–`stun3.l.google.com:19302`) to discover network paths. During a call, your IP address may be visible to the STUN server and the peer you are calling.

KinPin does **not** use advertising networks, third-party analytics, Crashlytics, or data brokers, and we do **not** sell or rent your personal data.

## 4. Data Security & Retention

- Data transmitted between the app and Firebase is encrypted in transit over HTTPS/TLS.
- Message payloads support client-side end-to-end encryption (ECDH P-256 + AES-256-GCM), with Safety Number verification available in-app.
- Disappearing messages enforce expiration timestamps (`expiresAt`) in Firestore security rules, and status notes expire after 24 hours.
- Other account, contact, message, and call log data is retained until you request deletion.

## 5. Account & Data Deletion

To request deletion of your KinPin account, permanent PIN mapping, profile, contacts, messages, status notes, and call logs, email **`yuvrajpixel6a@gmail.com`** from the Google account email linked to your KinPin profile with the subject `"KinPin Account Deletion Request"`. Requests are processed promptly (within 30 days).

## 6. Children's Privacy

KinPin is not directed at children under 13, and we do not knowingly collect personal information from children under 13.

## 7. Changes to This Policy

If we update this Privacy Policy, we will post the revised version at this URL and update the Effective Date above.

## 8. Contact

For privacy questions or deletion requests, contact **`yuvrajpixel6a@gmail.com`**.
