package com.chrono.visualizer

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.media.MediaCodec
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import android.util.Size
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.currentActivity
import androidx.compose.ui.unit.dp
import com.chrono.visualizer.model.VisualizerConfig
import com.chrono.visualizer.model.VideoRecordingConfig
import java.io.File
import java.nio.ByteBuffer
import kotlin.coroutines.resumeWithException

/**
 * Records the visualizer as a video file by capturing each frame as a Bitmap
 * and encoding it using MediaCodec/ MediaMuxer.
 * 
 * This is an Android-specific implementation that runs on background threads
 * and does not block the UI. It captures the Compose UI rendering and
 * produces an MP4 video file with the visualizer responding to audio playback.
 */
class VideoRecorder(
    private val visualizerConfig: VisualizerConfig,
    private val outputFile: File,
    private val onRecordingStarted: () -> Unit,
    private val onFrameAvailable: (Bitmap) -> Unit,
    private val onRecordingStopped: (outputFile: File) -> Unit,
    private val onError: (String) -> Unit,
) {
    companion object {
        /**
         * Starts video recording with the given configuration.
         * 
         * @param visualizerConfig The current visualizer configuration
         * @param outputFile The file to save the recorded video to
         * @param onFrame Called with each captured frame (Bitmap)
         * @param onDone Called when recording stops, provides the output file
         * @param onError Called if an error occurs
         */
        fun startRecording(
            visualizerConfig: VisualizerConfig,
            outputFile: File,
            onFrame: (Bitmap) -> Unit,
            onDone: (outputFile: File) -> Unit,
            onError: (String) -> Unit,
        ) {
            val recorder = VideoRecorder(
                visualizerConfig = visualizerConfig,
                outputFile = outputFile,
                onRecordingStarted = {},
                onFrameAvailable = onFrame,
                onRecordingStopped = onDone,
                onError = onError,
            )
            recorder.start()
        }
    }

    private var isRunning = false
    private var startTimeNs: Long = 0

    fun start() {
        if (isRunning) return
        isRunning = true
        Thread {
            try {
                onRecordingStarted()
                recordVideo()
            } catch (e: Exception) {
                onError(e.message ?: "Recording error")
            } finally {
                isRunning = false
            }
        }.start()
    }

    private fun recordVideo() {
        var mediaMuxer: MediaMuxer? = null
        var mediaCodec: MediaCodec? = null
        var isFirstFrame = true
        var presentationTimeUs: Long = 0
        var frameCount = 0
        var targetWidth = visualizerConfig.videoRecording.resolutionWidth
        var targetHeight = visualizerConfig.videoRecording.resolutionHeight
        var targetFramerate = visualizerConfig.videoRecording.frameRate

        try {
            // Ensure output directory exists
            outputFile.parentFile.mkdirs()

            // Calculate target aspect ratio based on orientation
            val (encWidth, encHeight) = when {
                visualizerConfig.videoRecording.orientation == com.chrono.visualizer.model.VideoOrientation.PORTRAIT -> {
                    // Portrait: swap dimensions
                    targetHeight.coerceAtLeast(270).coerceIn(270, 1080)
                    targetWidth.coerceAtLeast(480).coerceIn(480, 1920)
                    // Portrait: width is the smaller dimension
                    Size(targetHeight, targetWidth)
                }
                else -> {
                    // Landscape: standard width > height
                    targetWidth.coerceAtLeast(480).coerceIn(480, 1920)
                    targetHeight.coerceAtLeast(270).coerceIn(270, 1080)
                    Size(targetWidth, targetHeight)
                }
            }

            // Configure MediaMuxer for MP4 output
            mediaMuxer = MediaMuxer(outputFile.absolutePath)

            // Configure MediaCodec for H.264 video encoding
            val format = MediaFormat.createVideoFormat("video/avc", encWidth, encHeight)
            // Use ColorFormat.YUV_420_888 for hardware encoding on most devices
            // Fall back to NV21 if YUV_420_888 is not supported
            val colorFormat = try {
                MediaCodecInfo.CodecCapabilities
                    .COLOR_FormatSurface
            } catch (_: Exception) {
                MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface
            }
            format.setInteger(MediaFormat.KEY_COLOR_FORMAT, colorFormat)
            format.setInteger(MediaFormat.KEY_IFrameInterval, 1)
            format.setInteger(MediaFormat.KEY_FRAME_RATE, targetFramerate)
            // Bitrate: roughly width * height * 8 Mbps for decent quality
            format.setInteger(MediaFormat.KEY_BIT_RATE, encWidth * encHeight * 8)

            // Create MediaCodec encoder
            mediaCodec = MediaCodec.createEncoderByType("video/avc")
            mediaCodec!!.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            mediaCodec!!.start()

            // Main recording loop
            val targetFrameNs = 1000000000 / targetFramerate
            var lastFrameNs = System.nanoTime()

            while (isRunning) {
                // Check if we've reached max duration
                if (visualizerConfig.videoRecording.maxDurationMs > 0) {
                    val elapsedMs = (System.nanoTime() - startTimeNs) / 1_000_000
                    if (elapsedMs >= visualizerConfig.videoRecording.maxDurationMs) {
                        break
                    }
                }

                // Try to dequeue an input buffer
                val inputBufferId = mediaCodec!!.dequeueInputBuffer(1000L)
                if (inputBufferId >= 0) {
                    val inputBuffer = mediaCodec!!.getInputBuffer(inputBufferId)

                    // Capture the current visualizer frame as Bitmap
                    val rawBitmap = captureCurrentFrame()
                    if (rawBitmap != null) {
                        // Scale/crop the bitmap to the target encoding resolution
                        val scaledBitmap = scaleBitmap(rawBitmap, encWidth, encHeight)

                        // Convert Bitmap to the format expected by MediaCodec
                        // For surface-based encoding, we'd pass a Surface
                        // Since we're using pixel-based encoding with ARGB_8888:
                        val bytesPerRow = encWidth * 4
                        val totalBytes = bytesPerRow * encHeight

                        // Copy scaled bitmap pixels to input buffer
                        if (inputBuffer != null && totalBytes <= inputBuffer.capacity()) {
                            // Get the buffer's byte array
                            val bufferArray = inputBuffer.array()
                            // Copy pixels row by row
                            for (y in 0 until encHeight) {
                                val sourceRow = y * encWidth
                                val destOffset = y * bytesPerRow
                                System.arraycopy(
                                    scaledBitmap.pixels,
                                    sourceRow,
                                    bufferArray,
                                    destOffset,
                                    encWidth * 4
                                )
                            }

                            // Queue the input buffer with presentation time
                            val now = System.nanoTime()
                            presentationTimeUs = if (isFirstFrame) 0 else now - lastFrameNs
                            isFirstFrame = false
                            lastFrameNs = now

                            mediaCodec!!.queueInputBuffer(
                                inputBufferId,
                                0,
                                totalBytes,
                                presentationTimeUs,
                                0
                            )
                            frameCount++
                        }

                        // Notify the caller (UI) about the captured frame
                        onFrameAvailable(scaledBitmap)
                    }
                }

                // Control frame rate - sleep if we're ahead of schedule
                val elapsed = System.nanoTime() - lastFrameNs
                val delay = targetFrameNs - elapsed
                if (delay > 0) {
                    Thread.sleep(Math.max(0, delay / 1_000_000.toLong()))
                }
            }

            // Signal end of stream
            mediaCodec!!.signalEndOfStream()

            // Wait for encoding to complete
            var outputBufferId = mediaCodec!!.dequeueOutputBuffer(
                /*info=*/ java.util.concurrent.atomic.AtomicLong(),
                10000L
            )

            while (outputBufferId >= 0) {
                mediaCodec!!.releaseOutputBuffer(outputBufferId, false)
                outputBufferId = mediaCodec!!.dequeueOutputBuffer(
                    /*info=*/ java.util.concurrent.atomic.AtomicLong(),
                    10000L
                )
            }

            // Stop and release MediaCodec
            mediaCodec!!.stop()
            mediaCodec!!.release()
            mediaCodec = null

            // Stop and release MediaMuxer
            mediaMuxer?.stop()
            mediaMuxer?.release()
            mediaMuxer = null

            // Wait a moment for filesystems to flush
            Thread.sleep(200)

            onRecordingStopped(outputFile)

        } catch (e: Exception) {
            e.printStackTrace()
            onError(e.message ?: "Recording error")
            // Attempt cleanup
            mediaMuxer?.stop()
            mediaMuxer?.release()
            mediaCodec?.release()
        }
    }

    /**
     * Captures the current frame from the Compose UI.
     * Currently captures the device's decor view and scales it.
     */
    private fun captureCurrentFrame(): Bitmap? {
        try {
            // Get the current activity
            val activity = currentActivity()
            if (activity == null) return null

            // Get the decor view (root view of the window)
            val decorView = activity.window.decorView
            if (decorView == null) return null

            // Get the target encoding resolution
            val targetWidth = visualizerConfig.videoRecording.resolutionWidth
            val targetHeight = visualizerConfig.videoRecording.resolutionHeight

            // Create bitmap at target resolution
            val bitmap = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)

            // Draw the decor view and scale to target size
            canvas.save()
            canvas.scale(
                targetWidth.toFloat() / decorView.width,
                targetHeight.toFloat() / decorView.height
            )
            decorView.draw(canvas)
            canvas.restore()

            return bitmap
        } catch (e: Exception) {
            e.printStackTrace()
            return null
        }
    }

    /**
     * Scales a bitmap to the target dimensions using bilinear filtering.
     */
    private fun scaleBitmap(original: Bitmap, targetWidth: Int, targetHeight: Int): Bitmap {
        if (original.width == targetWidth && original.height == targetHeight) {
            return original
        }
        return Bitmap.createScaledBitmap(original, targetWidth, targetHeight, true)
    }
}