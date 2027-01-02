package com.yuvraj.messaging.kinpin.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yuvraj.messaging.kinpin.domain.link.LinkPreviewExtractor
import com.yuvraj.messaging.kinpin.domain.model.Message
import com.yuvraj.messaging.kinpin.domain.model.MessageType
import com.yuvraj.messaging.kinpin.domain.model.ReceiptStatus
import com.yuvraj.messaging.kinpin.ui.theme.KinPinPingRed
import com.yuvraj.messaging.kinpin.ui.theme.KinPinReadBlue
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun MessageBubbleItem(
    message: Message,
    currentUid: String,
    otherMemberIds: List<String>,
    isGroup: Boolean,
    isHighlighted: Boolean,
    onSwipeReply: (Message) -> Unit,
    onLongPress: (Message) -> Unit,
    onReactionClick: (Message, String) -> Unit,
    onMediaClick: (Message) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val dragOffset = remember { Animatable(0f) }
    val isOutgoing = message.senderId == currentUid
    val isStarred = currentUid in message.starredBy
    val receipt = message.receiptFor(currentUid, otherMemberIds)
    val linkPreview = remember(message.body) {
        if (message.type == MessageType.TEXT && !message.isDeleted) {
            LinkPreviewExtractor.extractFirst(message.body)
        } else null
    }

    if (message.type == MessageType.SYSTEM) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = message.body,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        return
    }

    if (message.type == MessageType.PING) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            contentAlignment = if (isOutgoing) Alignment.CenterEnd else Alignment.CenterStart
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = KinPinPingRed.copy(alpha = if (isOutgoing) 0.22f else 0.16f),
                modifier = Modifier.border(1.2.dp, KinPinPingRed.copy(alpha = 0.65f), RoundedCornerShape(22.dp))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Vibration,
                        contentDescription = null,
                        tint = KinPinPingRed,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "PING!!!",
                        color = KinPinPingRed,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.6.sp,
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = formatClockTime(message.createdAtMillis),
                        style = MaterialTheme.typography.labelSmall,
                        color = KinPinPingRed.copy(alpha = 0.8f)
                    )
                }
            }
        }
        return
    }

    val bubbleShape = if (isOutgoing) {
        RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 4.dp)
    } else {
        RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 4.dp, bottomEnd = 18.dp)
    }

    val bubbleColor = when {
        isHighlighted -> MaterialTheme.colorScheme.secondaryContainer
        isOutgoing -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val contentColor = when {
        isHighlighted -> MaterialTheme.colorScheme.onSecondaryContainer
        isOutgoing -> Color.White
        else -> MaterialTheme.colorScheme.onSurface
    }

    val maxDragPx = 150f
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
    ) {
        // Reply hint icon revealed while swiping right (driven purely on GPU graphicsLayer)
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 6.dp)
                .graphicsLayer {
                    val progress = (dragOffset.value / 90f).coerceIn(0f, 1f)
                    alpha = progress
                    val s = 0.72f + 0.28f * progress
                    scaleX = s
                    scaleY = s
                }
                .size(34.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Reply,
                contentDescription = "Reply",
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(18.dp)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { translationX = dragOffset.value }
                .draggable(
                    orientation = Orientation.Horizontal,
                    state = rememberDraggableState { delta ->
                        val next = (dragOffset.value + delta).coerceIn(0f, maxDragPx)
                        if (dragOffset.value < 95f && next >= 95f) {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        scope.launch { dragOffset.snapTo(next) }
                    },
                    onDragStopped = {
                        if (dragOffset.value >= 95f) {
                            onSwipeReply(message)
                        }
                        scope.launch {
                            dragOffset.animateTo(
                                targetValue = 0f,
                                animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium)
                            )
                        }
                    }
                ),
            horizontalAlignment = if (isOutgoing) Alignment.End else Alignment.Start
        ) {
            Surface(
                shape = bubbleShape,
                color = bubbleColor,
                tonalElevation = if (isOutgoing) 2.dp else 1.dp,
                modifier = Modifier
                    .widthIn(min = 78.dp, max = 300.dp)
                    .clip(bubbleShape)
                    .combinedClickable(
                        onClick = {
                            if (message.type == MessageType.IMAGE || message.type == MessageType.VIDEO) {
                                onMediaClick(message)
                            }
                        },
                        onLongClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onLongPress(message)
                        }
                    )
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (isGroup && !isOutgoing) {
                        Text(
                            text = message.senderName,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    // Reply quote strip
                    if (message.replyToPreview.isNotBlank() && !message.isDeleted) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(contentColor.copy(alpha = 0.08f))
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(26.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = message.replyToPreview,
                                style = MaterialTheme.typography.bodySmall,
                                color = contentColor.copy(alpha = 0.8f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (message.isDeleted) {
                        Text(
                            text = "This message was unsent",
                            style = MaterialTheme.typography.bodyMedium,
                            fontStyle = FontStyle.Italic,
                            color = contentColor.copy(alpha = 0.6f)
                        )
                    } else {
                        when (message.type) {
                            MessageType.VOICE -> {
                                VoiceWaveformBubble(
                                    durationMs = message.mediaDurationMs,
                                    waveform = message.waveform,
                                    isOutgoing = isOutgoing
                                )
                            }
                            MessageType.IMAGE, MessageType.VIDEO -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(164.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                        .clickable { onMediaClick(message) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Icon(
                                            imageVector = if (message.type == MessageType.VIDEO) Icons.Rounded.PlayCircle else Icons.Rounded.Image,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(40.dp)
                                        )
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = message.fileName.ifBlank { if (message.type == MessageType.VIDEO) "Video clip" else "Photo attachment" },
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                if (message.body.isNotBlank()) {
                                    Text(
                                        text = message.body,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = contentColor
                                    )
                                }
                            }
                            MessageType.FILE -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(contentColor.copy(alpha = 0.08f))
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Description,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = message.fileName.ifBlank { "Shared document" },
                                            style = MaterialTheme.typography.labelLarge,
                                            color = contentColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val kb = (message.fileSizeBytes / 1024L).coerceAtLeast(1L)
                                        Text(
                                            text = if (kb >= 1024) "${"%.1f".format(kb / 1024f)} MB" else "$kb KB",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = contentColor.copy(alpha = 0.65f)
                                        )
                                    }
                                }
                            }
                            else -> {
                                Text(
                                    text = message.body,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = contentColor
                                )
                            }
                        }

                        // Rich link preview card
                        if (linkPreview != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = contentColor.copy(alpha = 0.07f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Link,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = linkPreview.domain.uppercase(),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = linkPreview.title,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = contentColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = linkPreview.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = contentColor.copy(alpha = 0.68f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Footer: E2EE lock, timer, star, edited, time, BBM D/R receipt badge
                    Row(
                        modifier = Modifier.align(Alignment.End),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (isStarred) {
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = "Starred",
                                tint = Color(0xFFFBBF24),
                                modifier = Modifier.size(12.dp)
                            )
                        }
                        if (message.expiresAtMillis != null) {
                            Icon(
                                imageVector = Icons.Rounded.Timer,
                                contentDescription = "Disappearing",
                                tint = contentColor.copy(alpha = 0.6f),
                                modifier = Modifier.size(12.dp)
                            )
                        }
                        if (message.isEncrypted && !message.isDeleted) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = "Encrypted",
                                tint = contentColor.copy(alpha = 0.55f),
                                modifier = Modifier.size(10.dp)
                            )
                        }
                        if (message.isEdited && !message.isDeleted) {
                            Text(
                                text = "edited",
                                style = MaterialTheme.typography.labelSmall,
                                color = contentColor.copy(alpha = 0.6f)
                            )
                        }
                        Text(
                            text = formatClockTime(message.createdAtMillis),
                            style = MaterialTheme.typography.labelSmall,
                            color = contentColor.copy(alpha = 0.68f)
                        )
                        if (isOutgoing && !message.isDeleted) {
                            BbmReceiptBadge(status = receipt)
                        }
                    }
                }
            }

            // Emoji reactions row
            if (message.reactions.isNotEmpty() && !message.isDeleted) {
                val grouped = message.reactions.values.groupingBy { it }.eachCount()
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(top = 3.dp, start = 6.dp, end = 6.dp)
                ) {
                    grouped.forEach { (emoji, count) ->
                        val mine = message.reactions[currentUid] == emoji
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
                            modifier = Modifier
                                .border(
                                    width = if (mine) 1.dp else 0.dp,
                                    color = if (mine) MaterialTheme.colorScheme.primary else Color.Transparent,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onReactionClick(message, emoji)
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(text = emoji, fontSize = 12.sp)
                                if (count > 1) {
                                    Text(
                                        text = "$count",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Classic BBM-inspired D (Delivered) / R (Read) status badge!
 */
@Composable
fun BbmReceiptBadge(status: ReceiptStatus) {
    when (status) {
        ReceiptStatus.SENDING -> {
            Icon(
                imageVector = Icons.Rounded.Schedule,
                contentDescription = "Sending",
                tint = Color.White.copy(alpha = 0.72f),
                modifier = Modifier.size(13.dp)
            )
        }
        ReceiptStatus.SENT -> {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = "Sent",
                tint = Color.White.copy(alpha = 0.85f),
                modifier = Modifier.size(13.dp)
            )
        }
        ReceiptStatus.DELIVERED -> {
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.White.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "D",
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Black,
                    color = Color.White
                )
            }
        }
        ReceiptStatus.READ -> {
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.White),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "R",
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
