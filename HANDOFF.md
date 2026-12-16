# GymForm Agent Handoff

- **Account in use**: `tkantigravity1@gmail.com`
- **Last updated**: 2026-12-16

## Completed
- **GĐ0 (`phase-0-skeleton`)**: Merged to `main`.
- **GĐ1 (`phase-1-camera-guide`)**: Merged to `main`.
- **GĐ2 (`phase-2-pose-detection`)**:
  - `app/src/main/assets/pose_landmarker_lite.task`
  - `pose/PoseModels.kt`, `pose/Smoother.kt`, `pose/AngleCalculator.kt`
  - `pose/PoseDetector.kt` (`MediaPipePoseDetector` live + video modes, `AutoCloseable`)
  - `pose/VideoFrameReader.kt` (sequential frame decoding + scaling + bitmap recycling)
  - `camera/CameraGuide.kt` (visibility >= 0.5, frame margins, viewing angle estimation, luminance, tilt)
  - `camera/CameraController.kt` (live `PoseDetector` + FPS counter + `ON_STOP`/`onDispose` cleanup)
  - `ui/components/SkeletonOverlay.kt`, updated `RecordScreen`/`RecordViewModel`, and `AnalyzeScreen`/`AnalyzeViewModel`
  - Unit tests: `AngleCalculatorTest`, `SmootherTest`, expanded `CameraGuideTest`.

## In Progress
- Verifying GĐ2 build/tests and merging to `main`, then starting GĐ3 (`phase-3-rep-counting`).

## Next Steps (GĐ3)
1. Create `exercise/RepCounter.kt` implementing `IDLE -> DOWN (< downThreshold) -> UP (> upThreshold) => rep++ -> IDLE` with hysteresis, `minRepDurationMs` filtering, per-rep telemetry (`startMs`, `bottomMs`, `endMs`, `minAngle`, `endAngle`, `frames`), and auto-set timeout detection.
2. Create `session/RestTimer.kt` tracking rest duration from the end of the previous set to the first rep of the next set.
3. Wire `RepCounter` + `RestTimer` into `RecordViewModel` (live rep/set/rest display) and `AnalyzeViewModel` (offline rep counting), verifying Squat end-to-end first, then Bench Press and Deadlift.
4. Write unit tests in `RepCounterTest` (clean reps, jitter around thresholds, too-fast reps < `minRepDurationMs`, mid-rep pauses, person leaving frame, auto set completion) and `RestTimerTest`.

## Commands Run & Results
- `./gradlew assembleDebug test`: BUILD SUCCESSFUL (`GRADLE_EXIT=0`). All GĐ0, GĐ1, GĐ2 unit tests pass.
