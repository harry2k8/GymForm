# GymForm Architecture

## 1. Data Flow
```
CameraX Live (Preview + ImageAnalysis + VideoCapture)
   OR
Video File (VideoFrameReader - sequential frames)
   |
   v
PoseDetector (MediaPipe Pose Landmarker - 33 landmarks)
   |
   v
Smoother (EMA) + AngleCalculator
   |
   +---> CameraGuide (visibility, framing, angle ratio, brightness) -> GuideState(ok, messages)
   +---> RepCounter (IDLE -> DOWN -> UP -> IDLE + hysteresis + minRepDurationMs)
   +---> FormAnalyzer (data-driven FormRule evaluator, >=3 frames, rep score)
   |
   v
WorkoutSessionViewModel + RestTimer (StateFlow)
   |
   v
Room (Workout, ExerciseLog, SetLog, FormError)
   |
   v
History & Stats UI (Vico charts, Top errors, Video replay with error markers)
```

## 2. Package Structure (`com.gymform`)
- `camera/`
  - `CameraController`: CameraX binding (`Preview`, `ImageAnalysis`, `VideoCapture`), front/back switching, error handling, lifecycle cleanup.
  - `VideoRecorder`: MP4 recording via CameraX `VideoCapture` to app-private `filesDir/videos`, free-space validation.
  - `CameraGuide`: Interface + implementation evaluating `GuideState(ok, messages)` using brightness, tilt, landmark visibility, bounding margins, and viewing-angle ratio.
- `pose/`
  - `PoseDetector`: MediaPipe Tasks Vision `PoseLandmarker` wrapper (live image stream & video frame mode), `AutoCloseable`.
  - `VideoFrameReader`: Sequential `MediaMetadataRetriever` / `MediaExtractor` frame reader for imported/recorded MP4s.
  - `Smoother`: Exponential Moving Average (EMA) landmark smoother.
  - `AngleCalculator`: Pure math functions for 2D/3D joint angles, vertical deviation, distance ratios, spine curvature.
- `exercise/`
  - `ExerciseConfig`: Data class `(id, name, cameraAngle: CameraAngleSpec, repSignal: RepSignal, rules: List<FormRule>)`.
  - `CameraAngleSpec`: Recommended angle, camera height, distance hint, required landmark indices, expected view type (`SIDE`, `DIAGONAL_45`, `FRONT`, `SIDE_OR_DIAGONAL`).
  - `RepSignal`: 3 landmark indices forming the tracked angle, `downThreshold`, `upThreshold`, `minRepDurationMs`.
  - `FormRule`: `(id, name, severity, condition, phase, fixTip, drills)`.
  - `ExerciseRepository`: Provides data-driven configs for Squat, Bench Press, Deadlift (extensible via config/JSON).
  - `RepCounter`: Pure Kotlin state machine with hysteresis, duration filter, and per-rep telemetry.
  - `FormAnalyzer`: Pure Kotlin rule evaluator with >=3 consecutive frame debouncing, >=0.5 visibility guard, rep scoring, and >=30% set-level prioritization.
- `session/`
  - `WorkoutSessionViewModel`: Orchestrates live/imported analysis, rep/set state, rest timer, saving to Room.
  - `RestTimer`: Coroutine-based timer tracking rest seconds between sets.
- `data/`
  - `AppDatabase`, DAOs, Entities (`Workout`, `ExerciseLog`, `SetLog`, `FormError`), `WorkoutRepository`.
  - Queries: weekly volume per exercise, max weight progression over time, top `ruleId` error counts.
- `ui/`
  - `theme/`, `components/` (SkeletonOverlay, CameraPlacementCanvas, DisclaimerBanner, ErrorBadge)
  - `home/`, `record/`, `analyze/`, `history/`, `stats/`
- `di/`
  - Hilt modules (`DatabaseModule`, `AppModule`).

## 3. Core Design Rules
1. **Data-Driven Configuration**: No `if (exerciseId == "squat")` inside `RepCounter`, `FormAnalyzer`, or `CameraGuide`. All thresholds, landmarks, conditions, and camera specs live in `ExerciseConfig`.
2. **Background Analysis**: Frame analysis runs on `Dispatchers.Default` targeting 15–30 FPS; frame dropping (`STRATEGY_KEEP_ONLY_LATEST`) prevents backpressure on live camera.
3. **Lifecycle Safety**: CameraX and MediaPipe `PoseLandmarker` are explicitly closed/unbound in `onStop`/`onCleared`.
4. **Offline & Private**: All inference and storage happen on-device; videos saved in app-private storage.
