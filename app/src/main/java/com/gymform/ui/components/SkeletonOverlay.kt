package com.gymform.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.gymform.pose.PoseConnections
import com.gymform.pose.PoseFrame
import com.gymform.pose.PosePoint
import com.gymform.ui.theme.AmberWarning
import com.gymform.ui.theme.GreenPrimary

enum class OverlayScaleMode {
    FILL_CENTER,
    FIT_CENTER
}

/**
 * Draws smoothed 33-landmark pose bones and joints over a live camera preview or video frame.
 */
@Composable
fun SkeletonOverlay(
    poseFrame: PoseFrame?,
    modifier: Modifier = Modifier,
    isMirrored: Boolean = false,
    scaleMode: OverlayScaleMode = OverlayScaleMode.FILL_CENTER,
    minVisibility: Float = 0.5f,
    boneColor: Color = GreenPrimary,
    jointColor: Color = AmberWarning
) {
    Canvas(modifier = modifier) {
        val frame = poseFrame ?: return@Canvas
        val landmarks = frame.landmarks
        if (landmarks.isEmpty()) return@Canvas

        val (drawW, drawH, offsetX, offsetY) = computeViewportTransform(
            srcW = frame.frameWidth,
            srcH = frame.frameHeight,
            dstW = size.width,
            dstH = size.height,
            scaleMode = scaleMode
        )

        fun toOffset(pt: PosePoint): Offset {
            val nx = if (isMirrored) 1f - pt.x else pt.x
            return Offset(offsetX + nx * drawW, offsetY + pt.y * drawH)
        }

        PoseConnections.bodyConnections.forEach { (startIdx, endIdx) ->
            val start = landmarks.getOrNull(startIdx) ?: return@forEach
            val end = landmarks.getOrNull(endIdx) ?: return@forEach
            if (start.visibility >= minVisibility && end.visibility >= minVisibility) {
                drawLine(
                    color = boneColor,
                    start = toOffset(start),
                    end = toOffset(end),
                    strokeWidth = 6f
                )
            }
        }

        landmarks.forEach { pt ->
            if (pt.visibility >= minVisibility) {
                drawCircle(
                    color = jointColor,
                    radius = 7f,
                    center = toOffset(pt)
                )
            }
        }
    }
}

private data class ViewportRect(
    val drawWidth: Float,
    val drawHeight: Float,
    val offsetX: Float,
    val offsetY: Float
)

private fun computeViewportTransform(
    srcW: Int,
    srcH: Int,
    dstW: Float,
    dstH: Float,
    scaleMode: OverlayScaleMode
): ViewportRect {
    if (srcW <= 0 || srcH <= 0 || dstW <= 0f || dstH <= 0f) {
        return ViewportRect(dstW, dstH, 0f, 0f)
    }
    val srcRatio = srcW.toFloat() / srcH.toFloat()
    val dstRatio = dstW / dstH

    return when (scaleMode) {
        OverlayScaleMode.FIT_CENTER -> {
            if (srcRatio > dstRatio) {
                val h = dstW / srcRatio
                ViewportRect(dstW, h, 0f, (dstH - h) / 2f)
            } else {
                val w = dstH * srcRatio
                ViewportRect(w, dstH, (dstW - w) / 2f, 0f)
            }
        }
        OverlayScaleMode.FILL_CENTER -> {
            if (srcRatio > dstRatio) {
                val w = dstH * srcRatio
                ViewportRect(w, dstH, (dstW - w) / 2f, 0f)
            } else {
                val h = dstW / srcRatio
                ViewportRect(dstW, h, 0f, (dstH - h) / 2f)
            }
        }
    }
}
