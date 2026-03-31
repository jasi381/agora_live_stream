package dev.jasmeetsingh.livestreaming_agora.utils



sealed class RecordingState {
    data object Idle : RecordingState()
    data object Recording : RecordingState()
    data object Processing : RecordingState()  // Encrypting after recording stops
    data class Error(val message: String) : RecordingState()
    data object Saved : RecordingState()
}