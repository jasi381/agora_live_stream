package dev.jasmeetsingh.livestreaming_agora.viewModel


import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope

import dagger.hilt.android.lifecycle.HiltViewModel
import dev.jasmeetsingh.livestreaming_agora.utils.PlayerManager
import dev.jasmeetsingh.livestreaming_agora.utils.Recording
import dev.jasmeetsingh.livestreaming_agora.utils.RecordingRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class RecordingsUiState(
    val currentlyPlaying: String? = null, // fileName of currently playing recording
    val isPlaying: Boolean = false,
    val showDeleteDialog: Recording? = null
)

@HiltViewModel
class RecordingsViewModel @Inject constructor(
    private val recordingRepository: RecordingRepository,
    val playerManager: PlayerManager
) : ViewModel() {

    val recordings = recordingRepository.getAllRecordings()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _uiState = MutableStateFlow(RecordingsUiState())
    val uiState: StateFlow<RecordingsUiState> = _uiState.asStateFlow()

    fun playRecording(recording: Recording) {
        playerManager.playEncryptedFile(recording.fileName)
        _uiState.value = _uiState.value.copy(
            currentlyPlaying = recording.fileName,
            isPlaying = true
        )
    }

    fun stopPlayback() {
        playerManager.stop()
        _uiState.value = _uiState.value.copy(
            currentlyPlaying = null,
            isPlaying = false
        )
    }

    fun showDeleteConfirmation(recording: Recording) {
        _uiState.value = _uiState.value.copy(showDeleteDialog = recording)
    }

    fun dismissDeleteDialog() {
        _uiState.value = _uiState.value.copy(showDeleteDialog = null)
    }

    fun deleteRecording(recording: Recording) {
        viewModelScope.launch {
            // Stop if currently playing this recording
            if (_uiState.value.currentlyPlaying == recording.fileName) {
                stopPlayback()
            }
            recordingRepository.deleteRecording(recording)
            _uiState.value = _uiState.value.copy(showDeleteDialog = null)
        }
    }

    override fun onCleared() {
        super.onCleared()
        playerManager.release()
    }
}