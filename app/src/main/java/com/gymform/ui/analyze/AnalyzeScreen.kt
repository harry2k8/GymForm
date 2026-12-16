package com.gymform.ui.analyze

import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.UploadFile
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gymform.ui.components.OverlayScaleMode
import com.gymform.ui.components.SkeletonOverlay
import com.gymform.ui.theme.RedError
import kotlinx.coroutines.delay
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

    // Poll VideoView playback timestamp to synchronize the skeleton overlay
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
                    text = "Đang nhận diện tư thế (${(uiState.progress * 100).roundToInt()}%)...",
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
                    .weight(1f)
                    .fillMaxWidth()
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

            Text(
                text = "Đã phân tích ${uiState.processedFrameCount} khung • ${uiState.detectedSets.size} set • ${uiState.totalReps} rep",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surface),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Chọn video đã quay hoặc video có sẵn để phân tích khung xương",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(24.dp)
                )
            }
        }
    }
}
