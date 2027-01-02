package com.yuvraj.messaging.kinpin.ui.screens

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.yuvraj.messaging.kinpin.domain.model.CallType
import com.yuvraj.messaging.kinpin.domain.model.Chat
import com.yuvraj.messaging.kinpin.domain.model.ChatType
import com.yuvraj.messaging.kinpin.domain.model.DisappearingOption
import com.yuvraj.messaging.kinpin.domain.model.Message
import com.yuvraj.messaging.kinpin.domain.model.MessageType
import com.yuvraj.messaging.kinpin.domain.model.PresenceStatus
import com.yuvraj.messaging.kinpin.domain.model.UserProfile
import com.yuvraj.messaging.kinpin.ui.components.KinAvatar
import com.yuvraj.messaging.kinpin.ui.components.LiveRecordingWaveform
import com.yuvraj.messaging.kinpin.ui.components.MessageBubbleItem
import com.yuvraj.messaging.kinpin.ui.components.PingRippleOverlay
import com.yuvraj.messaging.kinpin.ui.components.TypingDotsIndicator
import com.yuvraj.messaging.kinpin.ui.components.formatDuration
import com.yuvraj.messaging.kinpin.ui.theme.KinPinPingRed
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val QUICK_REACTIONS = listOf("❤️", "😂", "😮", "😢", "🔥", "👍")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatDetailScreen(
    chat: Chat,
    messages: List<Message>,
    currentUser: UserProfile,
    peerProfile: UserProfile?,
    pingEventNonce: Long,
    pingSenderName: String,
    onBack: () -> Unit,
    onSendText: (String, replyTo: Message?) -> Unit,
    onEditMessage: (Message, String) -> Unit,
    onUnsendMessage: (Message) -> Unit,
    onSendPing: () -> Unit,
    onSendVoiceNote: (Long) -> Unit,
    onSendMedia: (MessageType, String, Long) -> Unit,
    onToggleReaction: (Message, String) -> Unit,
    onToggleStar: (Message) -> Unit,
    onPinMessage: (Message?) -> Unit,
    onChangeDisappearing: (Long) -> Unit,
    onStartCall: (CallType) -> Unit,
    onOpenSafetyNumber: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var draft by remember { mutableStateOf("") }
    var replyingTo by remember { mutableStateOf<Message?>(null) }
    var editingMessage by remember { mutableStateOf<Message?>(null) }
    var selectedMessage by remember { mutableStateOf<Message?>(null) }
    var mediaViewerMessage by remember { mutableStateOf<Message?>(null) }
    var showAttachSheet by remember { mutableStateOf(false) }
    var showTimerSheet by remember { mutableStateOf(false) }
    var showOverflow by remember { mutableStateOf(false) }
    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var highlightedId by remember { mutableStateOf<String?>(null) }

    // Voice recording state
    var isRecording by remember { mutableStateOf(false) }
    var recordSeconds by remember { mutableLongStateOf(0L) }

    // PING! shake + ripple state
    val shakeOffset = remember { Animatable(0f) }
    var showPingOverlay by remember { mutableStateOf(false) }

    androidx.activity.compose.BackHandler(
        enabled = searchOpen || isRecording || editingMessage != null || replyingTo != null
    ) {
        when {
            searchOpen -> {
                searchOpen = false
                searchQuery = ""
            }
            isRecording -> isRecording = false
            editingMessage != null -> {
                editingMessage = null
                draft = ""
            }
            replyingTo != null -> replyingTo = null
        }
    }

    val otherMembers = remember(chat.memberIds, currentUser.uid) {
        chat.memberIds.filter { it != currentUser.uid }
    }

    val mediaPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val mime = context.contentResolver.getType(uri).orEmpty()
            val type = if (mime.startsWith("video")) MessageType.VIDEO else MessageType.IMAGE
            onSendMedia(type, uri.lastPathSegment ?: if (type == MessageType.VIDEO) "video.mp4" else "photo.jpg", 420_000L)
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onSendMedia(MessageType.FILE, uri.lastPathSegment ?: "document.pdf", 215_000L)
        }
    }

    // Trigger screen-shake + ripple + hardware vibration when PING! fires
    LaunchedEffect(pingEventNonce) {
        if (pingEventNonce > 0L) {
            showPingOverlay = true
            vibratePing(context)
            launch {
                val pattern = listOf(28f, -28f, 22f, -22f, 14f, -14f, 6f, -6f, 0f)
                pattern.forEach { target ->
                    shakeOffset.animateTo(target, tween(45))
                }
            }
            delay(1350L)
            showPingOverlay = false
        }
    }

    LaunchedEffect(isRecording) {
        if (isRecording) {
            recordSeconds = 0L
            while (isRecording) {
                delay(1000L)
                recordSeconds++
            }
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty() && searchQuery.isBlank()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    val displayedMessages = remember(messages, searchQuery) {
        if (searchQuery.isBlank()) messages
        else messages.filter { it.body.contains(searchQuery, ignoreCase = true) }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .graphicsLayer { translationX = shakeOffset.value }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .imePadding()
        ) {
            // Top bar
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                    KinAvatar(
                        name = chat.title,
                        accentHex = chat.accentHex,
                        size = 42.dp,
                        presence = peerProfile?.presence
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onOpenSafetyNumber() }
                    ) {
                        Text(
                            text = chat.title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val typing = chat.typingUserIds.any { it != currentUser.uid }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (typing) {
                                TypingDotsIndicator(color = MaterialTheme.colorScheme.primary)
                                Text(
                                    text = "typing…",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            } else {
                                Text(
                                    text = when {
                                        peerProfile?.presence == PresenceStatus.ONLINE -> "Online"
                                        peerProfile?.presence == PresenceStatus.AWAY -> "Away"
                                        else -> "Last seen recently"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    IconButton(onClick = { onStartCall(CallType.AUDIO) }) {
                        Icon(Icons.Rounded.Call, contentDescription = "Voice call")
                    }
                    IconButton(onClick = { onStartCall(CallType.VIDEO) }) {
                        Icon(Icons.Rounded.Videocam, contentDescription = "Video call")
                    }
                    Box {
                        IconButton(onClick = { showOverflow = true }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "More options")
                        }
                        DropdownMenu(
                            expanded = showOverflow,
                            onDismissRequest = { showOverflow = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Send PING!") },
                                leadingIcon = { Icon(Icons.Rounded.Vibration, null, tint = KinPinPingRed) },
                                onClick = {
                                    showOverflow = false
                                    onSendPing()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Search messages") },
                                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                                onClick = {
                                    showOverflow = false
                                    searchOpen = true
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    val opt = DisappearingOption.fromSeconds(chat.disappearingSeconds)
                                    Text("Disappearing: ${opt.shortLabel}")
                                },
                                leadingIcon = { Icon(Icons.Rounded.Timer, null) },
                                onClick = {
                                    showOverflow = false
                                    showTimerSheet = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Security code") },
                                leadingIcon = { Icon(Icons.Rounded.VerifiedUser, null) },
                                onClick = {
                                    showOverflow = false
                                    onOpenSafetyNumber()
                                }
                            )
                        }
                    }
                }
            }

            // Search bar
            AnimatedVisibility(visible = searchOpen) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search in conversation…") },
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = {
                        searchOpen = false
                        searchQuery = ""
                    }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close search")
                    }
                }
            }

            // Pinned Message Banner
            AnimatedVisibility(
                visible = chat.pinnedMessagePreview.isNotBlank(),
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            val idx = messages.indexOfFirst { it.id == chat.pinnedMessageId }
                            if (idx >= 0) {
                                highlightedId = chat.pinnedMessageId
                                scope.launch {
                                    listState.animateScrollToItem(idx)
                                    delay(1400L)
                                    highlightedId = null
                                }
                            }
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Pinned message",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = chat.pinnedMessagePreview,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { onPinMessage(null) },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Unpin", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            // Disappearing timer badge
            if (chat.disappearingSeconds > 0L) {
                val opt = DisappearingOption.fromSeconds(chat.disappearingSeconds)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                        modifier = Modifier.clickable { showTimerSheet = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Rounded.Timer, null, modifier = Modifier.size(13.dp))
                            Text(
                                text = "Messages disappear after ${opt.label}",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            }

            // Messages list
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(
                    items = displayedMessages,
                    key = { it.id },
                    contentType = { it.type }
                ) { msg ->
                    MessageBubbleItem(
                        message = msg,
                        currentUid = currentUser.uid,
                        otherMemberIds = otherMembers,
                        isGroup = false,
                        isHighlighted = highlightedId == msg.id,
                        onSwipeReply = {
                            editingMessage = null
                            replyingTo = it
                        },
                        onLongPress = { selectedMessage = it },
                        onReactionClick = onToggleReaction,
                        onMediaClick = { mediaViewerMessage = it },
                        modifier = Modifier.animateItem()
                    )
                }
            }

            // Reply / Edit context bar
            AnimatedVisibility(visible = replyingTo != null || editingMessage != null) {
                val isEdit = editingMessage != null
                val previewText = editingMessage?.body ?: replyingTo?.body.orEmpty()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (isEdit) Icons.Rounded.Edit else Icons.AutoMirrored.Rounded.Reply,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isEdit) "Editing message" else "Replying to ${replyingTo?.senderName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = previewText.ifBlank { "Attachment" },
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = {
                            replyingTo = null
                            editingMessage = null
                            if (isEdit) draft = ""
                        },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Cancel", modifier = Modifier.size(18.dp))
                    }
                }
            }

            // Composer bar
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                tonalElevation = 3.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                AnimatedContent(targetState = isRecording, label = "composerMode") { recording ->
                    if (recording) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            IconButton(onClick = { isRecording = false }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Cancel", tint = KinPinPingRed)
                            }
                            Text(
                                text = formatDuration(recordSeconds),
                                style = MaterialTheme.typography.titleSmall,
                                color = KinPinPingRed,
                                fontWeight = FontWeight.Bold
                            )
                            LiveRecordingWaveform(
                                color = KinPinPingRed,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        val duration = (recordSeconds.coerceAtLeast(1L)) * 1000L
                                        isRecording = false
                                        onSendVoiceNote(duration)
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Rounded.Stop,
                                        contentDescription = "Send voice note",
                                        tint = MaterialTheme.colorScheme.onPrimary
                                    )
                                }
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            IconButton(onClick = { showAttachSheet = true }) {
                                Icon(Icons.Rounded.AttachFile, contentDescription = "Attach")
                            }
                            IconButton(onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onSendPing()
                            }) {
                                Icon(
                                    imageVector = Icons.Rounded.Vibration,
                                    contentDescription = "Send PING!",
                                    tint = KinPinPingRed
                                )
                            }

                            OutlinedTextField(
                                value = draft,
                                onValueChange = { draft = it },
                                placeholder = { Text("Message") },
                                maxLines = 4,
                                shape = RoundedCornerShape(24.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    focusedBorderColor = Color.Transparent,
                                    unfocusedBorderColor = Color.Transparent
                                ),
                                modifier = Modifier.weight(1f)
                            )

                            val hasText = draft.isNotBlank()
                            Surface(
                                shape = CircleShape,
                                color = if (hasText) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        if (hasText) {
                                            val text = draft.trim()
                                            draft = ""
                                            val editTarget = editingMessage
                                            if (editTarget != null) {
                                                editingMessage = null
                                                onEditMessage(editTarget, text)
                                            } else {
                                                val rep = replyingTo
                                                replyingTo = null
                                                onSendText(text, rep)
                                            }
                                        } else {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            isRecording = true
                                        }
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (hasText) Icons.AutoMirrored.Rounded.Send else Icons.Rounded.Mic,
                                        contentDescription = if (hasText) "Send" else "Voice note",
                                        tint = if (hasText) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Classic BBM PING!!! Ripple Overlay
        PingRippleOverlay(
            visible = showPingOverlay,
            senderName = pingSenderName
        )
    }

    // Message Long-Press Action Sheet
    selectedMessage?.let { msg ->
        ModalBottomSheet(onDismissRequest = { selectedMessage = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Quick Emoji Reaction Bar
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp, horizontal = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        QUICK_REACTIONS.forEach { emoji ->
                            Text(
                                text = emoji,
                                fontSize = 26.sp,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable {
                                        onToggleReaction(msg, emoji)
                                        selectedMessage = null
                                    }
                                    .padding(6.dp)
                            )
                        }
                    }
                }

                SheetActionRow(Icons.AutoMirrored.Rounded.Reply, "Reply") {
                    replyingTo = msg
                    selectedMessage = null
                }
                if (msg.body.isNotBlank() && !msg.isDeleted) {
                    SheetActionRow(Icons.Rounded.ContentCopy, "Copy text") {
                        clipboard.setText(AnnotatedString(msg.body))
                        selectedMessage = null
                    }
                }
                val isStarred = currentUser.uid in msg.starredBy
                SheetActionRow(
                    if (isStarred) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                    if (isStarred) "Unstar message" else "Star message"
                ) {
                    onToggleStar(msg)
                    selectedMessage = null
                }
                SheetActionRow(Icons.Rounded.PushPin, "Pin to chat") {
                    onPinMessage(msg)
                    selectedMessage = null
                }
                if (msg.senderId == currentUser.uid && !msg.isDeleted) {
                    if (msg.type == MessageType.TEXT) {
                        SheetActionRow(Icons.Rounded.Edit, "Edit message") {
                            editingMessage = msg
                            draft = msg.body
                            selectedMessage = null
                        }
                    }
                    SheetActionRow(Icons.Rounded.Delete, "Unsend for everyone", tint = KinPinPingRed) {
                        onUnsendMessage(msg)
                        selectedMessage = null
                    }
                }
            }
        }
    }

    // Attachments sheet
    if (showAttachSheet) {
        ModalBottomSheet(onDismissRequest = { showAttachSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Share with ${chat.title}", style = MaterialTheme.typography.titleMedium)
                SheetActionRow(Icons.Rounded.Image, "Photo or Video") {
                    showAttachSheet = false
                    mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                }
                SheetActionRow(Icons.Rounded.Description, "File / Document") {
                    showAttachSheet = false
                    filePicker.launch(arrayOf("*/*"))
                }
                SheetActionRow(Icons.Rounded.Timer, "Disappearing Timer") {
                    showAttachSheet = false
                    showTimerSheet = true
                }
                SheetActionRow(Icons.Rounded.Vibration, "Send PING!!! Nudge", tint = KinPinPingRed) {
                    showAttachSheet = false
                    onSendPing()
                }
            }
        }
    }

    // Disappearing timer sheet
    if (showTimerSheet) {
        ModalBottomSheet(onDismissRequest = { showTimerSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Disappearing messages", style = MaterialTheme.typography.titleMedium)
                Text(
                    "New messages in this chat automatically expire after the selected duration.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                DisappearingOption.entries.forEach { option ->
                    val selected = chat.disappearingSeconds == option.seconds
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onChangeDisappearing(option.seconds)
                                showTimerSheet = false
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(option.label, style = MaterialTheme.typography.bodyLarge)
                            if (selected) {
                                Icon(Icons.Rounded.Timer, null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }
    }

    // Full-screen pinch-to-zoom Media Lightbox Viewer
    mediaViewerMessage?.let { media ->
        var scale by remember { mutableFloatStateOf(1f) }
        Dialog(
            onDismissRequest = { mediaViewerMessage = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.95f))
                    .pointerInput(Unit) {
                        detectTransformGestures { _, _, zoom, _ ->
                            scale = (scale * zoom).coerceIn(1f, 3.5f)
                        }
                    }
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth(0.92f)
                        .height(340.dp)
                        .graphicsLayer(scaleX = scale, scaleY = scale)
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color(0xFF18181B)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = if (media.type == MessageType.VIDEO) Icons.Rounded.Videocam else Icons.Rounded.Image,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(64.dp)
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = media.fileName.ifBlank { "Encrypted Media" },
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                        Text(
                            text = "Pinch to zoom",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.78f)
                        )
                    }
                }

                IconButton(
                    onClick = { mediaViewerMessage = null },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(16.dp)
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                }
            }
        }
    }
}

@Composable
private fun SheetActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            Text(label, style = MaterialTheme.typography.bodyLarge, color = tint)
        }
    }
}

private fun vibratePing(context: Context) {
    runCatching {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vm.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        val timings = longArrayOf(0, 120, 60, 120, 60, 180)
        val amplitudes = intArrayOf(0, 255, 0, 255, 0, 255)
        vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
    }
}
