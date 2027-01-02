package com.yuvraj.messaging.kinpin.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yuvraj.messaging.kinpin.domain.model.PresenceStatus
import com.yuvraj.messaging.kinpin.ui.theme.KinPinAwayAmber
import com.yuvraj.messaging.kinpin.ui.theme.KinPinOnlineGreen
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun parseHexColor(hex: String, fallback: Color = Color(0xFF3F3F46)): Color {
    return runCatching {
        Color(android.graphics.Color.parseColor(hex))
    }.getOrDefault(fallback)
}

fun initialsOf(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    return when {
        parts.isEmpty() -> "KP"
        parts.size == 1 -> parts[0].take(2).uppercase()
        else -> "${parts.first().first()}${parts.last().first()}".uppercase()
    }
}

fun formatClockTime(millis: Long): String {
    return SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(millis))
}

fun formatRelativeTime(millis: Long): String {
    val diff = System.currentTimeMillis() - millis
    val mins = diff / 60_000L
    val hours = diff / 3_600_000L
    val days = diff / 86_400_000L
    return when {
        mins < 1 -> "now"
        mins < 60 -> "${mins}m"
        hours < 24 -> "${hours}h"
        days == 1L -> "Yesterday"
        days < 7 -> SimpleDateFormat("EEE", Locale.getDefault()).format(Date(millis))
        else -> SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(millis))
    }
}

fun formatDuration(seconds: Long): String {
    val m = seconds / 60
    val s = seconds % 60
    return "%d:%02d".format(m, s)
}

@Composable
fun KinAvatar(
    name: String,
    accentHex: String = "#3F3F46",
    size: Dp = 48.dp,
    presence: PresenceStatus? = null,
    showStatusRing: Boolean = false,
    emojiBadge: String? = null,
    modifier: Modifier = Modifier
) {
    // Calm muted flat avatar (no electric gradients or neon sweep rings)
    val baseColor = remember(accentHex) {
        parseHexColor(accentHex).let { c ->
            Color(
                red = (c.red * 0.65f + 0.14f).coerceIn(0f, 1f),
                green = (c.green * 0.65f + 0.14f).coerceIn(0f, 1f),
                blue = (c.blue * 0.65f + 0.16f).coerceIn(0f, 1f),
                alpha = 1f
            )
        }
    }
    val initials = remember(name) { initialsOf(name) }

    Box(
        modifier = modifier.size(size + if (showStatusRing) 6.dp else 0.dp),
        contentAlignment = Alignment.Center
    ) {
        if (showStatusRing) {
            Box(
                modifier = Modifier
                    .size(size + 6.dp)
                    .clip(CircleShape)
                    .border(
                        width = 1.5.dp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                        shape = CircleShape
                    )
            )
        }

        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(baseColor),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = initials,
                color = Color.White.copy(alpha = 0.94f),
                fontWeight = FontWeight.SemiBold,
                fontSize = (size.value * 0.34f).sp
            )
        }

        if (presence != null && presence != PresenceStatus.OFFLINE) {
            val dotColor = if (presence == PresenceStatus.ONLINE) KinPinOnlineGreen else KinPinAwayAmber
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size((size.value * 0.28f).coerceIn(10f, 15f).dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.background)
                    .border(2.dp, Color.Transparent, CircleShape)
            ) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clip(CircleShape)
                        .background(dotColor)
                )
            }
        } else if (!emojiBadge.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .border(1.dp, MaterialTheme.colorScheme.background, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(text = emojiBadge, fontSize = 10.sp)
            }
        }
    }
}

@Composable
fun TypingDotsIndicator(
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "typing")
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(3) { index ->
            val scaleState = transition.animateFloat(
                initialValue = 0.6f,
                targetValue = 1.0f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 480, delayMillis = index * 140, easing = LinearEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "dot$index"
            )
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .graphicsLayer {
                        val s = scaleState.value
                        scaleX = s
                        scaleY = s
                        alpha = 0.45f + 0.55f * ((s - 0.6f) / 0.4f)
                    }
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}
