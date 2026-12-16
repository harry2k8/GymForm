package com.gymform.ui.record

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gymform.camera.CameraError
import com.gymform.camera.CameraFrameEvaluationInput
import com.gymform.camera.CameraGuide
import com.gymform.camera.GuideState
import com.gymform.camera.LiveAnalysisResult
import com.gymform.exercise.ExerciseConfig
import com.gymform.exercise.ExerciseRepository
import com.gymform.pose.PoseFrame
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * UI state for the live recording, pose overlay, and camera-angle guidance screen.
 */
data class RecordUiState(
    val exercises: List<ExerciseConfig>,
    val selectedExercise: ExerciseConfig,
    val guideState: GuideState = GuideState(ok = false, messages = listOf("Đang khởi tạo camera...")),
    val currentPoseFrame: PoseFrame? = null,
    val fps: Float = 0f,
    val countdownSeconds: Int? = null,
    val isRecording: Boolean = false,
    val recordingElapsedSeconds: Long = 0L,
    val isFrontCamera: Boolean = false,
    val showPlacementGuide: Boolean = false,
    val lastSavedVideoPath: String? = null,
    val errorMessage: String? = null,
    val isCameraBusy: Boolean = false
)

@HiltViewModel
class RecordViewModel @Inject constructor(
    exerciseRepository: ExerciseRepository,
    private val cameraGuide: CameraGuide
) : ViewModel() {

    private val allExercises = exerciseRepository.getExercises()
    private val _uiState = MutableStateFlow(
        RecordUiState(
            exercises = allExercises,
            selectedExercise = allExercises.first()
        )
    )
    val uiState: StateFlow<RecordUiState> = _uiState.asStateFlow()

    private var countdownJob: Job? = null
    private var timerJob: Job? = null

    fun selectExercise(exerciseId: String) {
        if (_uiState.value.isRecording || _uiState.value.countdownSeconds != null) return
        val match = allExercises.firstOrNull { it.id == exerciseId } ?: return
        _uiState.update { it.copy(selectedExercise = match, errorMessage = null) }
    }

    fun togglePlacementGuide(show: Boolean) {
        _uiState.update { it.copy(showPlacementGuide = show) }
    }

    fun onLiveAnalysis(result: LiveAnalysisResult) {
        val currentExercise = _uiState.value.selectedExercise
        val state = cameraGuide.evaluate(currentExercise, result.evaluationInput)
        _uiState.update {
            it.copy(
                guideState = state,
                currentPoseFrame = result.poseFrame,
                fps = result.fps
            )
        }
    }

    fun onFrameMetrics(input: CameraFrameEvaluationInput) {
        onLiveAnalysis(
            LiveAnalysisResult(
                evaluationInput = input,
                poseFrame = input.poseFrame,
                fps = _uiState.value.fps
            )
        )
    }

    fun onCameraError(error: CameraError) {
        cancelCountdown()
        stopElapsedTimer()
        val (message, busy) = when (error) {
            CameraError.PermissionDenied ->
                "Chưa có quyền Camera. Vui lòng cấp quyền để tiếp tục." to false
            CameraError.CameraBusy ->
                "Camera đang được ứng dụng khác sử dụng. Hãy đóng ứng dụng đó và thử lại." to true
            is CameraError.CameraUnavailable ->
                error.message to false
            is CameraError.LowStorage ->
                error.message to false
            is CameraError.RecordingFailure ->
                error.message to false
        }
        _uiState.update {
            it.copy(
                isRecording = false,
                errorMessage = message,
                isCameraBusy = busy
            )
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null, isCameraBusy = false) }
    }

    fun onCameraSwitched(isFront: Boolean) {
        _uiState.update { it.copy(isFrontCamera = isFront, currentPoseFrame = null) }
    }

    /**
     * Starts a cancellable 5-second countdown before invoking [onCountdownFinished].
     */
    fun startCountdown(hasEnoughStorage: Boolean, onCountdownFinished: () -> Unit) {
        if (_uiState.value.isRecording || _uiState.value.countdownSeconds != null) return
        if (!hasEnoughStorage) {
            onCameraError(
                CameraError.LowStorage("Dung lượng trống dưới 50 MB, không thể quay video mới.")
            )
            return
        }
        _uiState.update { it.copy(errorMessage = null, lastSavedVideoPath = null) }
        countdownJob = viewModelScope.launch {
            for (sec in 5 downTo 1) {
                _uiState.update { it.copy(countdownSeconds = sec) }
                delay(1000L)
            }
            _uiState.update { it.copy(countdownSeconds = null) }
            onCountdownFinished()
        }
    }

    fun cancelCountdown() {
        countdownJob?.cancel()
        countdownJob = null
        _uiState.update { it.copy(countdownSeconds = null) }
    }

    fun onRecordingStarted() {
        _uiState.update {
            it.copy(
                isRecording = true,
                recordingElapsedSeconds = 0L,
                errorMessage = null
            )
        }
        startElapsedTimer()
    }

    fun onRecordingSaved(path: String) {
        stopElapsedTimer()
        _uiState.update {
            it.copy(
                isRecording = false,
                lastSavedVideoPath = path
            )
        }
    }

    fun onRecordingStoppedDueToLifecycle() {
        cancelCountdown()
        stopElapsedTimer()
        _uiState.update { it.copy(isRecording = false) }
    }

    private fun startElapsedTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (true) {
                delay(1000L)
                _uiState.update {
                    it.copy(recordingElapsedSeconds = it.recordingElapsedSeconds + 1L)
                }
            }
        }
    }

    private fun stopElapsedTimer() {
        timerJob?.cancel()
        timerJob = null
    }

    override fun onCleared() {
        countdownJob?.cancel()
        timerJob?.cancel()
        super.onCleared()
    }
}
