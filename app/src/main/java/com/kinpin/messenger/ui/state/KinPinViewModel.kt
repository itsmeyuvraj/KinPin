package com.kinpin.messenger.ui.state

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.messaging.FirebaseMessaging
import com.kinpin.messenger.KinPinApplication
import com.kinpin.messenger.data.FirebaseKinPinRepository
import com.kinpin.messenger.data.KinPinRepository
import com.kinpin.messenger.call.WebRtcCallEngine
import com.kinpin.messenger.domain.model.CallLog
import com.kinpin.messenger.domain.model.CallSignalType
import com.kinpin.messenger.domain.model.CallType
import com.kinpin.messenger.domain.model.Chat
import com.kinpin.messenger.domain.model.Message
import com.kinpin.messenger.domain.model.MessageType
import com.kinpin.messenger.domain.model.PinRequest
import com.kinpin.messenger.domain.model.StatusUpdate
import com.kinpin.messenger.domain.model.ThemeSettings
import com.kinpin.messenger.domain.model.UserProfile
import com.kinpin.messenger.domain.model.PinRequestStatus
import com.kinpin.messenger.domain.model.CallStatus
import com.kinpin.messenger.notifications.KinPinMessagingService
import com.kinpin.messenger.notifications.KinPinNotifier
import com.kinpin.messenger.update.AppUpdateInfo
import com.kinpin.messenger.update.UpdateChannel
import com.kinpin.messenger.update.UpdateManager
import android.content.Context
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import org.webrtc.PeerConnection
import java.util.concurrent.atomic.AtomicInteger

data class ActiveCallUi(
    val callId: String = "",
    val peerUid: String,
    val peerName: String,
    val peerPin: String,
    val peerAccentHex: String,
    val callType: CallType,
    val isIncoming: Boolean = false,
    val status: CallStatus = CallStatus.RINGING,
    val answeredAtMillis: Long? = null
)

data class PingEvent(
    val nonce: Long,
    val chatId: String,
    val senderName: String
)

