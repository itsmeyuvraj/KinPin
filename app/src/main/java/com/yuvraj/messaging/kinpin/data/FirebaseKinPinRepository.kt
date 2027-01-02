package com.yuvraj.messaging.kinpin.data

import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.yuvraj.messaging.kinpin.domain.crypto.E2EECryptoEngine
import com.yuvraj.messaging.kinpin.domain.crypto.EncryptedPayload
import com.yuvraj.messaging.kinpin.domain.model.CallLog
import com.yuvraj.messaging.kinpin.domain.model.CallSignal
import com.yuvraj.messaging.kinpin.domain.model.CallSignalType
import com.yuvraj.messaging.kinpin.domain.model.CallStatus
import com.yuvraj.messaging.kinpin.domain.model.CallType
import com.yuvraj.messaging.kinpin.domain.model.Chat
import com.yuvraj.messaging.kinpin.domain.model.ChatType
import com.yuvraj.messaging.kinpin.domain.model.Message
import com.yuvraj.messaging.kinpin.domain.model.MessageType
import com.yuvraj.messaging.kinpin.domain.model.PinRequest
import com.yuvraj.messaging.kinpin.domain.model.PinRequestStatus
import com.yuvraj.messaging.kinpin.domain.model.PresenceStatus
import com.yuvraj.messaging.kinpin.domain.model.StatusUpdate
import com.yuvraj.messaging.kinpin.domain.model.UserProfile
import com.yuvraj.messaging.kinpin.domain.pin.PinGenerator
import com.yuvraj.messaging.kinpin.notifications.PushRelayClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.UUID

/**
 * Live Firebase Auth + Firestore Enterprise (named DB: kinpin-db) repository.
 *
 * Strictly honors every audited rule contract in firestore.rules:
 * - Permanent 8-char BBM PIN atomically bound 1:1 across users, users_private, and pin_directory.
 * - Reinstalling the app and signing back in with Google restores the exact same permanent PIN.
 * - Canonical sorted UID-pair IDs for pin_requests and DIRECT chats.
 * - Required expiresAt on every message (9999-12-31 sentinel for non-expiring chats).
 * - Real ECDH P-256 + AES-256-GCM encryption for 1:1 text messages with IV rotation on edit.
 */
