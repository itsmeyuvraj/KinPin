package com.kinpin.messenger.ui.screens

import android.content.Context
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.kinpin.messenger.call.WebRtcCallEngine
import com.kinpin.messenger.domain.model.CallStatus
import com.kinpin.messenger.domain.model.CallType
import com.kinpin.messenger.ui.components.KinAvatar
import com.kinpin.messenger.ui.components.formatDuration
import com.kinpin.messenger.ui.theme.KinPinOnlineGreen
import com.kinpin.messenger.ui.theme.KinPinPingRed
import kotlinx.coroutines.delay
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer

@Composable
fun CallActiveScreen(
    peerName: String,
    peerAccentHex: String,
    callType: CallType,
    isIncoming: Boolean,
    status: CallStatus,
    audioStateLabel: String,
    webRtcEngine: WebRtcCallEngine?,
    onAnswerCall: () -> Unit,
    onDeclineCall: () -> Unit,
    onEndCall: (durationSeconds: Long) -> Unit,
    onToggleMute: (Boolean) -> Unit,
    onToggleSpeaker: (Boolean) -> Unit,
    onToggleVideo: (Boolean) -> Unit,
    onSwitchCamera: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    var muted by remember { mutableStateOf(false) }
    var speakerOn by remember { mutableStateOf(callType == CallType.VIDEO) }
    var videoEnabled by remember { mutableStateOf(callType == CallType.VIDEO) }
    val connected = status == CallStatus.ACTIVE
    var seconds by remember { mutableLongStateOf(0L) }

    // Keep the screen on while ringing or in an active call.
    DisposableEffect(view) {
        val previous = view.keepScreenOn
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = previous }
    }

    LaunchedEffect(connected) {
        seconds = 0L
        if (connected) {
            while (true) {
                delay(1000L)
                seconds++
            }
        }
    }

    // Play default ringtone + vibration while an incoming call is ringing.
    DisposableEffect(isIncoming, status) {
        var ringtone: Ringtone? = null
        var vibrator: Vibrator? = null
        if (isIncoming && status == CallStatus.RINGING) {
            runCatching {
                val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                ringtone = RingtoneManager.getRingtone(context, uri)?.also { it.play() }
            }
            runCatching {
                vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                }
                val pattern = longArrayOf(0, 600, 900)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator?.vibrate(pattern, 0)
                }
            }
        }
        onDispose {
            runCatching { ringtone?.stop() }
            runCatching { vibrator?.cancel() }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0A0A0C))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
    ) {
        // Full-screen remote video layer when on an active video call
        if (callType == CallType.VIDEO && connected && webRtcEngine != null) {
            var remoteView by remember(webRtcEngine) { mutableStateOf<SurfaceViewRenderer?>(null) }
            DisposableEffect(webRtcEngine) {
                onDispose {
                    webRtcEngine.attachRemoteRenderer(null)
                    runCatching { remoteView?.release() }
                    remoteView = null
                }
            }
            AndroidView(
                factory = { ctx ->
                    SurfaceViewRenderer(ctx).apply {
                        init(webRtcEngine.eglBase.eglBaseContext, null)
                        setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                        setEnableHardwareScaler(true)
                        remoteView = this
                        webRtcEngine.attachRemoteRenderer(this)
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
            // Subtle dark scrim so controls & timer remain readable over live video
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.28f))
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.systemBars)
                .padding(24.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xCC18181B),
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.Lock, null, tint = Color(0xFFA1A1AA), modifier = Modifier.size(13.dp))
                    Text(
                        text = if (callType == CallType.VIDEO) "Video call" else "Voice call",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFE4E4E7)
                    )
                }
            }

            // Local camera PiP preview on active video calls
            if (callType == CallType.VIDEO && connected && videoEnabled && webRtcEngine != null) {
                var localView by remember(webRtcEngine) { mutableStateOf<SurfaceViewRenderer?>(null) }
                DisposableEffect(webRtcEngine) {
                    onDispose {
                        webRtcEngine.attachLocalRenderer(null)
                        runCatching { localView?.release() }
                        localView = null
                    }
                }
                AndroidView(
                    factory = { ctx ->
                        SurfaceViewRenderer(ctx).apply {
                            init(webRtcEngine.eglBase.eglBaseContext, null)
                            setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                            setMirror(true)
                            setZOrderMediaOverlay(true)
                            localView = this
                            webRtcEngine.attachLocalRenderer(this)
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 48.dp)
                        .size(width = 104.dp, height = 148.dp)
                        .clip(RoundedCornerShape(16.dp))
                )
            }

            Column(
                modifier = Modifier.align(
                    if (callType == CallType.VIDEO && connected) Alignment.TopStart else Alignment.Center
                ).let { m ->
                    if (callType == CallType.VIDEO && connected) m.padding(top = 56.dp) else m
                },
                horizontalAlignment = if (callType == CallType.VIDEO && connected) Alignment.Start else Alignment.CenterHorizontally
            ) {
                if (!(callType == CallType.VIDEO && connected)) {
                    Box(contentAlignment = Alignment.Center) {
                        if (!connected) {
                            val pulse = rememberInfiniteTransition(label = "callPulse")
                            val ringScaleState = pulse.animateFloat(
                                initialValue = 1f,
                                targetValue = 1.28f,
                                animationSpec = infiniteRepeatable(tween(1400, easing = EaseInOutSine), RepeatMode.Reverse),
                                label = "r1"
                            )
                            Box(
                                modifier = Modifier
                                    .size(124.dp)
                                    .graphicsLayer {
                                        val s = ringScaleState.value
                                        scaleX = s
                                        scaleY = s
                                    }
                                    .clip(CircleShape)
                                    .background(
                                        (if (isIncoming) KinPinOnlineGreen else Color.White).copy(alpha = 0.14f)
                                    )
                            )
                        }
                        KinAvatar(name = peerName, accentHex = peerAccentHex, size = 108.dp)
                    }
                    Spacer(Modifier.height(24.dp))
                }
                Text(
                    text = peerName,
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = when {
                        connected -> formatDuration(seconds)
                        isIncoming -> if (callType == CallType.VIDEO) "Incoming video call…" else "Incoming voice call…"
                        else -> "Ringing…"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = Color(0xFFE4E4E7)
                )
                if (connected && audioStateLabel.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = audioStateLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFFA1A1AA)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                if (isIncoming && !connected) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(68.dp)
                                    .clip(CircleShape)
                                    .background(KinPinPingRed)
                                    .clickable { onDeclineCall() },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CallEnd,
                                    contentDescription = "Decline call",
                                    tint = Color.White,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                            Text("Decline", style = MaterialTheme.typography.labelMedium, color = Color(0xFFE4E4E7))
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(68.dp)
                                    .clip(CircleShape)
                                    .background(KinPinOnlineGreen)
                                    .clickable { onAnswerCall() },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (callType == CallType.VIDEO) Icons.Rounded.Videocam else Icons.Rounded.Call,
                                    contentDescription = "Answer call",
                                    tint = Color.White,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                            Text("Answer", style = MaterialTheme.typography.labelMedium, color = Color(0xFFE4E4E7))
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        CallControlCircle(
                            icon = if (muted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                            label = if (muted) "Unmute" else "Mute",
                            active = muted,
                            onClick = {
                                muted = !muted
                                onToggleMute(muted)
                            }
                        )
                        CallControlCircle(
                            icon = Icons.AutoMirrored.Rounded.VolumeUp,
                            label = "Speaker",
                            active = speakerOn,
                            onClick = {
                                speakerOn = !speakerOn
                                onToggleSpeaker(speakerOn)
                            }
                        )
                        CallControlCircle(
                            icon = if (videoEnabled) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                            label = "Video",
                            active = videoEnabled,
                            onClick = {
                                videoEnabled = !videoEnabled
                                onToggleVideo(videoEnabled)
                            }
                        )
                        CallControlCircle(
                            icon = Icons.Rounded.Cameraswitch,
                            label = "Flip",
                            active = false,
                            onClick = onSwitchCamera
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(KinPinPingRed)
                            .clickable { onEndCall(seconds) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CallEnd,
                            contentDescription = "End call",
                            tint = Color.White,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CallControlCircle(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(if (active) Color.White else Color(0xCC1F1F23))
                .clickable { onClick() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) Color.Black else Color.White,
                modifier = Modifier.size(22.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFFE4E4E7)
        )
    }
}
