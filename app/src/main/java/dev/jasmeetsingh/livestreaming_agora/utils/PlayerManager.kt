package dev.jasmeetsingh.livestreaming_agora.utils


import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlayerManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val cryptoManager: AESCryptoManager,
    private val fileManager: EncryptedFileManager
) {
    private var exoPlayer: ExoPlayer? = null

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    fun getPlayer(): ExoPlayer {
        return exoPlayer ?: ExoPlayer.Builder(context).build().also {
            exoPlayer = it
        }
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    fun playEncryptedFile(fileName: String) {
        val encryptedFile = fileManager.getEncryptedFilePath(fileName)
        if (!encryptedFile.exists()) return

        val player = getPlayer()

        // Create custom DataSource.Factory for our encrypted files
        val dataSourceFactory = DataSource.Factory {
            DecryptingDataSource(
                cryptoManager = cryptoManager,
                encryptedFile = encryptedFile,
                tempDir = fileManager.getTempDir()
            )
        }

        val mediaSource = ProgressiveMediaSource.Factory(dataSourceFactory)
            .createMediaSource(MediaItem.fromUri("encrypted://$fileName"))

        player.setMediaSource(mediaSource)
        player.prepare()
        player.playWhenReady = true
    }

    fun pause() {
        exoPlayer?.pause()
    }

    fun resume() {
        exoPlayer?.play()
    }

    fun stop() {
        exoPlayer?.stop()
        exoPlayer?.clearMediaItems()
    }

    fun release() {
        exoPlayer?.release()
        exoPlayer = null
        // Clean up any temp playback files
        fileManager.cleanTempFiles()
    }

    fun isPlaying(): Boolean = exoPlayer?.isPlaying == true
}