package com.gymform.camera

import android.content.Context
import android.os.StatFs
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.core.content.ContextCompat
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Thrown or reported when device internal storage is below the safe minimum for MP4 recording.
 */
class InsufficientStorageException(message: String) : Exception(message)

/**
 * Callbacks for video recording lifecycle events.
 */
interface VideoRecordingListener {
    fun onRecordingStarted()
    fun onRecordingSaved(filePath: String)
    fun onRecordingError(message: String)
}

/**
 * Records MP4 videos into app-private storage (`filesDir/videos`) using CameraX VideoCapture.
 */
class VideoRecorder(private val context: Context) {

    companion object {
        const val MIN_FREE_BYTES: Long = 50L * 1024L * 1024L // 50 MB minimum free space
        private const val VIDEO_DIR_NAME = "videos"
    }

    private var activeRecording: Recording? = null
    private var currentOutputFile: File? = null

    val isRecording: Boolean
        get() = activeRecording != null

    /**
     * Checks available bytes in app-private storage.
     */
    fun hasEnoughStorage(): Boolean = availableStorageBytes() >= MIN_FREE_BYTES

    fun availableStorageBytes(): Long {
        val dir = ensureVideoDirectory()
        val statFs = StatFs(dir.absolutePath)
        return statFs.availableBytes
    }

    /**
     * Starts MP4 recording for [exerciseId] using [videoCapture].
     * Returns [Result.failure] with [InsufficientStorageException] or [IllegalStateException] on pre-check failure.
     */
    fun startRecording(
        videoCapture: VideoCapture<Recorder>,
        exerciseId: String,
        listener: VideoRecordingListener
    ): Result<File> {
        if (activeRecording != null) {
            return Result.failure(IllegalStateException("Đang quay video, không thể bắt đầu lại"))
        }
        if (!hasEnoughStorage()) {
            return Result.failure(
                InsufficientStorageException("Dung lượng trống dưới 50 MB, vui lòng giải phóng bộ nhớ trước khi quay")
            )
        }

        val videoDir = ensureVideoDirectory()
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val safeExerciseId = exerciseId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val outputFile = File(videoDir, "gymform_${safeExerciseId}_$timestamp.mp4")
        currentOutputFile = outputFile

        val outputOptions = FileOutputOptions.Builder(outputFile).build()
        val executor = ContextCompat.getMainExecutor(context)

        return try {
            val recording = videoCapture.output
                .prepareRecording(context, outputOptions)
                .start(executor) { event ->
                    when (event) {
                        is VideoRecordEvent.Start -> listener.onRecordingStarted()
                        is VideoRecordEvent.Finalize -> {
                            activeRecording = null
                            if (event.hasError()) {
                                outputFile.delete()
                                listener.onRecordingError(
                                    "Lỗi lưu video (mã ${event.error}): ${event.cause?.message ?: "Không xác định"}"
                                )
                            } else {
                                listener.onRecordingSaved(outputFile.absolutePath)
                            }
                        }
                    }
                }
            activeRecording = recording
            Result.success(outputFile)
        } catch (e: Exception) {
            outputFile.delete()
            activeRecording = null
            Result.failure(e)
        }
    }

    /**
     * Stops active recording if any. Finalization will arrive via [VideoRecordingListener].
     */
    fun stopRecording() {
        activeRecording?.stop()
    }

    /**
     * Releases any active recording when the camera lifecycle is torn down.
     */
    fun release() {
        try {
            activeRecording?.stop()
        } catch (_: Exception) {
            // Ignore errors during teardown
        } finally {
            activeRecording = null
        }
    }

    private fun ensureVideoDirectory(): File {
        val dir = File(context.filesDir, VIDEO_DIR_NAME)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }
}
