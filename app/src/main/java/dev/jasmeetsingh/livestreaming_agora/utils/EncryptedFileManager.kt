package dev.jasmeetsingh.livestreaming_agora.utils



import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class EncryptedFileManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        private const val RECORDINGS_DIR = "encrypted_recordings"
        private const val ENC_EXTENSION = ".enc"
    }

    /**
     * Get the directory where encrypted recordings are stored
     * Uses app-private internal storage (not accessible by file managers)
     */
    fun getRecordingsDir(): File {
        val dir = File(context.filesDir, RECORDINGS_DIR)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    /**
     * Generate a unique filename for a new encrypted recording
     */
    fun generateEncryptedFileName(): String {
        val timestamp = System.currentTimeMillis()
        return "recording_${timestamp}$ENC_EXTENSION"
    }

    /**
     * Get the full path for a new encrypted recording
     */
    fun getEncryptedFilePath(fileName: String): File {
        return File(getRecordingsDir(), fileName)
    }

    /**
     * Get all encrypted recordings
     */
    fun getAllRecordings(): List<File> {
        return getRecordingsDir()
            .listFiles { file -> file.extension == "enc" }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()
    }

    /**
     * Delete an encrypted recording
     */
    fun deleteRecording(fileName: String): Boolean {
        val file = File(getRecordingsDir(), fileName)
        return file.delete()
    }

    /**
     * Get temp directory for unencrypted MP4 (pre-encryption)
     */
    fun getTempDir(): File {
        val dir = File(context.cacheDir, "temp_recordings")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    /**
     * Generate a temp MP4 file path (will be deleted after encryption)
     */
    fun generateTempMp4Path(): File {
        val timestamp = System.currentTimeMillis()
        return File(getTempDir(), "temp_${timestamp}.mp4")
    }

    /**
     * Clean up any leftover temp files
     */
    fun cleanTempFiles() {
        getTempDir().listFiles()?.forEach { it.delete() }
    }
}