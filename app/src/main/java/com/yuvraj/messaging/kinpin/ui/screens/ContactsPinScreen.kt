package com.yuvraj.messaging.kinpin.ui.screens

import android.content.Intent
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
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yuvraj.messaging.kinpin.domain.model.PinRequest
import com.yuvraj.messaging.kinpin.domain.model.PinRequestStatus
import com.yuvraj.messaging.kinpin.domain.model.UserProfile
import com.yuvraj.messaging.kinpin.domain.pin.PinGenerator
import com.yuvraj.messaging.kinpin.ui.components.KinAvatar
import com.yuvraj.messaging.kinpin.ui.components.PermanentPinCard
import com.yuvraj.messaging.kinpin.ui.theme.KinPinOnlineGreen
import com.yuvraj.messaging.kinpin.ui.theme.KinPinPingRed
import com.yuvraj.messaging.kinpin.ui.theme.PinMonoStyle

@Composable
fun ContactsPinScreen(
    currentUser: UserProfile,
    contacts: List<UserProfile>,
    pinRequests: List<PinRequest>,
    onSendPinInvite: (String, String) -> Unit,
    onAcceptRequest: (PinRequest) -> Unit,
    onDeclineRequest: (PinRequest) -> Unit,
    onOpenChatWithContact: (UserProfile) -> Unit,
    onPingContact: (UserProfile) -> Unit,
    onOpenQrScanner: () -> Unit,
    onShowToast: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var showAddPinDialog by remember { mutableStateOf(false) }
    var pinInput by remember { mutableStateOf("") }
    var noteInput by remember { mutableStateOf("") }

    val pendingIncoming = remember(pinRequests, currentUser.uid) {
        pinRequests.filter { it.toUid == currentUser.uid && it.status == PinRequestStatus.PENDING }
    }
    val pendingOutgoing = remember(pinRequests, currentUser.uid) {
        pinRequests.filter { it.fromUid == currentUser.uid && it.status == PinRequestStatus.PENDING }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.statusBars)
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Contacts",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "${contacts.size} saved",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            FilledTonalButton(
                onClick = { showAddPinDialog = true },
                shape = RoundedCornerShape(18.dp)
            ) {
                Icon(Icons.Rounded.PersonAdd, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Add PIN")
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 110.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item {
                PermanentPinCard(
                    displayName = currentUser.displayName,
                    pin = currentUser.pin,
                    onCopyPin = {
                        val formatted = PinGenerator.format(currentUser.pin)
                        clipboard.setText(AnnotatedString(formatted))
                        onShowToast("PIN $formatted copied")
                    },
                    onSharePin = {
                        val formatted = PinGenerator.format(currentUser.pin)
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(
                                Intent.EXTRA_TEXT,
                                "Add me to your close circle on KinPin! My permanent PIN is $formatted"
                            )
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Share your KinPin"))
                    },
                    onScanQr = onOpenQrScanner
                )
            }

            // Incoming Invites
            if (pendingIncoming.isNotEmpty()) {
                item {
                    Text(
                        text = "PENDING INVITES (${pendingIncoming.size})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                    )
                }
                items(pendingIncoming, key = { it.id }) { req ->
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                KinAvatar(name = req.fromName, size = 46.dp, accentHex = "#6366F1")
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(req.fromName, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = PinGenerator.format(req.fromPin),
                                        style = PinMonoStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            if (req.note.isNotBlank()) {
                                Text(
                                    text = "“${req.note}”",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(
                                    onClick = { onDeclineRequest(req) },
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Close, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Decline")
                                }
                                Button(
                                    onClick = { onAcceptRequest(req) },
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = KinPinOnlineGreen),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Accept", color = Color.White)
                                }
                            }
                        }
                    }
                }
            }

            // Outgoing Invites
            if (pendingOutgoing.isNotEmpty()) {
                item {
                    Text(
                        text = "SENT INVITES",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                    )
                }
                items(pendingOutgoing, key = { it.id }) { req ->
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(req.toName.ifBlank { "KinPin User" }, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = PinGenerator.format(req.toPin),
                                    style = PinMonoStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    text = "Pending",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Accepted Contacts
            item {
                Text(
                    text = "CLOSE CONTACTS",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                )
            }

            items(contacts, key = { it.uid }) { contact ->
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenChatWithContact(contact) }
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        KinAvatar(
                            name = contact.displayName,
                            accentHex = contact.accentHex,
                            size = 48.dp,
                            presence = contact.presence
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(contact.displayName, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = PinGenerator.format(contact.pin),
                                style = PinMonoStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (contact.statusText.isNotBlank()) {
                                Text(
                                    text = "${contact.statusEmoji} ${contact.statusText}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                        IconButton(onClick = { onPingContact(contact) }) {
                            Icon(
                                imageVector = Icons.Rounded.Vibration,
                                contentDescription = "PING!",
                                tint = KinPinPingRed
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddPinDialog) {
        AlertDialog(
            onDismissRequest = { showAddPinDialog = false },
            title = { Text("Add by PIN") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "Enter your friend's 8-character PIN to add them and start chatting right away.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { pinInput = PinGenerator.normalize(it) },
                        label = { Text("8-character PIN (e.g. KP7F29M4)") },
                        singleLine = true,
                        textStyle = PinMonoStyle,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = noteInput,
                        onValueChange = { noteInput = it.take(120) },
                        label = { Text("Note (optional)") },
                        placeholder = { Text("Hey, it's me!") },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    TextButton(onClick = {
                        showAddPinDialog = false
                        onOpenQrScanner()
                    }) {
                        Icon(Icons.Rounded.QrCodeScanner, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Scan QR code instead")
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = PinGenerator.isValid(pinInput),
                    onClick = {
                        onSendPinInvite(pinInput, noteInput.trim())
                        pinInput = ""
                        noteInput = ""
                        showAddPinDialog = false
                    }
                ) {
                    Text("Add & Chat")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddPinDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
