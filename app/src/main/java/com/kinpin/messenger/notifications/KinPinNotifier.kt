package com.kinpin.messenger.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.media.AudioAttributes
import android.media.RingtoneManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.content.ContextCompat
import com.kinpin.messenger.MainActivity
import com.kinpin.messenger.R
import com.kinpin.messenger.domain.pin.PinGenerator

/**
 * Native Android notification manager covering every major KinPin event:
 * - New messages (text, voice, photo, video, file)
 * - Reactions on your messages
 * - PING!!! alerts (distinct double-burst vibration)
 * - Incoming PIN / message requests & accepted requests
 * - Incoming calls (CallStyle with full-screen intent + Answer/Decline actions)
 * - 24-hour status updates from friends
 * - App update available
 */
object KinPinNotifier {
    const val CHANNEL_MESSAGES = "kinpin_messages"
    const val CHANNEL_PINGS = "kinpin_pings"
    const val CHANNEL_REQUESTS = "kinpin_requests"
    const val CHANNEL_CALLS = "kinpin_calls_v2"
    const val CHANNEL_UPDATES = "kinpin_updates"

    const val EXTRA_CHAT_ID = "open_chat_id"
    const val EXTRA_TAB = "open_tab"
    const val EXTRA_OPEN_SETTINGS = "open_settings"
    const val EXTRA_CALL_ID = "call_id"
    const val EXTRA_CALL_ACTION = "call_action"
    const val CALL_ACTION_ANSWER = "ANSWER"
    const val CALL_ACTION_DECLINE = "DECLINE"

