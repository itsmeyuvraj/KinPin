package com.yuvraj.messaging.kinpin.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yuvraj.messaging.kinpin.domain.model.Chat
import com.yuvraj.messaging.kinpin.domain.model.ChatType
import com.yuvraj.messaging.kinpin.domain.model.MessageType
import com.yuvraj.messaging.kinpin.domain.model.PresenceStatus
import com.yuvraj.messaging.kinpin.domain.model.UserProfile
import com.yuvraj.messaging.kinpin.ui.components.KinAvatar
import com.yuvraj.messaging.kinpin.ui.components.TypingDotsIndicator
import com.yuvraj.messaging.kinpin.ui.components.formatRelativeTime
import com.yuvraj.messaging.kinpin.ui.theme.KinPinPingRed

/**
 * Signal-authentic 1:1 Chats inbox: left avatar for settings, clean single-line header,
 * crisp flat rows, solid Signal Blue unread badges.
 */
@Composable
fun ChatsListScreen(
    currentUser: UserProfile,
    contacts: List<UserProfile>,
    chats: List<Chat>,
    onChatClick: (Chat) -> Unit,
    onContactClick: (UserProfile) -> Unit,
    onProfileClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var searchExpanded by remember { mutableStateOf(false) }

    androidx.activity.compose.BackHandler(enabled = searchExpanded) {
        searchExpanded = false
        searchQuery = ""
    }

    val filteredChats = remember(chats, searchQuery) {
        val sorted = chats.sortedWith(
            compareByDescending<Chat> { it.isPinnedChat }.thenByDescending { it.lastMessageAtMillis }
        )
        if (searchQuery.isBlank()) sorted
        else sorted.filter {
            it.title.contains(searchQuery, ignoreCase = true) ||
                it.lastMessageText.contains(searchQuery, ignoreCase = true)
        }
    }

    val contactsByUid = remember(contacts) { contacts.associateBy { it.uid } }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
        ) {
            // Signal-style compact top bar: [Avatar]  KinPin          [Search]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                KinAvatar(
                    name = currentUser.displayName,
                    accentHex = currentUser.accentHex,
                    size = 30.dp,
                    modifier = Modifier.clickable { onProfileClick() }
                )
                Spacer(Modifier.width(16.dp))
                Text(
                    text = "KinPin",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = {
                    searchExpanded = !searchExpanded
                    if (!searchExpanded) searchQuery = ""
                }) {
                    Icon(
                        imageVector = if (searchExpanded) Icons.Rounded.Close else Icons.Rounded.Search,
                        contentDescription = "Search",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            AnimatedVisibility(visible = searchExpanded) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search") },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }

            LazyColumn(
                contentPadding = PaddingValues(top = 4.dp, bottom = 104.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (filteredChats.isEmpty()) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 32.dp, vertical = 64.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "No chats yet",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Open the PINs tab to add someone from your close circle.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                    }
                } else {
                    items(
                        items = filteredChats,
                        key = { it.id },
                        contentType = { it.type }
                    ) { chat ->
                        val peer = if (chat.type == ChatType.DIRECT) {
                            chat.memberIds.firstOrNull { it != currentUser.uid }?.let { contactsByUid[it] }
                        } else null

                        SignalChatRow(
                            chat = chat,
                            currentUid = currentUser.uid,
                            peerPresence = peer?.presence,
                            onClick = { onChatClick(chat) },
                            modifier = Modifier.animateItem()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SignalChatRow(
    chat: Chat,
    currentUid: String,
    peerPresence: PresenceStatus?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isTyping = chat.typingUserIds.any { it != currentUid }
    val isOutgoingLast = chat.lastMessageSenderId == currentUid
    val hasUnread = chat.unreadCount > 0

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        KinAvatar(
            name = chat.title,
            accentHex = chat.accentHex,
            size = 52.dp,
            presence = if (chat.type == ChatType.DIRECT && peerPresence == PresenceStatus.ONLINE) peerPresence else null
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = chat.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = if (hasUnread) FontWeight.Bold else FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (chat.isPinnedChat) {
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = "Pinned",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                    if (chat.disappearingSeconds > 0L) {
                        Icon(
                            imageVector = Icons.Rounded.Timer,
                            contentDescription = "Disappearing",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
                Text(
                    text = formatRelativeTime(chat.lastMessageAtMillis),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (hasUnread) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (isTyping) {
                        TypingDotsIndicator(color = MaterialTheme.colorScheme.primary)
                        Text(
                            text = "typing…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else if (chat.lastMessageType == MessageType.PING) {
                        Icon(
                            imageVector = Icons.Rounded.Vibration,
                            contentDescription = null,
                            tint = KinPinPingRed,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "PING!!!",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = KinPinPingRed
                        )
                    } else {
                        if (isOutgoingLast) {
                            Text(
                                text = if (chat.unreadCount == 0) "R" else "D",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (chat.unreadCount == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = chat.lastMessageText.ifBlank { "No messages yet" },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (hasUnread) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (hasUnread) FontWeight.Medium else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (hasUnread) {
                    Box(
                        modifier = Modifier
                            .padding(start = 10.dp)
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (chat.unreadCount > 99) "99" else "${chat.unreadCount}",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
