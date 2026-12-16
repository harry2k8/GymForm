package com.gymform.ui.analyze

import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gymform.exercise.FormErrorEvent
import com.gymform.exercise.PrioritizedFixItem
import com.gymform.exercise.Severity
import com.gymform.ui.components.OverlayScaleMode
import com.gymform.ui.components.SkeletonOverlay
import com.gymform.ui.theme.AmberWarning
import com.gymform.ui.theme.GreenPrimary
import com.gymform.ui.theme.RedError
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun AnalyzeScreen(
    modifier: Modifier = Modifier,
    viewModel: AnalyzeViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var videoViewRef by remember { mutableStateOf<VideoView?>(null) }

    val pickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            viewModel.analyzeVideoUri(context, uri)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.refreshRecordedVideos(context)
    }

    DisposableEffect(Unit) {
        onDispose {
            videoViewRef?.stopPlayback()
        }
    }

    LaunchedEffect(uiState.selectedVideoUri, uiState.poseFrames) {
        while (uiState.selectedVideoUri != null) {
            val pos = videoViewRef?.currentPosition?.toLong() ?: 0L
            viewModel.updatePlaybackPosition(pos)
            delay(50L)
        }
    }

    val activePoseFrame = remember(uiState.currentPositionMs, uiState.poseFrames) {
        viewModel.findFrameForTimestamp(uiState.currentPositionMs)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            uiState.exercises.forEach { exercise ->
                FilterChip(
                    selected = exercise.id == uiState.selectedExercise.id,
                    onClick = { viewModel.selectExercise(exercise.id) },
                    enabled = !uiState.isAnalyzing,
                    label = { Text(exercise.name) }
                )
            }
        }

        Button(
            onClick = { pickerLauncher.launch("video/*") },
            enabled = !uiState.isAnalyzing,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.UploadFile, contentDescription = null)
            Text(" Chọn video từ thiết bị để phân tích")
        }

        if (uiState.recordedVideos.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Video đã quay:", style = MaterialTheme.typography.labelMedium)
                uiState.recordedVideos.take(5).forEach { file ->
                    OutlinedButton(
                        onClick = { viewModel.analyzeRecordedFile(context, file) },
                        enabled = !uiState.isAnalyzing
                    ) {
                        Text(file.name.take(18))
                    }
                }
            }
        }

        if (uiState.isAnalyzing) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Đang phân tích tư thế & lỗi form (${(uiState.progress * 100).roundToInt()}%)...",
                    style = MaterialTheme.typography.bodyMedium
                )
                LinearProgressIndicator(
                    progress = { uiState.progress },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        uiState.errorMessage?.let { msg ->
            Card(
                colors = CardDefaults.cardColors(containerColor = RedError.copy(alpha = 0.16f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = msg,
                    color = Color(0xFFFCA5A5),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        val videoUri = uiState.selectedVideoUri
        if (videoUri != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(280.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.Black)
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            val controller = MediaController(ctx)
                            controller.setAnchorView(this)
                            setMediaController(controller)
                            setOnPreparedListener { mp ->
                                mp.isLooping = true
                                start()
                            }
                            setVideoURI(videoUri)
                            videoViewRef = this
                        }
                    },
                    update = { view ->
                        if (view.tag != videoUri) {
                            view.tag = videoUri
                            view.setVideoURI(videoUri)
                        }
                    }
                )

                SkeletonOverlay(
                    poseFrame = activePoseFrame,
                    scaleMode = OverlayScaleMode.FIT_CENTER,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Interactive timeline with error markers
            if (uiState.durationMs > 0L) {
                ErrorTimelineBar(
                    durationMs = uiState.durationMs,
                    currentPositionMs = uiState.currentPositionMs,
                    errors = uiState.errorEvents,
                    onSeekToMs = { targetMs ->
                        videoViewRef?.seekTo(targetMs.toInt())
                        viewModel.updatePlaybackPosition(targetMs)
                    }
                )
            }

            // Summary metrics card
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val scoreText = uiState.averageScore?.let { "$it/100" } ?: "--"
                    Text(
                        text = "Điểm form trung bình: $scoreText • ${uiState.detectedSets.size} set • ${uiState.totalReps} rep",
                        style = MaterialTheme.typography.titleMedium,
                        color = if ((uiState.averageScore ?: 100) >= 80) GreenPrimary else AmberWarning
                    )
                    Text(
                        text = "Đã xử lý ${uiState.processedFrameCount} khung hình (${uiState.errorEvents.size} lỗi form được đánh dấu)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Clickable timestamp error chips to jump directly to error moments
            if (uiState.errorEvents.isNotEmpty()) {
                Text(
                    text = "Mốc lỗi trên video (chạm để tua tới):",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    uiState.errorEvents.forEach { err ->
                        AssistChip(
                            onClick = {
                                videoViewRef?.seekTo(err.timestampMs.toInt())
                                viewModel.updatePlaybackPosition(err.timestampMs)
                            },
                            label = {
                                Text("Rep ${err.repIndex} (${formatTimestamp(err.timestampMs)}): ${err.ruleName}")
                            }
                        )
                    }
                }
            }

            // Prioritized fix tips and corrective drills
            if (uiState.prioritizedFixes.isNotEmpty()) {
                Text(
                    text = "Lỗi cần khắc phục & bài tập sửa lỗi",
                    style = MaterialTheme.typography.titleMedium
                )
                uiState.prioritizedFixes.forEach { fix ->
                    FixAdviceCard(fix = fix)
                }
            } else if (!uiState.isAnalyzing && uiState.totalReps > 0) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = GreenPrimary.copy(alpha = 0.14f))
                ) {
                    Text(
                        text = "Không phát hiện lỗi form đáng kể trong các rep đã phân tích!",
                        color = GreenPrimary,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(240.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surface),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Chọn video đã quay hoặc video có sẵn để phân tích tư thế, đếm rep và phát hiện lỗi form",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(24.dp)
                )
            }
        }
    }
}

