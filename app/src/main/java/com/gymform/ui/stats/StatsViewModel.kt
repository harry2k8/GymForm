package com.gymform.ui.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gymform.data.MaxWeightPointRow
import com.gymform.data.WeeklyVolumeRow
import com.gymform.data.WorkoutRepository
import com.gymform.exercise.ExerciseConfig
import com.gymform.exercise.ExerciseRepository
import com.gymform.exercise.FormAnalyzer
import com.gymform.exercise.FormRule
import com.gymform.exercise.Severity
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

data class TopErrorStatItem(
    val ruleId: String,
    val ruleName: String,
    val severity: Severity,
    val occurrenceCount: Int,
    val fixTip: String,
    val drills: List<String>,
    val highSeverityWarning: String?
)

data class WeightChartPoint(
    val label: String,
    val weightKg: Float
)

data class StatsUiState(
    val exercises: List<ExerciseConfig>,
    val selectedExercise: ExerciseConfig,
    val weightChartPoints: List<WeightChartPoint> = emptyList(),
    val weeklyVolumes: List<WeeklyVolumeRow> = emptyList(),
    val topErrors: List<TopErrorStatItem> = emptyList()
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class StatsViewModel @Inject constructor(
    private val workoutRepository: WorkoutRepository,
    exerciseRepository: ExerciseRepository
) : ViewModel() {

    private val allExercises = exerciseRepository.getExercises()
    private val rulesById: Map<String, FormRule> =
        allExercises.flatMap { it.rules }.associateBy { it.id }

    private val selectedExerciseId = MutableStateFlow(allExercises.first().id)

    val uiState: StateFlow<StatsUiState> = combine(
        selectedExerciseId,
        selectedExerciseId.flatMapLatest { workoutRepository.observeMaxWeightOverTime(it) },
        selectedExerciseId.flatMapLatest { workoutRepository.observeWeeklyVolume(it) },
        workoutRepository.observeTopErrors(10)
    ) { exId, weightRows, weeklyRows, topErrorRows ->
        val selected = allExercises.firstOrNull { it.id == exId } ?: allExercises.first()
        val chartPoints = toChartPoints(weightRows)
        val topErrorItems = topErrorRows.map { row ->
            val rule = rulesById[row.ruleId]
            val sev = rule?.severity
                ?: runCatching { Severity.valueOf(row.severity) }.getOrDefault(Severity.MEDIUM)
            TopErrorStatItem(
                ruleId = row.ruleId,
                ruleName = rule?.name ?: row.ruleId,
                severity = sev,
                occurrenceCount = row.occurrenceCount,
                fixTip = rule?.fixTip ?: "Kiểm tra lại kỹ thuật và biên độ chuyển động.",
                drills = rule?.drills.orEmpty(),
                highSeverityWarning = if (sev == Severity.HIGH) FormAnalyzer.HIGH_SEVERITY_WARNING else null
            )
        }
        StatsUiState(
            exercises = allExercises,
            selectedExercise = selected,
            weightChartPoints = chartPoints,
            weeklyVolumes = weeklyRows,
            topErrors = topErrorItems
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = StatsUiState(
            exercises = allExercises,
            selectedExercise = allExercises.first()
        )
    )

    fun selectExercise(exerciseId: String) {
        if (allExercises.any { it.id == exerciseId }) {
            selectedExerciseId.value = exerciseId
        }
    }

    private fun toChartPoints(rows: List<MaxWeightPointRow>): List<WeightChartPoint> {
        val fmt = SimpleDateFormat("dd/MM", Locale.getDefault())
        return rows.map { row ->
            WeightChartPoint(
                label = fmt.format(Date(row.workoutDate)),
                weightKg = row.maxWeightKg
            )
        }
    }
}
