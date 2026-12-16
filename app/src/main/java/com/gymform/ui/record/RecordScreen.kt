package com.gymform.ui.record

import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gymform.camera.CameraController
import com.gymform.camera.CameraError
import com.gymform.camera.VideoRecordingListener
import com.gymform.ui.components.CameraPermissionGate
import com.gymform.ui.components.CameraPlacementCanvas
import com.gymform.ui.components.OverlayScaleMode
import com.gymform.ui.components.SkeletonOverlay
import com.gymform.ui.theme.GreenPrimary
import com.gymform.ui.theme.RedError
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun RecordScreen(
    modifier: Modifier = Modifier,
    viewModel: RecordViewModel = hiltViewModel()
) {
    CameraPermissionGate(modifier = modifier) {
        RecordScreenContent(viewModel = viewModel)
    }
}

@Composable
private fun RecordScreenContent(viewModel: RecordViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }

    val cameraController = remember(context) {
        CameraController(
            context = context,
            onLiveAnalysis = viewModel::onLiveAnalysis,
            onCameraError = viewModel::onCameraError,
            initialFrontCamera = uiState.isFrontCamera
        )
    }

    val recordingListener = remember(viewModel) {
        object : VideoRecordingListener {
            override fun onRecordingStarted() {
                viewModel.onRecordingStarted()
            }

            override fun onRecordingSaved(filePath: String) {
                viewModel.onRecordingSaved(filePath)
            }

            override fun onRecordingError(message: String) {
                viewModel.onCameraError(CameraError.RecordingFailure(message))
            }
        }
    }

    DisposableEffect(lifecycleOwner, cameraController) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    previewViewRef?.let { preview ->
                        cameraController.bindToLifecycle(lifecycleOwner, preview)
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    viewModel.onRecordingStoppedDueToLifecycle()
                    cameraController.unbind()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.onRecordingStoppedDueToLifecycle()
            cameraController.release()
        }
    }

    val borderColor = if (uiState.guideState.ok) GreenPrimary else RedError

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Exercise selector row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            uiState.exercises.forEach { exercise ->
                FilterChip(
                    selected = exercise.id == uiState.selectedExercise.id,
                    onClick = { viewModel.selectExercise(exercise.id) },
                    enabled = !uiState.isRecording && uiState.countdownSeconds == null,
                    label = { Text(exercise.name) }
                )
            }
            Spacer(modifier = Modifier.weight(1f, fill = false))
            OutlinedButton(onClick = { viewModel.togglePlacementGuide(true) }) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                    contentDescription = "Hướng dẫn góc máy",
                    modifier = Modifier.size(18.dp)
                )
                Text(" Góc máy")
            }
        }

        // Camera preview with pose skeleton overlay and green/red guide border
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .border(width = 4.dp, color = borderColor, shape = RoundedCornerShape(16.dp))
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    PreviewView(ctx).also { preview ->
                        preview.scaleType = PreviewView.ScaleType.FILL_CENTER
                        previewViewRef = preview
                        cameraController.bindToLifecycle(lifecycleOwner, preview)
                    }
                }
            )

            SkeletonOverlay(
                poseFrame = uiState.currentPoseFrame,
                isMirrored = uiState.isFrontCamera,
                scaleMode = OverlayScaleMode.FILL_CENTER,
                modifier = Modifier.fillMaxSize()
            )

            // Top overlay: timer / FPS + Rep/Set pill + flip camera
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        val fpsSuffix = if (uiState.fps > 0f) " • ${uiState.fps.roundToInt()} FPS" else ""
                        Text(
                            text = if (uiState.isRecording) {
                                "REC ${formatSeconds(uiState.recordingElapsedSeconds)}$fpsSuffix"
                            } else {
                                "${uiState.selectedExercise.name} • ${uiState.selectedExercise.cameraAngle.angleDescription}$fpsSuffix"
                            },
                            color = if (uiState.isRecording) RedError else Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Box(
                        modifier = Modifier
                            .background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        val restText = if (uiState.isResting) " • Nghỉ ${uiState.restSeconds}s" else ""
                        val scoreText = uiState.lastRepReport?.let { " • Điểm ${it.score}" } ?: ""
                        Text(
                            text = "Set ${uiState.currentSetNumber} • ${uiState.currentReps} reps$restText$scoreText",
                            color = GreenPrimary,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    uiState.lastRepReport?.errors?.firstOrNull()?.let { latestErr ->
                        Box(
                            modifier = Modifier
                                .background(RedError.copy(alpha = 0.8f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "${latestErr.ruleName}: ${latestErr.fixTip}",
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }

                IconButton(
                    onClick = {
                        if (cameraController.toggleCamera()) {
                            viewModel.onCameraSwitched(cameraController.isFrontCamera)
                        }
                    },
                    enabled = !uiState.isRecording && uiState.countdownSeconds == null,
                    modifier = Modifier.background(Color.Black.copy(alpha = 0.6f), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.Cameraswitch,
                        contentDescription = "Đổi camera trước/sau",
                        tint = Color.White
                    )
                }
            }

            // Center countdown overlay (5s cancellable)
            uiState.countdownSeconds?.let { sec ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = sec.toString(),
                            fontSize = 72.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                        Text(
                            text = "Chuẩn bị vào vị trí...",
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium
                        )
                        OutlinedButton(onClick = { viewModel.cancelCountdown() }) {
                            Icon(Icons.Default.Close, contentDescription = null)
                            Text(" Hủy đếm ngược")
                        }
                    }
                }
            }

            // Bottom guide hints overlay
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.68f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (uiState.guideState.ok) {
                    Text(
                        text = "Khung hình, ánh sáng & góc quay đạt — sẵn sàng quay",
                        color = GreenPrimary,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                } else {
                    uiState.guideState.messages.forEach { hint ->
                        Text(
                            text = "• $hint",
                            color = Color(0xFFFCA5A5),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }

        // Error card
        uiState.errorMessage?.let { msg ->
            Card(
                colors = CardDefaults.cardColors(containerColor = RedError.copy(alpha = 0.16f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = msg,
                        color = Color(0xFFFCA5A5),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    if (uiState.isCameraBusy) {
                        TextButton(
                            onClick = {
                                viewModel.clearError()
                                previewViewRef?.let {
                                    cameraController.bindToLifecycle(lifecycleOwner, it)
                                }
                            }
                        ) {
                            Text("Thử lại")
                        }
                    } else {
                        TextButton(onClick = { viewModel.clearError() }) {
                            Text("Đóng")
                        }
                    }
                }
            }
        }

        // Last saved confirmation
        uiState.lastSavedVideoPath?.let { path ->
            Text(
                text = "Đã lưu video: ${File(path).name}",
                color = GreenPrimary,
                style = MaterialTheme.typography.labelMedium
            )
        }

        // Record / Stop + Weight + End Set buttons
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = uiState.weightInput,
                onValueChange = viewModel::updateWeightInput,
                label = { Text("Tạ (kg)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.width(92.dp)
            )
            if (uiState.isRecording) {
                Button(
                    onClick = { cameraController.stopRecording() },
                    colors = ButtonDefaults.buttonColors(containerColor = RedError),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                ) {
                    Icon(Icons.Default.Stop, contentDescription = null)
                    Text(" Dừng (${formatSeconds(uiState.recordingElapsedSeconds)})")
                }
            } else if (uiState.countdownSeconds != null) {
                OutlinedButton(
                    onClick = { viewModel.cancelCountdown() },
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                ) {
                    Icon(Icons.Default.Close, contentDescription = null)
                    Text(" Hủy (${uiState.countdownSeconds}s)")
                }
            } else {
                Button(
                    onClick = {
                        viewModel.startCountdown(
                            hasEnoughStorage = cameraController.hasEnoughStorage(),
                            onCountdownFinished = {
                                cameraController.startRecording(
                                    exerciseId = uiState.selectedExercise.id,
                                    listener = recordingListener
                                )
                            }
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                ) {
                    Icon(Icons.Default.FiberManualRecord, contentDescription = null)
                    Text(" Quay (5s)")
                }
            }

            if (uiState.currentReps > 0) {
                OutlinedButton(
                    onClick = { viewModel.finishCurrentSetManually() },
                    modifier = Modifier.height(52.dp)
                ) {
                    Text("Xong set")
                }
            }
        }
    }

    if (uiState.showPlacementGuide) {
        AlertDialog(
            onDismissRequest = { viewModel.togglePlacementGuide(false) },
            confirmButton = {
                TextButton(onClick = { viewModel.togglePlacementGuide(false) }) {
                    Text("Đã hiểu")
                }
            },
            title = { Text("${uiState.selectedExercise.name} — Đặt camera") },
            text = {
                CameraPlacementCanvas(spec = uiState.selectedExercise.cameraAngle)
            }
        )
    }
}

private fun formatSeconds(totalSeconds: Long): String {
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format(Locale.US, "%02d:%02d", minutes, seconds)
}
