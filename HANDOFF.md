# GymForm Agent Handoff

- **Account in use**: `tkantigravity1@gmail.com`
- **Last updated**: 2026-12-16

## Completed
- **GĐ0 (`phase-0-skeleton`)**: Merged to `main`.
- **GĐ1 (`phase-1-camera-guide`)**: Merged to `main`.
- **GĐ2 (`phase-2-pose-detection`)**: Merged to `main`.
- **GĐ3 (`phase-3-rep-counting`)**:
  - `exercise/RepCounter.kt` (`IDLE -> DOWN -> UP -> IDLE`, hysteresis, `minRepDurationMs`, inactivity auto-set, `RepFrameSnapshot` capture for GĐ4).
  - `session/RestTimer.kt`.
  - Wired into `RecordViewModel`/`RecordScreen` (live set/rep/rest overlay + manual "Xong set" button) and `AnalyzeViewModel`/`AnalyzeScreen`.
  - Unit tests: `RepCounterTest`, `RestTimerTest`.

## In Progress
- Running final GĐ3 `./gradlew assembleDebug test`, merging to `main`, and starting GĐ4 (`phase-4-form-analysis`).

## Next Steps (GĐ4)
1. Create `exercise/FormAnalyzer.kt` evaluating `ExerciseConfig.rules` (`RuleCondition` sealed hierarchy) over `CompletedRep.snapshots`:
   - Skip landmarks with visibility < 0.5.
   - Require >= 3 consecutive violating frames for per-frame `ANY`/`DOWN`/`UP` rules (and evaluate `BOTTOM` rules at bottom window / rep min/end).
   - Score each rep: `100 - sum(LOW:5, MEDIUM:15, HIGH:30)` clamped to `[0, 100]`.
   - Prioritize errors appearing in >= 30% of reps in a set; emit HIGH-severity warning recommending reducing weight and stopping if feeling pain.
   - Produce timestamped `FormErrorEvent(ruleId, ruleName, severity, timestampMs, repIndex, fixTip, drills)`.
2. Wire `FormAnalyzer` into `AnalyzeViewModel`/`AnalyzeScreen` (video timeline error markers clickable to seek, top error cards with fix tips & drills, rep scores) and `RecordViewModel`/`RecordScreen` (live/set form feedback).
3. Write comprehensive unit tests in `FormAnalyzerTest` covering every rule across Squat, Bench Press, Deadlift, 3-frame consecutive filter, visibility < 0.5 ignore, rep scoring, and >=30% prioritization.

## Commands Run & Results
- `./gradlew assembleDebug test`: BUILD SUCCESSFUL (`GRADLE_EXIT=0`). All GĐ0, GĐ1, GĐ2, GĐ3 unit tests pass.
