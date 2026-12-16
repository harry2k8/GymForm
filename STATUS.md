# GymForm Project Status

## Current State
- **Active Phase**: GĐ0 – Khung dự án (Setting up build tools & project skeleton)
- **Completed Phases**: None yet

## Environment & Technical Decisions
1. **Repository Location**: `G:\Antigravity project\Project 1 Introduce about AI\GymForm` (kept separate from existing `human-tetris-ai` and `index.html` in the parent workspace).
2. **Build Environment (Windows)**:
   - JDK 21 installed at `C:\Program Files\Java\jdk-21`.
   - C: drive has ~6.2 GB free, G: drive has ~83.7 GB free, so Android SDK (`G:\Android\Sdk`), Gradle (`G:\Android\gradle-8.11.1`), and `GRADLE_USER_HOME` (`G:\Android\.gradle`) are placed on `G:\` to avoid filling `C:\`.
   - `git` installed via MSYS2 at `G:\msys64\usr\bin\git.exe`.
3. **Tech Versions**:
   - Gradle 8.11.1, AGP 8.7.3, Kotlin 2.0.21, Compose BOM 2024.10.01, KSP 2.0.21-1.0.28.
   - `minSdk = 26`, `compileSdk = 35`, `targetSdk = 35`.
   - Room 2.6.1, Hilt 2.52, Navigation Compose 2.8.4, CameraX 1.4.0, MediaPipe Tasks Vision 0.10.14 (or latest verified compatible), Vico 2.0.0-beta.2 (or latest verified).

## Remaining Issues / Notes
- Installing Android SDK packages (`platform-tools`, `platforms;android-35`, `build-tools;35.0.0`) and generating Gradle wrapper in progress.
