package com.yuvraj.messaging.kinpin.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallMissed
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yuvraj.messaging.kinpin.domain.model.CallLog
import com.yuvraj.messaging.kinpin.domain.model.CallStatus
import com.yuvraj.messaging.kinpin.domain.model.CallType
import com.yuvraj.messaging.kinpin.ui.components.KinAvatar
import com.yuvraj.messaging.kinpin.ui.components.formatDuration
import com.yuvraj.messaging.kinpin.ui.components.formatRelativeTime
import com.yuvraj.messaging.kinpin.ui.theme.KinPinOnlineGreen
import com.yuvraj.messaging.kinpin.ui.theme.KinPinPingRed

@Composable
fun CallsScreen(
    currentUid: String,
    callLogs: List<CallLog>,
    onCallAgain: (CallLog, CallType) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.statusBars)
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
            Text(
                text = "Calls",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "Voice and video calls",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        val sortedLogs = androidx.compose.runtime.remember(callLogs) {
            callLogs.sortedByDescending { it.createdAtMillis }
        }
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 110.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(sortedLogs, key = { it.id }) { log ->
                val isOutgoing = log.callerId == currentUid
                val isMissed = log.status == CallStatus.MISSED || log.status == CallStatus.DECLINED
                val statusIcon = when {
                    isMissed -> Icons.AutoMirrored.Rounded.CallMissed
                    isOutgoing -> Icons.AutoMirrored.Rounded.CallMade
                    else -> Icons.AutoMirrored.Rounded.CallReceived
                }
                val statusColor = when {
                    isMissed -> KinPinPingRed
                    else -> KinPinOnlineGreen
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateItem()
                        .clickable { onCallAgain(log, log.callType) }
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        KinAvatar(
                            name = log.peerName,
                            accentHex = log.peerAccentHex,
                            size = 48.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = log.peerName,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (isMissed) KinPinPingRed else MaterialTheme.colorScheme.onSurface
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(statusIcon, null, tint = statusColor, modifier = Modifier.size(14.dp))
                                Text(
                                    text = buildString {
                                        append(if (isMissed) "Missed" else if (isOutgoing) "Outgoing" else "Incoming")
                                        append(" · ")
                                        append(formatRelativeTime(log.createdAtMillis))
                                        if (log.durationSeconds > 0L) {
                                            append(" · ")
                                            append(formatDuration(log.durationSeconds))
                                        }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        IconButton(onClick = { onCallAgain(log, CallType.AUDIO) }) {
                            Icon(Icons.Rounded.Call, contentDescription = "Voice call")
                        }
                        IconButton(onClick = { onCallAgain(log, CallType.VIDEO) }) {
                            Icon(Icons.Rounded.Videocam, contentDescription = "Video call")
                        }
                    }
                }
            }
        }
    }
}
