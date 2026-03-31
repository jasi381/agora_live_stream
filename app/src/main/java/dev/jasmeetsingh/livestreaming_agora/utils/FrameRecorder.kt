package dev.jasmeetsingh.livestreaming_agora.utils


import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.util.Log
import io.agora.base.VideoFrame
import io.agora.rtc2.RtcEngine
import io.agora.rtc2.video.IVideoFrameObserver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FrameRecorder @Inject constructor(
    private val cryptoManager: AESCryptoManager,
    private val fileManager: EncryptedFileManager
) {
    companion object {
        private const val TAG = "FrameRecorder"
        private const val VIDEO_MIME = MediaFormat.MIMETYPE_VIDEO_AVC // H.264
        private const val WIDTH = 1280
        private const val HEIGHT = 720
        private const val FRAME_RATE = 30
        private const val BIT_RATE = 4_000_000 // 4 Mbps
        private const val I_FRAME_INTERVAL = 2 // seconds
        private const val TIMEOUT_US = 10_000L
    }

    private val _state = MutableStateFlow<RecordingState>(RecordingState.Idle)
    val state: StateFlow<RecordingState> = _state.asStateFlow()

    private val _recordingDurationMs = MutableStateFlow(0L)
    val recordingDurationMs: StateFlow<Long> = _recordingDurationMs.asStateFlow()

    private var mediaCodec: MediaCodec? = null
    private var mediaMuxer: MediaMuxer? = null
    private var videoTrackIndex = -1
    private var muxerStarted = false
    private var isRecording = AtomicBoolean(false)
    private var startTimeNs = 0L
    private var tempMp4File: File? = null
    private var frameCount = 0

    private val scope = CoroutineScope(Dispatchers.IO)

    /**
     * Register as Agora video frame observer and start recording.
     * We use onRenderVideoFrame to capture what's being displayed.
     */
    fun startRecording(rtcEngine: RtcEngine): Boolean {
        if (isRecording.get()) return false

        try {
            tempMp4File = fileManager.generateTempMp4Path()

            // Setup MediaCodec encoder
            val format = MediaFormat.createVideoFormat(VIDEO_MIME, WIDTH, HEIGHT).apply {
                setInteger(MediaFormat.KEY_BIT_RATE, BIT_RATE)
                setInteger(MediaFormat.KEY_FRAME_RATE, FRAME_RATE)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, I_FRAME_INTERVAL)
                setInteger(
                    MediaFormat.KEY_COLOR_FORMAT,
                    MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible
                )
            }

            mediaCodec = MediaCodec.createEncoderByType(VIDEO_MIME).apply {
                configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                start()
            }

            // Setup MediaMuxer
            mediaMuxer = MediaMuxer(
                tempMp4File!!.absolutePath,
                MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4
            )

            frameCount = 0
            muxerStarted = false
            videoTrackIndex = -1
            startTimeNs = System.nanoTime()
            isRecording.set(true)
            _state.value = RecordingState.Recording

            // Register video frame observer
            rtcEngine.registerVideoFrameObserver(videoFrameObserver)

            Log.d(TAG, "Recording started: ${tempMp4File?.absolutePath}")
            return true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start recording", e)
            _state.value = RecordingState.Error("Failed to start recording: ${e.message}")
            cleanup()
            return false
        }
    }

    /**
     * Stop recording, finalize MP4, encrypt, and save.
     * Returns the encrypted filename or null on failure.
     */
    fun stopRecording(rtcEngine: RtcEngine, onComplete: (String?) -> Unit) {
        if (!isRecording.get()) {
            onComplete(null)
            return
        }

        isRecording.set(false)
        _state.value = RecordingState.Processing

        // Unregister observer
        rtcEngine.registerVideoFrameObserver(null)

        scope.launch {
            try {
                // Drain remaining frames from encoder
                drainEncoder(endOfStream = true)

                // Stop and release codec/muxer
                mediaCodec?.stop()
                mediaCodec?.release()
                mediaCodec = null

                if (muxerStarted) {
                    mediaMuxer?.stop()
                }
                mediaMuxer?.release()
                mediaMuxer = null

                // Encrypt the temp MP4
                val encFileName = fileManager.generateEncryptedFileName()
                val encFile = fileManager.getEncryptedFilePath(encFileName)

                tempMp4File?.let { tmpFile ->
                    if (tmpFile.exists() && tmpFile.length() > 0) {
                        cryptoManager.encryptFile(tmpFile, encFile)
                        // Delete temp MP4
                        tmpFile.delete()

                        val durationMs = _recordingDurationMs.value
                        Log.d(TAG, "Recording saved: $encFileName, duration: ${durationMs}ms")
                        _state.value = RecordingState.Saved
                        onComplete(encFileName)
                    } else {
                        Log.e(TAG, "Temp file is empty or missing")
                        _state.value = RecordingState.Error("Recording file is empty")
                        onComplete(null)
                    }
                } ?: run {
                    _state.value = RecordingState.Error("No temp file found")
                    onComplete(null)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to stop recording", e)
                _state.value = RecordingState.Error("Failed to save: ${e.message}")
                onComplete(null)
            } finally {
                _recordingDurationMs.value = 0L
            }
        }
    }

    private val videoFrameObserver = object : IVideoFrameObserver {

        override fun onRenderVideoFrame(
            channelId: String?,
            uid: Int,
            frame: VideoFrame?
        ): Boolean {
            if (!isRecording.get() || frame == null) return true

            // We record the local user's composed view (uid = 0) or any remote
            // For simplicity, record whichever frames come in
            try {
                encodeFrame(frame)
                val elapsedMs = (System.nanoTime() - startTimeNs) / 1_000_000
                _recordingDurationMs.value = elapsedMs
            } catch (e: Exception) {
                Log.e(TAG, "Error encoding frame", e)
            }

            return true
        }

        override fun onCaptureVideoFrame(
            sourceType: Int,
            frame: VideoFrame?
        ): Boolean {
            // We can also capture local camera frames here if needed
            if (!isRecording.get() || frame == null) return true
            try {
                encodeFrame(frame)
                val elapsedMs = (System.nanoTime() - startTimeNs) / 1_000_000
                _recordingDurationMs.value = elapsedMs
            } catch (e: Exception) {
                Log.e(TAG, "Error encoding captured frame", e)
            }
            return true
        }

        override fun onPreEncodeVideoFrame(sourceType: Int, frame: VideoFrame?): Boolean = true
        override fun onMediaPlayerVideoFrame(
            videoFrame: VideoFrame?,
            mediaPlayerId: Int
        ): Boolean {
            TODO("Not yet implemented")
        }

        override fun getVideoFrameProcessMode(): Int = IVideoFrameObserver.PROCESS_MODE_READ_ONLY
        override fun getVideoFormatPreference(): Int = IVideoFrameObserver.VIDEO_PIXEL_I420
        override fun getRotationApplied(): Boolean {
            TODO("Not yet implemented")
        }

        override fun getMirrorApplied(): Boolean {
            TODO("Not yet implemented")
        }

        override fun getObservedFramePosition(): Int {
            return IVideoFrameObserver.POSITION_POST_CAPTURER or
                    IVideoFrameObserver.POSITION_PRE_RENDERER
        }
    }

    private fun encodeFrame(frame: VideoFrame) {
        val codec = mediaCodec ?: return
        val buffer = frame.buffer

        // Convert VideoFrame to I420 bytes
        val i420Buffer = buffer.toI420()
        val yuvData = i420ToByteArray(i420Buffer, WIDTH, HEIGHT)
        i420Buffer.release()

        // Feed frame to encoder
        val inputIndex = codec.dequeueInputBuffer(TIMEOUT_US)
        if (inputIndex >= 0) {
            val inputBuffer = codec.getInputBuffer(inputIndex) ?: return
            inputBuffer.clear()
            inputBuffer.put(yuvData)

            val presentationTimeUs = (System.nanoTime() - startTimeNs) / 1000
            codec.queueInputBuffer(inputIndex, 0, yuvData.size, presentationTimeUs, 0)
            frameCount++
        }

        // Drain output
        drainEncoder(endOfStream = false)
    }

    private fun drainEncoder(endOfStream: Boolean) {
        val codec = mediaCodec ?: return
        val muxer = mediaMuxer ?: return

        if (endOfStream) {
            val inputIndex = codec.dequeueInputBuffer(TIMEOUT_US)
            if (inputIndex >= 0) {
                codec.queueInputBuffer(
                    inputIndex, 0, 0, 0,
                    MediaCodec.BUFFER_FLAG_END_OF_STREAM
                )
            }
        }

        val bufferInfo = MediaCodec.BufferInfo()
        while (true) {
            val outputIndex = codec.dequeueOutputBuffer(bufferInfo, TIMEOUT_US)
            when {
                outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    val newFormat = codec.outputFormat
                    videoTrackIndex = muxer.addTrack(newFormat)
                    muxer.start()
                    muxerStarted = true
                }
                outputIndex >= 0 -> {
                    val outputBuffer = codec.getOutputBuffer(outputIndex) ?: continue

                    if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) {
                        bufferInfo.size = 0
                    }

                    if (bufferInfo.size > 0 && muxerStarted) {
                        outputBuffer.position(bufferInfo.offset)
                        outputBuffer.limit(bufferInfo.offset + bufferInfo.size)
                        muxer.writeSampleData(videoTrackIndex, outputBuffer, bufferInfo)
                    }

                    codec.releaseOutputBuffer(outputIndex, false)

                    if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                        break
                    }
                }
                else -> break
            }
        }
    }

    /**
     * Convert I420 buffer to byte array suitable for MediaCodec
     */
    private fun i420ToByteArray(
        buffer: VideoFrame.I420Buffer,
        width: Int,
        height: Int
    ): ByteArray {
        val ySize = width * height
        val uvSize = width * height / 4
        val totalSize = ySize + uvSize * 2

        val data = ByteArray(totalSize)

        // Copy Y plane
        val yBuffer = buffer.dataY
        yBuffer.position(0)
        val yStride = buffer.strideY
        for (row in 0 until height) {
            yBuffer.position(row * yStride)
            yBuffer.get(data, row * width, width)
        }

        // Copy U plane
        val uBuffer = buffer.dataU
        uBuffer.position(0)
        val uStride = buffer.strideU
        val halfHeight = height / 2
        val halfWidth = width / 2
        for (row in 0 until halfHeight) {
            uBuffer.position(row * uStride)
            uBuffer.get(data, ySize + row * halfWidth, halfWidth)
        }

        // Copy V plane
        val vBuffer = buffer.dataV
        vBuffer.position(0)
        val vStride = buffer.strideV
        for (row in 0 until halfHeight) {
            vBuffer.position(row * vStride)
            vBuffer.get(data, ySize + uvSize + row * halfWidth, halfWidth)
        }

        return data
    }

    private fun cleanup() {
        try {
            mediaCodec?.stop()
            mediaCodec?.release()
        } catch (_: Exception) {}
        try {
            if (muxerStarted) mediaMuxer?.stop()
            mediaMuxer?.release()
        } catch (_: Exception) {}
        mediaCodec = null
        mediaMuxer = null
        muxerStarted = false
        videoTrackIndex = -1
    }
}