package com.kinpin.messenger.ui.navigation

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kinpin.messenger.domain.model.ChatType
import com.kinpin.messenger.domain.model.PinRequestStatus
import com.kinpin.messenger.ui.components.FloatingKinBottomBar
import com.kinpin.messenger.ui.components.KinTab
import com.kinpin.messenger.ui.components.UpdateDialog
import com.kinpin.messenger.ui.screens.AuthScreen
import com.kinpin.messenger.ui.screens.CallActiveScreen
import com.kinpin.messenger.ui.screens.CallsScreen
import com.kinpin.messenger.ui.screens.ChatDetailScreen
import com.kinpin.messenger.ui.screens.ChatsListScreen
import com.kinpin.messenger.ui.screens.ContactsPinScreen
import com.kinpin.messenger.ui.screens.ProfileSettingsScreen
import com.kinpin.messenger.ui.screens.QrScannerSheet
import com.kinpin.messenger.ui.screens.SafetyNumberScreen
import com.kinpin.messenger.ui.screens.StarredMessagesScreen
import com.kinpin.messenger.ui.screens.UpdatesScreen
import com.kinpin.messenger.ui.state.KinPinViewModel

sealed interface KinRoute {
    data object Home : KinRoute
    data class ChatDetail(val chatId: String) : KinRoute
    data object ProfileSettings : KinRoute
    data object Starred : KinRoute
    data class SafetyNumber(val peerUid: String) : KinRoute
}

