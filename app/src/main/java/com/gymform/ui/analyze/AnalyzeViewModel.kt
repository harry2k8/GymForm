package com.gymform.ui.analyze

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gymform.data.WorkoutRepository
import com.gymform.di.DefaultDispatcher
import com.gymform.exercise.CompletedSet
import com.gymform.exercise.ExerciseConfig
import com.gymform.exercise.ExerciseRepository
import com.gymform.exercise.FormAnalyzer
import com.gymform.exercise.FormErrorEvent
import com.gymform.exercise.PrioritizedFixItem
import com.gymform.exercise.RepCounter
import com.gymform.exercise.SetFormReport
import com.gymform.pose.MediaPipePoseDetector
import com.gymform.pose.PoseFrame
import com.gymform.pose.VideoFrameReader
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

/**
 * UI state for importing and analyzing recorded videos frame-by-frame with form feedback.
 */
data class AnalyzeUiState(
    val exercises: List<ExerciseConfig>,
    val selectedExercise: ExerciseConfig,
    val selectedVideoUri: Uri? = null,
    val selectedVideoName: String? = null,
    val recordedVideos: List<File> = emptyList(),
    val isAnalyzing: Boolean = false,
    val progress: Float = 0f,
    val durationMs: Long = 0L,
    val currentPositionMs: Long = 0L,
    val poseFrames: List<PoseFrame> = emptyList(),
    val processedFrameCount: Int = 0,
    val detectedSets: List<CompletedSet> = emptyList(),
    val totalReps: Int = 0,
    val setReports: List<SetFormReport> = emptyList(),
    val errorEvents: List<FormErrorEvent> = emptyList(),
    val prioritizedFixes: List<PrioritizedFixItem> = emptyList(),
    val averageScore: Int? = null,
    val weightInput: String = "60",
    val savedToHistory: Boolean = false,
    val errorMessage: String? = null
)

@HiltViewModel
class AnalyzeViewModel @Inject constructor(
    exerciseRepository: ExerciseRepository,
    private val formAnalyzer: FormAnalyzer,
    private val workoutRepository: WorkoutRepository,
    @DefaultDispatcher private val defaultDispatcher: CoroutineDispatcher
) : ViewModel() {

    private val allExercises = exerciseRepository.getExercises()
    private val _uiState = MutableStateFlow(
        AnalyzeUiState(
            exercises = allExercises,
            selectedExercise = allExercises.first()
        )
    )
    val uiState: StateFlow<AnalyzeUiState> = _uiState.asStateFlow()

    private var analysisJob: Job? = null

    fun selectExercise(exerciseId: String) {
        if (_uiState.value.isAnalyzing) return
        val match = allExercises.firstOrNull { it.id == exerciseId } ?: return
        _uiState.update { it.copy(selectedExercise = match) }
    }

    fun refreshRecordedVideos(context: Context) {
        val dir = File(context.filesDir, "videos")
        val files = dir.listFiles { f -> f.isFile && f.extension.equals("mp4", ignoreCase = true) }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()
        _uiState.update { it.copy(recordedVideos = files) }
    }

    fun analyzeVideoUri(context: Context, uri: Uri, displayName: String? = null) {
        analysisJob?.cancel()
        _uiState.update {
            it.copy(
                selectedVideoUri = uri,
                selectedVideoName = displayName ?: uri.lastPathSegment ?: "Video đã chọn",
                isAnalyzing = true,
                progress = 0f,
                poseFrames = emptyList(),
                processedFrameCount = 0,
                detectedSets = emptyList(),
                totalReps = 0,
                setReports = emptyList(),
                errorEvents = emptyList(),
                prioritizedFixes = emptyList(),
                averageScore = null,
                savedToHistory = false,
                errorMessage = null
            )
        }

        val appContext = context.applicationContext
        analysisJob = viewModelScope.launch(defaultDispatcher) {
            try {
                MediaPipePoseDetector.createVideoDetector(appContext).use { detector ->
                    val reader = VideoFrameReader()
                    val result = reader.analyzeVideo(
                        context = appContext,
                        uri = uri,
                        detector = detector,
                        onProgress = { pct ->
                            _uiState.update { it.copy(progress = pct) }
                        }
                    )
                    val exercise = _uiState.value.selectedExercise
                    val repCounter = RepCounter(exercise)
                    result.frames.forEach { frame ->
                        repCounter.onPoseFrame(frame)
                    }
                    val lastTimestamp = result.frames.lastOrNull()?.timestampMs ?: result.durationMs
                    repCounter.endCurrentSet(lastTimestamp)
                    val sets = repCounter.completedSets
                    val totalReps = sets.sumOf { it.reps.size }

                    val reports = sets.map { formAnalyzer.analyzeSet(exercise, it) }
                    val allErrors = reports.flatMap { it.allErrors }.sortedBy { it.timestampMs }
                    val fixes = reports.flatMap { it.prioritizedFixes }
                        .distinctBy { it.ruleId }
                        .sortedByDescending { it.isPriority }
                    val avgScore = if (reports.isEmpty()) null else reports.map { it.averageScore }.average().toInt()

                    _uiState.update {
                        it.copy(
                            isAnalyzing = false,
                            progress = 1f,
                            durationMs = result.durationMs,
                            poseFrames = result.frames,
                            processedFrameCount = result.processedFrameCount,
                            detectedSets = sets,
                            totalReps = totalReps,
                            setReports = reports,
                            errorEvents = allErrors,
                            prioritizedFixes = fixes,
                            averageScore = avgScore
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isAnalyzing = false,
                        errorMessage = "Không thể phân tích video: ${e.message ?: "Lỗi không xác định"}"
                    )
                }
            }
        }
    }

    fun updateWeightInput(value: String) {
        _uiState.update { it.copy(weightInput = value, savedToHistory = false) }
    }

    fun saveAnalyzedSetsToHistory() {
        val state = _uiState.value
        if (state.detectedSets.isEmpty() || state.savedToHistory) return
        val weightKg = state.weightInput.toFloatOrNull()?.coerceAtLeast(0f) ?: 0f
        val videoPath = state.selectedVideoUri?.let { uri ->
            if (uri.scheme == "file") uri.path else uri.toString()
        }
        viewModelScope.launch {
            state.detectedSets.forEachIndexed { idx, set ->
                val report = state.setReports.getOrNull(idx)
                workoutRepository.saveCompletedSet(
                    exerciseId = state.selectedExercise.id,
                    weightKg = weightKg,
                    reps = set.reps.size,
                    restSeconds = set.restSecondsBeforeSet,
                    videoPath = videoPath,
                    errors = report?.allErrors.orEmpty()
                )
            }
            _uiState.update { it.copy(savedToHistory = true) }
        }
    }

    fun analyzeRecordedFile(context: Context, file: File) {
        analyzeVideoUri(context, Uri.fromFile(file), file.name)
    }

    fun updatePlaybackPosition(positionMs: Long) {
        _uiState.update { it.copy(currentPositionMs = positionMs) }
    }

    fun findFrameForTimestamp(positionMs: Long): PoseFrame? {
        val frames = _uiState.value.poseFrames
        if (frames.isEmpty()) return null
        var low = 0
        var high = frames.lastIndex
        var bestIdx = 0
        while (low <= high) {
            val mid = (low + high) ushr 1
            val ts = frames[mid].timestampMs
            if (ts <= positionMs) {
                bestIdx = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return frames[bestIdx]
    }

    override fun onCleared() {
        analysisJob?.cancel()
        super.onCleared()
    }
}
