package com.gymform.ui.analyze

import com.gymform.data.WorkoutRepository
import com.gymform.exercise.DefaultExerciseRepository
import com.gymform.exercise.FormAnalyzer
import com.gymform.pose.PoseFrame
import com.gymform.pose.PosePoint
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AnalyzeViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var viewModel: AnalyzeViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        viewModel = AnalyzeViewModel(
            exerciseRepository = DefaultExerciseRepository(),
            formAnalyzer = FormAnalyzer(),
            workoutRepository = mockk<WorkoutRepository>(relaxed = true),
            defaultDispatcher = testDispatcher
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun selectExercise_andUpdateWeightInput_updatesState() {
        viewModel.selectExercise("bench_press")
        assertEquals("bench_press", viewModel.uiState.value.selectedExercise.id)

        viewModel.updateWeightInput("72.5")
        assertEquals("72.5", viewModel.uiState.value.weightInput)
    }

    @Test
    fun findFrameForTimestamp_returnsNullWhenEmpty() {
        assertNull(viewModel.findFrameForTimestamp(500L))
    }

    @Test
    fun updatePlaybackPosition_updatesCurrentPosition() {
        viewModel.updatePlaybackPosition(1250L)
        assertEquals(1250L, viewModel.uiState.value.currentPositionMs)
    }
}
