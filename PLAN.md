# GymForm Development Plan

## 1. Overview
- **App Name**: GymForm
- **Package**: `com.gymform`
- **Purpose**: Offline Android app for gym exercise form analysis, rep/set counting, rest timing, and progress tracking.
- **Tech Stack**:
  - Kotlin, Jetpack Compose (Material 3), `minSdk = 26`, `compileSdk = 35`, `targetSdk = 35`
  - CameraX (Preview, ImageAnalysis, VideoCapture)
  - MediaPipe Tasks Vision (`tasks-vision`, Pose Landmarker running offline on-device)
  - Room (KSP), Hilt (KSP), Navigation Compose, Kotlin Coroutines & `StateFlow`
  - Vico (Compose charts)
  - Gradle Version Catalog (`gradle/libs.versions.toml`)
  - Testing: JUnit4, MockK, `kotlinx-coroutines-test`

## 2. Mandatory Features
1. Live video recording in-app AND importing recorded videos for analysis.
2. Pose detection, form error detection, displaying error name + fix tip + corrective drills.
3. Camera angle setup guidance per exercise: pose checks full body in frame, viewing angle, brightness; green border when OK, red border with actionable hints ("lùi ra xa", "hạ máy xuống ngang hông"); 5-second countdown before recording.
4. Automatic rep counting, set counting, and inter-set rest timer.
5. Local persistence: exercise, weight (kg), reps, sets, rest seconds, video path.
6. Error tracking: top frequent errors with fix tips, weight progression chart over time.
7. Multi-exercise extensible by configuration (start with Squat, Bench Press, Deadlift).
8. In-app safety disclaimer: for reference only, not a replacement for a coach; stop exercising immediately if feeling pain.

## 3. Phases (GĐ0 – GĐ6)

### GĐ0 – Project Skeleton (`phase-0-skeleton`)
- Create Android Compose project with `gradle/libs.versions.toml`.
- Set up package hierarchy: `camera/`, `pose/`, `exercise/`, `session/`, `data/`, `ui/`, `di/`.
- Configure Hilt (`GymFormApp`, DI modules).
- Compose camera permission request flow.
- Navigation Compose with placeholder screens (`Home`, `Record`, `Analyze`, `History`, `Stats`) + safety disclaimer banner.
- **Exit Criteria**: `./gradlew assembleDebug` and `./gradlew test` pass.

### GĐ1 – Camera & Angle Guidance (`phase-1-camera-guide`)
- `CameraController`: Preview + ImageAnalysis + VideoCapture, front/back camera switch, lifecycle-aware release.
- `VideoRecorder`: MP4 recording into app-private directory, storage check.
- `ExerciseConfig`, `CameraAngleSpec`, `RepSignal`, `FormRule`, `ExerciseRepository` with data for Squat, Bench Press, Deadlift.
- `CameraGuide` interface + `GuideState` (initial version: brightness & device tilt checks), green/red preview border + hints.
- Record screen: exercise selector, record/stop button, timer, cancellable 5s countdown, Canvas illustration of camera placement per `ExerciseConfig.cameraAngle`.
- Error handling: permission denied, low storage, camera in use/unavailable.
- Unit tests for `ExerciseRepository` and brightness logic.

### GĐ2 – Pose Detection (`phase-2-pose-detection`)
- MediaPipe Pose Landmarker (33 landmarks) on live CameraX stream and recorded video frames (`VideoFrameReader` sequential frame decoding).
- `Smoother` (EMA smoothing) + `AngleCalculator`.
- Pose skeleton overlay on live preview and video playback/analysis.
- Connect pose output to `CameraGuide` (required landmarks visibility >= 0.5, framing margins, viewing angle check).
- Target >= 15 FPS on real device (`Dispatchers.Default`).
- Unit tests for `AngleCalculator` and `Smoother`.

### GĐ3 – Rep & Set Counting (`phase-3-rep-counting`)
- `RepCounter` state machine (`IDLE -> DOWN -> UP -> IDLE`) driven by `RepSignal` from `ExerciseConfig`.
- Hysteresis thresholds + `minRepDurationMs` filtering.
- Auto set completion after inactivity timeout N seconds or manual end-set button; `RestTimer` measuring rest from end of previous set to first rep of next set.
- Verify Squat end-to-end first, then Bench Press and Deadlift.
- Unit tests with simulated angle sequences (clean reps, jitter, too-fast reps, mid-rep stops). Target error <= 1 rep.

### GĐ4 – Form Analysis (`phase-4-form-analysis`)
- `FormAnalyzer` executing data-driven `FormRule`s for Squat, Bench Press, Deadlift.
- Consecutive frame filter (>= 3 frames), landmark visibility >= 0.5.
- Rep score = `100 - (LOW: 5, MEDIUM: 15, HIGH: 30)`.
- Prioritize errors appearing in >= 30% of reps in a set; HIGH severity warning includes reduce-weight & stop-if-pain guidance.
- Error timeline markers on video review (`Analyze` screen) + error details (`fixTip`, `drills`).
- Unit tests for every form rule and scoring/prioritization logic.

### GĐ5 – Storage & Progress Tracking (`phase-5-storage-stats`)
- Room database (`AppDatabase`, DAOs, Entities, Repository) for `Workout`, `ExerciseLog`, `SetLog`, `FormError`.
- Enter/edit weight per set, save sessions & videos.
- `History` screen (workouts, sets, video playback with error markers).
- `Stats` screen: Vico weight progression chart over time, weekly volume, top frequent errors with fix tips.
- Unit tests for DAO/Repository logic.

### GĐ6 – Polish & Verification (`phase-6-polish`)
- Fill any missing unit tests.
- Audit camera/MediaPipe/bitmap memory leaks, battery/thermal behavior during continuous recording, screen rotation handling.
- Write `README.md` with build and real-device test instructions.

## 4. End-of-Phase Self-Review Checklist
- Phase exit criteria met?
- Camera and detector released properly (`onStop`/`onCleared`)? Safe on rotation, permission loss, camera busy?
- Rep counting edge cases: jitter, too-fast rep, mid-rep pause, user leaving frame?
- Exercise config and rules strictly data-driven (no hardcoded exercise names in logic)?
- New tests cover all newly added logic?
- Any serious bugs fixed before merging to `main`?
