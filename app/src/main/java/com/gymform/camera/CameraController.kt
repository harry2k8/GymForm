package com.gymform.camera

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.VideoCapture
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Typed camera errors surfaced to UI for explicit handling.
 */
sealed interface CameraError {
    data object PermissionDenied : CameraError
    data object CameraBusy : CameraError
    data class CameraUnavailable(val message: String) : CameraError
    data class LowStorage(val message: String) : CameraError
    data class RecordingFailure(val message: String) : CameraError
}

/**
 * Manages CameraX Preview, ImageAnalysis, VideoCapture, front/back lens switching,
 * accelerometer tilt tracking, and lifecycle cleanup.
 */
class CameraController(
    private val context: Context,
    private val onFrameMetrics: (CameraFrameEvaluationInput) -> Unit,
    private val onCameraError: (CameraError) -> Unit
) : SensorEventListener {

    private val analysisExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val videoRecorder = VideoRecorder(context)

    private var cameraProvider: ProcessCameraProvider? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var boundLifecycleOwner: LifecycleOwner? = null
    private var boundPreviewView: PreviewView? = null
    private var lensFacing: Int = CameraSelector.LENS_FACING_BACK
    private var latestTiltDegrees: Float = 0f
    private var yBufferCache: ByteArray = ByteArray(0)
    private var isReleased: Boolean = false

    private val sensorManager: SensorManager? =
        context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val accelerometer: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    val isFrontCamera: Boolean
        get() = lensFacing == CameraSelector.LENS_FACING_FRONT

    val isRecording: Boolean
        get() = videoRecorder.isRecording

    fun hasEnoughStorage(): Boolean = videoRecorder.hasEnoughStorage()

    /**
     * Binds CameraX use cases (Preview, ImageAnalysis, VideoCapture) to [lifecycleOwner].
     */
    fun bindToLifecycle(lifecycleOwner: LifecycleOwner, previewView: PreviewView) {
        isReleased = false
        boundLifecycleOwner = lifecycleOwner
        boundPreviewView = previewView
        registerTiltSensor()

        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            if (isReleased) return@addListener
            try {
                val provider = providerFuture.get()
                cameraProvider = provider
                bindUseCases(provider, lifecycleOwner, previewView)
            } catch (e: Exception) {
                onCameraError(classifyCameraException(e))
            }
        }, ContextCompat.getMainExecutor(context))
    }

    /**
     * Switches between back and front camera when not actively recording.
     */
    fun toggleCamera(): Boolean {
        if (videoRecorder.isRecording) {
            onCameraError(CameraError.RecordingFailure("Hãy dừng quay trước khi đổi camera"))
            return false
        }
        val provider = cameraProvider ?: return false
        val targetFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
            CameraSelector.LENS_FACING_FRONT
        } else {
            CameraSelector.LENS_FACING_BACK
        }
        val targetSelector = CameraSelector.Builder().requireLensFacing(targetFacing).build()
        return try {
            if (!provider.hasCamera(targetSelector)) {
                onCameraError(CameraError.CameraUnavailable("Thiết bị không có camera được chọn"))
                false
            } else {
                lensFacing = targetFacing
                val owner = boundLifecycleOwner
                val view = boundPreviewView
                if (owner != null && view != null) {
                    bindUseCases(provider, owner, view)
                }
                true
            }
        } catch (e: Exception) {
            onCameraError(classifyCameraException(e))
            false
        }
    }

    /**
     * Starts recording MP4 into app-private storage.
     */
    fun startRecording(exerciseId: String, listener: VideoRecordingListener): Boolean {
        val capture = videoCapture
        if (capture == null) {
            onCameraError(CameraError.CameraUnavailable("Camera chưa sẵn sàng để quay"))
            return false
        }
        val result = videoRecorder.startRecording(capture, exerciseId, listener)
        result.onFailure { error ->
            when (error) {
                is InsufficientStorageException ->
                    onCameraError(CameraError.LowStorage(error.message ?: "Thiếu dung lượng lưu trữ"))
                else ->
                    onCameraError(CameraError.RecordingFailure(error.message ?: "Không thể bắt đầu quay"))
            }
        }
        return result.isSuccess
    }

    fun stopRecording() {
        videoRecorder.stopRecording()
    }

    /**
     * Releases camera bindings, stops active recording, unregisters sensors, and stops analyzer thread.
     */
    fun unbind() {
        videoRecorder.release()
        unregisterTiltSensor()
        try {
            cameraProvider?.unbindAll()
        } catch (_: Exception) {
            // Ignore unbind errors during lifecycle stop
        }
    }

    /**
     * Full teardown when the screen leaves composition or ViewModel clears.
     */
    fun release() {
        isReleased = true
        unbind()
        analysisExecutor.shutdownNow()
    }

    private fun bindUseCases(
        provider: ProcessCameraProvider,
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView
    ) {
        val selector = CameraSelector.Builder().requireLensFacing(lensFacing).build()
        if (!provider.hasCamera(selector)) {
            val fallbackFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                CameraSelector.LENS_FACING_FRONT
            } else {
                CameraSelector.LENS_FACING_BACK
            }
            val fallbackSelector = CameraSelector.Builder().requireLensFacing(fallbackFacing).build()
            if (!provider.hasCamera(fallbackSelector)) {
                onCameraError(CameraError.CameraUnavailable("Không tìm thấy camera khả dụng trên thiết bị"))
                return
            }
            lensFacing = fallbackFacing
        }

        val activeSelector = CameraSelector.Builder().requireLensFacing(lensFacing).build()
        val preview = Preview.Builder().build().also {
            it.surfaceProvider = previewView.surfaceProvider
        }

        val imageAnalysis = ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
            .also { analysis ->
                analysis.setAnalyzer(analysisExecutor) { imageProxy ->
                    processFrame(imageProxy)
                }
            }

        val recorder = Recorder.Builder()
            .setQualitySelector(
                QualitySelector.from(
                    Quality.HD,
                    FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)
                )
            )
            .build()
        val capture = VideoCapture.withOutput(recorder)
        videoCapture = capture

        provider.unbindAll()
        val camera = provider.bindToLifecycle(
            lifecycleOwner,
            activeSelector,
            preview,
            imageAnalysis,
            capture
        )

        camera.cameraInfo.cameraState.observe(lifecycleOwner) { state ->
            val err = state.error ?: return@observe
            when (err.code) {
                CameraState.ERROR_CAMERA_IN_USE,
                CameraState.ERROR_MAX_CAMERAS_IN_USE -> {
                    onCameraError(CameraError.CameraBusy)
                }
                CameraState.ERROR_CAMERA_DISABLED,
                CameraState.ERROR_CAMERA_FATAL_ERROR,
                CameraState.ERROR_DO_NOT_DISTURB_MODE_ENABLED -> {
                    onCameraError(
                        CameraError.CameraUnavailable("Camera tạm thời không khả dụng (mã ${err.code})")
                    )
                }
            }
        }
    }

    private fun processFrame(imageProxy: ImageProxy) {
        try {
            val yPlane = imageProxy.planes.firstOrNull() ?: return
            val buffer = yPlane.buffer
            val size = buffer.remaining()
            if (yBufferCache.size < size) {
                yBufferCache = ByteArray(size)
            }
            buffer.rewind()
            buffer.get(yBufferCache, 0, size)
            val lum = LuminanceAndTiltCalculator.computeAverageLuminance(
                yPlaneBytes = yBufferCache,
                activeLength = size,
                sampleStep = 16
            )
            onFrameMetrics(
                CameraFrameEvaluationInput(
                    averageLuminance = lum,
                    deviceTiltDegrees = latestTiltDegrees
                )
            )
        } finally {
            imageProxy.close()
        }
    }

    private fun classifyCameraException(e: Exception): CameraError {
        val msg = e.message.orEmpty()
        return when {
            e is SecurityException -> CameraError.PermissionDenied
            msg.contains("CAMERA_IN_USE", ignoreCase = true) ||
                msg.contains("in use", ignoreCase = true) -> CameraError.CameraBusy
            else -> CameraError.CameraUnavailable(
                msg.ifBlank { "Không thể mở camera" }
            )
        }
    }

    private fun registerTiltSensor() {
        accelerometer?.let {
            sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }
    }

    private fun unregisterTiltSensor() {
        sensorManager?.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type != Sensor.TYPE_ACCELEROMETER) return
        latestTiltDegrees = LuminanceAndTiltCalculator.computeUprightTiltDegrees(
            ax = event.values[0],
            ay = event.values[1],
            az = event.values[2]
        )
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
