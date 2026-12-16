package com.gymform.pose

import android.content.Context
import android.graphics.Bitmap
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.ImageProcessingOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarkerResult

/**
 * Abstraction for offline pose detection over live camera frames and video frames.
 */
interface PoseDetector : AutoCloseable {
    fun detectLive(bitmap: Bitmap, rotationDegrees: Int, timestampMs: Long)
    fun detectVideoFrame(bitmap: Bitmap, timestampMs: Long): PoseFrame?
    fun resetSmoother()
}

/**
 * MediaPipe Tasks Vision PoseLandmarker wrapper running offline on-device.
 */
class MediaPipePoseDetector private constructor(
    private val landmarker: PoseLandmarker,
    private val mode: RunningMode,
    private val smoother: Smoother = Smoother(),
    private val onLiveResult: ((PoseFrame?) -> Unit)? = null
) : PoseDetector {

    companion object {
        private const val MODEL_ASSET_PATH = "pose_landmarker_lite.task"
        private const val MIN_CONFIDENCE = 0.5f

        /**
         * Creates a detector configured for CameraX live stream analysis.
         */
        fun createLiveDetector(
            context: Context,
            onResult: (PoseFrame?) -> Unit,
            onError: (Throwable) -> Unit = {}
        ): MediaPipePoseDetector {
            val smoother = Smoother()
            var detectorRef: MediaPipePoseDetector? = null

            val baseOptions = BaseOptions.builder()
                .setDelegate(Delegate.CPU)
                .setModelAssetPath(MODEL_ASSET_PATH)
                .build()

            val options = PoseLandmarker.PoseLandmarkerOptions.builder()
                .setBaseOptions(baseOptions)
                .setRunningMode(RunningMode.LIVE_STREAM)
                .setNumPoses(1)
                .setMinPoseDetectionConfidence(MIN_CONFIDENCE)
                .setMinPosePresenceConfidence(MIN_CONFIDENCE)
                .setMinTrackingConfidence(MIN_CONFIDENCE)
                .setResultListener { result, input ->
                    val frame = mapResultToFrame(
                        result = result,
                        timestampMs = result.timestampMs(),
                        width = input.width,
                        height = input.height,
                        smoother = smoother
                    )
                    detectorRef?.lastResultWidth = input.width
                    detectorRef?.lastResultHeight = input.height
                    onResult(frame)
                }
                .setErrorListener { error ->
                    onError(error)
                }
                .build()

            val landmarker = PoseLandmarker.createFromOptions(context, options)
            return MediaPipePoseDetector(
                landmarker = landmarker,
                mode = RunningMode.LIVE_STREAM,
                smoother = smoother,
                onLiveResult = onResult
            ).also { detectorRef = it }
        }

        /**
         * Creates a detector configured for sequential video frame analysis.
         */
        fun createVideoDetector(context: Context): MediaPipePoseDetector {
            val baseOptions = BaseOptions.builder()
                .setDelegate(Delegate.CPU)
                .setModelAssetPath(MODEL_ASSET_PATH)
                .build()

            val options = PoseLandmarker.PoseLandmarkerOptions.builder()
                .setBaseOptions(baseOptions)
                .setRunningMode(RunningMode.VIDEO)
                .setNumPoses(1)
                .setMinPoseDetectionConfidence(MIN_CONFIDENCE)
                .setMinPosePresenceConfidence(MIN_CONFIDENCE)
                .setMinTrackingConfidence(MIN_CONFIDENCE)
                .build()

            val landmarker = PoseLandmarker.createFromOptions(context, options)
            return MediaPipePoseDetector(
                landmarker = landmarker,
                mode = RunningMode.VIDEO
            )
        }

        private fun mapResultToFrame(
            result: PoseLandmarkerResult,
            timestampMs: Long,
            width: Int,
            height: Int,
            smoother: Smoother
        ): PoseFrame? {
            val firstPose = result.landmarks().firstOrNull() ?: return null
            if (firstPose.isEmpty()) return null
            val points = firstPose.map { lm ->
                PosePoint(
                    x = lm.x(),
                    y = lm.y(),
                    z = lm.z(),
                    visibility = lm.visibility().orElse(1f)
                )
            }
            return smoother.smooth(
                PoseFrame(
                    timestampMs = timestampMs,
                    landmarks = points,
                    frameWidth = width,
                    frameHeight = height
                )
            )
        }
    }

    @Volatile
    private var isClosed: Boolean = false
    private var lastTimestampMs: Long = -1L
    private var lastResultWidth: Int = 0
    private var lastResultHeight: Int = 0

    override fun detectLive(bitmap: Bitmap, rotationDegrees: Int, timestampMs: Long) {
        if (isClosed || mode != RunningMode.LIVE_STREAM) return
        val safeTimestamp = maxOf(timestampMs, lastTimestampMs + 1L)
        lastTimestampMs = safeTimestamp

        val mpImage = BitmapImageBuilder(bitmap).build()
        val processingOptions = ImageProcessingOptions.builder()
            .setRotationDegrees(rotationDegrees)
            .build()
        try {
            landmarker.detectAsync(mpImage, processingOptions, safeTimestamp)
        } catch (_: Exception) {
            onLiveResult?.invoke(null)
        }
    }

    override fun detectVideoFrame(bitmap: Bitmap, timestampMs: Long): PoseFrame? {
        if (isClosed || mode != RunningMode.VIDEO) return null
        val safeTimestamp = maxOf(timestampMs, lastTimestampMs + 1L)
        lastTimestampMs = safeTimestamp

        val mpImage = BitmapImageBuilder(bitmap).build()
        val result = landmarker.detectForVideo(mpImage, safeTimestamp)
        return mapResultToFrame(
            result = result,
            timestampMs = safeTimestamp,
            width = bitmap.width,
            height = bitmap.height,
            smoother = smoother
        )
    }

    override fun resetSmoother() {
        smoother.reset()
        lastTimestampMs = -1L
    }

    override fun close() {
        if (isClosed) return
        isClosed = true
        smoother.reset()
        try {
            landmarker.close()
        } catch (_: Exception) {
            // Ignore close errors during teardown
        }
    }
}
