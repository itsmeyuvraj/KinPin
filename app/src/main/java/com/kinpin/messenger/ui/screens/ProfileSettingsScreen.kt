package com.kinpin.messenger.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kinpin.messenger.domain.model.ThemeMode
import com.kinpin.messenger.domain.model.ThemeSettings
import com.kinpin.messenger.domain.model.UserProfile
import com.kinpin.messenger.domain.pin.PinGenerator
import com.kinpin.messenger.ui.components.KinAvatar
import com.kinpin.messenger.ui.theme.KinPinPingRed
import com.kinpin.messenger.ui.theme.PinMonoStyle
import com.kinpin.messenger.update.UpdateChannel

@Composable
fun ProfileSettingsScreen(
    currentUser: UserProfile,
    themeSettings: ThemeSettings,
    currentVersionName: String,
    updateChannel: UpdateChannel,
    isCheckingUpdate: Boolean,
    isSavingProfile: Boolean,
    notificationsEnabled: Boolean,
    onToggleNotifications: (Boolean) -> Unit,
    onBack: () -> Unit,
    onUpdateTheme: (ThemeSettings) -> Unit,
    onUpdateProfileStatus: (statusText: String, bio: String) -> Unit,
    onChangeUpdateChannel: (UpdateChannel) -> Unit,
    onCheckForUpdates: () -> Unit,
    onOpenStarred: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    var statusDraft by remember(currentUser.statusText) { mutableStateOf(currentUser.statusText) }
    var bioDraft by remember(currentUser.bio) { mutableStateOf(currentUser.bio) }
    var saveAttempted by remember { mutableStateOf(false) }

    val hasChanges = statusDraft.trim() != currentUser.statusText.trim() ||
        bioDraft.trim() != currentUser.bio.trim()
    val showSaved = saveAttempted && !hasChanges && !isSavingProfile

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.statusBars)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text(
                text = "Profile & Settings",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(start = 6.dp)
            )
        }

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // Identity card
            item {
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            KinAvatar(
                                name = currentUser.displayName,
                                accentHex = currentUser.accentHex,
                                size = 62.dp
                            )
                            Column {
                                Text(currentUser.displayName, style = MaterialTheme.typography.titleLarge)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.VerifiedUser,
                                        null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = PinGenerator.format(currentUser.pin),
                                        style = PinMonoStyle.copy(fontSize = MaterialTheme.typography.titleSmall.fontSize),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Text(
                                    text = "Private backup linked to Google",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        OutlinedTextField(
                            value = statusDraft,
                            onValueChange = { statusDraft = it.take(120) },
                            label = { Text("Status line") },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = bioDraft,
                            onValueChange = { bioDraft = it.take(180) },
                            label = { Text("About me") },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                focusManager.clearFocus()
                                saveAttempted = true
                                onUpdateProfileStatus(statusDraft.trim(), bioDraft.trim())
                            },
                            enabled = hasChanges && !isSavingProfile,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            when {
                                isSavingProfile -> {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Saving…")
                                }
                                showSaved -> {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("Saved")
                                }
                                else -> {
                                    Text("Save Profile")
                                }
                            }
                        }
                    }
                }
            }

            // Starred shortcut
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenStarred() }
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Rounded.Star, null, tint = MaterialTheme.colorScheme.primary)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Starred Messages", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Important notes saved from your chats",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(Icons.Rounded.ChevronRight, null)
                    }
                }
            }

            // Appearance
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            "APPEARANCE",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThemeMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = themeSettings.themeMode == mode,
                                    onClick = { onUpdateTheme(themeSettings.copy(themeMode = mode)) },
                                    label = { Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }) }
                                )
                            }
                        }
                        SettingSwitchRow(
                            icon = Icons.Rounded.ColorLens,
                            title = "Match wallpaper",
                            subtitle = "Adapt accent colors to your phone theme",
                            checked = themeSettings.useDynamicColor,
                            onCheckedChange = { onUpdateTheme(themeSettings.copy(useDynamicColor = it)) }
                        )
                        SettingSwitchRow(
                            icon = Icons.Rounded.DarkMode,
                            title = "Pure black",
                            subtitle = "Use true black backgrounds in dark mode",
                            checked = themeSettings.useAmoledBlack,
                            onCheckedChange = { onUpdateTheme(themeSettings.copy(useAmoledBlack = it)) }
                        )
                    }
                }
            }

            // Privacy & Haptics
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            "PRIVACY",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        SettingSwitchRow(
                            icon = Icons.Rounded.DoneAll,
                            title = "Read receipts",
                            subtitle = "Let friends see when you've read messages",
                            checked = themeSettings.readReceiptsEnabled,
                            onCheckedChange = { onUpdateTheme(themeSettings.copy(readReceiptsEnabled = it)) }
                        )
                        SettingSwitchRow(
                            icon = Icons.Rounded.Vibration,
                            title = "Vibration",
                            subtitle = "Feedback for pings, replies, and reactions",
                            checked = themeSettings.hapticsEnabled,
                            onCheckedChange = { onUpdateTheme(themeSettings.copy(hapticsEnabled = it)) }
                        )
                    }
                }
            }

            // Notifications
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            "NOTIFICATIONS",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        SettingSwitchRow(
                            icon = Icons.Rounded.Notifications,
                            title = "Alerts for all events",
                            subtitle = "Messages, PINGs, reactions, requests, calls & updates",
                            checked = notificationsEnabled,
                            onCheckedChange = onToggleNotifications
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                    }
                                    runCatching { context.startActivity(intent) }
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Spacer(Modifier.size(22.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Sounds & categories", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Customize tones for messages, PINGs, calls & requests",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(Icons.Rounded.ChevronRight, null)
                        }
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                            val allowed = com.kinpin.messenger.notifications.KinPinNotifier.canUseFullScreenIntent(context)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        val intent = Intent(
                                            Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                                            android.net.Uri.parse("package:${context.packageName}")
                                        )
                                        runCatching { context.startActivity(intent) }
                                    }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Spacer(Modifier.size(22.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Full-screen incoming calls", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        if (allowed) "Allowed — calls can wake the lock screen"
                                        else "Off — tap to let incoming calls open full screen",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (allowed) MaterialTheme.colorScheme.onSurfaceVariant
                                        else MaterialTheme.colorScheme.error
                                    )
                                }
                                Icon(Icons.Rounded.ChevronRight, null)
                            }
                        }
                    }
                }
            }

            // App Updates (MySocial-style OTA updater)
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            "APP UPDATES",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            UpdateChannel.entries.forEach { ch ->
                                FilterChip(
                                    selected = updateChannel == ch,
                                    onClick = { onChangeUpdateChannel(ch) },
                                    label = { Text(ch.label) }
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !isCheckingUpdate) { onCheckForUpdates() }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SystemUpdate,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Check for updates", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Installed: v$currentVersionName · ${updateChannel.label} channel",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isCheckingUpdate) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Icon(Icons.Rounded.ChevronRight, null)
                            }
                        }
                    }
                }
            }

            item {
                OutlinedButton(
                    onClick = onSignOut,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, bottom = 32.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Logout, null, tint = KinPinPingRed)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Sign out",
                        color = KinPinPingRed,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
