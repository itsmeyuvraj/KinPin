package com.yuvraj.messaging.kinpin.notifications

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Sends authenticated push-trigger requests to the KinPin Cloud Run relay.
 * Zero server secrets live in the APK: each call attaches the signed-in user's
 * short-lived Firebase Auth ID token, and the relay verifies membership in Firestore.
 */
object PushRelayClient {
    private const val ENDPOINT = "https://kinpin-push-relay-128837262198.asia-southeast1.run.app/v1/push"
    private const val TAG = "KinPinPush"

    suspend fun sendPush(
        auth: FirebaseAuth,
        type: String,
        recipientUid: String,
        chatId: String = "",
        callId: String = "",
        requestId: String = "",
        body: String = "",
        isVideo: Boolean = false
    ) {
        if (recipientUid.isBlank()) return
        val user = auth.currentUser ?: return
        if (recipientUid == user.uid) return

        withContext(Dispatchers.IO) {
            runCatching {
                val tokenResult = user.getIdToken(false).await()
                val idToken = tokenResult.token ?: return@runCatching

                val payload = JSONObject().apply {
                    put("type", type)
                    put("recipientUid", recipientUid)
                    if (chatId.isNotBlank()) put("chatId", chatId)
                    if (callId.isNotBlank()) put("callId", callId)
                    if (requestId.isNotBlank()) put("requestId", requestId)
                    if (body.isNotBlank()) put("body", body.take(200))
                    if (isVideo) put("isVideo", true)
                }.toString()

                val conn = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 8000
                    readTimeout = 8000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    setRequestProperty("Authorization", "Bearer $idToken")
                }

                conn.outputStream.use { os ->
                    os.write(payload.toByteArray(Charsets.UTF_8))
                }

                val code = conn.responseCode
                if (code !in 200..299) {
                    Log.w(TAG, "Push relay HTTP $code for type=$type")
                }
                conn.disconnect()
            }.onFailure { err ->
                Log.w(TAG, "Push relay call skipped: ${err.message}")
            }
        }
    }
}