class FirebaseKinPinRepository(
    private val auth: FirebaseAuth,
    private val cryptoEngine: E2EECryptoEngine,
    databaseId: String = "kinpin-db"
) : KinPinRepository {

    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(FirebaseApp.getInstance(), databaseId)
    private val pushScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val registrations = mutableListOf<ListenerRegistration>()
    private val messageListeners = mutableMapOf<String, ListenerRegistration>()
    private val messageRetryCounts = mutableMapOf<String, Int>()
    private val pendingLocalMessages = mutableMapOf<String, LinkedHashMap<String, Message>>()

    private fun pushToChatPeer(chatId: String, type: String, body: String) {
        val myUid = _currentUser.value?.uid ?: return
        val peerUid = _chats.value.firstOrNull { it.id == chatId }
            ?.memberIds?.firstOrNull { it != myUid } ?: return
        pushScope.launch {
            PushRelayClient.sendPush(auth, type = type, recipientUid = peerUid, chatId = chatId, body = body)
        }
    }

    private fun pushToUser(recipientUid: String, type: String, callId: String = "", requestId: String = "", body: String = "", isVideo: Boolean = false) {
        pushScope.launch {
            PushRelayClient.sendPush(auth, type = type, recipientUid = recipientUid, callId = callId, requestId = requestId, body = body, isVideo = isVideo)
        }
    }

    private fun pushCallEnd(callId: String) {
        val myUid = _currentUser.value?.uid ?: return
        val peerUid = _callLogs.value.firstOrNull { it.id == callId }
            ?.participantIds?.firstOrNull { it != myUid } ?: return
        pushToUser(recipientUid = peerUid, type = "CALL_END", callId = callId)
    }

    private val _currentUser = MutableStateFlow<UserProfile?>(null)
    override val currentUser: StateFlow<UserProfile?> = _currentUser.asStateFlow()

    private val _contacts = MutableStateFlow<List<UserProfile>>(emptyList())
    override val contacts: StateFlow<List<UserProfile>> = _contacts.asStateFlow()

    private val _chats = MutableStateFlow<List<Chat>>(emptyList())
    override val chats: StateFlow<List<Chat>> = _chats.asStateFlow()

    private val _messagesByChat = MutableStateFlow<Map<String, List<Message>>>(emptyMap())
    override val messagesByChat: StateFlow<Map<String, List<Message>>> = _messagesByChat.asStateFlow()

    private val _pinRequests = MutableStateFlow<List<PinRequest>>(emptyList())
    override val pinRequests: StateFlow<List<PinRequest>> = _pinRequests.asStateFlow()

    private val _statusUpdates = MutableStateFlow<List<StatusUpdate>>(emptyList())
    override val statusUpdates: StateFlow<List<StatusUpdate>> = _statusUpdates.asStateFlow()

    private val _callLogs = MutableStateFlow<List<CallLog>>(emptyList())
    override val callLogs: StateFlow<List<CallLog>> = _callLogs.asStateFlow()

    private val _syncErrors = MutableSharedFlow<String>(extraBufferCapacity = 8)
    override val syncErrors: SharedFlow<String> = _syncErrors.asSharedFlow()

    private fun canonicalPair(a: String, b: String): String = if (a < b) "${a}_${b}" else "${b}_${a}"

    // Exact 9999-12-31T00:00:00Z UTC matching firestore.rules timestamp.date(9999, 12, 31)
    private fun farFutureSentinel(): Timestamp = Timestamp(253402214400L, 0)

    override suspend fun start() {
        val firebaseUser = auth.currentUser ?: return
        val profile = ensureOrRestorePermanentPinProfile(firebaseUser)
        _currentUser.value = profile
        attachRealtimeListeners(firebaseUser.uid)
    }

    override fun stop() {
        pushScope.cancel()
        registrations.forEach { it.remove() }
        registrations.clear()
        messageListeners.values.forEach { it.remove() }
        messageListeners.clear()
        messageRetryCounts.clear()
        pendingLocalMessages.clear()
    }

    /**
     * Restores the exact permanent PIN from users_private/{uid} on reinstall.
     * On first-ever sign-in, atomically claims a unique PIN across pin_directory, users_private, and users.
     */
    private suspend fun ensureOrRestorePermanentPinProfile(user: FirebaseUser): UserProfile {
        val privateRef = db.collection("users_private").document(user.uid)
        val userRef = db.collection("users").document(user.uid)

        val existingPrivate = privateRef.get().await()
        if (existingPrivate.exists()) {
            val savedPin = existingPrivate.getString("pin") ?: PinGenerator.generateCandidateForUid(user.uid)
            val existingPublic = userRef.get().await()
            val displayName = existingPublic.getString("displayName")
                ?: user.displayName?.take(80)?.ifBlank { "KinPin User" }
                ?: "KinPin User"
            val currentPubKey = existingPublic.getString("publicKey").orEmpty()
            val devicePubKey = cryptoEngine.publicKeyBase64

            if (currentPubKey != devicePubKey) {
                val batch = db.batch()
                val pinRef = db.collection("pin_directory").document(savedPin)
                batch.update(
                    userRef,
                    mapOf(
                        "displayName" to displayName,
                        "publicKey" to devicePubKey,
                        "presence" to PresenceStatus.ONLINE.name,
                        "lastSeenAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    pinRef,
                    mapOf(
                        "displayName" to displayName,
                        "publicKey" to devicePubKey
                    )
                )
                batch.commit().await()
            } else {
                userRef.update(
                    mapOf(
                        "presence" to PresenceStatus.ONLINE.name,
                        "lastSeenAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).addOnFailureListener { err ->
                    Log.w("KinPinRepo", "Presence update skipped: ${err.message}")
                }
            }

            return UserProfile(
                uid = user.uid,
                pin = savedPin,
                displayName = displayName,
                photoUrl = existingPublic.getString("photoUrl").orEmpty(),
                bio = existingPublic.getString("bio").orEmpty(),
                statusText = existingPublic.getString("statusText").orEmpty(),
                statusEmoji = existingPublic.getString("statusEmoji") ?: "💬",
                presence = PresenceStatus.ONLINE,
                publicKey = devicePubKey
            )
        }

        // First-ever sign-in: claim a unique permanent PIN atomically
        val displayName = user.displayName?.take(80)?.ifBlank { "KinPin User" } ?: "KinPin User"
        val email = user.email.orEmpty()
        val pubKey = cryptoEngine.publicKeyBase64
        val photoUrl = user.photoUrl?.toString().orEmpty().takeIf { it.startsWith("https://") }.orEmpty()

        for (attempt in 0 until 8) {
            val candidatePin = PinGenerator.generateCandidateForUid(user.uid, attempt)
            val pinRef = db.collection("pin_directory").document(candidatePin)
            val existingPin = pinRef.get().await()
            if (existingPin.exists()) continue

            val batch = db.batch()
            batch.set(
                pinRef,
                buildMap<String, Any> {
                    put("pin", candidatePin)
                    put("uid", user.uid)
                    put("displayName", displayName)
                    put("publicKey", pubKey)
                    if (photoUrl.isNotEmpty()) put("photoUrl", photoUrl)
                    put("createdAt", FieldValue.serverTimestamp())
                }
            )
            batch.set(
                privateRef,
                mapOf(
                    "uid" to user.uid,
                    "email" to email,
                    "pin" to candidatePin,
                    "disappearingDefaultSeconds" to 0L,
                    "readReceiptsEnabled" to true,
                    "typingIndicatorsEnabled" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                userRef,
                buildMap<String, Any> {
                    put("uid", user.uid)
                    put("pin", candidatePin)
                    put("displayName", displayName)
                    if (photoUrl.isNotEmpty()) put("photoUrl", photoUrl)
                    put("bio", "")
                    put("statusText", "")
                    put("statusEmoji", "💬")
                    put("presence", PresenceStatus.ONLINE.name)
                    put("publicKey", pubKey)
                    put("lastSeenAt", FieldValue.serverTimestamp())
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
            )
            val result = runCatching { batch.commit().await() }
            if (result.isSuccess) {
                return UserProfile(
                    uid = user.uid,
                    pin = candidatePin,
                    displayName = displayName,
                    photoUrl = photoUrl,
                    bio = "",
                    statusText = "",
                    statusEmoji = "💬",
                    presence = PresenceStatus.ONLINE,
                    publicKey = pubKey
                )
            }
        }
        throw IllegalStateException("Unable to claim a permanent KinPin right now. Please retry.")
    }

    private fun attachRealtimeListeners(uid: String) {
        stop()

        // 1. Contacts list
        registrations += db.collection("users").document(uid).collection("contacts")
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w("KinPinRepo", "contacts listener error: ${err.code} ${err.message}", err)
                    return@addSnapshotListener
                }
                val list = snap?.documents.orEmpty().mapNotNull { doc ->
                    val cUid = doc.getString("uid") ?: return@mapNotNull null
                    UserProfile(
                        uid = cUid,
                        pin = doc.getString("pin").orEmpty(),
                        displayName = doc.getString("displayName") ?: "Contact",
                        presence = PresenceStatus.ONLINE
                    )
                }
                _contacts.value = list
            }

        // 2. Chats where user is a member
        registrations += db.collection("chats")
            .whereArrayContains("memberIds", uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w("KinPinRepo", "chats listener error: ${err.code} ${err.message}", err)
                    return@addSnapshotListener
                }
                val list = snap?.documents.orEmpty().mapNotNull { doc ->
                    @Suppress("UNCHECKED_CAST")
                    val typingMap = doc.get("typingMap") as? Map<String, Boolean> ?: emptyMap()
                    val chatType = runCatching { ChatType.valueOf(doc.getString("type") ?: "DIRECT") }.getOrDefault(ChatType.DIRECT)
                    if (chatType != ChatType.DIRECT) return@mapNotNull null
                    val chat = Chat(
                        id = doc.getString("id") ?: doc.id,
                        type = chatType,
                        title = doc.getString("title").orEmpty(),
                        memberIds = (doc.get("memberIds") as? List<*>)?.filterIsInstance<String>().orEmpty(),
                        adminIds = (doc.get("adminIds") as? List<*>)?.filterIsInstance<String>().orEmpty(),
                        createdBy = doc.getString("createdBy").orEmpty(),
                        lastMessageText = doc.getString("lastMessageText").orEmpty(),
                        lastMessageSenderId = doc.getString("lastMessageSenderId").orEmpty(),
                        lastMessageType = runCatching { MessageType.valueOf(doc.getString("lastMessageType") ?: "TEXT") }.getOrDefault(MessageType.TEXT),
                        lastMessageAtMillis = doc.getTimestamp("lastMessageAt")?.toDate()?.time ?: 0L,
                        disappearingSeconds = doc.getLong("disappearingSeconds") ?: 0L,
                        pinnedMessageId = doc.getString("pinnedMessageId").orEmpty(),
                        pinnedMessagePreview = doc.getString("pinnedMessagePreview").orEmpty(),
                        typingUserIds = typingMap.filterValues { it }.keys
                    )
                    listenToChatMessages(chat)
                    chat
                }
                _chats.value = list
            }

        // 3. Incoming & Outgoing PIN requests (separate filtered queries matching rules)
        var incomingReqs = emptyList<PinRequest>()
        var outgoingReqs = emptyList<PinRequest>()
        fun publishReqs() {
            _pinRequests.value = (incomingReqs + outgoingReqs).distinctBy { it.id }
        }
        registrations += db.collection("pin_requests").whereEqualTo("toUid", uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w("KinPinRepo", "incoming requests listener error: ${err.code} ${err.message}", err)
                    return@addSnapshotListener
                }
                incomingReqs = snap?.documents.orEmpty().mapNotNull(::parsePinRequest)
                publishReqs()
            }
        registrations += db.collection("pin_requests").whereEqualTo("fromUid", uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w("KinPinRepo", "outgoing requests listener error: ${err.code} ${err.message}", err)
                    return@addSnapshotListener
                }
                outgoingReqs = snap?.documents.orEmpty().mapNotNull(::parsePinRequest)
                publishReqs()
            }

        // 4. Status updates (owner query + unexpired close-circle query with clock-skew buffer)
        var myNotes = emptyList<StatusUpdate>()
        var circleNotes = emptyList<StatusUpdate>()
        fun publishNotes() {
            _statusUpdates.value = (myNotes + circleNotes).distinctBy { it.id }
        }
        registrations += db.collection("status_updates").whereEqualTo("ownerId", uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w("KinPinRepo", "my status updates listener error: ${err.code} ${err.message}", err)
                    return@addSnapshotListener
                }
                myNotes = snap?.documents.orEmpty().mapNotNull(::parseStatusUpdate)
                publishNotes()
            }
        registrations += db.collection("status_updates")
            .whereArrayContains("visibleTo", uid)
            .whereGreaterThan("expiresAt", Timestamp(System.currentTimeMillis() / 1000L + 60L, 0))
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w("KinPinRepo", "circle status updates listener error: ${err.code} ${err.message}", err)
                    return@addSnapshotListener
                }
                circleNotes = snap?.documents.orEmpty().mapNotNull(::parseStatusUpdate)
                publishNotes()
            }

        // 5. Call logs
        registrations += db.collection("call_logs")
            .whereArrayContains("participantIds", uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w("KinPinRepo", "call logs listener error: ${err.code} ${err.message}", err)
                    return@addSnapshotListener
                }
                _callLogs.value = snap?.documents.orEmpty().mapNotNull { doc ->
                    val id = doc.getString("id") ?: doc.id
                    val participants = (doc.get("participantIds") as? List<*>)?.filterIsInstance<String>().orEmpty()
                    val peerUid = participants.firstOrNull { it != uid }
                    val peer = peerUid?.let { p -> _contacts.value.firstOrNull { it.uid == p } }
                    val reqName = peerUid?.let { p ->
                        val req = _pinRequests.value.firstOrNull { it.fromUid == p || it.toUid == p }
                        if (req?.fromUid == p) req.fromName else req?.toName
                    }
                    CallLog(
                        id = id,
                        callerId = doc.getString("callerId").orEmpty(),
                        calleeIds = (doc.get("calleeIds") as? List<*>)?.filterIsInstance<String>().orEmpty(),
                        participantIds = participants,
                        peerName = peer?.displayName ?: reqName?.takeIf { it.isNotBlank() } ?: "KinPin Contact",
                        peerPin = peer?.pin.orEmpty(),
                        callType = runCatching { CallType.valueOf(doc.getString("callType") ?: "AUDIO") }.getOrDefault(CallType.AUDIO),
                        status = runCatching { CallStatus.valueOf(doc.getString("status") ?: "ENDED") }.getOrDefault(CallStatus.ENDED),
                        durationSeconds = doc.getLong("durationSeconds") ?: 0L,
                        answeredAtMillis = doc.getTimestamp("answeredAt")?.toDate()?.time,
                        createdAtMillis = doc.getTimestamp("createdAt")?.toDate()?.time ?: 0L
                    )
                }
            }
    }

    private fun publishChatMessages(chatId: String, serverMessages: List<Message>) {
        val merged = synchronized(pendingLocalMessages) {
            val pending = pendingLocalMessages[chatId]
            if (pending != null) {
                serverMessages.forEach { pending.remove(it.id) }
            }
            (serverMessages + pending?.values.orEmpty())
                .distinctBy { it.id }
                .sortedBy { it.createdAtMillis }
        }
        _messagesByChat.value = _messagesByChat.value + (chatId to merged)
    }

    private fun listenToChatMessages(chat: Chat, forwardBufferSec: Long? = null) {
        if (messageListeners.containsKey(chat.id)) return
        val bufferSec = forwardBufferSec ?: if (chat.disappearingSeconds <= 0L) 300L else 10L
        val lowerBound = Timestamp(System.currentTimeMillis() / 1000L + bufferSec, 0)
        val reg = db.collection("chats").document(chat.id).collection("messages")
            .whereGreaterThan("expiresAt", lowerBound)
            .orderBy("expiresAt", Query.Direction.ASCENDING)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.e("KinPinRepo", "messages listener error for ${chat.id}: ${err.code} ${err.message}", err)
                    messageListeners.remove(chat.id)?.remove()
                    val attempts = (messageRetryCounts[chat.id] ?: 0) + 1
                    messageRetryCounts[chat.id] = attempts
                    if (err.code == FirebaseFirestoreException.Code.PERMISSION_DENIED &&
                        chat.disappearingSeconds <= 0L &&
                        attempts <= 1
                    ) {
                        // Retry once with a larger forward buffer in case the device clock is behind server time.
                        listenToChatMessages(chat, forwardBufferSec = 3600L)
                    } else if (attempts <= 2) {
                        _syncErrors.tryEmit("Chat sync error (${err.code.name})")
                    }
                    return@addSnapshotListener
                }
                messageRetryCounts.remove(chat.id)
                val list = snap?.documents.orEmpty().mapNotNull { doc ->
                    val isEnc = doc.getBoolean("isEncrypted") ?: false
                    val ciphertext = doc.getString("ciphertext").orEmpty()
                    val iv = doc.getString("iv").orEmpty()
                    val rawBody = doc.getString("body").orEmpty()
                    val displayBody = if (isEnc && ciphertext.isNotEmpty() && iv.isNotEmpty()) {
                        val peer = _contacts.value.firstOrNull { it.uid in chat.memberIds && it.uid != _currentUser.value?.uid }
                        if (peer != null && peer.publicKey.isNotEmpty()) {
                            runCatching {
                                cryptoEngine.decrypt(EncryptedPayload(ciphertext, iv), peer.publicKey)
                            }.getOrDefault(rawBody.ifBlank { "Encrypted message" })
                        } else rawBody.ifBlank { "Encrypted message" }
                    } else rawBody

                    @Suppress("UNCHECKED_CAST")
                    val reactions = doc.get("reactions") as? Map<String, String> ?: emptyMap()
                    val exp = doc.getTimestamp("expiresAt")
                    val isSentinel = exp != null && exp.seconds > 200_000_000_000L

                    Message(
                        id = doc.getString("id") ?: doc.id,
                        chatId = chat.id,
                        senderId = doc.getString("senderId").orEmpty(),
                        senderName = doc.getString("senderName").orEmpty(),
                        type = runCatching { MessageType.valueOf(doc.getString("type") ?: "TEXT") }.getOrDefault(MessageType.TEXT),
                        body = displayBody,
                        ciphertext = ciphertext,
                        iv = iv,
                        isEncrypted = isEnc,
                        replyToId = doc.getString("replyToId").orEmpty(),
                        replyToPreview = doc.getString("replyToPreview").orEmpty(),
                        mediaUrl = doc.getString("mediaUrl").orEmpty(),
                        mediaDurationMs = doc.getLong("mediaDurationMs") ?: 0L,
                        fileName = doc.getString("fileName").orEmpty(),
                        fileSizeBytes = doc.getLong("fileSizeBytes") ?: 0L,
                        reactions = reactions,
                        deliveredTo = (doc.get("deliveredTo") as? List<*>)?.filterIsInstance<String>().orEmpty(),
                        readBy = (doc.get("readBy") as? List<*>)?.filterIsInstance<String>().orEmpty(),
                        starredBy = (doc.get("starredBy") as? List<*>)?.filterIsInstance<String>().orEmpty(),
                        isEdited = doc.getBoolean("isEdited") ?: false,
                        isDeleted = doc.getBoolean("isDeleted") ?: false,
                        expiresAtMillis = if (isSentinel) null else exp?.toDate()?.time,
                        createdAtMillis = doc.getTimestamp("createdAt")?.toDate()?.time ?: System.currentTimeMillis()
                    )
                }
                publishChatMessages(chat.id, list)
            }
        messageListeners[chat.id] = reg
    }

    override suspend fun sendPinInvite(rawPin: String, note: String): Result<Chat> = runCatching {
        val me = _currentUser.value ?: error("Not signed in")
        val norm = PinGenerator.normalize(rawPin)
        require(PinGenerator.isValid(norm)) { "Enter a valid 8-character PIN" }
        require(norm != me.pin) { "That is your own PIN!" }

        val targetDoc = db.collection("pin_directory").document(norm).get().await()
        require(targetDoc.exists()) { "No KinPin user found for ${PinGenerator.format(norm)}" }

        val toUid = targetDoc.getString("uid") ?: error("Invalid PIN directory entry")
        val toName = targetDoc.getString("displayName") ?: "KinPin User"
        val reqId = canonicalPair(me.uid, toUid)
        val reqRef = db.collection("pin_requests").document(reqId)
        val contactRef = db.collection("users").document(me.uid).collection("contacts").document(toUid)
        val chatRef = db.collection("chats").document(reqId)

        val existingReq = reqRef.get().await()
        val existingContact = contactRef.get().await()
        val existingChat = chatRef.get().await()
        val members = listOf(me.uid, toUid).sorted()

        if (existingReq.exists() && existingReq.getString("status") == PinRequestStatus.DECLINED.name) {
            error("Unable to message this person right now.")
        }

        val batch = db.batch()
        if (!existingReq.exists()) {
            batch.set(
                reqRef,
                mapOf(
                    "id" to reqId,
                    "fromUid" to me.uid,
                    "toUid" to toUid,
                    "fromPin" to me.pin,
                    "toPin" to norm,
                    "fromName" to me.displayName,
                    "toName" to toName,
                    "note" to note.take(200),
                    "status" to PinRequestStatus.PENDING.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        } else if (existingReq.getString("status") == PinRequestStatus.PENDING.name &&
            existingReq.getString("toUid") == me.uid
        ) {
            batch.update(
                reqRef,
                mapOf(
                    "status" to PinRequestStatus.ACCEPTED.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (!existingContact.exists()) {
                batch.set(
                    contactRef,
                    mapOf(
                        "uid" to toUid,
                        "pin" to norm,
                        "displayName" to toName,
                        "addedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
        } else if (existingReq.getString("status") == PinRequestStatus.ACCEPTED.name &&
            !existingContact.exists()
        ) {
            batch.set(
                contactRef,
                mapOf(
                    "uid" to toUid,
                    "pin" to norm,
                    "displayName" to toName,
                    "addedAt" to FieldValue.serverTimestamp()
                )
            )
        }

        if (!existingChat.exists()) {
            batch.set(
                chatRef,
                mapOf(
                    "id" to reqId,
                    "type" to ChatType.DIRECT.name,
                    "title" to toName,
                    "memberIds" to members,
                    "adminIds" to members,
                    "createdBy" to me.uid,
                    "lastMessageText" to "",
                    "lastMessageSenderId" to "",
                    "lastMessageType" to MessageType.TEXT.name,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "disappearingSeconds" to 0L,
                    "typingMap" to emptyMap<String, Boolean>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                chatRef.collection("members").document(me.uid),
                buildMap<String, Any> {
                    put("uid", me.uid)
                    put("pin", me.pin)
                    put("displayName", me.displayName)
                    put("publicKey", me.publicKey)
                    if (me.photoUrl.startsWith("https://")) put("photoUrl", me.photoUrl)
                    put("joinedAt", FieldValue.serverTimestamp())
                }
            )
        }
        batch.commit().await()

        val newChat = Chat(
            id = reqId,
            type = ChatType.DIRECT,
            title = toName,
            memberIds = members,
            adminIds = members,
            createdBy = me.uid,
            lastMessageAtMillis = System.currentTimeMillis()
        )
        if (_chats.value.none { it.id == reqId }) {
            _chats.value = listOf(newChat) + _chats.value
        }
        listenToChatMessages(newChat)
        if (!existingReq.exists()) {
            pushToUser(recipientUid = toUid, type = "REQUEST", requestId = reqId, body = note)
        }
        newChat
    }

    override suspend fun acceptPinRequest(request: PinRequest): Result<Unit> = runCatching {
        val me = _currentUser.value ?: error("Not signed in")
        val batch = db.batch()
        batch.update(
            db.collection("pin_requests").document(request.id),
            mapOf(
                "status" to PinRequestStatus.ACCEPTED.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            db.collection("users").document(me.uid).collection("contacts").document(request.fromUid),
            mapOf(
                "uid" to request.fromUid,
                "pin" to request.fromPin,
                "displayName" to request.fromName,
                "addedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
        pushToUser(recipientUid = request.fromUid, type = "REQUEST_ACCEPTED", requestId = request.id)
    }

    override suspend fun declinePinRequest(request: PinRequest): Result<Unit> = runCatching {
        db.collection("pin_requests").document(request.id).update(
            mapOf(
                "status" to PinRequestStatus.DECLINED.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    override suspend fun openOrCreateDirectChat(contact: UserProfile): Result<Chat> = runCatching {
        val me = _currentUser.value ?: error("Not signed in")
        val chatId = canonicalPair(me.uid, contact.uid)
        _chats.value.firstOrNull { it.id == chatId }?.let { cached ->
            listenToChatMessages(cached)
            return@runCatching cached
        }
        val chatRef = db.collection("chats").document(chatId)
        val existing = chatRef.get().await()
        val members = listOf(me.uid, contact.uid).sorted()
        if (!existing.exists()) {
            val batch = db.batch()
            batch.set(
                chatRef,
                mapOf(
                    "id" to chatId,
                    "type" to ChatType.DIRECT.name,
                    "title" to contact.displayName,
                    "memberIds" to members,
                    "adminIds" to members,
                    "createdBy" to me.uid,
                    "lastMessageText" to "",
                    "lastMessageSenderId" to "",
                    "lastMessageType" to MessageType.TEXT.name,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "disappearingSeconds" to 0L,
                    "typingMap" to emptyMap<String, Boolean>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                chatRef.collection("members").document(me.uid),
                buildMap<String, Any> {
                    put("uid", me.uid)
                    put("pin", me.pin)
                    put("displayName", me.displayName)
                    put("publicKey", me.publicKey)
                    if (me.photoUrl.startsWith("https://")) put("photoUrl", me.photoUrl)
                    put("joinedAt", FieldValue.serverTimestamp())
                }
            )
            batch.commit().await()
        }
        val chat = Chat(
            id = chatId,
            type = ChatType.DIRECT,
            title = contact.displayName,
            memberIds = members,
            adminIds = members,
            createdBy = me.uid,
            accentHex = contact.accentHex,
            lastMessageAtMillis = System.currentTimeMillis()
        )
        if (_chats.value.none { it.id == chatId }) {
            _chats.value = listOf(chat) + _chats.value
        }
        listenToChatMessages(chat)
        chat
    }

    private fun stageOptimisticMessage(msg: Message, previewText: String) {
        val merged = synchronized(pendingLocalMessages) {
            val map = pendingLocalMessages.getOrPut(msg.chatId) { LinkedHashMap() }
            map[msg.id] = msg
            val existing = _messagesByChat.value[msg.chatId].orEmpty()
            (existing + msg).distinctBy { it.id }.sortedBy { it.createdAtMillis }
        }
        _messagesByChat.value = _messagesByChat.value + (msg.chatId to merged)
        _chats.value = _chats.value.map { c ->
            if (c.id == msg.chatId) {
                c.copy(
                    lastMessageText = previewText,
                    lastMessageSenderId = msg.senderId,
                    lastMessageType = msg.type,
                    lastMessageAtMillis = msg.createdAtMillis
                )
            } else c
        }
    }

    private fun rollbackOptimisticMessage(chatId: String, msgId: String) {
        synchronized(pendingLocalMessages) {
            pendingLocalMessages[chatId]?.remove(msgId)
        }
        val current = _messagesByChat.value[chatId].orEmpty()
        _messagesByChat.value = _messagesByChat.value + (chatId to current.filterNot { it.id == msgId })
    }

    override suspend fun sendTextMessage(chatId: String, text: String, replyTo: Message?): Result<Unit> = runCatching {
        val me = _currentUser.value ?: error("Not signed in")
        val chat = _chats.value.firstOrNull { it.id == chatId } ?: error("Chat not found")
        val msgId = UUID.randomUUID().toString()
        val expiresAt = computeExpiresAt(chat.disappearingSeconds)

        val peer = _contacts.value.firstOrNull { it.uid in chat.memberIds && it.uid != me.uid }
        val encrypted = if (chat.type == ChatType.DIRECT && peer != null && peer.publicKey.isNotEmpty()) {
            runCatching { cryptoEngine.encrypt(text, peer.publicKey) }.getOrNull()
        } else null

        val optimisticMsg = Message(
            id = msgId,
            chatId = chatId,
            senderId = me.uid,
            senderName = me.displayName,
            type = MessageType.TEXT,
            body = text.take(4000),
            ciphertext = encrypted?.ciphertextBase64.orEmpty(),
            iv = encrypted?.ivBase64.orEmpty(),
            isEncrypted = encrypted != null,
            replyToId = replyTo?.id.orEmpty(),
            replyToPreview = replyTo?.body?.take(240).orEmpty(),
            expiresAtMillis = if (chat.disappearingSeconds <= 0L) null else expiresAt.toDate().time,
            createdAtMillis = System.currentTimeMillis()
        )
        val preview = if (encrypted != null) "Encrypted message" else text.take(240)
        stageOptimisticMessage(optimisticMsg, preview)

        val data = buildMap<String, Any> {
            put("id", msgId)
            put("chatId", chatId)
            put("senderId", me.uid)
            put("senderName", me.displayName)
            put("type", MessageType.TEXT.name)
            put("body", if (encrypted != null) "" else text.take(4000))
            put("isEncrypted", encrypted != null)
            if (encrypted != null) {
                put("ciphertext", encrypted.ciphertextBase64)
                put("iv", encrypted.ivBase64)
            }
            if (replyTo != null) {
                put("replyToId", replyTo.id)
                put("replyToPreview", replyTo.body.take(240))
            }
            put("reactions", emptyMap<String, String>())
            put("deliveredTo", emptyList<String>())
            put("readBy", emptyList<String>())
            put("starredBy", emptyList<String>())
            put("isEdited", false)
            put("isDeleted", false)
            put("expiresAt", expiresAt)
            put("createdAt", FieldValue.serverTimestamp())
            put("updatedAt", FieldValue.serverTimestamp())
        }

        val batch = db.batch()
        batch.set(db.collection("chats").document(chatId).collection("messages").document(msgId), data)
        batch.update(
            db.collection("chats").document(chatId),
            mapOf(
                "lastMessageText" to preview,
                "lastMessageSenderId" to me.uid,
                "lastMessageType" to MessageType.TEXT.name,
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        try {
            batch.commit().await()
            pushToChatPeer(chatId, "MESSAGE", if (encrypted != null) "Sent a message" else text.take(200))
        } catch (err: Throwable) {
            rollbackOptimisticMessage(chatId, msgId)
            throw err
        }
    }

    override suspend fun editMessage(chatId: String, message: Message, newText: String): Result<Unit> = runCatching {
        val updates = mutableMapOf<String, Any>(
            "isEdited" to true,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (message.isEncrypted) {
            val chat = _chats.value.firstOrNull { it.id == chatId }
            val peer = _contacts.value.firstOrNull { it.uid in chat?.memberIds.orEmpty() && it.uid != _currentUser.value?.uid }
            if (peer != null && peer.publicKey.isNotEmpty()) {
                val enc = cryptoEngine.encrypt(newText, peer.publicKey)
                updates["body"] = ""
                updates["ciphertext"] = enc.ciphertextBase64
                updates["iv"] = enc.ivBase64
            }
        } else {
            updates["body"] = newText.take(4000)
        }
        db.collection("chats").document(chatId).collection("messages").document(message.id).update(updates).await()
    }

    override suspend fun unsendMessage(chatId: String, message: Message): Result<Unit> = runCatching {
        db.collection("chats").document(chatId).collection("messages").document(message.id).update(
            mapOf(
                "body" to "",
                "isEncrypted" to false,
                "isDeleted" to true,
                "ciphertext" to FieldValue.delete(),
                "iv" to FieldValue.delete(),
                "mediaUrl" to FieldValue.delete(),
                "mediaMimeType" to FieldValue.delete(),
                "mediaDurationMs" to FieldValue.delete(),
                "fileName" to FieldValue.delete(),
                "fileSizeBytes" to FieldValue.delete(),
                "replyToId" to FieldValue.delete(),
                "replyToPreview" to FieldValue.delete(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    override suspend fun sendPing(chatId: String): Result<Unit> = runCatching {
        val me = _currentUser.value ?: error("Not signed in")
        val chat = _chats.value.firstOrNull { it.id == chatId } ?: error("Chat not found")
        val msgId = UUID.randomUUID().toString()
        val expiresAt = computeExpiresAt(chat.disappearingSeconds)
        stageOptimisticMessage(
            Message(
                id = msgId,
                chatId = chatId,
                senderId = me.uid,
                senderName = me.displayName,
                type = MessageType.PING,
                body = "PING!!!",
                expiresAtMillis = if (chat.disappearingSeconds <= 0L) null else expiresAt.toDate().time,
                createdAtMillis = System.currentTimeMillis()
            ),
            "PING!!!"
        )
        val batch = db.batch()
        batch.set(
            db.collection("chats").document(chatId).collection("messages").document(msgId),
            mapOf(
                "id" to msgId,
                "chatId" to chatId,
                "senderId" to me.uid,
                "senderName" to me.displayName,
                "type" to MessageType.PING.name,
                "body" to "PING!!!",
                "isEncrypted" to false,
                "reactions" to emptyMap<String, String>(),
                "deliveredTo" to emptyList<String>(),
                "readBy" to emptyList<String>(),
                "starredBy" to emptyList<String>(),
                "isEdited" to false,
                "isDeleted" to false,
                "expiresAt" to expiresAt,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.update(
            db.collection("chats").document(chatId),
            mapOf(
                "lastMessageText" to "PING!!!",
                "lastMessageSenderId" to me.uid,
                "lastMessageType" to MessageType.PING.name,
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        try {
            batch.commit().await()
            pushToChatPeer(chatId, "PING", "PING!!!")
        } catch (err: Throwable) {
            rollbackOptimisticMessage(chatId, msgId)
            throw err
        }
    }

    override suspend fun sendVoiceNote(chatId: String, durationMs: Long): Result<Unit> =
        sendMedia(chatId, MessageType.VOICE, "voice_note.m4a", durationMs)

    override suspend fun sendMedia(chatId: String, type: MessageType, fileName: String, fileSizeBytes: Long): Result<Unit> = runCatching {
        val me = _currentUser.value ?: error("Not signed in")
        val chat = _chats.value.firstOrNull { it.id == chatId } ?: error("Chat not found")
        val msgId = UUID.randomUUID().toString()
        val expiresAt = computeExpiresAt(chat.disappearingSeconds)
        stageOptimisticMessage(
            Message(
                id = msgId,
                chatId = chatId,
                senderId = me.uid,
                senderName = me.displayName,
                type = type,
                body = "",
                fileName = fileName.take(200),
                fileSizeBytes = fileSizeBytes.coerceIn(0L, 104857600L),
                mediaDurationMs = if (type == MessageType.VOICE) fileSizeBytes.coerceIn(0L, 3600000L) else 0L,
                expiresAtMillis = if (chat.disappearingSeconds <= 0L) null else expiresAt.toDate().time,
                createdAtMillis = System.currentTimeMillis()
            ),
            fileName.take(240)
        )
        try {
            db.collection("chats").document(chatId).collection("messages").document(msgId).set(
                mapOf(
                    "id" to msgId,
                    "chatId" to chatId,
                    "senderId" to me.uid,
                    "senderName" to me.displayName,
                    "type" to type.name,
                    "body" to "",
                    "fileName" to fileName.take(200),
                    "fileSizeBytes" to fileSizeBytes.coerceIn(0L, 104857600L),
                    "mediaDurationMs" to (if (type == MessageType.VOICE) fileSizeBytes.coerceIn(0L, 3600000L) else 0L),
                    "isEncrypted" to false,
                    "reactions" to emptyMap<String, String>(),
                    "deliveredTo" to emptyList<String>(),
                    "readBy" to emptyList<String>(),
                    "starredBy" to emptyList<String>(),
                    "isEdited" to false,
                    "isDeleted" to false,
                    "expiresAt" to expiresAt,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            val preview = when (type) {
                MessageType.VOICE -> "Sent a voice note"
                MessageType.IMAGE -> "Sent a photo"
                MessageType.VIDEO -> "Sent a video"
                else -> fileName.ifBlank { "Sent a file" }
            }
            pushToChatPeer(chatId, "MESSAGE", preview)
        } catch (err: Throwable) {
            rollbackOptimisticMessage(chatId, msgId)
            throw err
        }
    }

    override suspend fun toggleReaction(chatId: String, message: Message, emoji: String): Result<Unit> = runCatching {
        val uid = _currentUser.value?.uid ?: error("Not signed in")
        val current = message.reactions[uid]
        val value: Any = if (current == emoji) FieldValue.delete() else emoji
        db.collection("chats").document(chatId).collection("messages").document(message.id)
            .update("reactions.$uid", value).await()
    }

    override suspend fun toggleStar(chatId: String, message: Message): Result<Unit> = runCatching {
        val uid = _currentUser.value?.uid ?: error("Not signed in")
        val op = if (uid in message.starredBy) FieldValue.arrayRemove(uid) else FieldValue.arrayUnion(uid)
        db.collection("chats").document(chatId).collection("messages").document(message.id)
            .update("starredBy", op).await()
    }

    override suspend fun setPinnedMessage(chatId: String, message: Message?): Result<Unit> = runCatching {
        db.collection("chats").document(chatId).update(
            mapOf(
                "pinnedMessageId" to (message?.id.orEmpty()),
                "pinnedMessagePreview" to (message?.body?.take(200).orEmpty()),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    override suspend fun setDisappearingTimer(chatId: String, seconds: Long): Result<Unit> = runCatching {
        db.collection("chats").document(chatId).update(
            mapOf(
                "disappearingSeconds" to seconds.coerceIn(0L, 604800L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    override suspend fun markChatRead(chatId: String) {
        val uid = _currentUser.value?.uid ?: return
        val msgs = _messagesByChat.value[chatId].orEmpty()
        msgs.filter { it.senderId != uid && uid !in it.readBy && !it.isDeleted }.takeLast(15).forEach { msg ->
            runCatching {
                db.collection("chats").document(chatId).collection("messages").document(msg.id)
                    .update("readBy", FieldValue.arrayUnion(uid))
            }
        }
    }

    override suspend fun postStatusUpdate(text: String, emoji: String, accentHex: String): Result<Unit> = runCatching {
        val me = _currentUser.value ?: error("Not signed in")
        val id = UUID.randomUUID().toString()
        val visible = (listOf(me.uid) + _contacts.value.take(7).map { it.uid }).distinct()
        // Subtract 30s clock-skew buffer so expiresAt never exceeds server request.time + 24h
        val exp = Timestamp(java.util.Date(System.currentTimeMillis() + 86_400_000L - 30_000L))
        db.collection("status_updates").document(id).set(
            mapOf(
                "id" to id,
                "ownerId" to me.uid,
                "ownerName" to me.displayName,
                "ownerPin" to me.pin,
                "text" to text.take(280),
                "moodEmoji" to emoji.take(16),
                "accentHex" to accentHex,
                "visibleTo" to visible,
                "likedBy" to emptyList<String>(),
                "createdAt" to FieldValue.serverTimestamp(),
                "expiresAt" to exp
            )
        ).await()
    }

    override suspend fun toggleStatusLike(update: StatusUpdate): Result<Unit> = runCatching {
        val uid = _currentUser.value?.uid ?: error("Not signed in")
        if (update.ownerId == uid) return@runCatching
        val op = if (uid in update.likedBy) FieldValue.arrayRemove(uid) else FieldValue.arrayUnion(uid)
        db.collection("status_updates").document(update.id).update("likedBy", op).await()
    }

    override suspend fun updateProfile(statusText: String, bio: String): Result<Unit> = runCatching {
        val me = _currentUser.value ?: error("Not signed in")
        db.collection("users").document(me.uid).update(
            mapOf(
                "statusText" to statusText.take(160),
                "bio" to bio.take(200),
                "lastSeenAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        _currentUser.value = me.copy(statusText = statusText, bio = bio)
    }

    override suspend fun initiateCall(peerUid: String, callType: CallType): Result<String> = runCatching {
        val me = _currentUser.value ?: error("Not signed in")
        val id = UUID.randomUUID().toString()
        db.collection("call_logs").document(id).set(
            mapOf(
                "id" to id,
                "callerId" to me.uid,
                "calleeIds" to listOf(peerUid),
                "participantIds" to listOf(me.uid, peerUid),
                "callType" to callType.name,
                "status" to CallStatus.RINGING.name,
                "durationSeconds" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        pushToUser(recipientUid = peerUid, type = "CALL", callId = id, isVideo = callType == CallType.VIDEO)
        id
    }

    override suspend fun answerCall(callId: String): Result<Unit> = runCatching {
        db.collection("call_logs").document(callId).update(
            mapOf(
                "status" to CallStatus.ACTIVE.name,
                "durationSeconds" to 0L,
                "answeredAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    override suspend fun declineCall(callId: String): Result<Unit> = runCatching {
        db.collection("call_logs").document(callId).update(
            mapOf(
                "status" to CallStatus.DECLINED.name,
                "durationSeconds" to 0L,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        pushCallEnd(callId)
    }

    override suspend fun cancelCall(callId: String): Result<Unit> = runCatching {
        db.collection("call_logs").document(callId).update(
            mapOf(
                "status" to CallStatus.MISSED.name,
                "durationSeconds" to 0L,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        pushCallEnd(callId)
    }

    override suspend fun endCall(callId: String, durationSeconds: Long): Result<Unit> = runCatching {
        val existing = _callLogs.value.firstOrNull { it.id == callId }
        val maxServerSafe = existing?.answeredAtMillis?.let { answered ->
            ((System.currentTimeMillis() - answered) / 1000L - 2L).coerceAtLeast(0L)
        } ?: durationSeconds
        val safeDuration = durationSeconds.coerceAtLeast(0L).coerceAtMost(maxServerSafe)
        db.collection("call_logs").document(callId).update(
            mapOf(
                "status" to CallStatus.ENDED.name,
                "durationSeconds" to safeDuration,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        pushCallEnd(callId)
    }

    override suspend fun sendCallOffer(callId: String, sdp: String): Result<Unit> = runCatching {
        val me = _currentUser.value ?: error("Not signed in")
        db.collection("call_logs").document(callId)
            .collection("signals").document("offer")
            .set(
                mapOf(
                    "id" to "offer",
                    "senderId" to me.uid,
                    "type" to CallSignalType.OFFER.name,
                    "sdp" to sdp.take(32768),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
    }

    override suspend fun sendCallAnswer(callId: String, sdp: String): Result<Unit> = runCatching {
        val me = _currentUser.value ?: error("Not signed in")
        db.collection("call_logs").document(callId)
            .collection("signals").document("answer")
            .set(
                mapOf(
                    "id" to "answer",
                    "senderId" to me.uid,
                    "type" to CallSignalType.ANSWER.name,
                    "sdp" to sdp.take(32768),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
    }

    override suspend fun sendIceCandidate(
        callId: String,
        index: Int,
        candidate: String,
        sdpMid: String?,
        sdpMLineIndex: Int
    ): Result<Unit> = runCatching {
        val me = _currentUser.value ?: error("Not signed in")
        require(index in 0..49) { "ICE candidate limit reached" }
        val id = "ice_${me.uid}_$index"
        val payload = buildMap<String, Any> {
            put("id", id)
            put("senderId", me.uid)
            put("type", CallSignalType.ICE.name)
            put("candidate", candidate.take(2048))
            if (!sdpMid.isNullOrEmpty()) {
                put("sdpMid", sdpMid.take(64))
            }
            if (sdpMLineIndex in 0..32) {
                put("sdpMLineIndex", sdpMLineIndex)
            }
            put("createdAt", FieldValue.serverTimestamp())
        }
        db.collection("call_logs").document(callId)
            .collection("signals").document(id)
            .set(payload).await()
    }

    override fun observeCallSignals(callId: String): kotlinx.coroutines.flow.Flow<List<CallSignal>> =
        kotlinx.coroutines.flow.callbackFlow {
            val reg = db.collection("call_logs").document(callId)
                .collection("signals")
                .addSnapshotListener { snap, err ->
                    if (err != null) {
                        Log.w("KinPinRepo", "call signals listener error: ${err.code} ${err.message}", err)
                        return@addSnapshotListener
                    }
                    val signals = snap?.documents.orEmpty().mapNotNull { doc ->
                        val typeStr = doc.getString("type") ?: return@mapNotNull null
                        val type = runCatching { CallSignalType.valueOf(typeStr) }.getOrNull() ?: return@mapNotNull null
                        CallSignal(
                            id = doc.getString("id") ?: doc.id,
                            senderId = doc.getString("senderId").orEmpty(),
                            type = type,
                            sdp = doc.getString("sdp"),
                            candidate = doc.getString("candidate"),
                            sdpMid = doc.getString("sdpMid"),
                            sdpMLineIndex = doc.getLong("sdpMLineIndex")?.toInt(),
                            createdAtMillis = doc.getTimestamp("createdAt")?.toDate()?.time ?: 0L
                        )
                    }
                    trySend(signals)
                }
            awaitClose { reg.remove() }
        }

    override suspend fun syncFcmToken(deviceId: String, token: String) {
        val uid = auth.currentUser?.uid ?: return
        if (deviceId.length !in 8..64 || token.length !in 20..4096) return
        runCatching {
            db.collection("users_private").document(uid)
                .collection("devices").document(deviceId)
                .set(
                    mapOf(
                        "deviceId" to deviceId,
                        "token" to token,
                        "platform" to "ANDROID",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
        }.onFailure { err ->
            Log.w("KinPinRepo", "FCM token sync skipped: ${err.message}")
        }
    }

    override suspend fun removeFcmToken(deviceId: String) {
        val uid = auth.currentUser?.uid ?: return
        if (deviceId.length !in 8..64) return
        runCatching {
            db.collection("users_private").document(uid)
                .collection("devices").document(deviceId)
                .delete().await()
        }
    }

    override fun computeSafetyNumber(peer: UserProfile): String {
        val me = _currentUser.value ?: return ""
        return cryptoEngine.computeSafetyNumber(peer.publicKey, peer.pin, me.pin)
    }

    private fun computeExpiresAt(disappearingSeconds: Long): Timestamp {
        if (disappearingSeconds <= 0L) return farFutureSentinel()
        // Subtract a small buffer to avoid positive client clock skew exceeding server request.time + disappearingSeconds
        val safeMillis = (disappearingSeconds * 1000L - 5_000L).coerceAtLeast(10_000L)
        return Timestamp(java.util.Date(System.currentTimeMillis() + safeMillis))
    }

    private fun parsePinRequest(doc: com.google.firebase.firestore.DocumentSnapshot): PinRequest? {
        val id = doc.getString("id") ?: doc.id
        return PinRequest(
            id = id,
            fromUid = doc.getString("fromUid") ?: return null,
            toUid = doc.getString("toUid") ?: return null,
            fromPin = doc.getString("fromPin").orEmpty(),
            toPin = doc.getString("toPin").orEmpty(),
            fromName = doc.getString("fromName").orEmpty(),
            toName = doc.getString("toName").orEmpty(),
            note = doc.getString("note").orEmpty(),
            status = runCatching { PinRequestStatus.valueOf(doc.getString("status") ?: "PENDING") }.getOrDefault(PinRequestStatus.PENDING),
            createdAtMillis = doc.getTimestamp("createdAt")?.toDate()?.time ?: System.currentTimeMillis()
        )
    }

    private fun parseStatusUpdate(doc: com.google.firebase.firestore.DocumentSnapshot): StatusUpdate? {
        val id = doc.getString("id") ?: doc.id
        return StatusUpdate(
            id = id,
            ownerId = doc.getString("ownerId") ?: return null,
            ownerName = doc.getString("ownerName").orEmpty(),
            ownerPin = doc.getString("ownerPin").orEmpty(),
            text = doc.getString("text").orEmpty(),
            moodEmoji = doc.getString("moodEmoji") ?: "✨",
            accentHex = doc.getString("accentHex") ?: "#0F766E",
            visibleTo = (doc.get("visibleTo") as? List<*>)?.filterIsInstance<String>().orEmpty(),
            likedBy = (doc.get("likedBy") as? List<*>)?.filterIsInstance<String>().orEmpty(),
            createdAtMillis = doc.getTimestamp("createdAt")?.toDate()?.time ?: System.currentTimeMillis(),
            expiresAtMillis = doc.getTimestamp("expiresAt")?.toDate()?.time ?: System.currentTimeMillis()
        )
    }
}
