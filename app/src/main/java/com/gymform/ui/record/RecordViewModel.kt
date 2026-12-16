package com.gymform.ui.record

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gymform.camera.CameraError
import com.gymform.camera.CameraFrameEvaluationInput
import com.gymform.camera.CameraGuide
import com.gymform.camera.GuideState
import com.gymform.camera.LiveAnalysisResult
import com.gymform.data.WorkoutRepository
import com.gymform.exercise.CompletedSet
import com.gymform.exercise.ExerciseConfig
import com.gymform.exercise.ExerciseRepository
import com.gymform.exercise.FormAnalyzer
import com.gymform.exercise.RepCounter
import com.gymform.exercise.RepCounterEvent
import com.gymform.exercise.RepFormReport
import com.gymform.exercise.SetFormReport
import com.gymform.pose.PoseFrame
import com.gymform.session.RestTimer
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
 * UI state for the live recording, pose overlay, rep/set counting, and camera guidance screen.
 */
data class RecordUiState(
    val exercises: List<ExerciseConfig>,
    val selectedExercise: ExerciseConfig,
    val guideState: GuideState = GuideState(ok = false, messages = listOf("Đang khởi tạo camera...")),
    val currentPoseFrame: PoseFrame? = null,
    val fps: Float = 0f,
    val currentReps: Int = 0,
    val currentSetNumber: Int = 1,
    val completedSets: List<CompletedSet> = emptyList(),
    val lastRepReport: RepFormReport? = null,
    val latestSetReport: SetFormReport? = null,
    val isResting: Boolean = false,
    val restSeconds: Long = 0L,
    val countdownSeconds: Int? = null,
    val isRecording: Boolean = false,
    val recordingElapsedSeconds: Long = 0L,
    val isFrontCamera: Boolean = false,
    val showPlacementGuide: Boolean = false,
    val lastSavedVideoPath: String? = null,
    val weightInput: String = "60",
    val lastSavedSetId: Long? = null,
    val errorMessage: String? = null,
    val isCameraBusy: Boolean = false
)

@HiltViewModel
class RecordViewModel @Inject constructor(
    exerciseRepository: ExerciseRepository,
    private val cameraGuide: CameraGuide,
    private val formAnalyzer: FormAnalyzer,
    private val workoutRepository: WorkoutRepository
) : ViewModel() {

    private val allExercises = exerciseRepository.getExercises()
    private val initialExercise = allExercises.first()
    private var repCounter = RepCounter(initialExercise)
    private val restTimer = RestTimer()

    private val _uiState = MutableStateFlow(
        RecordUiState(
            exercises = allExercises,
            selectedExercise = initialExercise
        )
    )
    val uiState: StateFlow<RecordUiState> = _uiState.asStateFlow()

    private var countdownJob: Job? = null
    private var timerJob: Job? = null

    init {
        viewModelScope.launch {
            restTimer.isResting.collect { resting ->
                _uiState.update { it.copy(isResting = resting) }
            }
        }
        viewModelScope.launch {
            restTimer.restSeconds.collect { secs ->
                _uiState.update { it.copy(restSeconds = secs) }
            }
        }
    }

    fun selectExercise(exerciseId: String) {
        if (_uiState.value.isRecording || _uiState.value.countdownSeconds != null) return
        val match = allExercises.firstOrNull { it.id == exerciseId } ?: return
        repCounter = RepCounter(match)
        restTimer.reset()
        _uiState.update {
            it.copy(
                selectedExercise = match,
                currentReps = 0,
                currentSetNumber = 1,
                completedSets = emptyList(),
                errorMessage = null
            )
        }
    }

    fun updateWeightInput(value: String) {
        _uiState.update { it.copy(weightInput = value) }
    }

    fun togglePlacementGuide(show: Boolean) {
        _uiState.update { it.copy(showPlacementGuide = show) }
    }

    fun onLiveAnalysis(result: LiveAnalysisResult) {
        val currentExercise = _uiState.value.selectedExercise
        val state = cameraGuide.evaluate(currentExercise, result.evaluationInput)

        val pose = result.poseFrame
        if (pose != null || _uiState.value.currentReps > 0) {
            val event = repCounter.onPoseFrame(pose)
            if (repCounter.state != com.gymform.exercise.RepPhaseState.IDLE && restTimer.isResting.value) {
                restTimer.stopOnNextSetStart(pose?.timestampMs ?: System.currentTimeMillis())
            }
            if (event is RepCounterEvent.RepCompleted) {
                val repReport = formAnalyzer.analyzeRep(currentExercise, event.rep)
                _uiState.update { it.copy(lastRepReport = repReport) }
            }
            if (event is RepCounterEvent.SetCompleted) {
                restTimer.startRest(viewModelScope, event.set.endMs)
                val setReport = formAnalyzer.analyzeSet(currentExercise, event.set)
                _uiState.update { it.copy(latestSetReport = setReport) }
                persistSet(currentExercise, event.set, setReport)
            }
        }

        _uiState.update {
            it.copy(
                guideState = state,
                currentPoseFrame = pose,
                fps = result.fps,
                currentReps = repCounter.currentRepsCount,
                currentSetNumber = repCounter.currentSetNumber,
                completedSets = repCounter.completedSets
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

    fun finishCurrentSetManually() {
        val endedAt = System.currentTimeMillis()
        val set = repCounter.endCurrentSet(endedAt)
        if (set != null) {
            restTimer.startRest(viewModelScope, endedAt)
            val currentExercise = _uiState.value.selectedExercise
            val setReport = formAnalyzer.analyzeSet(currentExercise, set)
            _uiState.update {
                it.copy(
                    currentReps = 0,
                    currentSetNumber = repCounter.currentSetNumber,
                    completedSets = repCounter.completedSets,
                    latestSetReport = setReport
                )
            }
            persistSet(currentExercise, set, setReport)
        }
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

    fun startCountdown(hasEnoughStorage: Boolean, onCountdownFinished: () -> Unit) {
        if (_uiState.value.isRecording || _uiState.value.countdownSeconds != null) return
        if (!hasEnoughStorage) {
            onCameraError(
                CameraError.LowStorage("Dung lượng trống dưới 50 MB, không thể quay video mới.")
            )
            return
        }
        _uiState.update {
            it.copy(
                errorMessage = null,
                lastSavedVideoPath = null,
                lastSavedSetId = null
            )
        }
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
        val setId = _uiState.value.lastSavedSetId
        if (setId != null) {
            viewModelScope.launch {
                workoutRepository.updateSetVideoPath(setId, path)
            }
        }
        _uiState.update {
            it.copy(
                isRecording = false,
                lastSavedVideoPath = path
            )
        }
    }

    private fun persistSet(
        exercise: ExerciseConfig,
        set: CompletedSet,
        report: SetFormReport
    ) {
        val weightKg = _uiState.value.weightInput.toFloatOrNull()?.coerceAtLeast(0f) ?: 0f
        val videoPath = _uiState.value.lastSavedVideoPath
        viewModelScope.launch {
            val savedId = workoutRepository.saveCompletedSet(
                exerciseId = exercise.id,
                weightKg = weightKg,
                reps = set.reps.size,
                restSeconds = set.restSecondsBeforeSet,
                videoPath = videoPath,
                errors = report.allErrors
            )
            _uiState.update { it.copy(lastSavedSetId = savedId) }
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
        restTimer.reset()
        super.onCleared()
    }
}
