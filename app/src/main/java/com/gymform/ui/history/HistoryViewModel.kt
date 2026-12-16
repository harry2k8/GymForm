package com.gymform.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gymform.data.SetLogWithErrors
import com.gymform.data.WorkoutRepository
import com.gymform.data.WorkoutWithExercises
import com.gymform.exercise.ExerciseRepository
import com.gymform.exercise.FormRule
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

data class HistoryUiState(
    val workouts: List<WorkoutWithExercises> = emptyList(),
    val exerciseNames: Map<String, String> = emptyMap(),
    val rulesById: Map<String, FormRule> = emptyMap(),
    val editingSet: SetLogWithErrors? = null,
    val replaySet: SetLogWithErrors? = null,
    val replayMissingFile: Boolean = false
)

@HiltViewModel
class HistoryViewModel @Inject constructor(
    private val workoutRepository: WorkoutRepository,
    exerciseRepository: ExerciseRepository
) : ViewModel() {

    private val exercises = exerciseRepository.getExercises()
    private val exerciseNames = exercises.associate { it.id to it.name }
    private val rulesById = exercises.flatMap { it.rules }.associateBy { it.id }

    private val editingSet = MutableStateFlow<SetLogWithErrors?>(null)
    private val replaySet = MutableStateFlow<SetLogWithErrors?>(null)
    private val replayMissingFile = MutableStateFlow(false)

    val uiState: StateFlow<HistoryUiState> = combine(
        workoutRepository.observeWorkoutsWithDetails(),
        editingSet,
        replaySet,
        replayMissingFile
    ) { workouts, edit, replay, missing ->
        HistoryUiState(
            workouts = workouts,
            exerciseNames = exerciseNames,
            rulesById = rulesById,
            editingSet = edit,
            replaySet = replay,
            replayMissingFile = missing
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = HistoryUiState(
            exerciseNames = exerciseNames,
            rulesById = rulesById
        )
    )

    fun openEditWeight(set: SetLogWithErrors) {
        editingSet.value = set
    }

    fun dismissEditWeight() {
        editingSet.value = null
    }

    fun saveEditedWeight(setId: Long, newWeightKg: Float) {
        editingSet.value = null
        viewModelScope.launch {
            workoutRepository.updateSetWeight(setId, newWeightKg)
        }
    }

    fun openVideoReplay(set: SetLogWithErrors) {
        val path = set.setLog.videoPath
        if (path.isNullOrBlank()) {
            replayMissingFile.value = true
            replaySet.value = set
            return
        }
        val missing = !path.startsWith("content://") && !File(path).exists()
        replayMissingFile.value = missing
        replaySet.value = set
    }

    fun dismissVideoReplay() {
        replaySet.value = null
        replayMissingFile.value = false
    }

    fun deleteWorkout(workoutId: Long) {
        viewModelScope.launch {
            workoutRepository.deleteWorkout(workoutId)
        }
    }
}
