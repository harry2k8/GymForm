package com.gymform.camera

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.VideoCapture
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.gymform.pose.MediaPipePoseDetector
import com.gymform.pose.PoseDetector
import com.gymform.pose.PoseFrame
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
 * Per-frame analysis payload emitted on background analysis thread.
 */
data class LiveAnalysisResult(
    val evaluationInput: CameraFrameEvaluationInput,
    val poseFrame: PoseFrame?,
    val fps: Float
)

/**
 * Manages CameraX Preview, ImageAnalysis (with MediaPipe PoseDetector), VideoCapture,
 * front/back lens switching, accelerometer tilt tracking, and lifecycle cleanup.
 */
class CameraController(
    private val context: Context,
    private val onLiveAnalysis: (LiveAnalysisResult) -> Unit,
    private val onCameraError: (CameraError) -> Unit,
    initialFrontCamera: Boolean = false
) : SensorEventListener {

    companion object {
        // Cap live pose inference to ~22 FPS to reduce thermal throttling and battery drain
        private const val MIN_ANALYSIS_INTERVAL_MS = 45L
    }

    private val analysisExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val videoRecorder = VideoRecorder(context)

    private var cameraProvider: ProcessCameraProvider? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var poseDetector: PoseDetector? = null
    private var boundLifecycleOwner: LifecycleOwner? = null
    private var boundPreviewView: PreviewView? = null
    private var lensFacing: Int = if (initialFrontCamera) {
        CameraSelector.LENS_FACING_FRONT
    } else {
        CameraSelector.LENS_FACING_BACK
    }
    @Volatile
    private var latestLuminance: Float = 128f
    @Volatile
    private var latestTiltDegrees: Float = 0f
    private var yBufferCache: ByteArray = ByteArray(0)
    private var lastAnalyzedTimestampMs: Long = 0L
    @Volatile
    private var isReleased: Boolean = false

    private var fpsWindowStartMs: Long = 0L
    private var fpsFrameCount: Int = 0
    @Volatile
    private var currentFps: Float = 0f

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
     * Binds CameraX use cases and initializes the live PoseDetector.
     */
    fun bindToLifecycle(lifecycleOwner: LifecycleOwner, previewView: PreviewView) {
        isReleased = false
        boundLifecycleOwner = lifecycleOwner
        boundPreviewView = previewView
        ensurePoseDetector()
        registerTiltSensor()

        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            if (isReleased || !lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                return@addListener
            }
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
                poseDetector?.resetSmoother()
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
     * Releases camera bindings and closes the PoseDetector on lifecycle stop.
     */
    fun unbind() {
        videoRecorder.release()
        unregisterTiltSensor()
        try {
            cameraProvider?.unbindAll()
        } catch (_: Exception) {
            // Ignore unbind errors during lifecycle stop
        }
        closePoseDetector()
    }

    /**
     * Full teardown when the screen leaves composition.
     */
    fun release() {
        isReleased = true
        unbind()
        analysisExecutor.shutdownNow()
    }

    private fun ensurePoseDetector() {
        if (poseDetector != null) return
        poseDetector = try {
            MediaPipePoseDetector.createLiveDetector(
                context = context,
                onResult = { poseFrame ->
                    updateFps()
                    val evalInput = CameraFrameEvaluationInput(
                        averageLuminance = latestLuminance,
                        deviceTiltDegrees = latestTiltDegrees,
                        poseFrame = poseFrame,
                        requirePose = true
                    )
                    onLiveAnalysis(
                        LiveAnalysisResult(
                            evaluationInput = evalInput,
                            poseFrame = poseFrame,
                            fps = currentFps
                        )
                    )
                }
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun closePoseDetector() {
        try {
            poseDetector?.close()
        } catch (_: Exception) {
            // Ignore close failures
        } finally {
            poseDetector = null
        }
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
            .setResolutionSelector(
                ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            Size(480, 640),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                        )
                    )
                    .build()
            )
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
            val yPlane = imageProxy.planes.firstOrNull()
            if (yPlane != null) {
                val buffer = yPlane.buffer
                val size = buffer.remaining()
                if (yBufferCache.size < size) {
                    yBufferCache = ByteArray(size)
                }
                buffer.rewind()
                buffer.get(yBufferCache, 0, size)
                latestLuminance = LuminanceAndTiltCalculator.computeAverageLuminance(
                    yPlaneBytes = yBufferCache,
                    activeLength = size,
                    sampleStep = 16
                )
            }

            val ts = SystemClock.uptimeMillis()
            if (ts - lastAnalyzedTimestampMs < MIN_ANALYSIS_INTERVAL_MS) {
                return
            }
            lastAnalyzedTimestampMs = ts

            val detector = poseDetector
            if (detector != null) {
                val bitmap = imageProxy.toBitmap()
                val rotation = imageProxy.imageInfo.rotationDegrees
                detector.detectLive(bitmap, rotation, ts)
            } else {
                updateFps()
                onLiveAnalysis(
                    LiveAnalysisResult(
                        evaluationInput = CameraFrameEvaluationInput(
                            averageLuminance = latestLuminance,
                            deviceTiltDegrees = latestTiltDegrees,
                            poseFrame = null,
                            requirePose = false
                        ),
                        poseFrame = null,
                        fps = currentFps
                    )
                )
            }
        } finally {
            imageProxy.close()
        }
    }

    private fun updateFps() {
        val now = SystemClock.uptimeMillis()
        if (fpsWindowStartMs == 0L) {
            fpsWindowStartMs = now
            fpsFrameCount = 1
            return
        }
        fpsFrameCount++
        val elapsed = now - fpsWindowStartMs
        if (elapsed >= 1000L) {
            currentFps = (fpsFrameCount * 1000f) / elapsed.toFloat()
            fpsWindowStartMs = now
            fpsFrameCount = 0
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
