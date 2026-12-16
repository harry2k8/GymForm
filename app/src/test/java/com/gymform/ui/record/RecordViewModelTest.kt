package com.gymform.ui.record

import com.gymform.camera.CameraError
import com.gymform.camera.CameraFrameEvaluationInput
import com.gymform.camera.DefaultCameraGuide
import com.gymform.data.WorkoutRepository
import com.gymform.exercise.DefaultExerciseRepository
import com.gymform.exercise.FormAnalyzer
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RecordViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var viewModel: RecordViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        viewModel = RecordViewModel(
            exerciseRepository = DefaultExerciseRepository(),
            cameraGuide = DefaultCameraGuide(),
            formAnalyzer = FormAnalyzer(),
            workoutRepository = mockk<WorkoutRepository>(relaxed = true)
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun selectExercise_andFrameMetrics_updateGuideState() {
        viewModel.selectExercise("deadlift")
        assertEquals("deadlift", viewModel.uiState.value.selectedExercise.id)

        viewModel.onFrameMetrics(CameraFrameEvaluationInput(averageLuminance = 120f, deviceTiltDegrees = 3f))
        assertTrue(viewModel.uiState.value.guideState.ok)
    }

    @Test
    fun countdown_runsFiveSecondsAndCanBeCancelled() = runTest {
        var started = false
        viewModel.startCountdown(hasEnoughStorage = true) { started = true }
        runCurrent()
        assertEquals(5, viewModel.uiState.value.countdownSeconds)

        advanceTimeBy(2000L)
        runCurrent()
        assertEquals(3, viewModel.uiState.value.countdownSeconds)

        viewModel.cancelCountdown()
        assertNull(viewModel.uiState.value.countdownSeconds)
        assertFalse(started)
    }

    @Test
    fun countdown_completesAndInvokesCallback() = runTest {
        var started = false
        viewModel.startCountdown(hasEnoughStorage = true) { started = true }
        runCurrent()

        advanceTimeBy(5000L)
        runCurrent()
        assertNull(viewModel.uiState.value.countdownSeconds)
        assertTrue(started)
    }

    @Test
    fun lowStorage_andCameraBusy_surfaceClearErrors() {
        var started = false
        viewModel.startCountdown(hasEnoughStorage = false) { started = true }
        assertFalse(started)
        assertNotNull(viewModel.uiState.value.errorMessage)

        viewModel.onCameraError(CameraError.CameraBusy)
        assertTrue(viewModel.uiState.value.isCameraBusy)
        assertTrue(viewModel.uiState.value.errorMessage!!.contains("ứng dụng khác"))

        viewModel.clearError()
        assertFalse(viewModel.uiState.value.isCameraBusy)
        assertNull(viewModel.uiState.value.errorMessage)
    }
}
