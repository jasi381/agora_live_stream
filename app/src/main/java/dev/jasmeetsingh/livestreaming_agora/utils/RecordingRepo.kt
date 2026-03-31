package dev.jasmeetsingh.livestreaming_agora.utils

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton




@Singleton
class RecordingRepository @Inject constructor(
    private val recordingDao: RecordingDao,
    private val fileManager: EncryptedFileManager
) {
    fun getAllRecordings(): Flow<List<Recording>> {
        return recordingDao.getAllRecordings().map { entities ->
            entities.map { it.toDomain() }
        }
    }

    suspend fun saveRecording(
        fileName: String,
        channelName: String,
        durationMs: Long
    ): Long {
        val file = fileManager.getEncryptedFilePath(fileName)
        val entity = RecordingEntity(
            fileName = fileName,
            channelName = channelName,
            durationMs = durationMs,
            fileSizeBytes = if (file.exists()) file.length() else 0L
        )
        return recordingDao.insertRecording(entity)
    }

    suspend fun deleteRecording(recording: Recording) {
        // Delete the encrypted file
        fileManager.deleteRecording(recording.fileName)
        // Delete from DB
        recordingDao.deleteByFileName(recording.fileName)
    }

    private fun RecordingEntity.toDomain(): Recording {
        return Recording(
            id = id,
            fileName = fileName,
            channelName = channelName,
            durationMs = durationMs,
            fileSizeBytes = fileSizeBytes,
            createdAt = createdAt
        )
    }
}