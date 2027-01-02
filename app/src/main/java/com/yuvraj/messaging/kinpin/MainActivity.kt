package com.yuvraj.messaging.kinpin

import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.yuvraj.messaging.kinpin.R
import com.yuvraj.messaging.kinpin.notifications.KinPinNotifier
import com.yuvraj.messaging.kinpin.ui.navigation.KinPinApp
import com.yuvraj.messaging.kinpin.ui.state.KinPinViewModel
import com.yuvraj.messaging.kinpin.ui.state.NotificationTarget
import com.yuvraj.messaging.kinpin.ui.theme.KinPinTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: KinPinViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        handleNotificationIntent(intent)

        setContent {
            val themeSettings = viewModel.themeSettings.collectAsStateWithLifecycle().value
            val activeCall = viewModel.activeCall.collectAsStateWithLifecycle().value
            androidx.compose.runtime.LaunchedEffect(activeCall != null) {
                val show = activeCall != null
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O_MR1) {
                    setShowWhenLocked(show)
                    setTurnScreenOn(show)
                } else {
                    @Suppress("DEPRECATION")
                    if (show) {
                        window.addFlags(
                            android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                                android.view.WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                        )
                    } else {
                        window.clearFlags(
                            android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                                android.view.WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                        )
                    }
                }
            }
            KinPinTheme(settings = themeSettings) {
                KinPinApp(
                    viewModel = viewModel,
                    onGoogleSignInClick = { launchGoogleSignIn() }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        viewModel.setAppForeground(true)
    }

    override fun onStop() {
        viewModel.setAppForeground(false)
        super.onStop()
    }

    private fun handleNotificationIntent(intent: Intent?) {
        if (intent == null) return
        val callId = intent.getStringExtra(KinPinNotifier.EXTRA_CALL_ID)
        val callAction = intent.getStringExtra(KinPinNotifier.EXTRA_CALL_ACTION)
        if (!callId.isNullOrBlank()) {
            viewModel.handleIncomingCallIntent(
                callId = callId,
                autoAnswer = callAction == KinPinNotifier.CALL_ACTION_ANSWER
            )
            intent.removeExtra(KinPinNotifier.EXTRA_CALL_ID)
            intent.removeExtra(KinPinNotifier.EXTRA_CALL_ACTION)
        }
        val chatId = intent.getStringExtra(KinPinNotifier.EXTRA_CHAT_ID)
        val tab = intent.getStringExtra(KinPinNotifier.EXTRA_TAB)
        val openSettings = intent.getBooleanExtra(KinPinNotifier.EXTRA_OPEN_SETTINGS, false)
        if (!chatId.isNullOrBlank() || !tab.isNullOrBlank() || openSettings) {
            viewModel.setNotificationTarget(
                NotificationTarget(chatId = chatId, tab = tab, openSettings = openSettings)
            )
            intent.removeExtra(KinPinNotifier.EXTRA_CHAT_ID)
            intent.removeExtra(KinPinNotifier.EXTRA_TAB)
            intent.removeExtra(KinPinNotifier.EXTRA_OPEN_SETTINGS)
        }
    }

    private fun launchGoogleSignIn() {
        val webClientId = getString(R.string.default_web_client_id_override)
        val credentialManager = CredentialManager.create(this)
        val signInOption = GetSignInWithGoogleOption.Builder(webClientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        lifecycleScope.launch {
            viewModel.reportAuthError("")
            try {
                val result = credentialManager.getCredential(this@MainActivity, request)
                val credential = result.credential
                if (credential is CustomCredential &&
                    credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                ) {
                    val googleToken = GoogleIdTokenCredential.createFrom(credential.data)
                    viewModel.signInWithGoogleIdToken(googleToken.idToken)
                } else {
                    viewModel.reportAuthError("Could not complete sign-in. Please try again.")
                }
            } catch (err: GetCredentialCancellationException) {
                Log.w(TAG, "Sign-in canceled: ${err.type} ${err.errorMessage}", err)
            } catch (err: NoCredentialException) {
                Log.w(TAG, "No Google account available: ${err.errorMessage}", err)
                viewModel.reportAuthError("No Google account found on this device.")
            } catch (err: GetCredentialException) {
                Log.e(TAG, "Credential error: ${err.type} ${err.errorMessage}", err)
                viewModel.reportAuthError("Couldn't sign in right now. Please try again.")
            } catch (err: Throwable) {
                Log.e(TAG, "Unexpected sign-in error", err)
                viewModel.reportAuthError("Couldn't sign in right now. Please try again.")
            }
        }
    }

    companion object {
        private const val TAG = "KinPinAuth"
    }
}
