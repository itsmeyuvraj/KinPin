package com.kinpin.messenger.call

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.util.Log
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.MediaStreamTrack
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Self-contained 1:1 WebRTC voice and video engine.
 * Signaling (SDP offer/answer + ICE candidates) is exchanged via Firestore callbacks.
 */
class WebRtcCallEngine(
    private val context: Context,
    private val isVideoCall: Boolean,
    private val onLocalOffer: (sdp: String) -> Unit,
    private val onLocalAnswer: (sdp: String) -> Unit,
    private val onLocalIceCandidate: (candidate: String, sdpMid: String?, sdpMLineIndex: Int) -> Unit,
    private val onIceStateChanged: (state: PeerConnection.IceConnectionState) -> Unit,
    private val onError: (message: String) -> Unit
) {
    val eglBase: EglBase = EglBase.create()

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val disposed = AtomicBoolean(false)
    private val remoteDescSet = AtomicBoolean(false)
    private val pendingIce = mutableListOf<IceCandidate>()
    private val lock = Any()

    private var previousAudioMode: Int = AudioManager.MODE_NORMAL
    private var previousSpeakerOn: Boolean = false
    private var focusRequest: AudioFocusRequest? = null

    private var factory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var audioDeviceModule: JavaAudioDeviceModule? = null
    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var videoSource: VideoSource? = null
    private var localVideoTrack: VideoTrack? = null
    private var remoteVideoTrack: VideoTrack? = null
    private var videoCapturer: CameraVideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null

    private var localRenderer: SurfaceViewRenderer? = null
    private var remoteRenderer: SurfaceViewRenderer? = null

    init {
        initFactory()
        configureAudioForCall(speakerOn = isVideoCall)
        createPeerConnection()
    }

    private fun initFactory() {
        ensureWebRtcInitialized(context.applicationContext)

        val adm = JavaAudioDeviceModule.builder(context.applicationContext)
            .setUseHardwareAcousticEchoCanceler(true)
            .setUseHardwareNoiseSuppressor(true)
            .setAudioRecordErrorCallback(object : JavaAudioDeviceModule.AudioRecordErrorCallback {
                override fun onWebRtcAudioRecordInitError(errorMessage: String?) {
                    Log.e(TAG, "Audio record init error: $errorMessage")
                }

                override fun onWebRtcAudioRecordStartError(
                    errorCode: JavaAudioDeviceModule.AudioRecordStartErrorCode?,
                    errorMessage: String?
                ) {
                    Log.e(TAG, "Audio record start error: $errorCode $errorMessage")
                }

                override fun onWebRtcAudioRecordError(errorMessage: String?) {
                    Log.e(TAG, "Audio record error: $errorMessage")
                }
            })
            .setAudioTrackErrorCallback(object : JavaAudioDeviceModule.AudioTrackErrorCallback {
                override fun onWebRtcAudioTrackInitError(errorMessage: String?) {
                    Log.e(TAG, "Audio track init error: $errorMessage")
                }

                override fun onWebRtcAudioTrackStartError(
                    errorCode: JavaAudioDeviceModule.AudioTrackStartErrorCode?,
                    errorMessage: String?
                ) {
                    Log.e(TAG, "Audio track start error: $errorCode $errorMessage")
                }

                override fun onWebRtcAudioTrackError(errorMessage: String?) {
                    Log.e(TAG, "Audio track error: $errorMessage")
                }
            })
            .createAudioDeviceModule()
        audioDeviceModule = adm

        factory = PeerConnectionFactory.builder()
            .setAudioDeviceModule(adm)
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(eglBase.eglBaseContext, true, true))
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(eglBase.eglBaseContext))
            .createPeerConnectionFactory()
    }

    private fun createPeerConnection() {
        val f = factory ?: return
        val iceServers = listOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun2.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun3.l.google.com:19302").createIceServer()
        )
        val config = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }

        val pc = f.createPeerConnection(config, object : PeerConnection.Observer {
            override fun onSignalingChange(state: PeerConnection.SignalingState?) {
                Log.d(TAG, "Signaling state: $state")
            }

            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                Log.d(TAG, "ICE state: $state")
                if (state != null && !disposed.get()) {
                    onIceStateChanged(state)
                }
            }

            override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit

            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {
                Log.d(TAG, "ICE gathering: $state")
            }

            override fun onIceCandidate(candidate: IceCandidate?) {
                if (candidate == null || disposed.get()) return
                onLocalIceCandidate(candidate.sdp, candidate.sdpMid, candidate.sdpMLineIndex)
            }

            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit
            override fun onAddStream(stream: MediaStream?) = Unit
            override fun onRemoveStream(stream: MediaStream?) = Unit
            override fun onDataChannel(dc: DataChannel?) = Unit
            override fun onRenegotiationNeeded() = Unit

            override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
                val track = receiver?.track() ?: return
                if (track.kind() == MediaStreamTrack.AUDIO_TRACK_KIND) {
                    track.setEnabled(true)
                    Log.d(TAG, "Remote audio track attached")
                } else if (track is VideoTrack) {
                    remoteVideoTrack = track
                    remoteRenderer?.let { renderer ->
                        runCatching { track.addSink(renderer) }
                    }
                    Log.d(TAG, "Remote video track attached")
                }
            }

            override fun onTrack(transceiver: RtpTransceiver?) {
                val track = transceiver?.receiver?.track() ?: return
                if (track.kind() == MediaStreamTrack.AUDIO_TRACK_KIND) {
                    track.setEnabled(true)
                } else if (track is VideoTrack) {
                    remoteVideoTrack = track
                    remoteRenderer?.let { renderer ->
                        runCatching { track.addSink(renderer) }
                    }
                }
            }
        })

        if (pc == null) {
            onError("Could not initialize call audio")
            return
        }
        peerConnection = pc

        val audioConstraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googHighpassFilter", "true"))
        }
        val aSource = f.createAudioSource(audioConstraints)
        audioSource = aSource
        val aTrack = f.createAudioTrack("kinpin_audio_0", aSource).apply { setEnabled(true) }
        localAudioTrack = aTrack
        pc.addTrack(aTrack, listOf("kinpin_stream"))

        if (isVideoCall) {
            setupVideoTrack(f, pc)
        }
    }

    private fun setupVideoTrack(f: PeerConnectionFactory, pc: PeerConnection) {
        runCatching {
            val capturer = createCameraCapturer(context) ?: return
            videoCapturer = capturer
            val vSource = f.createVideoSource(capturer.isScreencast)
            videoSource = vSource
            val helper = SurfaceTextureHelper.create("KinPinCaptureThread", eglBase.eglBaseContext)
            surfaceTextureHelper = helper
            capturer.initialize(helper, context.applicationContext, vSource.capturerObserver)
            capturer.startCapture(640, 480, 24)
            val vTrack = f.createVideoTrack("kinpin_video_0", vSource).apply { setEnabled(true) }
            localVideoTrack = vTrack
            localRenderer?.let { renderer -> runCatching { vTrack.addSink(renderer) } }
            pc.addTrack(vTrack, listOf("kinpin_stream"))
        }.onFailure { err ->
            Log.w(TAG, "Video capture unavailable, continuing with audio: ${err.message}", err)
        }
    }

    private fun createCameraCapturer(context: Context): CameraVideoCapturer? {
        val enumerator = Camera2Enumerator(context)
        val devices = enumerator.deviceNames
        // Prefer front camera for video calls.
        devices.firstOrNull { enumerator.isFrontFacing(it) }?.let { name ->
            enumerator.createCapturer(name, null)?.let { return it }
        }
        devices.firstOrNull { !enumerator.isFrontFacing(it) }?.let { name ->
            enumerator.createCapturer(name, null)?.let { return it }
        }
        return null
    }

    fun attachLocalRenderer(renderer: SurfaceViewRenderer?) {
        runCatching { localRenderer?.let { old -> localVideoTrack?.removeSink(old) } }
        localRenderer = renderer
        if (renderer != null) {
            runCatching { localVideoTrack?.addSink(renderer) }
        }
    }

    fun attachRemoteRenderer(renderer: SurfaceViewRenderer?) {
        runCatching { remoteRenderer?.let { old -> remoteVideoTrack?.removeSink(old) } }
        remoteRenderer = renderer
        if (renderer != null) {
            runCatching { remoteVideoTrack?.addSink(renderer) }
        }
    }

    fun createOffer() {
        val pc = peerConnection ?: return
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (isVideoCall) "true" else "false"))
        }
        pc.createOffer(object : SimpleSdpObserver("createOffer") {
            override fun onCreateSuccess(desc: SessionDescription?) {
                if (desc == null || disposed.get()) return
                pc.setLocalDescription(object : SimpleSdpObserver("setLocalOffer") {
                    override fun onSetSuccess() {
                        if (!disposed.get()) {
                            onLocalOffer(desc.description)
                        }
                    }

                    override fun onSetFailure(error: String?) {
                        Log.e(TAG, "setLocalOffer failed: $error")
                    }
                }, desc)
            }

            override fun onCreateFailure(error: String?) {
                Log.e(TAG, "createOffer failed: $error")
                onError("Could not start call audio")
            }
        }, constraints)
    }

    fun handleRemoteOffer(sdp: String) {
        val pc = peerConnection ?: return
        if (disposed.get()) return
        val offer = SessionDescription(SessionDescription.Type.OFFER, sdp)
        pc.setRemoteDescription(object : SimpleSdpObserver("setRemoteOffer") {
            override fun onSetSuccess() {
                if (disposed.get()) return
                remoteDescSet.set(true)
                drainPendingIceCandidates()
                val constraints = MediaConstraints().apply {
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (isVideoCall) "true" else "false"))
                }
                pc.createAnswer(object : SimpleSdpObserver("createAnswer") {
                    override fun onCreateSuccess(desc: SessionDescription?) {
                        if (desc == null || disposed.get()) return
                        pc.setLocalDescription(object : SimpleSdpObserver("setLocalAnswer") {
                            override fun onSetSuccess() {
                                if (!disposed.get()) {
                                    onLocalAnswer(desc.description)
                                }
                            }

                            override fun onSetFailure(error: String?) {
                                Log.e(TAG, "setLocalAnswer failed: $error")
                            }
                        }, desc)
                    }

                    override fun onCreateFailure(error: String?) {
                        Log.e(TAG, "createAnswer failed: $error")
                        onError("Could not connect call audio")
                    }
                }, constraints)
            }

            override fun onSetFailure(error: String?) {
                Log.e(TAG, "setRemoteOffer failed: $error")
            }
        }, offer)
    }

    fun handleRemoteAnswer(sdp: String) {
        val pc = peerConnection ?: return
        if (disposed.get()) return
        val answer = SessionDescription(SessionDescription.Type.ANSWER, sdp)
        pc.setRemoteDescription(object : SimpleSdpObserver("setRemoteAnswer") {
            override fun onSetSuccess() {
                if (disposed.get()) return
                remoteDescSet.set(true)
                drainPendingIceCandidates()
            }

            override fun onSetFailure(error: String?) {
                Log.e(TAG, "setRemoteAnswer failed: $error")
            }
        }, answer)
    }

    fun addRemoteIceCandidate(candidate: String, sdpMid: String?, sdpMLineIndex: Int) {
        if (disposed.get()) return
        val ice = IceCandidate(sdpMid ?: "0", sdpMLineIndex, candidate)
        if (remoteDescSet.get()) {
            runCatching { peerConnection?.addIceCandidate(ice) }
        } else {
            synchronized(lock) {
                if (pendingIce.size < 200) {
                    pendingIce.add(ice)
                }
            }
        }
    }

    private fun drainPendingIceCandidates() {
        val pc = peerConnection ?: return
        val items = synchronized(lock) {
            val copy = pendingIce.toList()
            pendingIce.clear()
            copy
        }
        items.forEach { ice -> runCatching { pc.addIceCandidate(ice) } }
    }

    fun setMuted(muted: Boolean) {
        runCatching { localAudioTrack?.setEnabled(!muted) }
    }

    fun setVideoEnabled(enabled: Boolean) {
        runCatching { localVideoTrack?.setEnabled(enabled) }
    }

    fun switchCamera() {
        runCatching { videoCapturer?.switchCamera(null) }
    }

    fun setSpeakerEnabled(speakerOn: Boolean) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val devices = audioManager.availableCommunicationDevices
                val targetType = if (speakerOn) {
                    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
                } else {
                    AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
                }
                val device = devices.firstOrNull { it.type == targetType }
                if (device != null) {
                    audioManager.setCommunicationDevice(device)
                } else if (!speakerOn) {
                    audioManager.clearCommunicationDevice()
                }
            } else {
                @Suppress("DEPRECATION")
                audioManager.isSpeakerphoneOn = speakerOn
            }
        }.onFailure { err ->
            Log.w(TAG, "Failed to update speaker route: ${err.message}")
        }
    }

    private fun configureAudioForCall(speakerOn: Boolean) {
        runCatching {
            previousAudioMode = audioManager.mode
            @Suppress("DEPRECATION")
            previousSpeakerOn = audioManager.isSpeakerphoneOn

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(attrs)
                    .build()
                focusRequest = req
                audioManager.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                audioManager.requestAudioFocus(null, AudioManager.STREAM_VOICE_CALL, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            }

            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            setSpeakerEnabled(speakerOn)
        }.onFailure { err ->
            Log.w(TAG, "Audio focus setup warning: ${err.message}")
        }
    }

    private fun restoreAudio() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                audioManager.clearCommunicationDevice()
            } else {
                @Suppress("DEPRECATION")
                audioManager.isSpeakerphoneOn = previousSpeakerOn
            }
            audioManager.mode = previousAudioMode
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
                focusRequest = null
            }
        }
    }

    fun release() {
        if (!disposed.compareAndSet(false, true)) return
        runCatching { localRenderer?.let { localVideoTrack?.removeSink(it) } }
        runCatching { remoteRenderer?.let { remoteVideoTrack?.removeSink(it) } }
        localRenderer = null
        remoteRenderer = null

        runCatching { videoCapturer?.stopCapture() }
        runCatching { videoCapturer?.dispose() }
        videoCapturer = null

        runCatching { surfaceTextureHelper?.dispose() }
        surfaceTextureHelper = null

        runCatching { localVideoTrack?.dispose() }
        localVideoTrack = null
        runCatching { videoSource?.dispose() }
        videoSource = null

        runCatching { localAudioTrack?.dispose() }
        localAudioTrack = null
        runCatching { audioSource?.dispose() }
        audioSource = null

        runCatching { peerConnection?.close() }
        runCatching { peerConnection?.dispose() }
        peerConnection = null

        runCatching { factory?.dispose() }
        factory = null

        runCatching { audioDeviceModule?.release() }
        audioDeviceModule = null

        runCatching { eglBase.release() }
        restoreAudio()
    }

    private open class SimpleSdpObserver(private val tag: String) : SdpObserver {
        override fun onCreateSuccess(desc: SessionDescription?) = Unit
        override fun onSetSuccess() = Unit
        override fun onCreateFailure(error: String?) {
            Log.e(TAG, "$tag create failure: $error")
        }
        override fun onSetFailure(error: String?) {
            Log.e(TAG, "$tag set failure: $error")
        }
    }

    companion object {
        private const val TAG = "KinPinWebRTC"
        private val initialized = AtomicBoolean(false)

        private fun ensureWebRtcInitialized(appContext: Context) {
            if (initialized.compareAndSet(false, true)) {
                val options = PeerConnectionFactory.InitializationOptions.builder(appContext)
                    .setEnableInternalTracer(false)
                    .createInitializationOptions()
                PeerConnectionFactory.initialize(options)
            }
        }
    }
}
