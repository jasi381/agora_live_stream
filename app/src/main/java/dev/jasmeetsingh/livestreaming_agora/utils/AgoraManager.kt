package dev.jasmeetsingh.livestreaming_agora.utils


import android.content.Context
import android.util.Log
import android.view.SurfaceView
import dagger.hilt.android.qualifiers.ApplicationContext
import io.agora.rtc2.ChannelMediaOptions
import io.agora.rtc2.Constants
import io.agora.rtc2.IRtcEngineEventHandler
import io.agora.rtc2.RtcEngine
import io.agora.rtc2.RtcEngineConfig
import io.agora.rtc2.video.VideoCanvas
import io.agora.rtc2.video.VideoEncoderConfiguration
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

sealed class AgoraEvent {
    data class UserJoined(val uid: Int) : AgoraEvent()
    data class UserOffline(val uid: Int) : AgoraEvent()
    data class RemoteVideoMuted(val uid: Int, val muted: Boolean) : AgoraEvent()
    data object JoinedChannel : AgoraEvent()
    data class Error(val code: Int, val message: String) : AgoraEvent()
}

@Singleton
class AgoraManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private var rtcEngine: RtcEngine? = null

    private val _isInitialized = MutableStateFlow(false)
    val isInitialized: StateFlow<Boolean> = _isInitialized.asStateFlow()

    private val _remoteUsers = MutableStateFlow<Set<Int>>(emptySet())
    val remoteUsers: StateFlow<Set<Int>> = _remoteUsers.asStateFlow()

    private val _events = MutableSharedFlow<AgoraEvent>(extraBufferCapacity = 10)
    val events = _events.asSharedFlow()

    private val eventHandler = object : IRtcEngineEventHandler() {
        override fun onJoinChannelSuccess(channel: String?, uid: Int, elapsed: Int) {
            Log.d(TAG, "onJoinChannelSuccess: channel=$channel, uid=$uid")
            _events.tryEmit(AgoraEvent.JoinedChannel)
        }

        override fun onUserJoined(uid: Int, elapsed: Int) {
            Log.d(TAG, "onUserJoined: uid=$uid")
            _remoteUsers.value = _remoteUsers.value + uid
            _events.tryEmit(AgoraEvent.UserJoined(uid))
        }

        override fun onUserOffline(uid: Int, reason: Int) {
            Log.d(TAG, "onUserOffline: uid=$uid, reason=$reason")
            _remoteUsers.value = _remoteUsers.value - uid
            _events.tryEmit(AgoraEvent.UserOffline(uid))
        }

        override fun onError(err: Int) {
            val msg = RtcEngine.getErrorDescription(err)
            Log.e(TAG, "onError: code=$err, msg=$msg")
            _events.tryEmit(AgoraEvent.Error(err, msg))
        }

        override fun onRemoteVideoStateChanged(uid: Int, state: Int, reason: Int, elapsed: Int) {
            Log.d(TAG, "onRemoteVideoStateChanged: uid=$uid, state=$state, reason=$reason")
            // state 0 = stopped, reason 5 = remote user muted
            // state 2 = decoding, reason 6 = remote user unmuted
            val muted = state == 0 && reason == 5
            val unmuted = state == 2 && reason == 6
            if (muted || unmuted) {
                _events.tryEmit(AgoraEvent.RemoteVideoMuted(uid, muted))
            }
        }

        override fun onFirstRemoteVideoFrame(uid: Int, width: Int, height: Int, elapsed: Int) {
            Log.d(TAG, "onFirstRemoteVideoFrame: uid=$uid, ${width}x$height")
        }

        override fun onFirstLocalVideoFrame(source: Constants.VideoSourceType?, width: Int, height: Int, elapsed: Int) {
            Log.d(TAG, "onFirstLocalVideoFrame: ${width}x$height")
        }
    }

    fun initialize(): Boolean {
        if (rtcEngine != null) {
            Log.d(TAG, "Engine already initialized, rtcEngine=$rtcEngine")
            return true
        }

        Log.d(TAG, "Creating RtcEngine with APP_ID=${AgoraConfig.APP_ID}, context=$context")

        try {
            val config = RtcEngineConfig()
            config.mContext = context
            config.mAppId = AgoraConfig.APP_ID
            config.mEventHandler = eventHandler

            val engine = RtcEngine.create(config)
            Log.d(TAG, "RtcEngine.create() returned: $engine")

            engine.enableVideo()
            engine.enableAudio()
            engine.setVideoEncoderConfiguration(
                VideoEncoderConfiguration(
                    VideoEncoderConfiguration.VD_1280x720,
                    VideoEncoderConfiguration.FRAME_RATE.FRAME_RATE_FPS_30,
                    VideoEncoderConfiguration.STANDARD_BITRATE,
                    VideoEncoderConfiguration.ORIENTATION_MODE.ORIENTATION_MODE_ADAPTIVE
                )
            )
            rtcEngine = engine
            _isInitialized.value = true
            Log.d(TAG, "Engine initialized successfully")
            return true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize engine", e)
            return false
        }
    }

    fun joinChannel(
        channelName: String,
        isBroadcaster: Boolean,
        uid: Int = 0
    ) {
        val engine = rtcEngine
        if (engine == null) {
            Log.e(TAG, "joinChannel FAILED: rtcEngine is null!")
            _events.tryEmit(AgoraEvent.Error(-1, "Engine not initialized"))
            return
        }

        val role = if (isBroadcaster) {
            Constants.CLIENT_ROLE_BROADCASTER
        } else {
            Constants.CLIENT_ROLE_AUDIENCE
        }

        val options = ChannelMediaOptions().apply {
            channelProfile = Constants.CHANNEL_PROFILE_LIVE_BROADCASTING
            clientRoleType = role
            publishMicrophoneTrack = isBroadcaster
            publishCameraTrack = isBroadcaster
            autoSubscribeAudio = true
            autoSubscribeVideo = true
        }

        // If audience, set low latency for interactive streaming
        if (!isBroadcaster) {
            options.audienceLatencyLevel = Constants.AUDIENCE_LATENCY_LEVEL_LOW_LATENCY
        }

        val token = AgoraConfig.TOKEN.ifEmpty { null }
        Log.d(TAG, "joinChannel: channel=$channelName, role=${if (isBroadcaster) "broadcaster" else "audience"}, token=${if (token == null) "null" else "present"}")
        val result = engine.joinChannel(token, channelName, uid, options)
        Log.d(TAG, "joinChannel result: $result (0=success)")
    }

    fun setupLocalVideo(surfaceView: SurfaceView) {
        val engine = rtcEngine
        if (engine == null) {
            Log.e(TAG, "setupLocalVideo FAILED: rtcEngine is null!")
            return
        }
        Log.d(TAG, "setupLocalVideo: surfaceView=$surfaceView")
        engine.startPreview()
        val canvas = VideoCanvas(surfaceView, VideoCanvas.RENDER_MODE_HIDDEN, 0)
        engine.setupLocalVideo(canvas)
    }

    fun setupRemoteVideo(surfaceView: SurfaceView, uid: Int) {
        val engine = rtcEngine
        if (engine == null) {
            Log.e(TAG, "setupRemoteVideo FAILED: rtcEngine is null!")
            return
        }
        Log.d(TAG, "setupRemoteVideo: uid=$uid, surfaceView=$surfaceView")
        val canvas = VideoCanvas(surfaceView, VideoCanvas.RENDER_MODE_HIDDEN, uid)
        engine.setupRemoteVideo(canvas)
    }

    fun leaveChannel() {
        Log.d(TAG, "leaveChannel")
        rtcEngine?.stopPreview()
        rtcEngine?.leaveChannel()
        _remoteUsers.value = emptySet()
    }

    fun toggleMic(muted: Boolean) {
        rtcEngine?.muteLocalAudioStream(muted)
    }

    fun toggleCamera(disabled: Boolean) {
        rtcEngine?.muteLocalVideoStream(disabled)
    }

    fun switchCamera() {
        rtcEngine?.switchCamera()
    }

    fun getEngine(): RtcEngine? = rtcEngine

    fun destroy() {
        Log.d(TAG, "destroy")
        rtcEngine?.stopPreview()
        rtcEngine?.leaveChannel()
        RtcEngine.destroy()
        rtcEngine = null
        _isInitialized.value = false
        _remoteUsers.value = emptySet()
    }

    companion object {
        private const val TAG = "AgoraManager"
    }
}
