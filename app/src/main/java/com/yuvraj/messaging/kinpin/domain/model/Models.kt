package com.yuvraj.messaging.kinpin.domain.model

enum class PresenceStatus {
    ONLINE, AWAY, OFFLINE
}

enum class PinRequestStatus {
    PENDING, ACCEPTED, DECLINED
}

enum class ChatType {
    DIRECT, GROUP
}

enum class MessageType {
    TEXT, VOICE, IMAGE, VIDEO, FILE, PING, SYSTEM
}

enum class ReceiptStatus {
    SENDING, SENT, DELIVERED, READ
}

enum class CallType {
    AUDIO, VIDEO
}

enum class CallStatus {
    RINGING, ACTIVE, ENDED, MISSED, DECLINED
}

enum class ThemeMode {
    SYSTEM, LIGHT, DARK
}

enum class DisappearingOption(val seconds: Long, val label: String, val shortLabel: String) {
    OFF(0L, "Off", "Off"),
    THIRTY_SECONDS(30L, "30 seconds", "30s"),
    FIVE_MINUTES(300L, "5 minutes", "5m"),
    ONE_HOUR(3600L, "1 hour", "1h"),
    ONE_DAY(86400L, "24 hours", "24h"),
    SEVEN_DAYS(604800L, "7 days", "7d");

    companion object {
        fun fromSeconds(seconds: Long): DisappearingOption {
            return entries.firstOrNull { it.seconds == seconds } ?: OFF
        }
    }
}

data class UserProfile(
    val uid: String = "",
    val pin: String = "",
    val displayName: String = "",
    val photoUrl: String = "",
    val bio: String = "",
    val statusText: String = "",
    val statusEmoji: String = "💬",
    val presence: PresenceStatus = PresenceStatus.ONLINE,
    val publicKey: String = "",
    val accentHex: String = "#0F766E",
    val lastSeenAtMillis: Long = System.currentTimeMillis(),
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class PinDirectoryEntry(
    val pin: String = "",
    val uid: String = "",
    val displayName: String = "",
    val publicKey: String = "",
    val photoUrl: String = ""
)

data class PinRequest(
    val id: String = "",
    val fromUid: String = "",
    val toUid: String = "",
    val fromPin: String = "",
    val toPin: String = "",
    val fromName: String = "",
    val toName: String = "",
    val note: String = "",
    val status: PinRequestStatus = PinRequestStatus.PENDING,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class Chat(
    val id: String = "",
    val type: ChatType = ChatType.DIRECT,
    val title: String = "",
    val memberIds: List<String> = emptyList(),
    val adminIds: List<String> = emptyList(),
    val createdBy: String = "",
    val lastMessageText: String = "",
    val lastMessageSenderId: String = "",
    val lastMessageType: MessageType = MessageType.TEXT,
    val lastMessageAtMillis: Long = System.currentTimeMillis(),
    val disappearingSeconds: Long = 0L,
    val pinnedMessageId: String = "",
    val pinnedMessagePreview: String = "",
    val typingUserIds: Set<String> = emptySet(),
    val unreadCount: Int = 0,
    val accentHex: String = "#0F766E",
    val isPinnedChat: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class Message(
    val id: String = "",
    val chatId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val type: MessageType = MessageType.TEXT,
    val body: String = "",
    val ciphertext: String = "",
    val iv: String = "",
    val isEncrypted: Boolean = false,
    val replyToId: String = "",
    val replyToPreview: String = "",
    val mediaUrl: String = "",
    val mediaMimeType: String = "",
    val mediaDurationMs: Long = 0L,
    val waveform: List<Float> = emptyList(),
    val fileName: String = "",
    val fileSizeBytes: Long = 0L,
    val reactions: Map<String, String> = emptyMap(),
    val deliveredTo: List<String> = emptyList(),
    val readBy: List<String> = emptyList(),
    val starredBy: List<String> = emptyList(),
    val isEdited: Boolean = false,
    val isDeleted: Boolean = false,
    val expiresAtMillis: Long? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    fun receiptFor(currentUid: String, otherMemberIds: List<String>): ReceiptStatus {
        if (senderId != currentUid) return ReceiptStatus.READ
        if (otherMemberIds.isEmpty()) return ReceiptStatus.SENT
        if (otherMemberIds.all { it in readBy }) return ReceiptStatus.READ
        if (otherMemberIds.any { it in deliveredTo } || deliveredTo.size > 1) return ReceiptStatus.DELIVERED
        return ReceiptStatus.SENT
    }
}

data class StatusUpdate(
    val id: String = "",
    val ownerId: String = "",
    val ownerName: String = "",
    val ownerPin: String = "",
    val text: String = "",
    val moodEmoji: String = "✨",
    val accentHex: String = "#0F766E",
    val visibleTo: List<String> = emptyList(),
    val likedBy: List<String> = emptyList(),
    val createdAtMillis: Long = System.currentTimeMillis(),
    val expiresAtMillis: Long = System.currentTimeMillis() + 86_400_000L
)

data class CallLog(
    val id: String = "",
    val callerId: String = "",
    val calleeIds: List<String> = emptyList(),
    val participantIds: List<String> = emptyList(),
    val peerName: String = "",
    val peerPin: String = "",
    val peerAccentHex: String = "#0F766E",
    val callType: CallType = CallType.AUDIO,
    val status: CallStatus = CallStatus.ENDED,
    val durationSeconds: Long = 0L,
    val answeredAtMillis: Long? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

enum class CallSignalType { OFFER, ANSWER, ICE }

data class CallSignal(
    val id: String = "",
    val senderId: String = "",
    val type: CallSignalType = CallSignalType.ICE,
    val sdp: String? = null,
    val candidate: String? = null,
    val sdpMid: String? = null,
    val sdpMLineIndex: Int? = null,
    val createdAtMillis: Long = 0L
)

data class LinkPreview(
    val url: String,
    val domain: String,
    val title: String,
    val subtitle: String
)

data class ThemeSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val useDynamicColor: Boolean = false,
    val useAmoledBlack: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val readReceiptsEnabled: Boolean = true,
    val typingIndicatorsEnabled: Boolean = true,
    val defaultDisappearingSeconds: Long = 0L
)