@Composable
fun KinPinApp(
    viewModel: KinPinViewModel,
    onGoogleSignInClick: () -> Unit
) {
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val contacts by viewModel.contacts.collectAsStateWithLifecycle()
    val chats by viewModel.chats.collectAsStateWithLifecycle()
    val messagesByChat by viewModel.messagesByChat.collectAsStateWithLifecycle()
    val pinRequests by viewModel.pinRequests.collectAsStateWithLifecycle()
    val statusUpdates by viewModel.statusUpdates.collectAsStateWithLifecycle()
    val callLogs by viewModel.callLogs.collectAsStateWithLifecycle()
    val themeSettings by viewModel.themeSettings.collectAsStateWithLifecycle()
    val isAuthLoading by viewModel.isAuthLoading.collectAsStateWithLifecycle()
    val isSavingProfile by viewModel.isSavingProfile.collectAsStateWithLifecycle()
    val notificationsEnabled by viewModel.notificationsEnabled.collectAsStateWithLifecycle()
    val pendingNotificationTarget by viewModel.pendingNotificationTarget.collectAsStateWithLifecycle()
    val authError by viewModel.authError.collectAsStateWithLifecycle()
    val activeCall by viewModel.activeCall.collectAsStateWithLifecycle()
    val webRtcEngine by viewModel.webRtcEngine.collectAsStateWithLifecycle()
    val callAudioStateLabel by viewModel.callAudioStateLabel.collectAsStateWithLifecycle()
    val pingEvent by viewModel.pingEvent.collectAsStateWithLifecycle()
    val updateChannel by viewModel.updateChannel.collectAsStateWithLifecycle()
    val availableUpdate by viewModel.availableUpdate.collectAsStateWithLifecycle()
    val isCheckingUpdate by viewModel.isCheckingUpdate.collectAsStateWithLifecycle()
    val isDownloadingUpdate by viewModel.isDownloadingUpdate.collectAsStateWithLifecycle()
    val downloadProgress by viewModel.downloadProgress.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var currentTab by remember { mutableStateOf(KinTab.CHATS) }
    var route by remember { mutableStateOf<KinRoute>(KinRoute.Home) }
    var previousChatId by remember { mutableStateOf<String?>(null) }
    var showQrScanner by remember { mutableStateOf(false) }

    BackHandler(enabled = route !is KinRoute.Home || currentTab != KinTab.CHATS) {
        when (route) {
            KinRoute.Starred -> route = KinRoute.ProfileSettings
            is KinRoute.SafetyNumber -> {
                route = previousChatId?.let { KinRoute.ChatDetail(it) } ?: KinRoute.Home
                previousChatId = null
            }
            is KinRoute.ChatDetail, KinRoute.ProfileSettings -> route = KinRoute.Home
            KinRoute.Home -> if (currentTab != KinTab.CHATS) currentTab = KinTab.CHATS
        }
    }

    val requiredPermissions = remember {
        buildList {
            add(Manifest.permission.CAMERA)
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val permissionsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { /* Individual screens handle any denied permission gracefully. */ }

    LaunchedEffect(Unit) {
        viewModel.toast.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(route) {
        viewModel.setActiveChatId((route as? KinRoute.ChatDetail)?.chatId)
    }

    LaunchedEffect(pendingNotificationTarget, currentUser, chats) {
        val target = pendingNotificationTarget ?: return@LaunchedEffect
        if (currentUser == null) return@LaunchedEffect
        when {
            !target.chatId.isNullOrBlank() -> {
                if (chats.any { it.id == target.chatId }) {
                    route = KinRoute.ChatDetail(target.chatId)
                    viewModel.consumeNotificationTarget()
                }
            }
            target.openSettings -> {
                route = KinRoute.ProfileSettings
                viewModel.consumeNotificationTarget()
            }
            !target.tab.isNullOrBlank() -> {
                route = KinRoute.Home
                runCatching { KinTab.valueOf(target.tab) }.getOrNull()?.let { currentTab = it }
                viewModel.consumeNotificationTarget()
            }
            else -> viewModel.consumeNotificationTarget()
        }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            isLoading = isAuthLoading,
            errorMessage = authError,
            onGoogleSignIn = onGoogleSignInClick
        )
        return
    }

    LaunchedEffect(Unit) {
        val prefs = context.getSharedPreferences("kinpin_prefs", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("permissions_requested_once", false)) {
            val missing = requiredPermissions.filter { perm ->
                ContextCompat.checkSelfPermission(context, perm) != PackageManager.PERMISSION_GRANTED
            }
            prefs.edit().putBoolean("permissions_requested_once", true).apply()
            if (missing.isNotEmpty()) {
                permissionsLauncher.launch(missing.toTypedArray())
            }
        }
    }

    val unreadChatsCount = remember(chats) { chats.count { it.unreadCount > 0 } }
    val pendingIncomingCount = remember(pinRequests, user.uid) {
        pinRequests.count { it.toUid == user.uid && it.status == PinRequestStatus.PENDING }
    }

    val saveableStateHolder = rememberSaveableStateHolder()

    Scaffold(
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .padding(bottom = if (route is KinRoute.Home) 88.dp else 16.dp)
            ) { data ->
                Snackbar(snackbarData = data)
            }
        }
    ) { _ ->
        Box(modifier = Modifier.fillMaxSize()) {
            AnimatedContent(
                targetState = route,
                transitionSpec = {
                    val pushSpec = tween<androidx.compose.ui.unit.IntOffset>(240, easing = FastOutSlowInEasing)
                    val popSpec = tween<androidx.compose.ui.unit.IntOffset>(210, easing = FastOutSlowInEasing)
                    if (targetState !is KinRoute.Home) {
                        (slideInHorizontally(pushSpec) { it / 4 } + fadeIn(tween(180, easing = FastOutSlowInEasing))) togetherWith
                            (slideOutHorizontally(pushSpec) { -it / 10 } + fadeOut(tween(150, easing = FastOutSlowInEasing))) using
                            SizeTransform(clip = false)
                    } else {
                        (slideInHorizontally(popSpec) { -it / 10 } + fadeIn(tween(170, easing = FastOutSlowInEasing))) togetherWith
                            (slideOutHorizontally(popSpec) { it / 4 } + fadeOut(tween(150, easing = FastOutSlowInEasing))) using
                            SizeTransform(clip = false)
                    }
                },
                label = "routeTransition"
            ) { activeRoute ->
                when (activeRoute) {
                    KinRoute.Home -> {
                        Box(modifier = Modifier.fillMaxSize()) {
                            AnimatedContent(
                                targetState = currentTab,
                                transitionSpec = {
                                    fadeIn(tween(140, easing = FastOutSlowInEasing)) togetherWith
                                        fadeOut(tween(90, easing = FastOutSlowInEasing)) using
                                        SizeTransform(clip = false)
                                },
                                label = "tabTransition"
                            ) { tab ->
                                saveableStateHolder.SaveableStateProvider(key = tab.name) {
                                    when (tab) {
                                        KinTab.CHATS -> ChatsListScreen(
                                            currentUser = user,
                                            contacts = contacts,
                                            chats = chats,
                                            onChatClick = { chat ->
                                                viewModel.markChatRead(chat.id)
                                                route = KinRoute.ChatDetail(chat.id)
                                            },
                                            onContactClick = { contact ->
                                                viewModel.openChatWithContact(contact) { chatId ->
                                                    route = KinRoute.ChatDetail(chatId)
                                                }
                                            },
                                            onProfileClick = { route = KinRoute.ProfileSettings }
                                        )
                                        KinTab.UPDATES -> UpdatesScreen(
                                            currentUser = user,
                                            updates = statusUpdates,
                                            onPostUpdate = { text, emoji, hex ->
                                                viewModel.postStatusUpdate(text, emoji, hex)
                                            },
                                            onToggleLike = { viewModel.toggleStatusLike(it) },
                                            onReplyToUpdate = { update ->
                                                val peer = contacts.firstOrNull { it.uid == update.ownerId }
                                                if (peer != null) {
                                                    viewModel.openChatWithContact(peer) { chatId ->
                                                        route = KinRoute.ChatDetail(chatId)
                                                    }
                                                } else {
                                                    viewModel.showToast("Open ${update.ownerName}'s chat to reply")
                                                }
                                            }
                                        )
                                        KinTab.PINS -> ContactsPinScreen(
                                            currentUser = user,
                                            contacts = contacts,
                                            pinRequests = pinRequests,
                                            onSendPinInvite = { pin, note ->
                                                viewModel.sendPinInvite(pin, note) { chatId ->
                                                    route = KinRoute.ChatDetail(chatId)
                                                }
                                            },
                                            onAcceptRequest = { viewModel.acceptPinRequest(it) },
                                            onDeclineRequest = { viewModel.declinePinRequest(it) },
                                            onOpenChatWithContact = { contact ->
                                                viewModel.openChatWithContact(contact) { chatId ->
                                                    route = KinRoute.ChatDetail(chatId)
                                                }
                                            },
                                            onPingContact = { contact ->
                                                viewModel.openChatWithContact(contact) { chatId ->
                                                    route = KinRoute.ChatDetail(chatId)
                                                    viewModel.sendPing(chatId, user.displayName)
                                                }
                                            },
                                            onOpenQrScanner = { showQrScanner = true },
                                            onShowToast = { viewModel.showToast(it) }
                                        )
                                        KinTab.CALLS -> CallsScreen(
                                            currentUid = user.uid,
                                            callLogs = callLogs,
                                            onCallAgain = { log, callType ->
                                                val peerUid = log.participantIds.firstOrNull { it != user.uid } ?: log.callerId
                                                viewModel.startCall(peerUid, log.peerName, log.peerPin, log.peerAccentHex, callType)
                                            }
                                        )
                                    }
                                }
                            }

                            FloatingKinBottomBar(
                                currentTab = currentTab,
                                unreadChatsCount = unreadChatsCount,
                                pendingRequestsCount = pendingIncomingCount,
                                onSelect = { currentTab = it },
                                modifier = Modifier.align(Alignment.BottomCenter)
                            )
                        }
                    }

                    is KinRoute.ChatDetail -> {
                        val chat = chats.firstOrNull { it.id == activeRoute.chatId }
                        if (chat == null) {
                            route = KinRoute.Home
                        } else {
                            val peer = if (chat.type == ChatType.DIRECT) {
                                contacts.firstOrNull { it.uid != user.uid && it.uid in chat.memberIds }
                            } else null
                            ChatDetailScreen(
                                chat = chat,
                                messages = messagesByChat[chat.id].orEmpty(),
                                currentUser = user,
                                peerProfile = peer,
                                pingEventNonce = if (pingEvent.chatId == chat.id) pingEvent.nonce else 0L,
                                pingSenderName = pingEvent.senderName.ifBlank { user.displayName },
                                onBack = { route = KinRoute.Home },
                                onSendText = { text, reply -> viewModel.sendText(chat.id, text, reply) },
                                onEditMessage = { msg, newText -> viewModel.editMessage(chat.id, msg, newText) },
                                onUnsendMessage = { msg -> viewModel.unsendMessage(chat.id, msg) },
                                onSendPing = { viewModel.sendPing(chat.id, user.displayName) },
                                onSendVoiceNote = { duration -> viewModel.sendVoiceNote(chat.id, duration) },
                                onSendMedia = { type, name, size -> viewModel.sendMedia(chat.id, type, name, size) },
                                onToggleReaction = { msg, emoji -> viewModel.toggleReaction(chat.id, msg, emoji) },
                                onToggleStar = { msg -> viewModel.toggleStar(chat.id, msg) },
                                onPinMessage = { msg -> viewModel.setPinnedMessage(chat.id, msg) },
                                onChangeDisappearing = { sec -> viewModel.setDisappearingTimer(chat.id, sec) },
                                onStartCall = { type ->
                                    val target = peer
                                    if (target != null) {
                                        viewModel.startCall(target.uid, chat.title, target.pin, chat.accentHex, type)
                                    } else {
                                        viewModel.showToast("Ask your friend to accept your request before calling")
                                    }
                                },
                                onOpenSafetyNumber = {
                                    if (peer != null) {
                                        previousChatId = chat.id
                                        route = KinRoute.SafetyNumber(peer.uid)
                                    } else {
                                        viewModel.showToast("Security code isn't available yet")
                                    }
                                }
                            )
                        }
                    }

                    KinRoute.ProfileSettings -> ProfileSettingsScreen(
                        currentUser = user,
                        themeSettings = themeSettings,
                        currentVersionName = viewModel.currentVersionName,
                        updateChannel = updateChannel,
                        isCheckingUpdate = isCheckingUpdate,
                        isSavingProfile = isSavingProfile,
                        notificationsEnabled = notificationsEnabled,
                        onToggleNotifications = { viewModel.setNotificationsEnabled(it) },
                        onBack = { route = KinRoute.Home },
                        onUpdateTheme = { viewModel.updateThemeSettings(it) },
                        onUpdateProfileStatus = { status, bio -> viewModel.updateProfile(status, bio) },
                        onChangeUpdateChannel = { viewModel.setUpdateChannel(it) },
                        onCheckForUpdates = { viewModel.checkForUpdates(manual = true) },
                        onOpenStarred = { route = KinRoute.Starred },
                        onSignOut = {
                            viewModel.signOut()
                            route = KinRoute.Home
                        }
                    )

                    KinRoute.Starred -> {
                        val allStarred = remember(messagesByChat, user.uid) {
                            messagesByChat.values.flatten()
                                .filter { user.uid in it.starredBy && !it.isDeleted }
                                .sortedByDescending { it.createdAtMillis }
                        }
                        StarredMessagesScreen(
                            starredMessages = allStarred,
                            onBack = { route = KinRoute.ProfileSettings }
                        )
                    }

                    is KinRoute.SafetyNumber -> {
                        val peer = contacts.firstOrNull { it.uid == activeRoute.peerUid }
                        if (peer == null) {
                            route = KinRoute.Home
                        } else {
                            SafetyNumberScreen(
                                peerName = peer.displayName,
                                peerPin = peer.pin,
                                safetyNumber = viewModel.safetyNumberFor(peer),
                                onBack = {
                                    route = previousChatId?.let { KinRoute.ChatDetail(it) } ?: KinRoute.Home
                                    previousChatId = null
                                }
                            )
                        }
                    }
                }
            }

            // Full-screen Active Call Overlay
            BackHandler(enabled = activeCall != null) {
                // Keep the call screen visible until the user answers, declines, or hangs up.
            }
            AnimatedVisibility(
                visible = activeCall != null,
                enter = fadeIn(tween(220)),
                exit = fadeOut(tween(220))
            ) {
                activeCall?.let { call ->
                    androidx.compose.runtime.key(call.callId, call.peerUid) {
                        CallActiveScreen(
                            peerName = call.peerName,
                            peerAccentHex = call.peerAccentHex,
                            callType = call.callType,
                            isIncoming = call.isIncoming,
                            status = call.status,
                            audioStateLabel = callAudioStateLabel,
                            webRtcEngine = webRtcEngine,
                            onAnswerCall = { viewModel.answerActiveCall() },
                            onDeclineCall = { viewModel.declineActiveCall() },
                            onEndCall = { seconds -> viewModel.endActiveCall(seconds) },
                            onToggleMute = { viewModel.setCallMuted(it) },
                            onToggleSpeaker = { viewModel.setCallSpeaker(it) },
                            onToggleVideo = { viewModel.setCallVideoEnabled(it) },
                            onSwitchCamera = { viewModel.switchCallCamera() }
                        )
                    }
                }
            }
        }
    }

    if (showQrScanner) {
        QrScannerSheet(
            onDismiss = { showQrScanner = false },
            onPinScanned = { pin ->
                viewModel.sendPinInvite(pin, "Scanned your KinPin QR!") { chatId ->
                    route = KinRoute.ChatDetail(chatId)
                }
            }
        )
    }

    availableUpdate?.let { info ->
        UpdateDialog(
            updateInfo = info,
            downloadProgress = downloadProgress,
            isDownloading = isDownloadingUpdate,
            onConfirmUpdate = { viewModel.downloadAndInstallUpdate() },
            onDismiss = { viewModel.dismissUpdateDialog() }
        )
    }
}
