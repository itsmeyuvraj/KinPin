package com.yuvraj.messaging.kinpin.notifications

import android.content.Context
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import java.util.UUID

/**
 * Receives high-priority Firebase Cloud Messaging (FCM) data pushes even when KinPin
 * is closed, swiped away, or the screen is locked.
 */
class KinPinMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        savePendingToken(applicationContext, token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val prefs = applicationContext.getSharedPreferences("kinpin_settings", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("notifications_enabled", true)) return

        val data = message.data
        val type = data["type"].orEmpty().uppercase()
        val senderName = data["senderName"].orEmpty().ifBlank { "KinPin Contact" }
        val senderPin = data["senderPin"].orEmpty()
        val chatId = data["chatId"].orEmpty()
        val callId = data["callId"].orEmpty()
        val requestId = data["requestId"].orEmpty()
        val body = data["body"].orEmpty()
        val isVideo = data["isVideo"] == "true"

        when (type) {
            "CALL" -> {
                if (callId.isNotBlank()) {
                    KinPinNotifier.notifyIncomingCall(
                        context = applicationContext,
                        callId = callId,
                        peerName = senderName,
                        isVideo = isVideo
                    )
                }
            }
            "CALL_END" -> {
                if (callId.isNotBlank()) {
                    KinPinNotifier.cancelCallNotification(applicationContext, callId)
                }
            }
            "PING" -> {
                if (chatId.isNotBlank() && !isViewingChat(chatId)) {
                    KinPinNotifier.notifyPing(applicationContext, chatId, senderName)
                }
            }
            "MESSAGE" -> {
                if (chatId.isNotBlank() && !isViewingChat(chatId)) {
                    KinPinNotifier.notifyMessage(
                        context = applicationContext,
                        chatId = chatId,
                        senderName = senderName,
                        preview = body.ifBlank { "Sent you a message" }
                    )
                }
            }
            "REQUEST" -> {
                if (requestId.isNotBlank()) {
                    KinPinNotifier.notifyPinRequest(
                        context = applicationContext,
                        requestId = requestId,
                        fromName = senderName,
                        fromPin = senderPin,
                        note = body
                    )
                }
            }
            "REQUEST_ACCEPTED" -> {
                if (requestId.isNotBlank()) {
                    KinPinNotifier.notifyRequestAccepted(
                        context = applicationContext,
                        requestId = requestId,
                        peerName = senderName
                    )
                }
            }
        }
    }

    private fun isViewingChat(chatId: String): Boolean {
        return isAppInForeground && activeChatId == chatId
    }

    companion object {
        @Volatile
        var isAppInForeground: Boolean = false

        @Volatile
        var activeChatId: String? = null

        private const val PREFS = "kinpin_fcm"
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_TOKEN = "pending_token"

        fun getOrCreateDeviceId(context: Context): String {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val existing = prefs.getString(KEY_DEVICE_ID, null)
            if (!existing.isNullOrBlank() && existing.length in 8..64) {
                return existing
            }
            val created = "and_" + UUID.randomUUID().toString().replace("-", "").take(24)
            prefs.edit().putString(KEY_DEVICE_ID, created).apply()
            return created
        }

        fun savePendingToken(context: Context, token: String) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_TOKEN, token)
                .apply()
        }

        fun getPendingToken(context: Context): String? {
            return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_TOKEN, null)
        }
    }
}
