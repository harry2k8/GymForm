package com.gymform.pose

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlin.math.roundToInt

/**
 * Metadata and decoded pose sequence produced by [VideoFrameReader].
 */
data class AnalyzedVideoResult(
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val frames: List<PoseFrame>,
    val processedFrameCount: Int
)

/**
 * Reads recorded or imported video files sequentially frame-by-frame for offline pose detection.
 */
class VideoFrameReader(
    private val targetFps: Int = DEFAULT_TARGET_FPS,
    private val maxDimensionPx: Int = DEFAULT_MAX_DIMENSION
) {
    companion object {
        const val DEFAULT_TARGET_FPS = 15
        const val DEFAULT_MAX_DIMENSION = 480
    }

    suspend fun analyzeVideo(
        context: Context,
        uri: Uri,
        detector: PoseDetector,
        onProgress: (Float) -> Unit = {}
    ): AnalyzedVideoResult {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            processRetriever(retriever, detector, onProgress)
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
                // Ignore release errors
            }
        }
    }

    suspend fun analyzeVideoPath(
        filePath: String,
        detector: PoseDetector,
        onProgress: (Float) -> Unit = {}
    ): AnalyzedVideoResult {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(filePath)
            processRetriever(retriever, detector, onProgress)
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
                // Ignore release errors
            }
        }
    }

    private suspend fun processRetriever(
        retriever: MediaMetadataRetriever,
        detector: PoseDetector,
        onProgress: (Float) -> Unit
    ): AnalyzedVideoResult {
        detector.resetSmoother()
        val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            ?.toLongOrNull() ?: 0L
        val rawWidth = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
            ?.toIntOrNull() ?: 0
        val rawHeight = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
            ?.toIntOrNull() ?: 0

        if (durationMs <= 0L) {
            return AnalyzedVideoResult(0L, rawWidth, rawHeight, emptyList(), 0)
        }

        val (scaledW, scaledH) = computeScaledSize(rawWidth, rawHeight, maxDimensionPx)
        val stepMs = (1000L / targetFps.coerceAtLeast(1)).coerceAtLeast(16L)
        val frames = mutableListOf<PoseFrame>()
        var processed = 0
        var timestampMs = 0L

        while (timestampMs <= durationMs) {
            currentCoroutineContext().ensureActive()
            val timeUs = timestampMs * 1000L
            val bitmap = extractScaledFrame(retriever, timeUs, scaledW, scaledH)
            if (bitmap != null) {
                try {
                    val poseFrame = detector.detectVideoFrame(bitmap, timestampMs)
                    if (poseFrame != null) {
                        frames.add(poseFrame)
                    }
                    processed++
                } finally {
                    bitmap.recycle()
                }
            }
            onProgress((timestampMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f))
            timestampMs += stepMs
        }
        onProgress(1f)

        return AnalyzedVideoResult(
            durationMs = durationMs,
            width = rawWidth,
            height = rawHeight,
            frames = frames,
            processedFrameCount = processed
        )
    }

    private fun extractScaledFrame(
        retriever: MediaMetadataRetriever,
        timeUs: Long,
        targetW: Int,
        targetH: Int
    ): Bitmap? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1 && targetW > 0 && targetH > 0) {
            retriever.getScaledFrameAtTime(
                timeUs,
                MediaMetadataRetriever.OPTION_CLOSEST,
                targetW,
                targetH
            )
        } else {
            val raw = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                ?: return null
            if (targetW > 0 && targetH > 0 && (raw.width != targetW || raw.height != targetH)) {
                val scaled = Bitmap.createScaledBitmap(raw, targetW, targetH, true)
                if (scaled != raw) raw.recycle()
                scaled
            } else {
                raw
            }
        }
    }

    private fun computeScaledSize(width: Int, height: Int, maxDim: Int): Pair<Int, Int> {
        if (width <= 0 || height <= 0) return 0 to 0
        val longest = maxOf(width, height)
        if (longest <= maxDim) return width to height
        val scale = maxDim.toFloat() / longest.toFloat()
        return (width * scale).roundToInt().coerceAtLeast(1) to
            (height * scale).roundToInt().coerceAtLeast(1)
    }
}
