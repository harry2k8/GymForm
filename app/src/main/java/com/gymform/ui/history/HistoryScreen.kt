package com.gymform.ui.history

import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gymform.data.SetLogWithErrors
import com.gymform.data.WorkoutWithExercises
import com.gymform.exercise.FormRule
import com.gymform.exercise.Severity
import com.gymform.ui.components.ErrorTimelineBar
import com.gymform.ui.components.TimelineErrorMarker
import com.gymform.ui.theme.AmberWarning
import com.gymform.ui.theme.GreenPrimary
import com.gymform.ui.theme.RedError
import kotlinx.coroutines.delay
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(
    modifier: Modifier = Modifier,
    viewModel: HistoryViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "Lịch sử buổi tập",
            style = MaterialTheme.typography.headlineMedium
        )

        if (uiState.workouts.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Chưa có buổi tập nào được lưu. Hãy quay hoặc phân tích video để lưu kết quả.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(uiState.workouts, key = { it.workout.id }) { workout ->
                    WorkoutCard(
                        item = workout,
                        exerciseNames = uiState.exerciseNames,
                        rulesById = uiState.rulesById,
                        onEditSetWeight = viewModel::openEditWeight,
                        onReplaySetVideo = viewModel::openVideoReplay,
                        onDeleteWorkout = { viewModel.deleteWorkout(workout.workout.id) }
                    )
                }
            }
        }
    }

    uiState.editingSet?.let { setWithErrors ->
        var weightText by remember(setWithErrors.setLog.id) {
            mutableStateOf(setWithErrors.setLog.weightKg.toString())
        }
        AlertDialog(
            onDismissRequest = viewModel::dismissEditWeight,
            title = { Text("Sửa mức tạ — Set ${setWithErrors.setLog.setIndex}") },
            text = {
                OutlinedTextField(
                    value = weightText,
                    onValueChange = { weightText = it },
                    label = { Text("Mức tạ (kg)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val parsed = weightText.toFloatOrNull()?.coerceAtLeast(0f) ?: 0f
                        viewModel.saveEditedWeight(setWithErrors.setLog.id, parsed)
                    }
                ) {
                    Text("Lưu")
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissEditWeight) {
                    Text("Hủy")
                }
            }
        )
    }

    uiState.replaySet?.let { setWithErrors ->
        SetVideoReplayDialog(
            setWithErrors = setWithErrors,
            rulesById = uiState.rulesById,
            missingFile = uiState.replayMissingFile,
            onDismiss = viewModel::dismissVideoReplay
        )
    }
}

@Composable
private fun WorkoutCard(
    item: WorkoutWithExercises,
    exerciseNames: Map<String, String>,
    rulesById: Map<String, FormRule>,
    onEditSetWeight: (SetLogWithErrors) -> Unit,
    onReplaySetVideo: (SetLogWithErrors) -> Unit,
    onDeleteWorkout: () -> Unit
) {
    val dateStr = remember(item.workout.date) {
        SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(item.workout.date))
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = dateStr,
                    style = MaterialTheme.typography.titleMedium,
                    color = GreenPrimary
                )
                IconButton(onClick = onDeleteWorkout) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Xóa buổi tập",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item.exercises.forEach { exWithSets ->
                val exName = exerciseNames[exWithSets.exerciseLog.exerciseId]
                    ?: exWithSets.exerciseLog.exerciseId
                Text(
                    text = exName,
                    style = MaterialTheme.typography.titleMedium
                )
                exWithSets.sets.forEach { setWithErrors ->
                    val s = setWithErrors.setLog
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Set ${s.setIndex}: ${s.reps} rep • ${s.weightKg} kg • Nghỉ ${s.restSeconds}s",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            if (setWithErrors.errors.isNotEmpty()) {
                                val names = setWithErrors.errors.map { err ->
                                    rulesById[err.ruleId]?.name ?: err.ruleId
                                }.distinct().joinToString(", ")
                                Text(
                                    text = "Lỗi: $names",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = AmberWarning
                                )
                            }
                        }
                        Row {
                            IconButton(onClick = { onEditSetWeight(setWithErrors) }) {
                                Icon(Icons.Default.Edit, contentDescription = "Sửa tạ")
                            }
                            if (!s.videoPath.isNullOrBlank()) {
                                IconButton(onClick = { onReplaySetVideo(setWithErrors) }) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = "Xem lại video",
                                        tint = GreenPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SetVideoReplayDialog(
    setWithErrors: SetLogWithErrors,
    rulesById: Map<String, FormRule>,
    missingFile: Boolean,
    onDismiss: () -> Unit
) {
    var videoViewRef by remember { mutableStateOf<VideoView?>(null) }
    var durationMs by remember { mutableStateOf(0L) }
    var positionMs by remember { mutableStateOf(0L) }

    DisposableEffect(Unit) {
        onDispose {
            videoViewRef?.stopPlayback()
        }
    }

    LaunchedEffect(videoViewRef) {
        while (true) {
            val vv = videoViewRef
            if (vv != null) {
                if (vv.duration > 0) durationMs = vv.duration.toLong()
                positionMs = vv.currentPosition.toLong()
            }
            delay(100L)
        }
    }

    val markers = remember(setWithErrors, rulesById) {
        setWithErrors.errors.map { err ->
            val sev = runCatching { Severity.valueOf(err.severity) }.getOrDefault(Severity.MEDIUM)
            TimelineErrorMarker(
                label = rulesById[err.ruleId]?.name ?: err.ruleId,
                timestampMs = err.timestampMs,
                severity = sev
            )
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Xem lại Set ${setWithErrors.setLog.setIndex}") },
        text = {
            if (missingFile) {
                Text(
                    text = "Không tìm thấy tệp video trên thiết bị.",
                    color = RedError
                )
            } else {
                val path = setWithErrors.setLog.videoPath.orEmpty()
                val uri = if (path.startsWith("content://")) Uri.parse(path) else Uri.fromFile(File(path))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Black)
                    ) {
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { ctx ->
                                VideoView(ctx).apply {
                                    val mc = MediaController(ctx)
                                    mc.setAnchorView(this)
                                    setMediaController(mc)
                                    setOnPreparedListener { mp ->
                                        mp.isLooping = true
                                        durationMs = duration.toLong().coerceAtLeast(0L)
                                        start()
                                    }
                                    setVideoURI(uri)
                                    videoViewRef = this
                                }
                            }
                        )
                    }
                    if (durationMs > 0L) {
                        ErrorTimelineBar(
                            durationMs = durationMs,
                            currentPositionMs = positionMs,
                            markers = markers,
                            onSeekToMs = { target ->
                                videoViewRef?.seekTo(target.toInt())
                                positionMs = target
                            }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Đóng")
            }
        }
    )
}