    private const val SIGNAL_BLUE = 0xFF2C6BED.toInt()
    private const val PING_RED = 0xFFE53935.toInt()

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val messages = NotificationChannel(
            CHANNEL_MESSAGES,
            "Messages",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "New messages and reactions"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 120, 80, 120)
        }

        val pings = NotificationChannel(
            CHANNEL_PINGS,
            "PING Alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Urgent BBM-style PING alerts"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 200, 90, 200, 90, 300)
        }

        val requests = NotificationChannel(
            CHANNEL_REQUESTS,
            "PIN & Message Requests",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "New friend requests and accepted invites"
            enableVibration(true)
        }

        val ringtoneUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        val ringtoneAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val calls = NotificationChannel(
            CHANNEL_CALLS,
            "Incoming Calls",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Full-screen incoming voice and video calls"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 600, 900, 600, 900)
            setSound(ringtoneUri, ringtoneAttrs)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
        }

        val updates = NotificationChannel(
            CHANNEL_UPDATES,
            "Status Notes & App Updates",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Friend status notes and new KinPin releases"
        }

        manager.createNotificationChannels(listOf(messages, pings, requests, calls, updates))
    }

    private fun canNotify(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                return false
            }
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    private fun buildPendingIntent(
        context: Context,
        requestCode: Int,
        chatId: String? = null,
        tab: String? = null,
        openSettings: Boolean = false
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (!chatId.isNullOrBlank()) putExtra(EXTRA_CHAT_ID, chatId)
            if (!tab.isNullOrBlank()) putExtra(EXTRA_TAB, tab)
            if (openSettings) putExtra(EXTRA_OPEN_SETTINGS, true)
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getActivity(context, requestCode, intent, flags)
    }

    private fun post(context: Context, id: Int, builder: NotificationCompat.Builder) {
        if (!canNotify(context)) return
        runCatching {
            NotificationManagerCompat.from(context).notify(id, builder.build())
        }
    }

    fun notifyMessage(context: Context, chatId: String, senderName: String, preview: String) {
        val notifId = ("msg:$chatId").hashCode()
        val builder = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(R.drawable.ic_stat_kinpin)
            .setColor(SIGNAL_BLUE)
            .setContentTitle(senderName.ifBlank { "New message" })
            .setContentText(preview.ifBlank { "Sent you a message" })
            .setStyle(NotificationCompat.BigTextStyle().bigText(preview))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setContentIntent(buildPendingIntent(context, notifId, chatId = chatId))
        post(context, notifId, builder)
    }

    fun notifyPing(context: Context, chatId: String, senderName: String) {
        val notifId = ("ping:$chatId").hashCode()
        val builder = NotificationCompat.Builder(context, CHANNEL_PINGS)
            .setSmallIcon(R.drawable.ic_stat_kinpin)
            .setColor(PING_RED)
            .setContentTitle("PING!!! from ${senderName.ifBlank { "a friend" }}")
            .setContentText("Tap to open the chat")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setVibrate(longArrayOf(0, 200, 90, 200, 90, 300))
            .setAutoCancel(true)
            .setContentIntent(buildPendingIntent(context, notifId, chatId = chatId))
        post(context, notifId, builder)
    }

    fun notifyReaction(context: Context, chatId: String, reactorName: String, emoji: String, messagePreview: String) {
        val notifId = ("react:$chatId").hashCode()
        val title = "$reactorName reacted $emoji"
        val body = if (messagePreview.isNotBlank()) "to \"$messagePreview\"" else "to your message"
        val builder = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(R.drawable.ic_stat_kinpin)
            .setColor(SIGNAL_BLUE)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setContentIntent(buildPendingIntent(context, notifId, chatId = chatId))
        post(context, notifId, builder)
    }

    fun notifyPinRequest(context: Context, requestId: String, fromName: String, fromPin: String, note: String) {
        val notifId = ("req:$requestId").hashCode()
        val formattedPin = PinGenerator.format(fromPin)
        val body = note.ifBlank { "PIN $formattedPin sent you a message request" }
        val builder = NotificationCompat.Builder(context, CHANNEL_REQUESTS)
            .setSmallIcon(R.drawable.ic_stat_kinpin)
            .setColor(SIGNAL_BLUE)
            .setContentTitle("$fromName added your PIN")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
            .setAutoCancel(true)
            .setContentIntent(buildPendingIntent(context, notifId, tab = "PINS"))
        post(context, notifId, builder)
    }

    fun notifyRequestAccepted(context: Context, requestId: String, peerName: String) {
        val notifId = ("acc:$requestId").hashCode()
        val builder = NotificationCompat.Builder(context, CHANNEL_REQUESTS)
            .setSmallIcon(R.drawable.ic_stat_kinpin)
            .setColor(SIGNAL_BLUE)
            .setContentTitle("$peerName accepted your request")
            .setContentText("You can now call and see updates from each other.")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(buildPendingIntent(context, notifId, chatId = requestId))
        post(context, notifId, builder)
    }

    fun canUseFullScreenIntent(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return true
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
        return manager.canUseFullScreenIntent()
    }

    fun notifyIncomingCall(context: Context, callId: String, peerName: String, isVideo: Boolean) {
        if (!canNotify(context)) return
        val notifId = ("call:$callId").hashCode()
        val displayName = peerName.ifBlank { "KinPin Contact" }
        val kind = if (isVideo) "video" else "voice"
        val piFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

        val fullScreenIntent = PendingIntent.getActivity(
            context,
            notifId,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
                putExtra(EXTRA_TAB, "CALLS")
                putExtra(EXTRA_CALL_ID, callId)
            },
            piFlags
        )

        val answerIntent = PendingIntent.getActivity(
            context,
            notifId + 1,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
                putExtra(EXTRA_CALL_ID, callId)
                putExtra(EXTRA_CALL_ACTION, CALL_ACTION_ANSWER)
            },
            piFlags
        )

        val declineIntent = PendingIntent.getBroadcast(
            context,
            notifId + 2,
            Intent(context, CallActionReceiver::class.java).apply {
                putExtra(EXTRA_CALL_ID, callId)
                putExtra(EXTRA_CALL_ACTION, CALL_ACTION_DECLINE)
            },
            piFlags
        )

        val caller = Person.Builder().setName(displayName).setImportant(true).build()
        val builder = NotificationCompat.Builder(context, CHANNEL_CALLS)
            .setSmallIcon(R.drawable.ic_stat_kinpin)
            .setColor(SIGNAL_BLUE)
            .setContentTitle(displayName)
            .setContentText("Incoming $kind call")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setStyle(
                NotificationCompat.CallStyle.forIncomingCall(caller, declineIntent, answerIntent)
                    .setIsVideo(isVideo)
            )
            .setVibrate(longArrayOf(0, 600, 900, 600, 900))
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(fullScreenIntent)
            .setFullScreenIntent(fullScreenIntent, true)

        val notification = builder.build().apply {
            flags = flags or android.app.Notification.FLAG_INSISTENT
        }
        runCatching {
            NotificationManagerCompat.from(context).notify(notifId, notification)
        }
    }

    fun cancelCallNotification(context: Context, callId: String) {
        if (callId.isBlank()) return
        val notifId = ("call:$callId").hashCode()
        runCatching {
            NotificationManagerCompat.from(context).cancel(notifId)
        }
    }

    fun notifyStatusUpdate(context: Context, updateId: String, ownerName: String, emoji: String, text: String) {
        val notifId = ("status:$updateId").hashCode()
        val builder = NotificationCompat.Builder(context, CHANNEL_UPDATES)
            .setSmallIcon(R.drawable.ic_stat_kinpin)
            .setColor(SIGNAL_BLUE)
            .setContentTitle("$ownerName posted an update $emoji")
            .setContentText(text.take(120))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(buildPendingIntent(context, notifId, tab = "UPDATES"))
        post(context, notifId, builder)
    }

    fun notifyAppUpdateAvailable(context: Context, versionName: String) {
        val notifId = "app_update:$versionName".hashCode()
        val builder = NotificationCompat.Builder(context, CHANNEL_UPDATES)
            .setSmallIcon(R.drawable.ic_stat_kinpin)
            .setColor(SIGNAL_BLUE)
            .setContentTitle("KinPin v$versionName is available")
            .setContentText("Tap to open Settings and update.")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(buildPendingIntent(context, notifId, openSettings = true))
        post(context, notifId, builder)
    }

    fun cancelChatNotification(context: Context, chatId: String) {
        val mgr = NotificationManagerCompat.from(context)
        mgr.cancel(("msg:$chatId").hashCode())
        mgr.cancel(("ping:$chatId").hashCode())
        mgr.cancel(("react:$chatId").hashCode())
    }
}
