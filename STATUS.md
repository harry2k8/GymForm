# GymForm Project Status

## Current State
- **Active Phase**: GĐ1 – Camera và hướng dẫn góc quay (preparing to start)
- **Completed Phases**:
  - **GĐ0 – Khung dự án**: Completed & verified (`assembleDebug` and `test` pass).

## Environment & Technical Decisions
1. **Repository Location**: `G:\Antigravity project\Project 1 Introduce about AI\GymForm` (kept separate from parent workspace files `human-tetris-ai` and `index.html`).
2. **Build Environment (Windows)**:
   - JDK 21 (`C:\Program Files\Java\jdk-21`), Android SDK (`G:\Android\Sdk`, `platforms;android-35`, `build-tools;35.0.0`), Gradle 8.11.1 (`GRADLE_USER_HOME=G:\Android\.gradle`), Git (`G:\msys64\usr\bin\git.exe`).
3. **Dependency Version Decisions (`gradle/libs.versions.toml`)**:
   - `mediapipeTasksVision = "0.10.35"` instead of `1.4.0`: `1.4.0` requires `minSdk 28`, violating project requirement `minSdk 26`; `0.10.35` has `minSdk 24`.
   - `vico = "2.0.1"` + `composeBom = "2025.01.00"`: Vico `3.4.0` requires `compileSdk 37` and AGP `9.1.0+`, whereas `2.0.1` works cleanly with `compileSdk 35` and AGP `8.7.3`.
   - `CAMERA` permission only (no `RECORD_AUDIO`): CameraX `VideoCapture` records video-only MP4s so users are not prompted for unneeded microphone access.

## Remaining Issues / Notes
- None for GĐ0. Ready to start GĐ1 (`phase-1-camera-guide`).
