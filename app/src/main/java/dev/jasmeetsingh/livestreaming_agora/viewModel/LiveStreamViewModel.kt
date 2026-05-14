package dev.jasmeetsingh.livestreaming_agora.viewModel


import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.jasmeetsingh.livestreaming_agora.utils.AgoraEvent
import dev.jasmeetsingh.livestreaming_agora.utils.AgoraManager
import dev.jasmeetsingh.livestreaming_agora.utils.FrameRecorder
import dev.jasmeetsingh.livestreaming_agora.utils.RecordingRepository
import dev.jasmeetsingh.livestreaming_agora.utils.RecordingState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LiveStreamUiState(
    val channelName: String = "",
    val isBroadcaster: Boolean = true,
    val isJoined: Boolean = false,
    val isMicMuted: Boolean = false,
    val isCameraOff: Boolean = false,
    val remoteUsers: Set<Int> = emptySet(),
    val remoteVideoMuted: Set<Int> = emptySet(),
    val errorMessage: String? = null
)

@HiltViewModel
class LiveStreamViewModel @Inject constructor(
    val agoraManager: AgoraManager,
    val frameRecorder: FrameRecorder,
    private val recordingRepository: RecordingRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(LiveStreamUiState())
    val uiState: StateFlow<LiveStreamUiState> = _uiState.asStateFlow()

    val recordingState: StateFlow<RecordingState> = frameRecorder.state
    val recordingDurationMs: StateFlow<Long> = frameRecorder.recordingDurationMs

    val remoteUsers = agoraManager.remoteUsers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    // Store join params directly to avoid race conditions
    private var pendingChannelName: String = ""
    private var pendingIsBroadcaster: Boolean = true
    private var isInitialized = false
    private var hasJoinedChannel = false
    private var localSurfaceView: android.view.SurfaceView? = null

    init {
        // Collect Agora events
        viewModelScope.launch {
            agoraManager.events.collect { event ->
                when (event) {
                    is AgoraEvent.JoinedChannel -> {
                        Log.d("LiveStreamVM", "Joined channel successfully")
                        _uiState.value = _uiState.value.copy(isJoined = true)
                    }
                    is AgoraEvent.UserJoined -> {
                        Log.d("LiveStreamVM", "Remote user joined: ${event.uid}")
                        _uiState.value = _uiState.value.copy(
                            remoteUsers = _uiState.value.remoteUsers + event.uid
                        )
                    }
                    is AgoraEvent.UserOffline -> {
                        Log.d("LiveStreamVM", "Remote user offline: ${event.uid}")
                        _uiState.value = _uiState.value.copy(
                            remoteUsers = _uiState.value.remoteUsers - event.uid
                        )
                    }
                    is AgoraEvent.RemoteVideoMuted -> {
                        Log.d("LiveStreamVM", "Remote video muted: uid=${event.uid}, muted=${event.muted}")
                        val current = _uiState.value.remoteVideoMuted
                        _uiState.value = _uiState.value.copy(
                            remoteVideoMuted = if (event.muted) current + event.uid else current - event.uid
                        )
                        // For audience: pause/resume recording frames when broadcaster toggles camera
                        if (!_uiState.value.isBroadcaster) {
                            frameRecorder.setVideoPaused(event.muted)
                        }
                    }
                    is AgoraEvent.Error -> {
                        Log.e("LiveStreamVM", "Agora error: ${event.code} - ${event.message}")
                        _uiState.value = _uiState.value.copy(
                            errorMessage = event.message
                        )
                    }
                }
            }
        }
    }

    fun initializeAndJoin(channelName: String, isBroadcaster: Boolean) {
        pendingChannelName = channelName
        pendingIsBroadcaster = isBroadcaster

        _uiState.value = _uiState.value.copy(
            channelName = channelName,
            isBroadcaster = isBroadcaster
        )

        val initialized = agoraManager.initialize()
        if (!initialized) {
            _uiState.value = _uiState.value.copy(
                errorMessage = "Failed to initialize Agora engine"
            )
            return
        }
        isInitialized = true
        Log.d("LiveStreamVM", "Agora initialized. Channel=$channelName, broadcaster=$isBroadcaster")

        if (isBroadcaster) {
            // If surface was already created (factory ran before this coroutine),
            // re-setup local video now that engine exists, then join
            val surface = localSurfaceView
            if (surface != null) {
                Log.d("LiveStreamVM", "Surface was already ready, setting up local video now")
                agoraManager.setupLocalVideo(surface)
                doJoinChannel()
            }
            // Otherwise, onLocalVideoReady() will handle it when surface is created
        } else {
            // Audience joins immediately
            doJoinChannel()
        }
    }

    fun onLocalVideoReady(surfaceView: android.view.SurfaceView) {
        Log.d("LiveStreamVM", "Local video surface ready, isInitialized=$isInitialized")
        localSurfaceView = surfaceView

        if (isInitialized) {
            // Engine is ready — setup video and join
            agoraManager.setupLocalVideo(surfaceView)
            doJoinChannel()
        }
        // If not initialized yet, initializeAndJoin will pick up localSurfaceView later
    }

    private fun doJoinChannel() {
        if (hasJoinedChannel) return
        hasJoinedChannel = true
        Log.d("LiveStreamVM", "Joining channel: $pendingChannelName")
        agoraManager.joinChannel(pendingChannelName, pendingIsBroadcaster)
    }

    fun toggleMic() {
        val newState = !_uiState.value.isMicMuted
        agoraManager.toggleMic(newState)
        _uiState.value = _uiState.value.copy(isMicMuted = newState)
    }

    fun toggleCamera() {
        val newState = !_uiState.value.isCameraOff
        agoraManager.toggleCamera(newState)
        frameRecorder.setVideoPaused(newState)
        _uiState.value = _uiState.value.copy(isCameraOff = newState)
    }

    fun switchCamera() {
        agoraManager.switchCamera()
    }

    fun toggleRecording() {
        val engine = agoraManager.getEngine() ?: return

        if (frameRecorder.state.value is RecordingState.Recording) {
            // Stop recording
            frameRecorder.stopRecording(engine) { encFileName, durationMs ->
                if (encFileName != null) {
                    viewModelScope.launch {
                        recordingRepository.saveRecording(
                            fileName = encFileName,
                            channelName = _uiState.value.channelName,
                            durationMs = durationMs
                        )
                    }
                }
            }
        } else {
            // Start recording
            frameRecorder.startRecording(engine)
        }
    }

    fun leaveChannel() {
        val engine = agoraManager.getEngine()
        if (engine != null && frameRecorder.state.value is RecordingState.Recording) {
            frameRecorder.stopRecording(engine) { encFileName, durationMs ->
                if (encFileName != null) {
                    viewModelScope.launch {
                        recordingRepository.saveRecording(
                            fileName = encFileName,
                            channelName = _uiState.value.channelName,
                            durationMs = durationMs
                        )
                    }
                }
            }
        }
        agoraManager.leaveChannel()
        hasJoinedChannel = false
        isInitialized = false
        localSurfaceView = null
        _uiState.value = LiveStreamUiState()
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(errorMessage = null)
    }

    override fun onCleared() {
        super.onCleared()
        // Only leave channel, don't destroy the singleton engine.
        // destroy() nulls out rtcEngine which breaks other ViewModels
        // that may reference the same singleton AgoraManager.
        agoraManager.leaveChannel()
    }
}
