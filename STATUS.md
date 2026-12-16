# GymForm Project Status

## Current State
- **Active Phase**: GĐ2 – Nhận diện tư thế (preparing to start)
- **Completed Phases**:
  - **GĐ0 – Khung dự án**: Completed & merged to `main`.
  - **GĐ1 – Camera và hướng dẫn góc quay**: Completed & merged to `main` (`assembleDebug` and `test` pass).

## Environment & Technical Decisions
1. **Data-Driven `RuleCondition` Sealed Hierarchy**: Defined `RuleCondition` predicates in `exercise/ExerciseModels.kt` so `DefaultExerciseRepository` stores Squat, Bench Press, and Deadlift rules strictly as data without exercise-name branching.
2. **CameraX + VideoRecorder**: Uses `Quality.HD` with `FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)` and `filesDir/videos` private storage with a 50 MB minimum free-space check (`StatFs`).
3. **GĐ1 `CameraGuide`**: Computes Y-plane luminance with stride sampling (`sampleStep = 16` live, `8` default) and accelerometer upright tilt (`MAX_TILT_DEGREES = 20f`). Ready for pose landmark integration in GĐ2.

## Remaining Issues / Notes
- Need MediaPipe Pose Landmarker `.task` model asset (`pose_landmarker_lite.task`) bundled in `app/src/main/assets/` for offline GĐ2 inference.
