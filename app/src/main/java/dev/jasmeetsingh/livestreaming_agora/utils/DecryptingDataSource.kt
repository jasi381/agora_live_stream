package dev.jasmeetsingh.livestreaming_agora.utils


import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSpec
import java.io.File
import java.io.InputStream


/**
 * Custom Media3 DataSource that decrypts AES-encrypted files on-the-fly.
 *
 * Since AES-CBC doesn't support random seeking, we decrypt to a temp file
 * first and then serve it. For streaming playback, this is the most reliable
 * approach with CBC mode.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class DecryptingDataSource(
    private val cryptoManager: AESCryptoManager,
    private val encryptedFile: File,
    private val tempDir: File
) : BaseDataSource(/* isNetwork = */ false) {

    private var inputStream: InputStream? = null
    private var bytesRemaining: Long = C.LENGTH_UNSET.toLong()
    private var tempDecryptedFile: File? = null
    private var opened = false

    override fun open(dataSpec: DataSpec): Long {
        transferInitializing(dataSpec)

        // Decrypt to temp file for seekable playback
        val tempFile = File(tempDir, "playback_${System.currentTimeMillis()}.tmp")
        cryptoManager.decryptToFile(encryptedFile, tempFile)
        tempDecryptedFile = tempFile

        val fileLength = tempFile.length()
        val position = dataSpec.position

        inputStream = tempFile.inputStream().also { stream ->
            if (position > 0) {
                stream.skip(position)
            }
        }

        bytesRemaining = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
            dataSpec.length
        } else {
            fileLength - position
        }

        opened = true
        transferStarted(dataSpec)
        return bytesRemaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT

        val stream = inputStream ?: return C.RESULT_END_OF_INPUT
        val readLength = if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
            minOf(length.toLong(), bytesRemaining).toInt()
        } else {
            length
        }

        val bytesRead = stream.read(buffer, offset, readLength)
        if (bytesRead == -1) return C.RESULT_END_OF_INPUT

        if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
            bytesRemaining -= bytesRead
        }

        bytesTransferred(bytesRead)
        return bytesRead
    }

    override fun getUri(): Uri? {
        return if (opened) Uri.fromFile(encryptedFile) else null
    }

    override fun close() {
        try {
            inputStream?.close()
        } catch (_: Exception) {}
        inputStream = null

        // Clean up temp decrypted file
        try {
            tempDecryptedFile?.delete()
        } catch (_: Exception) {}
        tempDecryptedFile = null

        opened = false
        bytesRemaining = 0
        transferEnded()
    }
}