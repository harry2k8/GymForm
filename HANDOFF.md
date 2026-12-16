# GymForm Agent Handoff

- **Account in use**: `tkantigravity1@gmail.com`
- **Last updated**: 2026-12-16

## Completed
- **GĐ0 (`phase-0-skeleton`)**: Merged to `main`.
- **GĐ1 (`phase-1-camera-guide`)**:
  - `exercise/PoseLandmarkIndices.kt`, `exercise/ExerciseModels.kt`, `exercise/ExerciseRepository.kt` (Squat, Bench Press, Deadlift data configs).
  - `di/ExerciseModule.kt`.
  - `camera/CameraGuide.kt` (`GuideState`, `CameraGuide`, `LuminanceAndTiltCalculator`, `DefaultCameraGuide`).
  - `camera/VideoRecorder.kt`, `camera/CameraController.kt` (Preview + ImageAnalysis + VideoCapture, front/back switch, error states, `ON_STOP`/`onDispose` release).
  - `ui/components/CameraPlacementCanvas.kt`, `ui/record/RecordViewModel.kt`, `ui/record/RecordScreen.kt`.
  - Unit tests: `ExerciseRepositoryTest`, `CameraGuideTest`, `RecordViewModelTest`.

## In Progress
- Starting GĐ2 on branch `phase-2-pose-detection`.

## Next Steps (GĐ2)
1. Download official MediaPipe `pose_landmarker_lite.task` (or `full`) model into `app/src/main/assets/pose_landmarker_lite.task` for offline on-device inference.
2. Create `pose/PoseModels.kt` (`PoseLandmark`, `PoseFrame`), `pose/Smoother.kt` (EMA landmark smoother), `pose/AngleCalculator.kt` (joint angle, vertical deviation, distance ratios, spine angle).
3. Create `pose/PoseDetector.kt` (MediaPipe `PoseLandmarker` wrapper for `LIVE_STREAM` / `IMAGE` / `VIDEO` modes, `AutoCloseable`, `Dispatchers.Default`) and `pose/VideoFrameReader.kt` (sequential frame reader for MP4 videos).
4. Extend `CameraGuide` (`DefaultCameraGuide`) to check pose landmarks: required landmarks visibility >= 0.5, body margins inside frame, viewing angle estimation from shoulder-width/torso-height ratio.
5. Create `ui/components/SkeletonOverlay.kt` to draw 33-landmark pose skeleton on live preview and `AnalyzeScreen` video playback/analysis.
6. Add unit tests for `AngleCalculator`, `Smoother`, and pose-based `CameraGuide` checks.

## Commands Run & Results
- `./gradlew assembleDebug test`: BUILD SUCCESSFUL (`GRADLE_EXIT=0`).