data class NotificationTarget(
    val chatId: String? = null,
    val tab: String? = null,
    val openSettings: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
class KinPinViewModel(application: Application) : AndroidViewModel(application) {

    private val cryptoEngine = (application as KinPinApplication).cryptoEngine
    private val updateManager = UpdateManager(application)
    private val prefs = application.getSharedPreferences("kinpin_settings", Context.MODE_PRIVATE)
    private val auth: FirebaseAuth? = runCatching { FirebaseAuth.getInstance() }.getOrNull()
    private val appStartedAtMillis = System.currentTimeMillis()

    private val _repository = MutableStateFlow<KinPinRepository?>(null)

    private val _isAuthLoading = MutableStateFlow(false)
    val isAuthLoading: StateFlow<Boolean> = _isAuthLoading.asStateFlow()

    private val _isSavingProfile = MutableStateFlow(false)
    val isSavingProfile: StateFlow<Boolean> = _isSavingProfile.asStateFlow()

    private val _notificationsEnabled = MutableStateFlow(prefs.getBoolean("notifications_enabled", true))
    val notificationsEnabled: StateFlow<Boolean> = _notificationsEnabled.asStateFlow()

    private val _pendingNotificationTarget = MutableStateFlow<NotificationTarget?>(null)
    val pendingNotificationTarget: StateFlow<NotificationTarget?> = _pendingNotificationTarget.asStateFlow()

    private var isAppForeground: Boolean = true
    private var activeChatId: String? = null

    private val seenMessageIds = mutableSetOf<String>()
    private val baselinedChatIds = mutableSetOf<String>()
    private val seenReactions = mutableMapOf<String, Map<String, String>>()
    private val seenRequestStatuses = mutableMapOf<String, PinRequestStatus>()
    private val seenCallIds = mutableSetOf<String>()
    private val dismissedCallIds = mutableSetOf<String>()
    private val seenStatusIds = mutableSetOf<String>()

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    private val _themeSettings = MutableStateFlow(ThemeSettings())
    val themeSettings: StateFlow<ThemeSettings> = _themeSettings.asStateFlow()

    private val _updateChannel = MutableStateFlow(
        runCatching {
            UpdateChannel.valueOf(prefs.getString("update_channel", UpdateChannel.ALPHA.name) ?: UpdateChannel.ALPHA.name)
        }.getOrDefault(UpdateChannel.ALPHA)
    )
    val updateChannel: StateFlow<UpdateChannel> = _updateChannel.asStateFlow()

    private val _availableUpdate = MutableStateFlow<AppUpdateInfo?>(null)
    val availableUpdate: StateFlow<AppUpdateInfo?> = _availableUpdate.asStateFlow()

    private val _isCheckingUpdate = MutableStateFlow(false)
    val isCheckingUpdate: StateFlow<Boolean> = _isCheckingUpdate.asStateFlow()

    private val _isDownloadingUpdate = MutableStateFlow(false)
    val isDownloadingUpdate: StateFlow<Boolean> = _isDownloadingUpdate.asStateFlow()

    private val _downloadProgress = MutableStateFlow<Float?>(null)
    val downloadProgress: StateFlow<Float?> = _downloadProgress.asStateFlow()

    val currentVersionName: String
        get() = updateManager.currentVersionName

    private val _activeCall = MutableStateFlow<ActiveCallUi?>(null)
    val activeCall: StateFlow<ActiveCallUi?> = _activeCall.asStateFlow()

    private val _webRtcEngine = MutableStateFlow<WebRtcCallEngine?>(null)
    val webRtcEngine: StateFlow<WebRtcCallEngine?> = _webRtcEngine.asStateFlow()

    private val _callAudioStateLabel = MutableStateFlow("")
    val callAudioStateLabel: StateFlow<String> = _callAudioStateLabel.asStateFlow()

    private var activeWebRtcCallId: String? = null
    private var callSignalsJob: Job? = null
    private val activeCallIceIndex = AtomicInteger(0)
    private val handledSignalIds = mutableSetOf<String>()
    private var pendingAutoAnswerCallId: String? = null

    private val _pingEvent = MutableStateFlow(PingEvent(0L, "", ""))
    val pingEvent: StateFlow<PingEvent> = _pingEvent.asStateFlow()

    private val _toast = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toast = _toast.asSharedFlow()

    private val _cachedUser = MutableStateFlow<UserProfile?>(loadCachedUser())

    val currentUser: StateFlow<UserProfile?> = combine(
        _repository.flatMapLatest { it?.currentUser ?: flowOf(null) },
        _cachedUser
    ) { live, cached ->
        live ?: cached
    }.stateIn(viewModelScope, SharingStarted.Eagerly, _cachedUser.value)

    val contacts: StateFlow<List<UserProfile>> = _repository
        .flatMapLatest { it?.contacts ?: flowOf(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val chats: StateFlow<List<Chat>> = _repository
        .flatMapLatest { it?.chats ?: flowOf(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val messagesByChat: StateFlow<Map<String, List<Message>>> = _repository
        .flatMapLatest { it?.messagesByChat ?: flowOf(emptyMap()) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val pinRequests: StateFlow<List<PinRequest>> = _repository
        .flatMapLatest { it?.pinRequests ?: flowOf(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val statusUpdates: StateFlow<List<StatusUpdate>> = _repository
        .flatMapLatest { it?.statusUpdates ?: flowOf(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val callLogs: StateFlow<List<CallLog>> = _repository
        .flatMapLatest { it?.callLogs ?: flowOf(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    init {
        viewModelScope.launch {
            _repository
                .flatMapLatest { it?.currentUser ?: flowOf(null) }
                .collect { live ->
                    if (live != null) {
                        saveCachedUser(live)
                        _cachedUser.value = live
                    }
                }
        }
        viewModelScope.launch {
            _repository
                .flatMapLatest { it?.syncErrors ?: flowOf<String>() }
                .collect { msg -> showToast(msg) }
        }
        viewModelScope.launch {
            messagesByChat.collect { map -> handleMessagesForNotifications(map) }
        }
        viewModelScope.launch {
            pinRequests.collect { list -> handlePinRequestsForNotifications(list) }
        }
        viewModelScope.launch {
            combine(currentUser, callLogs) { me, list -> me to list }
                .collect { (me, list) ->
                    if (me != null) {
                        handleCallsForNotifications(me, list)
                    }
                }
        }
        viewModelScope.launch {
            statusUpdates.collect { list -> handleStatusUpdatesForNotifications(list) }
        }
        if (auth?.currentUser != null) {
            connectFirebaseRepository()
        }
        checkForUpdates(manual = false)
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        _notificationsEnabled.value = enabled
        prefs.edit().putBoolean("notifications_enabled", enabled).apply()
        showToast(if (enabled) "Notifications turned on" else "Notifications turned off")
    }

    fun setAppForeground(foreground: Boolean) {
        isAppForeground = foreground
        KinPinMessagingService.isAppInForeground = foreground
        if (foreground) {
            activeChatId?.let { KinPinNotifier.cancelChatNotification(getApplication(), it) }
        }
    }

    fun setActiveChatId(chatId: String?) {
        activeChatId = chatId
        KinPinMessagingService.activeChatId = chatId
        if (chatId != null) {
            KinPinNotifier.cancelChatNotification(getApplication(), chatId)
        }
    }

    fun setNotificationTarget(target: NotificationTarget) {
        _pendingNotificationTarget.value = target
    }

    fun consumeNotificationTarget() {
        _pendingNotificationTarget.value = null
    }

    private fun handleMessagesForNotifications(map: Map<String, List<Message>>) {
        val me = currentUser.value ?: return
        val enabled = _notificationsEnabled.value
        val app = getApplication<Application>()

        map.forEach { (chatId, messages) ->
            val isFirstLoadForChat = baselinedChatIds.add(chatId)
            messages.forEach { msg ->
                val wasSeen = !seenMessageIds.add(msg.id)
                val prevReactions = seenReactions[msg.id].orEmpty()
                seenReactions[msg.id] = msg.reactions

                if (isFirstLoadForChat || !enabled) return@forEach

                // 1. New incoming message or PING
                if (!wasSeen && msg.senderId != me.uid && !msg.isDeleted && msg.type != MessageType.SYSTEM) {
                    val isFresh = msg.createdAtMillis >= appStartedAtMillis - 15_000L
                    if (isFresh) {
                        val viewingThisChat = isAppForeground && activeChatId == chatId
                        if (msg.type == MessageType.PING) {
                            _pingEvent.value = PingEvent(System.currentTimeMillis(), chatId, msg.senderName)
                            if (!viewingThisChat) {
                                KinPinNotifier.notifyPing(app, chatId, msg.senderName)
                            }
                        } else if (!viewingThisChat) {
                            val preview = when (msg.type) {
                                MessageType.VOICE -> "Sent a voice note"
                                MessageType.IMAGE -> "Sent a photo"
                                MessageType.VIDEO -> "Sent a video"
                                MessageType.FILE -> msg.fileName.ifBlank { "Sent a file" }
                                else -> msg.body
                            }
                            KinPinNotifier.notifyMessage(app, chatId, msg.senderName, preview)
                        }
                    }
                }

                // 2. New reaction on one of my messages
                if (wasSeen && msg.senderId == me.uid && !msg.isDeleted) {
                    val viewingThisChat = isAppForeground && activeChatId == chatId
                    msg.reactions.forEach { (reactorUid, emoji) ->
                        if (reactorUid != me.uid && prevReactions[reactorUid] != emoji && !viewingThisChat) {
                            val reactorName = contacts.value.firstOrNull { it.uid == reactorUid }?.displayName ?: "A friend"
                            val snippet = msg.body.take(60)
                            KinPinNotifier.notifyReaction(app, chatId, reactorName, emoji, snippet)
                        }
                    }
                }
            }
        }
    }

    private fun handlePinRequestsForNotifications(list: List<PinRequest>) {
        val me = currentUser.value ?: return
        val enabled = _notificationsEnabled.value
        val app = getApplication<Application>()

        list.forEach { req ->
            val prevStatus = seenRequestStatuses.put(req.id, req.status)
            if (!enabled) return@forEach

            if (prevStatus == null && req.toUid == me.uid && req.status == PinRequestStatus.PENDING) {
                if (req.createdAtMillis >= appStartedAtMillis - 15_000L) {
                    KinPinNotifier.notifyPinRequest(app, req.id, req.fromName, req.fromPin, req.note)
                }
            } else if (prevStatus == PinRequestStatus.PENDING &&
                req.status == PinRequestStatus.ACCEPTED &&
                req.fromUid == me.uid
            ) {
                KinPinNotifier.notifyRequestAccepted(app, req.id, req.toName)
            }
        }
    }

    private fun handleCallsForNotifications(me: UserProfile, list: List<CallLog>) {
        val enabled = _notificationsEnabled.value
        val app = getApplication<Application>()

        // 1. Keep the active call screen synced with live server status.
        val current = _activeCall.value
        if (current != null && current.callId.isNotBlank()) {
            val matching = list.firstOrNull { it.id == current.callId }
            if (matching != null) {
                when (matching.status) {
                    CallStatus.ACTIVE -> {
                        KinPinNotifier.cancelCallNotification(app, matching.id)
                        val updated = current.copy(
                            status = CallStatus.ACTIVE,
                            answeredAtMillis = matching.answeredAtMillis ?: current.answeredAtMillis
                        )
                        if (current.status != CallStatus.ACTIVE ||
                            current.answeredAtMillis != updated.answeredAtMillis
                        ) {
                            _activeCall.value = updated
                        }
                        startWebRtcSession(updated, isCaller = !updated.isIncoming)
                    }
                    CallStatus.DECLINED, CallStatus.MISSED, CallStatus.ENDED -> {
                        dismissedCallIds.add(matching.id)
                        KinPinNotifier.cancelCallNotification(app, matching.id)
                        stopWebRtcSession()
                        _activeCall.value = null
                        val reason = when (matching.status) {
                            CallStatus.DECLINED -> "Call declined"
                            CallStatus.MISSED -> "Missed call"
                            else -> "Call ended"
                        }
                        showToast(reason)
                    }
                    CallStatus.RINGING -> Unit
                }
            }
        }

        // 2. Auto-open full-screen incoming call screen for fresh RINGING calls.
        list.forEach { call ->
            if (call.status != CallStatus.RINGING) {
                KinPinNotifier.cancelCallNotification(app, call.id)
                return@forEach
            }
            if (call.callerId == me.uid || call.id in dismissedCallIds) return@forEach

            val isFresh = call.createdAtMillis == 0L ||
                call.createdAtMillis >= appStartedAtMillis - 60_000L ||
                (System.currentTimeMillis() - call.createdAtMillis) <= 90_000L
            if (!isFresh) return@forEach

            val peerContact = contacts.value.firstOrNull { it.uid == call.callerId }
            val peerName = peerContact?.displayName ?: call.peerName.ifBlank { "KinPin Contact" }
            val peerPin = peerContact?.pin ?: call.peerPin
            val peerAccent = peerContact?.accentHex ?: call.peerAccentHex

            if (_activeCall.value == null) {
                _activeCall.value = ActiveCallUi(
                    callId = call.id,
                    peerUid = call.callerId,
                    peerName = peerName,
                    peerPin = peerPin,
                    peerAccentHex = peerAccent,
                    callType = call.callType,
                    isIncoming = true,
                    status = CallStatus.RINGING
                )
            }

            if (pendingAutoAnswerCallId == call.id) {
                pendingAutoAnswerCallId = null
                answerActiveCall()
            } else if (seenCallIds.add(call.id) && enabled && !isAppForeground) {
                KinPinNotifier.notifyIncomingCall(app, call.id, peerName, call.callType == CallType.VIDEO)
            }
        }
    }

    private fun handleStatusUpdatesForNotifications(list: List<StatusUpdate>) {
        val me = currentUser.value ?: return
        val enabled = _notificationsEnabled.value
        val app = getApplication<Application>()

        list.forEach { note ->
            if (!seenStatusIds.add(note.id)) return@forEach
            if (!enabled) return@forEach
            if (note.ownerId != me.uid && note.createdAtMillis >= appStartedAtMillis - 15_000L) {
                KinPinNotifier.notifyStatusUpdate(app, note.id, note.ownerName, note.moodEmoji, note.text)
            }
        }
    }

    fun setUpdateChannel(channel: UpdateChannel) {
        _updateChannel.value = channel
        prefs.edit().putString("update_channel", channel.name).apply()
        showToast("Update channel set to ${channel.label}")
    }

    fun checkForUpdates(manual: Boolean = true) {
        if (_isCheckingUpdate.value) return
        viewModelScope.launch {
            _isCheckingUpdate.value = true
            val info = updateManager.checkForUpdate(_updateChannel.value)
            _isCheckingUpdate.value = false
            if (info.isUpdateAvailable) {
                _availableUpdate.value = info
                if (!manual && _notificationsEnabled.value && info.latestVersionName.isNotBlank()) {
                    KinPinNotifier.notifyAppUpdateAvailable(getApplication(), info.latestVersionName)
                }
            } else if (manual) {
                showToast(info.statusMessage ?: "You're up to date ($currentVersionName)")
            }
        }
    }

    fun downloadAndInstallUpdate() {
        val info = _availableUpdate.value ?: return
        if (info.downloadUrl.isBlank() || _isDownloadingUpdate.value) return
        viewModelScope.launch {
            _isDownloadingUpdate.value = true
            _downloadProgress.value = 0f
            val apk = updateManager.downloadApk(info.downloadUrl) { progress ->
                _downloadProgress.value = progress
            }
            _isDownloadingUpdate.value = false
            _downloadProgress.value = null
            if (apk != null) {
                _availableUpdate.value = null
                updateManager.promptInstall(apk)
            } else {
                showToast("Failed to download update APK")
            }
        }
    }

    fun dismissUpdateDialog() {
        if (!_isDownloadingUpdate.value) {
            _availableUpdate.value = null
        }
    }

    fun signInWithGoogleIdToken(idToken: String) {
        val firebaseAuth = auth ?: run {
            _authError.value = "Couldn't connect right now. Please try again."
            return
        }
        viewModelScope.launch {
            _isAuthLoading.value = true
            _authError.value = null
            runCatching {
                val cred = GoogleAuthProvider.getCredential(idToken, null)
                firebaseAuth.signInWithCredential(cred).await()
                val repo = FirebaseKinPinRepository(firebaseAuth, cryptoEngine)
                repo.start()
                _repository.value = repo
                registerFcmToken(repo)
            }.onFailure { err ->
                _authError.value = err.message ?: "Couldn't sign in right now. Please try again."
            }
            _isAuthLoading.value = false
        }
    }

    fun reportAuthError(message: String) {
        _authError.value = message
    }

    fun signOut() {
        stopWebRtcSession()
        pendingAutoAnswerCallId = null
        val repoToClose = _repository.value
        val deviceId = KinPinMessagingService.getOrCreateDeviceId(getApplication())
        viewModelScope.launch {
            runCatching { repoToClose?.removeFcmToken(deviceId) }
            repoToClose?.stop()
            runCatching { auth?.signOut() }
        }
        clearCachedUser()
        _cachedUser.value = null
        _repository.value = null
        _activeCall.value = null
        seenMessageIds.clear()
        baselinedChatIds.clear()
        seenReactions.clear()
        seenRequestStatuses.clear()
        seenCallIds.clear()
        dismissedCallIds.clear()
        seenStatusIds.clear()
        activeChatId = null
    }

    private fun connectFirebaseRepository() {
        val firebaseAuth = auth ?: return
        viewModelScope.launch {
            if (_cachedUser.value == null) {
                _isAuthLoading.value = true
            }
            runCatching {
                val repo = FirebaseKinPinRepository(firebaseAuth, cryptoEngine)
                repo.start()
                _repository.value = repo
                registerFcmToken(repo)
            }.onFailure { err ->
                if (_cachedUser.value == null) {
                    _authError.value = err.message
                } else {
                    showToast("Connecting… check your internet if chats don't update")
                }
            }
            _isAuthLoading.value = false
        }
    }

    private fun registerFcmToken(repo: KinPinRepository) {
        val app = getApplication<Application>()
        val deviceId = KinPinMessagingService.getOrCreateDeviceId(app)
        KinPinMessagingService.getPendingToken(app)?.let { cached ->
            viewModelScope.launch { repo.syncFcmToken(deviceId, cached) }
        }
        runCatching {
            FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
                if (!token.isNullOrBlank()) {
                    KinPinMessagingService.savePendingToken(app, token)
                    viewModelScope.launch { repo.syncFcmToken(deviceId, token) }
                }
            }
        }
    }

    private fun loadCachedUser(): UserProfile? {
        val firebaseUser = auth?.currentUser ?: return null
        val cachedUid = prefs.getString("cached_uid", null)
        if (cachedUid == firebaseUser.uid) {
            return UserProfile(
                uid = firebaseUser.uid,
                pin = prefs.getString("cached_pin", "").orEmpty(),
                displayName = prefs.getString("cached_name", null)
                    ?.ifBlank { null }
                    ?: firebaseUser.displayName?.take(80)?.ifBlank { "KinPin User" }
                    ?: "KinPin User",
                photoUrl = prefs.getString("cached_photo", "").orEmpty(),
                bio = prefs.getString("cached_bio", "").orEmpty(),
                statusText = prefs.getString("cached_status", "").orEmpty(),
                statusEmoji = prefs.getString("cached_emoji", "💬") ?: "💬",
                accentHex = prefs.getString("cached_accent", "#0F766E") ?: "#0F766E",
                publicKey = prefs.getString("cached_pubkey", "").orEmpty()
            )
        }
        // First cold start after upgrading while already signed in to Firebase Auth.
        return UserProfile(
            uid = firebaseUser.uid,
            pin = "",
            displayName = firebaseUser.displayName?.take(80)?.ifBlank { "KinPin User" } ?: "KinPin User",
            photoUrl = firebaseUser.photoUrl?.toString().orEmpty()
        )
    }

    private fun saveCachedUser(profile: UserProfile) {
        prefs.edit()
            .putString("cached_uid", profile.uid)
            .putString("cached_pin", profile.pin)
            .putString("cached_name", profile.displayName)
            .putString("cached_photo", profile.photoUrl)
            .putString("cached_bio", profile.bio)
            .putString("cached_status", profile.statusText)
            .putString("cached_emoji", profile.statusEmoji)
            .putString("cached_accent", profile.accentHex)
            .putString("cached_pubkey", profile.publicKey)
            .apply()
    }

    private fun clearCachedUser() {
        prefs.edit()
            .remove("cached_uid")
            .remove("cached_pin")
            .remove("cached_name")
            .remove("cached_photo")
            .remove("cached_bio")
            .remove("cached_status")
            .remove("cached_emoji")
            .remove("cached_accent")
            .remove("cached_pubkey")
            .apply()
    }

    fun updateThemeSettings(settings: ThemeSettings) {
        _themeSettings.value = settings
    }

    fun showToast(message: String) {
        _toast.tryEmit(message)
    }

    fun sendPinInvite(rawPin: String, note: String, onChatReady: ((String) -> Unit)? = null) {
        val repo = _repository.value ?: return
        viewModelScope.launch {
            repo.sendPinInvite(rawPin, note)
                .onSuccess { chat ->
                    showToast("Added ${chat.title} — say hi!")
                    onChatReady?.invoke(chat.id)
                }
                .onFailure { showToast(it.message ?: "Could not add this PIN") }
        }
    }

    fun acceptPinRequest(req: PinRequest) {
        val repo = _repository.value ?: return
        viewModelScope.launch {
            repo.acceptPinRequest(req)
                .onSuccess { showToast("${req.fromName} added") }
                .onFailure { showToast(it.message ?: "Could not accept request") }
        }
    }

    fun declinePinRequest(req: PinRequest) {
        val repo = _repository.value ?: return
        viewModelScope.launch { repo.declinePinRequest(req) }
    }

    fun openChatWithContact(contact: UserProfile, onOpened: (String) -> Unit) {
        val repo = _repository.value ?: return
        viewModelScope.launch {
            repo.openOrCreateDirectChat(contact)
                .onSuccess { onOpened(it.id) }
                .onFailure { showToast(it.message ?: "Could not open chat") }
        }
    }

    fun sendText(chatId: String, text: String, replyTo: Message?) {
        val repo = _repository.value ?: return
        viewModelScope.launch {
            repo.sendTextMessage(chatId, text, replyTo)
                .onFailure { showToast(it.message ?: "Send failed") }
        }
    }

    fun editMessage(chatId: String, message: Message, newText: String) {
        val repo = _repository.value ?: return
        viewModelScope.launch { repo.editMessage(chatId, message, newText) }
    }

    fun unsendMessage(chatId: String, message: Message) {
        val repo = _repository.value ?: return
        viewModelScope.launch { repo.unsendMessage(chatId, message) }
    }

    fun sendPing(chatId: String, senderLabel: String = "You") {
        val repo = _repository.value ?: return
        _pingEvent.value = PingEvent(System.currentTimeMillis(), chatId, senderLabel)
        viewModelScope.launch {
            repo.sendPing(chatId)
                .onFailure { showToast(it.message ?: "Could not send PING!") }
        }
    }

    fun sendVoiceNote(chatId: String, durationMs: Long) {
        val repo = _repository.value ?: return
        viewModelScope.launch { repo.sendVoiceNote(chatId, durationMs) }
    }

    fun sendMedia(chatId: String, type: MessageType, fileName: String, sizeBytes: Long) {
        val repo = _repository.value ?: return
        viewModelScope.launch { repo.sendMedia(chatId, type, fileName, sizeBytes) }
    }

    fun toggleReaction(chatId: String, message: Message, emoji: String) {
        val repo = _repository.value ?: return
        viewModelScope.launch { repo.toggleReaction(chatId, message, emoji) }
    }

    fun toggleStar(chatId: String, message: Message) {
        val repo = _repository.value ?: return
        viewModelScope.launch {
            repo.toggleStar(chatId, message)
            showToast(if (currentUser.value?.uid in message.starredBy) "Removed from starred" else "Starred")
        }
    }

    fun setPinnedMessage(chatId: String, message: Message?) {
        val repo = _repository.value ?: return
        viewModelScope.launch { repo.setPinnedMessage(chatId, message) }
    }

    fun setDisappearingTimer(chatId: String, seconds: Long) {
        val repo = _repository.value ?: return
        viewModelScope.launch { repo.setDisappearingTimer(chatId, seconds) }
    }

    fun markChatRead(chatId: String) {
        val repo = _repository.value ?: return
        viewModelScope.launch { repo.markChatRead(chatId) }
    }

    fun postStatusUpdate(text: String, emoji: String, accentHex: String) {
        val repo = _repository.value ?: return
        viewModelScope.launch {
            repo.postStatusUpdate(text, emoji, accentHex)
                .onSuccess { showToast("Note posted for 24 hours") }
                .onFailure { showToast(it.message ?: "Could not post note") }
        }
    }

    fun toggleStatusLike(update: StatusUpdate) {
        val repo = _repository.value ?: return
        viewModelScope.launch { repo.toggleStatusLike(update) }
    }

    fun updateProfile(statusText: String, bio: String) {
        if (_isSavingProfile.value) return
        val repo = _repository.value ?: return
        viewModelScope.launch {
            _isSavingProfile.value = true
            try {
                repo.updateProfile(statusText, bio)
                    .onSuccess { showToast("Profile saved") }
                    .onFailure { showToast("Couldn't save profile. Please try again.") }
            } finally {
                _isSavingProfile.value = false
            }
        }
    }

    fun handleIncomingCallIntent(callId: String, autoAnswer: Boolean) {
        if (callId.isBlank()) return
        KinPinNotifier.cancelCallNotification(getApplication<Application>(), callId)
        val cur = _activeCall.value
        if (cur != null && cur.callId == callId) {
            if (autoAnswer && cur.status == CallStatus.RINGING) {
                answerActiveCall()
            }
            return
        }
        val existing = callLogs.value.firstOrNull { it.id == callId }
        val me = currentUser.value
        if (existing != null && me != null && existing.status == CallStatus.RINGING && existing.callerId != me.uid) {
            val peerContact = contacts.value.firstOrNull { it.uid == existing.callerId }
            val ui = ActiveCallUi(
                callId = existing.id,
                peerUid = existing.callerId,
                peerName = peerContact?.displayName ?: existing.peerName.ifBlank { "KinPin Contact" },
                peerPin = peerContact?.pin ?: existing.peerPin,
                peerAccentHex = peerContact?.accentHex ?: existing.peerAccentHex,
                callType = existing.callType,
                isIncoming = true,
                status = CallStatus.RINGING
            )
            _activeCall.value = ui
            if (autoAnswer) {
                answerActiveCall()
            }
        } else if (autoAnswer) {
            pendingAutoAnswerCallId = callId
        }
    }

    fun startCall(peerUid: String, peerName: String, peerPin: String, peerAccentHex: String, callType: CallType) {
        if (_activeCall.value != null) return
        val repo = _repository.value ?: return
        viewModelScope.launch {
            repo.initiateCall(peerUid, callType)
                .onSuccess { callId ->
                    _activeCall.value = ActiveCallUi(
                        callId = callId,
                        peerUid = peerUid,
                        peerName = peerName,
                        peerPin = peerPin,
                        peerAccentHex = peerAccentHex,
                        callType = callType,
                        isIncoming = false,
                        status = CallStatus.RINGING
                    )
                }
                .onFailure { err ->
                    val message = if (err.message?.contains("PERMISSION_DENIED", ignoreCase = true) == true) {
                        "Ask your friend to accept your request before calling"
                    } else {
                        err.message ?: "Could not start call"
                    }
                    showToast(message)
                }
        }
    }

    fun answerActiveCall() {
        val call = _activeCall.value ?: return
        if (call.callId.isBlank() || call.status == CallStatus.ACTIVE) return
        val repo = _repository.value ?: return
        val app = getApplication<Application>()
        viewModelScope.launch {
            repo.answerCall(call.callId)
                .onSuccess {
                    KinPinNotifier.cancelCallNotification(app, call.callId)
                    val cur = _activeCall.value
                    if (cur != null && cur.callId == call.callId) {
                        val updated = cur.copy(status = CallStatus.ACTIVE)
                        _activeCall.value = updated
                        startWebRtcSession(updated, isCaller = false)
                    }
                }
                .onFailure { err ->
                    showToast(err.message ?: "Could not answer call")
                }
        }
    }

    fun declineActiveCall() {
        val call = _activeCall.value ?: return
        stopWebRtcSession()
        _activeCall.value = null
        if (call.callId.isNotBlank()) {
            dismissedCallIds.add(call.callId)
            KinPinNotifier.cancelCallNotification(getApplication<Application>(), call.callId)
        }
        val repo = _repository.value ?: return
        if (call.callId.isNotBlank()) {
            viewModelScope.launch { repo.declineCall(call.callId) }
        }
    }

    fun endActiveCall(durationSeconds: Long) {
        val call = _activeCall.value ?: return
        stopWebRtcSession()
        _activeCall.value = null
        if (call.callId.isNotBlank()) {
            dismissedCallIds.add(call.callId)
            KinPinNotifier.cancelCallNotification(getApplication<Application>(), call.callId)
        }
        val repo = _repository.value ?: return
        if (call.callId.isBlank()) return
        viewModelScope.launch {
            when {
                call.status == CallStatus.RINGING && !call.isIncoming -> repo.cancelCall(call.callId)
                call.status == CallStatus.RINGING && call.isIncoming -> repo.declineCall(call.callId)
                else -> repo.endCall(call.callId, durationSeconds)
            }
        }
    }

    private fun startWebRtcSession(call: ActiveCallUi, isCaller: Boolean) {
        if (call.callId.isBlank()) return
        if (activeWebRtcCallId == call.callId && _webRtcEngine.value != null) return
        val repo = _repository.value ?: return
        val me = currentUser.value ?: return

        stopWebRtcSession()
        activeWebRtcCallId = call.callId
        activeCallIceIndex.set(0)
        handledSignalIds.clear()
        _callAudioStateLabel.value = "Connecting audio…"

        val engine = WebRtcCallEngine(
            context = getApplication<Application>(),
            isVideoCall = call.callType == CallType.VIDEO,
            onLocalOffer = { sdp ->
                viewModelScope.launch {
                    repo.sendCallOffer(call.callId, sdp)
                        .onFailure { _callAudioStateLabel.value = "Audio signaling error" }
                }
            },
            onLocalAnswer = { sdp ->
                viewModelScope.launch {
                    repo.sendCallAnswer(call.callId, sdp)
                        .onFailure { _callAudioStateLabel.value = "Audio signaling error" }
                }
            },
            onLocalIceCandidate = { candidate, sdpMid, sdpMLineIndex ->
                val idx = activeCallIceIndex.getAndIncrement()
                if (idx < 50) {
                    viewModelScope.launch {
                        repo.sendIceCandidate(call.callId, idx, candidate, sdpMid, sdpMLineIndex)
                    }
                }
            },
            onIceStateChanged = { state ->
                _callAudioStateLabel.value = when (state) {
                    PeerConnection.IceConnectionState.CONNECTED,
                    PeerConnection.IceConnectionState.COMPLETED -> ""
                    PeerConnection.IceConnectionState.DISCONNECTED -> "Reconnecting…"
                    PeerConnection.IceConnectionState.FAILED -> "Audio connection failed"
                    PeerConnection.IceConnectionState.CLOSED -> ""
                    else -> "Connecting audio…"
                }
            },
            onError = { msg ->
                _callAudioStateLabel.value = msg
            }
        )
        _webRtcEngine.value = engine

        callSignalsJob = viewModelScope.launch {
            repo.observeCallSignals(call.callId).collect { signals ->
                val activeEngine = _webRtcEngine.value ?: return@collect
                signals.forEach { sig ->
                    if (sig.senderId == me.uid) return@forEach
                    if (!handledSignalIds.add(sig.id)) return@forEach
                    when (sig.type) {
                        CallSignalType.OFFER -> {
                            val sdp = sig.sdp
                            if (!isCaller && !sdp.isNullOrBlank()) {
                                activeEngine.handleRemoteOffer(sdp)
                            }
                        }
                        CallSignalType.ANSWER -> {
                            val sdp = sig.sdp
                            if (isCaller && !sdp.isNullOrBlank()) {
                                activeEngine.handleRemoteAnswer(sdp)
                            }
                        }
                        CallSignalType.ICE -> {
                            val cand = sig.candidate
                            if (!cand.isNullOrBlank()) {
                                activeEngine.addRemoteIceCandidate(
                                    candidate = cand,
                                    sdpMid = sig.sdpMid,
                                    sdpMLineIndex = sig.sdpMLineIndex ?: 0
                                )
                            }
                        }
                    }
                }
            }
        }

        if (isCaller) {
            engine.createOffer()
        }
    }

    private fun stopWebRtcSession() {
        callSignalsJob?.cancel()
        callSignalsJob = null
        activeWebRtcCallId = null
        handledSignalIds.clear()
        activeCallIceIndex.set(0)
        _callAudioStateLabel.value = ""
        val old = _webRtcEngine.value
        _webRtcEngine.value = null
        if (old != null) {
            runCatching { old.release() }
        }
    }

    fun setCallMuted(muted: Boolean) {
        _webRtcEngine.value?.setMuted(muted)
    }

    fun setCallSpeaker(speakerOn: Boolean) {
        _webRtcEngine.value?.setSpeakerEnabled(speakerOn)
    }

    fun setCallVideoEnabled(enabled: Boolean) {
        _webRtcEngine.value?.setVideoEnabled(enabled)
    }

    fun switchCallCamera() {
        _webRtcEngine.value?.switchCamera()
    }

    fun safetyNumberFor(peer: UserProfile): String {
        return _repository.value?.computeSafetyNumber(peer) ?: ""
    }

    override fun onCleared() {
        super.onCleared()
        stopWebRtcSession()
        _repository.value?.stop()
    }
}
