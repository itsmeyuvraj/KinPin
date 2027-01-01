import express from "express";
import { initializeApp, applicationDefault } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";
import { getFirestore } from "firebase-admin/firestore";
import { getMessaging } from "firebase-admin/messaging";

const PROJECT_ID = process.env.GOOGLE_CLOUD_PROJECT || "elliptical-ally-84flp";
const DATABASE_ID = process.env.FIRESTORE_DATABASE_ID || "kinpin-db";
const PORT = Number(process.env.PORT || 8080);

initializeApp({
  credential: applicationDefault(),
  projectId: PROJECT_ID,
});

const auth = getAuth();
const db = getFirestore(DATABASE_ID);
const messaging = getMessaging();

const app = express();
app.use(express.json({ limit: "16kb" }));

const ALLOWED_TYPES = new Set([
  "MESSAGE",
  "PING",
  "REQUEST",
  "REQUEST_ACCEPTED",
  "CALL",
  "CALL_END",
]);

function pairId(a, b) {
  return a < b ? `${a}_${b}` : `${b}_${a}`;
}

function safeStr(val, maxLen) {
  if (typeof val !== "string") return "";
  return val.trim().slice(0, maxLen);
}

app.get("/healthz", (_req, res) => {
  res.status(200).json({ ok: true, service: "kinpin-push-relay" });
});

app.post("/v1/push", async (req, res) => {
  try {
    const authHeader = req.headers.authorization || "";
    if (!authHeader.startsWith("Bearer ")) {
      return res.status(401).json({ error: "Missing bearer token" });
    }
    const idToken = authHeader.slice(7).trim();
    if (!idToken) {
      return res.status(401).json({ error: "Empty bearer token" });
    }

    let decoded;
    try {
      decoded = await auth.verifyIdToken(idToken);
    } catch {
      return res.status(401).json({ error: "Invalid ID token" });
    }

    const senderUid = decoded.uid;
    const type = safeStr(req.body?.type, 32).toUpperCase();
    const recipientUid = safeStr(req.body?.recipientUid, 128);
    const chatId = safeStr(req.body?.chatId, 160);
    const callId = safeStr(req.body?.callId, 160);
    const requestId = safeStr(req.body?.requestId, 160);
    const bodyPreview = safeStr(req.body?.body, 200);
    const isVideo = Boolean(req.body?.isVideo);

    if (!ALLOWED_TYPES.has(type) || !recipientUid || recipientUid === senderUid) {
      return res.status(400).json({ error: "Invalid push request" });
    }

    // Authorize sender -> recipient relationship directly against Firestore state.
    const senderDoc = await db.collection("users").doc(senderUid).get();
    const senderName = safeStr(senderDoc.data()?.displayName, 80) || "KinPin Contact";
    const senderPin = safeStr(senderDoc.data()?.pin, 12);

    if (type === "MESSAGE" || type === "PING") {
      if (!chatId) return res.status(400).json({ error: "chatId required" });
      const chatSnap = await db.collection("chats").doc(chatId).get();
      if (!chatSnap.exists) return res.status(403).json({ error: "Chat not found" });
      const members = chatSnap.data()?.memberIds || [];
      if (!members.includes(senderUid) || !members.includes(recipientUid)) {
        return res.status(403).json({ error: "Not a chat participant" });
      }
      const reqSnap = await db.collection("pin_requests").doc(pairId(senderUid, recipientUid)).get();
      if (reqSnap.exists && reqSnap.data()?.status === "DECLINED") {
        return res.status(403).json({ error: "Recipient blocked sender" });
      }
    } else if (type === "CALL" || type === "CALL_END") {
      if (!callId) return res.status(400).json({ error: "callId required" });
      const callSnap = await db.collection("call_logs").doc(callId).get();
      if (!callSnap.exists) return res.status(403).json({ error: "Call not found" });
      const participants = callSnap.data()?.participantIds || [];
      if (!participants.includes(senderUid) || !participants.includes(recipientUid)) {
        return res.status(403).json({ error: "Not a call participant" });
      }
      const status = callSnap.data()?.status;
      if (type === "CALL" && status !== "RINGING") {
        return res.status(409).json({ error: "Call is not ringing" });
      }
      if (type === "CALL_END" && !["ENDED", "MISSED", "DECLINED"].includes(status)) {
        return res.status(409).json({ error: "Call is still active" });
      }
    } else if (type === "REQUEST") {
      const targetId = requestId || pairId(senderUid, recipientUid);
      const reqSnap = await db.collection("pin_requests").doc(targetId).get();
      if (!reqSnap.exists) return res.status(403).json({ error: "Request not found" });
      const data = reqSnap.data();
      if (data?.fromUid !== senderUid || data?.toUid !== recipientUid || data?.status !== "PENDING") {
        return res.status(403).json({ error: "Unauthorized request push" });
      }
    } else if (type === "REQUEST_ACCEPTED") {
      const targetId = requestId || pairId(senderUid, recipientUid);
      const reqSnap = await db.collection("pin_requests").doc(targetId).get();
      if (!reqSnap.exists) return res.status(403).json({ error: "Request not found" });
      const data = reqSnap.data();
      if (data?.toUid !== senderUid || data?.fromUid !== recipientUid || data?.status !== "ACCEPTED") {
        return res.status(403).json({ error: "Unauthorized acceptance push" });
      }
    }

    // Look up recipient FCM tokens from owner-only subcollection.
    const devicesSnap = await db
      .collection("users_private")
      .doc(recipientUid)
      .collection("devices")
      .orderBy("updatedAt", "desc")
      .limit(5)
      .get();

    if (devicesSnap.empty) {
      return res.status(200).json({ sent: 0, reason: "no_devices" });
    }

    const tokenEntries = devicesSnap.docs
      .map((doc) => ({ id: doc.id, token: doc.data()?.token }))
      .filter((entry) => typeof entry.token === "string" && entry.token.length >= 20);

    if (tokenEntries.length === 0) {
      return res.status(200).json({ sent: 0, reason: "no_valid_tokens" });
    }

    const dataPayload = {
      type,
      senderUid,
      senderName,
      senderPin,
      chatId,
      callId,
      requestId: requestId || (type.startsWith("REQUEST") ? pairId(senderUid, recipientUid) : ""),
      body: bodyPreview,
      isVideo: isVideo ? "true" : "false",
    };

    const response = await messaging.sendEachForMulticast({
      tokens: tokenEntries.map((e) => e.token),
      data: dataPayload,
      android: {
        priority: "high",
        ttl: type === "CALL" ? 60_000 : 86_400_000,
      },
    });

    // Clean up stale/unregistered device tokens automatically.
    const staleDeletes = [];
    response.responses.forEach((r, idx) => {
      const code = r.error?.code || "";
      if (
        !r.success &&
        (code === "messaging/registration-token-not-registered" ||
          code === "messaging/invalid-registration-token")
      ) {
        staleDeletes.push(
          db
            .collection("users_private")
            .doc(recipientUid)
            .collection("devices")
            .doc(tokenEntries[idx].id)
            .delete()
            .catch(() => {})
        );
      }
    });
    if (staleDeletes.length > 0) {
      await Promise.all(staleDeletes);
    }

    return res.status(200).json({
      sent: response.successCount,
      failed: response.failureCount,
    });
  } catch (err) {
    console.error("push-relay error:", err);
    return res.status(500).json({ error: "Internal error" });
  }
});

app.listen(PORT, "0.0.0.0", () => {
  console.log(`kinpin-push-relay listening on :${PORT} (project=${PROJECT_ID}, db=${DATABASE_ID})`);
});
