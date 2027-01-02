package com.yuvraj.messaging.kinpin.data

import com.yuvraj.messaging.kinpin.domain.model.CallLog
import com.yuvraj.messaging.kinpin.domain.model.CallType
import com.yuvraj.messaging.kinpin.domain.model.Chat
import com.yuvraj.messaging.kinpin.domain.model.Message
import com.yuvraj.messaging.kinpin.domain.model.MessageType
import com.yuvraj.messaging.kinpin.domain.model.PinRequest
import com.yuvraj.messaging.kinpin.domain.model.StatusUpdate
import com.yuvraj.messaging.kinpin.domain.model.UserProfile
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

interface KinPinRepository {
    val currentUser: StateFlow<UserProfile?>
    val contacts: StateFlow<List<UserProfile>>
    val chats: StateFlow<List<Chat>>
    val messagesByChat: StateFlow<Map<String, List<Message>>>
    val pinRequests: StateFlow<List<PinRequest>>
    val statusUpdates: StateFlow<List<StatusUpdate>>
    val callLogs: StateFlow<List<CallLog>>
    val syncErrors: SharedFlow<String>

    suspend fun start()
    fun stop()

    suspend fun sendPinInvite(rawPin: String, note: String): Result<Chat>
    suspend fun acceptPinRequest(request: PinRequest): Result<Unit>
    suspend fun declinePinRequest(request: PinRequest): Result<Unit>

    suspend fun openOrCreateDirectChat(contact: UserProfile): Result<Chat>

    suspend fun sendTextMessage(chatId: String, text: String, replyTo: Message? = null): Result<Unit>
    suspend fun editMessage(chatId: String, message: Message, newText: String): Result<Unit>
    suspend fun unsendMessage(chatId: String, message: Message): Result<Unit>
    suspend fun sendPing(chatId: String): Result<Unit>
    suspend fun sendVoiceNote(chatId: String, durationMs: Long): Result<Unit>
    suspend fun sendMedia(chatId: String, type: MessageType, fileName: String, fileSizeBytes: Long): Result<Unit>

    suspend fun toggleReaction(chatId: String, message: Message, emoji: String): Result<Unit>
    suspend fun toggleStar(chatId: String, message: Message): Result<Unit>
    suspend fun setPinnedMessage(chatId: String, message: Message?): Result<Unit>
    suspend fun setDisappearingTimer(chatId: String, seconds: Long): Result<Unit>
    suspend fun markChatRead(chatId: String)

    suspend fun postStatusUpdate(text: String, emoji: String, accentHex: String): Result<Unit>
    suspend fun toggleStatusLike(update: StatusUpdate): Result<Unit>
    suspend fun updateProfile(statusText: String, bio: String): Result<Unit>
    suspend fun initiateCall(peerUid: String, callType: CallType): Result<String>
    suspend fun answerCall(callId: String): Result<Unit>
    suspend fun declineCall(callId: String): Result<Unit>
    suspend fun cancelCall(callId: String): Result<Unit>
    suspend fun endCall(callId: String, durationSeconds: Long): Result<Unit>
    suspend fun sendCallOffer(callId: String, sdp: String): Result<Unit>
    suspend fun sendCallAnswer(callId: String, sdp: String): Result<Unit>
    suspend fun sendIceCandidate(callId: String, index: Int, candidate: String, sdpMid: String?, sdpMLineIndex: Int): Result<Unit>
    fun observeCallSignals(callId: String): kotlinx.coroutines.flow.Flow<List<com.yuvraj.messaging.kinpin.domain.model.CallSignal>>
    suspend fun syncFcmToken(deviceId: String, token: String)
    suspend fun removeFcmToken(deviceId: String)

    fun computeSafetyNumber(peer: UserProfile): String
}
