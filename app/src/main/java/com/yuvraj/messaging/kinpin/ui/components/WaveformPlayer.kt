package com.yuvraj.messaging.kinpin.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

@Composable
fun VoiceWaveformBubble(
    durationMs: Long,
    waveform: List<Float>,
    isOutgoing: Boolean,
    modifier: Modifier = Modifier
) {
    var isPlaying by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }

    val bars = remember(waveform) {
        if (waveform.isNotEmpty()) waveform
        else listOf(0.28f, 0.55f, 0.85f, 0.42f, 0.92f, 0.65f, 0.35f, 0.78f, 0.95f, 0.5f, 0.68f, 0.32f, 0.8f, 0.62f, 0.4f, 0.72f, 0.45f, 0.25f)
    }

    LaunchedEffect(isPlaying) {
        if (isPlaying) {
            val stepMs = 60L
            val totalMs = durationMs.coerceAtLeast(3000L)
            while (isPlaying && progress < 1f) {
                delay(stepMs)
                progress = (progress + stepMs.toFloat() / totalMs).coerceAtMost(1f)
            }
            if (progress >= 1f) {
                isPlaying = false
                progress = 0f
            }
        }
    }

    val activeColor = if (isOutgoing) Color.White else MaterialTheme.colorScheme.primary
    val inactiveColor = activeColor.copy(alpha = 0.34f)
    val buttonBg = if (isOutgoing) Color.White.copy(alpha = 0.22f) else MaterialTheme.colorScheme.secondaryContainer
    val buttonTint = if (isOutgoing) Color.White else MaterialTheme.colorScheme.onSecondaryContainer

    Row(
        modifier = modifier.width(220.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(buttonBg)
                .clickable { isPlaying = !isPlaying },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (isPlaying) "Pause" else "Play",
                tint = buttonTint,
                modifier = Modifier.size(22.dp)
            )
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            progress = (offset.x / size.width).coerceIn(0f, 1f)
                        }
                    }
            ) {
                val barCount = bars.size
                val gap = 3.dp.toPx()
                val barWidth = ((size.width - gap * (barCount - 1)) / barCount).coerceAtLeast(2f)
                bars.forEachIndexed { idx, amp ->
                    val frac = idx.toFloat() / barCount.coerceAtLeast(1)
                    val h = (size.height * amp.coerceIn(0.18f, 1f))
                    val x = idx * (barWidth + gap)
                    val y = (size.height - h) / 2f
                    drawRoundRect(
                        color = if (frac <= progress) activeColor else inactiveColor,
                        topLeft = Offset(x, y),
                        size = Size(barWidth, h),
                        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                    )
                }
            }
            val shownSec: Long = if (isPlaying || progress > 0f) {
                ((durationMs * progress) / 1000f).toLong()
            } else {
                durationMs / 1000L
            }
            Text(
                text = formatDuration(shownSec.coerceAtLeast(1L)),
                style = MaterialTheme.typography.labelSmall,
                color = activeColor.copy(alpha = 0.78f)
            )
        }
    }
}

@Composable
fun LiveRecordingWaveform(
    color: Color = MaterialTheme.colorScheme.error,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "recWave")
    val seeds = remember { listOf(0.4f, 0.9f, 0.6f, 1f, 0.5f, 0.85f, 0.35f, 0.75f, 0.95f, 0.45f) }
    Row(
        modifier = modifier.height(24.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        seeds.forEachIndexed { index, target ->
            val animState = transition.animateFloat(
                initialValue = 0.25f,
                targetValue = target,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 360 + index * 35, easing = LinearEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "bar$index"
            )
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(22.dp)
                    .graphicsLayer { scaleY = animState.value }
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}
