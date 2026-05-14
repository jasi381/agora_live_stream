package dev.jasmeetsingh.livestreaming_agora.utils


import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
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
    private var _videoPaused = AtomicBoolean(false)
    private var placeholderJob: Job? = null
    private val codecLock = ReentrantLock()
    private var _channelName: String = ""

    // Cached avatar placeholder frame (generated once per channel name)
    private var cachedAvatarYuv: ByteArray? = null
    private var cachedAvatarChannel: String? = null

    private fun getPlaceholderYuv(): ByteArray {
        val name = _channelName
        val cached = cachedAvatarYuv
        if (cached != null && cachedAvatarChannel == name) return cached

        val yuv = renderAvatarToYuv(name)
        cachedAvatarYuv = yuv
        cachedAvatarChannel = name
        return yuv
    }

    /**
     * Renders the same circle-letter "Camera is off" avatar as the UI,
     * into a 1280x720 I420 YUV byte array for the encoder.
     */
    private fun renderAvatarToYuv(channelName: String): ByteArray {
        val bmp = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        // Dark background (matches Dark800 = #1E293B)
        canvas.drawColor(Color.parseColor("#1E293B"))

        val cx = WIDTH / 2f
        val cy = HEIGHT / 2f

        // Circle (Red500 at 20% alpha → blend on dark bg)
        val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#33EF4444") // Red500 with ~20% alpha
            style = Paint.Style.FILL
        }
        val circleRadius = 120f
        canvas.drawCircle(cx, cy - 30f, circleRadius, circlePaint)

        // Letter inside circle
        val letter = (channelName.firstOrNull()?.uppercaseChar() ?: 'B').toString()
        val letterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#EF4444") // Red500
            textSize = 120f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        val letterMetrics = letterPaint.fontMetrics
        val letterY = cy - 30f - (letterMetrics.ascent + letterMetrics.descent) / 2f
        canvas.drawText(letter, cx, letterY, letterPaint)

        // "Camera is off" text below circle
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#9CA3AF") // Gray400
            textSize = 40f
            typeface = Typeface.DEFAULT
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("Camera is off", cx, cy + circleRadius + 50f, textPaint)

        // Convert ARGB bitmap → I420 YUV
        val yuv = bitmapToI420(bmp)
        bmp.recycle()
        Log.d(TAG, "Avatar placeholder frame rendered for channel='$channelName'")
        return yuv
    }

    private fun bitmapToI420(bitmap: Bitmap): ByteArray {
        val w = bitmap.width
        val h = bitmap.height
        val ySize = w * h
        val uvSize = w * h / 4
        val data = ByteArray(ySize + uvSize * 2)

        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        // Y plane
        for (i in pixels.indices) {
            val r = (pixels[i] shr 16) and 0xFF
            val g = (pixels[i] shr 8) and 0xFF
            val b = pixels[i] and 0xFF
            data[i] = ((66 * r + 129 * g + 25 * b + 128) / 256 + 16).coerceIn(0, 255).toByte()
        }

        // U and V planes (subsampled 2x2)
        var uvIndex = 0
        for (row in 0 until h step 2) {
            for (col in 0 until w step 2) {
                val pixel = pixels[row * w + col]
                val r = (pixel shr 16) and 0xFF
                val g = (pixel shr 8) and 0xFF
                val b = pixel and 0xFF
                data[ySize + uvIndex] = ((-38 * r - 74 * g + 112 * b + 128) / 256 + 128).coerceIn(0, 255).toByte()
                data[ySize + uvSize + uvIndex] = ((112 * r - 94 * g - 18 * b + 128) / 256 + 128).coerceIn(0, 255).toByte()
                uvIndex++
            }
        }

        return data
    }

    private val scope = CoroutineScope(Dispatchers.IO)

    /**
     * Call when video is unavailable (local camera off or remote video muted).
     * When paused + recording, generates dark placeholder frames at 10fps
     * so the recording stays continuous.
     */
    fun setVideoPaused(paused: Boolean) {
        _videoPaused.set(paused)
        Log.d(TAG, "Video paused: $paused")

        if (paused && isRecording.get()) {
            startPlaceholderFrames()
        } else {
            stopPlaceholderFrames()
        }
    }

    private fun startPlaceholderFrames() {
        if (placeholderJob?.isActive == true) return
        placeholderJob = scope.launch {
            Log.d(TAG, "Placeholder frame generator started")
            // Feed a burst of initial frames so the codec pipeline fills up
            // and starts producing output (H.264 encoders buffer internally)
            repeat(5) {
                if (!isActive || !_videoPaused.get() || !isRecording.get()) return@launch
                encodePlaceholderFrame()
            }
            while (isActive && _videoPaused.get() && isRecording.get()) {
                encodePlaceholderFrame()
                val elapsedMs = (System.nanoTime() - startTimeNs) / 1_000_000
                _recordingDurationMs.value = elapsedMs
                delay(66) // ~15 fps for placeholders
            }
            Log.d(TAG, "Placeholder frame generator stopped, totalFrames=$frameCount")
        }
    }

    private fun stopPlaceholderFrames() {
        placeholderJob?.cancel()
        placeholderJob = null
    }

    private fun encodePlaceholderFrame() {
//        codecLock.withLock {
//            try {
//                val codec = mediaCodec ?: return
//                val inputIndex = codec.dequeueInputBuffer(TIMEOUT_US)
//                if (inputIndex >= 0) {
//                    val inputBuffer = codec.getInputBuffer(inputIndex) ?: return
//                    inputBuffer.clear()
//                    inputBuffer.put(placeholderYuv)
//                    val presentationTimeUs = (System.nanoTime() - startTimeNs) / 1000
//                    codec.queueInputBuffer(inputIndex, 0, placeholderYuv.size, presentationTimeUs, 0)
//                    frameCount++
//                    Log.d(TAG, "Placeholder frame #$frameCount encoded, pts=${presentationTimeUs}us")
//                } else {
//                    Log.w(TAG, "Placeholder: no input buffer available")
//                }
//                drainEncoderLocked(endOfStream = false)
//            } catch (e: Exception) {
//                Log.e(TAG, "Error encoding placeholder frame", e)
//            }
//        }
    }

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

            // If video is already paused, start generating placeholder frames
            if (_videoPaused.get()) {
                Log.d(TAG, "Video already paused at recording start, starting placeholder frames")
                startPlaceholderFrames()
            }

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
    /**
     * Callback provides (encryptedFileName, durationMs) or (null, 0) on failure.
     */
    fun stopRecording(rtcEngine: RtcEngine, onComplete: (String?, Long) -> Unit) {
        if (!isRecording.get()) {
            onComplete(null, 0L)
            return
        }

        // Capture duration NOW before anything resets it
        val capturedDurationMs = _recordingDurationMs.value
        Log.d(TAG, "Stop requested, captured duration=${capturedDurationMs}ms")

        isRecording.set(false)
        stopPlaceholderFrames()
        _state.value = RecordingState.Processing

        // Unregister observer
        rtcEngine.registerVideoFrameObserver(null)

        scope.launch {
            try {
                Log.d(TAG, "Stopping recording, frameCount=$frameCount, muxerStarted=$muxerStarted")

                // Drain remaining frames from encoder
                drainEncoder(endOfStream = true)

                // Stop and release codec/muxer
                codecLock.withLock {
                    mediaCodec?.stop()
                    mediaCodec?.release()
                    mediaCodec = null

                    if (muxerStarted) {
                        mediaMuxer?.stop()
                    }
                    mediaMuxer?.release()
                    mediaMuxer = null
                }

                // Encrypt the temp MP4
                val encFileName = fileManager.generateEncryptedFileName()
                val encFile = fileManager.getEncryptedFilePath(encFileName)

                tempMp4File?.let { tmpFile ->
                    if (tmpFile.exists() && tmpFile.length() > 0) {
                        cryptoManager.encryptFile(tmpFile, encFile)
                        // Delete temp MP4
                        tmpFile.delete()

                        Log.d(TAG, "Recording saved: $encFileName, duration: ${capturedDurationMs}ms, fileSize: ${encFile.length()}")
                        _state.value = RecordingState.Saved
                        onComplete(encFileName, capturedDurationMs)
                    } else {
                        Log.e(TAG, "Temp file is empty or missing: exists=${tmpFile.exists()}, size=${tmpFile.length()}")
                        _state.value = RecordingState.Error("Recording file is empty")
                        onComplete(null, 0L)
                    }
                } ?: run {
                    _state.value = RecordingState.Error("No temp file found")
                    onComplete(null, 0L)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to stop recording", e)
                _state.value = RecordingState.Error("Failed to save: ${e.message}")
                onComplete(null, 0L)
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
            if (!isRecording.get() || frame == null || _videoPaused.get()) return true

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
            if (!isRecording.get() || frame == null || _videoPaused.get()) return true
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
        val buffer = frame.buffer

        // Convert VideoFrame to I420 bytes (can be done outside lock)
        val i420Buffer = buffer.toI420()
        val yuvData = i420ToByteArray(i420Buffer, WIDTH, HEIGHT)
        i420Buffer.release()

        codecLock.withLock {
            val codec = mediaCodec ?: return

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
            drainEncoderLocked(endOfStream = false)
        }
    }

    private fun drainEncoder(endOfStream: Boolean) {
        codecLock.withLock {
            drainEncoderLocked(endOfStream)
        }
    }

    private fun drainEncoderLocked(endOfStream: Boolean) {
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
                    Log.d(TAG, "Muxer started, track=$videoTrackIndex")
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