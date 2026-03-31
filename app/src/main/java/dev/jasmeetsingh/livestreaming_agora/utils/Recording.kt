package dev.jasmeetsingh.livestreaming_agora.utils


data class Recording(
    val id: Long,
    val fileName: String,
    val channelName: String,
    val durationMs: Long,
    val fileSizeBytes: Long,
    val createdAt: Long
) {
    val formattedDuration: String
        get() {
            val totalSeconds = durationMs / 1000
            val minutes = totalSeconds / 60
            val seconds = totalSeconds % 60
            return String.format("%02d:%02d", minutes, seconds)
        }

    val formattedSize: String
        get() {
            val kb = fileSizeBytes / 1024.0
            val mb = kb / 1024.0
            return if (mb >= 1.0) {
                String.format("%.1f MB", mb)
            } else {
                String.format("%.0f KB", kb)
            }
        }
}