@Composable
private fun ErrorTimelineBar(
    durationMs: Long,
    currentPositionMs: Long,
    errors: List<FormErrorEvent>,
    onSeekToMs: (Long) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surface)
                .pointerInput(durationMs, errors) {
                    detectTapGestures { offset ->
                        val ratio = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        val tappedMs = (ratio * durationMs).toLong()
                        // Snap to nearby error marker if within 4% of timeline
                        val snapped = errors.minByOrNull { abs(it.timestampMs - tappedMs) }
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
            val progressX = 12f + usableWidth * (currentPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
            drawLine(
                color = GreenPrimary,
                start = Offset(12f, midY),
                end = Offset(progressX, midY),
                strokeWidth = 6f
            )

            errors.forEach { err ->
                val ratio = (err.timestampMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                val markerX = 12f + usableWidth * ratio
                val markerColor = if (err.severity == Severity.HIGH) RedError else AmberWarning
                drawCircle(
                    color = markerColor,
                    radius = 8f,
                    center = Offset(markerX, midY)
                )
            }
        }
        Text(
            text = "${formatTimestamp(currentPositionMs)} / ${formatTimestamp(durationMs)}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun FixAdviceCard(fix: PrioritizedFixItem) {
    val containerColor = if (fix.severity == Severity.HIGH) {
        RedError.copy(alpha = 0.14f)
    } else {
        MaterialTheme.colorScheme.surface
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = containerColor)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = fix.ruleName,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (fix.severity == Severity.HIGH) RedError else MaterialTheme.colorScheme.onSurface
                )
                val badge = if (fix.isPriority) {
                    "Ưu tiên (${fix.repOccurrenceCount}/${fix.totalReps} rep)"
                } else {
                    "${fix.repOccurrenceCount}/${fix.totalReps} rep"
                }
                Text(
                    text = "${fix.severity.name} • $badge",
                    style = MaterialTheme.typography.labelMedium,
                    color = AmberWarning
                )
            }
            fix.highSeverityWarning?.let { warn ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Warning, contentDescription = null, tint = RedError)
                    Text(
                        text = warn,
                        style = MaterialTheme.typography.bodyMedium,
                        color = RedError,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Text(
                text = "Cách khắc phục: ${fix.fixTip}",
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = "Bài tập bổ trợ: ${fix.drills.joinToString(", ")}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun formatTimestamp(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format(Locale.US, "%02d:%02d", min, sec)
}
