# GymForm Project Status

## Current State
- **Active Phase**: All phases GĐ0–GĐ6 completed and merged to `main`.
- **Completed Phases**:
  - **GĐ0 – Khung dự án**: Merged to `main`.
  - **GĐ1 – Camera và hướng dẫn góc quay**: Merged to `main`.
  - **GĐ2 – Nhận diện tư thế**: Merged to `main`.
  - **GĐ3 – Đếm rep, set**: Merged to `main`.
  - **GĐ4 – Phát hiện lỗi form**: Merged to `main`.
  - **GĐ5 – Lưu trữ và theo dõi**: Merged to `main`.
  - **GĐ6 – Hoàn thiện và kiểm thử**: Completed & merged to `main` (`./gradlew assembleDebug test --rerun-tasks` passed; 37/37 unit tests pass, 0 failures/errors/skipped).

## GĐ6 Audit & Technical Decisions
1. **Thermal & Memory Optimization (`CameraController.kt`)**:
   - Bounded `ImageAnalysis` resolution via `ResolutionSelector` (`Size(480, 640)` preferred) and throttled pose inference to `MIN_ANALYSIS_INTERVAL_MS = 45L` (~22 FPS max) to keep battery/thermal overhead low during continuous recording while staying within 15–30 FPS.
   - Guarded `ProcessCameraProvider.getInstance` async callback with `lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)` so delayed binds never attach after `ON_STOP`.
2. **Rotation & Lifecycle Safety (`RecordScreen.kt`, `AnalyzeScreen.kt`, `HistoryScreen.kt`)**:
   - Preserved `isFrontCamera` across rotation via `RecordViewModel` -> `initialFrontCamera`.
   - Restored `VideoView` seek position (`currentPositionMs`) in `AnalyzeScreen` after rotation and released `VideoView.stopPlayback()` in `DisposableEffect.onDispose`.
3. **Documentation**: Added `README.md` with build commands and real-device test checklist.

## Remaining Issues / Notes
- Unit tests and debug APK build verified locally; on-device camera/MediaPipe FPS and thermal verification should be executed on a physical Android device per `README.md` (no physical device/emulator attached in this environment).
