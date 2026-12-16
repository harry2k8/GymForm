package com.gymform.ui.stats

import com.gymform.data.MaxWeightPointRow
import com.gymform.data.SetLogEntity
import com.gymform.data.SetLogWithErrors
import com.gymform.data.TopErrorRow
import com.gymform.data.WeeklyVolumeRow
import com.gymform.data.WorkoutRepository
import com.gymform.exercise.DefaultExerciseRepository
import com.gymform.exercise.Severity
import com.gymform.ui.history.HistoryViewModel
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StatsAndHistoryViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun statsViewModel_mapsWeightPointsWeeklyVolumeAndEnrichesTopErrors() = runTest {
        val repo = mockk<WorkoutRepository>(relaxed = true)
        every { repo.observeMaxWeightOverTime("squat") } returns MutableStateFlow(
            listOf(
                MaxWeightPointRow(1_700_000_000_000L, 80f),
                MaxWeightPointRow(1_700_500_000_000L, 90f)
            )
        )
        every { repo.observeWeeklyVolume("squat") } returns MutableStateFlow(
            listOf(WeeklyVolumeRow("2026-W50", 2400f, 30))
        )
        every { repo.observeTopErrors(10) } returns MutableStateFlow(
            listOf(TopErrorRow("deadlift_rounded_back", "HIGH", 4))
        )

        val vm = StatsViewModel(repo, DefaultExerciseRepository())
        val collectJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.uiState.collect()
        }
        runCurrent()

        val state = vm.uiState.value
        assertEquals(2, state.weightChartPoints.size)
        assertEquals(90f, state.weightChartPoints[1].weightKg, 0.01f)
        assertEquals(1, state.weeklyVolumes.size)
        assertEquals(2400f, state.weeklyVolumes[0].totalVolumeKg, 0.01f)
        assertEquals(1, state.topErrors.size)
        assertEquals("Cong lưng", state.topErrors[0].ruleName)
        assertEquals(Severity.HIGH, state.topErrors[0].severity)
        assertNotNull(state.topErrors[0].highSeverityWarning)
        assertTrue(state.topErrors[0].drills.isNotEmpty())
        collectJob.cancel()
    }

    @Test
    fun historyViewModel_editsWeightAndFlagsMissingVideoFile() = runTest {
        val repo = mockk<WorkoutRepository>(relaxed = true)
        every { repo.observeWorkoutsWithDetails() } returns MutableStateFlow(emptyList())

        val vm = HistoryViewModel(repo, DefaultExerciseRepository())
        val collectJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.uiState.collect()
        }
        runCurrent()

        val set = SetLogWithErrors(
            setLog = SetLogEntity(
                id = 9L,
                exerciseLogId = 1L,
                setIndex = 1,
                reps = 6,
                weightKg = 70f,
                restSeconds = 60L,
                videoPath = "/nonexistent/path/video.mp4"
            ),
            errors = emptyList()
        )
        vm.openVideoReplay(set)
        runCurrent()
        assertTrue(vm.uiState.value.replayMissingFile)

        vm.saveEditedWeight(9L, 75f)
        runCurrent()
        coVerify { repo.updateSetWeight(9L, 75f) }
        collectJob.cancel()
    }
}
