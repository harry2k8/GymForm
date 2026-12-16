package com.gymform.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.gymform.exercise.Severity
import com.gymform.ui.theme.AmberWarning
import com.gymform.ui.theme.GreenPrimary
import com.gymform.ui.theme.RedError
import java.util.Locale
import kotlin.math.abs

/**
 * Lightweight marker descriptor shared by AnalyzeScreen and HistoryScreen video replay.
 */
data class TimelineErrorMarker(
    val label: String,
    val timestampMs: Long,
    val severity: Severity
)

@Composable
fun ErrorTimelineBar(
    durationMs: Long,
    currentPositionMs: Long,
    markers: List<TimelineErrorMarker>,
    onSeekToMs: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surface)
                .pointerInput(durationMs, markers) {
                    detectTapGestures { offset ->
                        val ratio = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        val tappedMs = (ratio * durationMs).toLong()
                        val snapped = markers.minByOrNull { abs(it.timestampMs - tappedMs) }
                            ?.takeIf { abs(it.timestampMs - tappedMs) <= durationMs * 0.04f }
                            ?.timestampMs
                            ?: tappedMs
                        onSeekToMs(snapped)
                    }
                }
        ) {
            val midY = size.height / 2f
            drawLine(
                color = Color.Gray.copy(alpha = 0.45f),
                start = Offset(12f, midY),
                end = Offset(size.width - 12f, midY),
                strokeWidth = 6f
            )
            val usableWidth = (size.width - 24f).coerceAtLeast(1f)
            val progressX =
                12f + usableWidth * (currentPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
            drawLine(
                color = GreenPrimary,
                start = Offset(12f, midY),
                end = Offset(progressX, midY),
                strokeWidth = 6f
            )

            markers.forEach { marker ->
                val ratio = (marker.timestampMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                val markerX = 12f + usableWidth * ratio
                val markerColor = if (marker.severity == Severity.HIGH) RedError else AmberWarning
                drawCircle(
                    color = markerColor,
                    radius = 8f,
                    center = Offset(markerX, midY)
                )
            }
        }
        Text(
            text = "${formatTimelineTimestamp(currentPositionMs)} / ${formatTimelineTimestamp(durationMs)}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

fun formatTimelineTimestamp(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format(Locale.US, "%02d:%02d", min, sec)
}
