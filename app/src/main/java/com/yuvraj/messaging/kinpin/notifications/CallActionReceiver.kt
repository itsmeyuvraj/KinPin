package com.yuvraj.messaging.kinpin.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.yuvraj.messaging.kinpin.domain.model.CallStatus

/**
 * Handles background call notification actions (Decline) without opening the full app UI.
 */
class CallActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val callId = intent.getStringExtra(KinPinNotifier.EXTRA_CALL_ID) ?: return
        val action = intent.getStringExtra(KinPinNotifier.EXTRA_CALL_ACTION) ?: return

        KinPinNotifier.cancelCallNotification(context, callId)
        if (action != KinPinNotifier.CALL_ACTION_DECLINE) return

        val pendingResult = goAsync()
        runCatching {
            val app = FirebaseApp.getInstance()
            val auth = FirebaseAuth.getInstance(app)
            if (auth.currentUser == null) {
                pendingResult.finish()
                return
            }
            val db = FirebaseFirestore.getInstance(app, "kinpin-db")
            db.collection("call_logs").document(callId)
                .update(
                    mapOf(
                        "status" to CallStatus.DECLINED.name,
                        "durationSeconds" to 0L,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .addOnCompleteListener { pendingResult.finish() }
        }.onFailure {
            pendingResult.finish()
        }
    }
}
