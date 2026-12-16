# GymForm Project Status

## Current State
- **Active Phase**: GĐ4 – Phát hiện lỗi form (preparing to start)
- **Completed Phases**:
  - **GĐ0 – Khung dự án**: Completed & merged to `main`.
  - **GĐ1 – Camera và hướng dẫn góc quay**: Completed & merged to `main`.
  - **GĐ2 – Nhận diện tư thế**: Completed & merged to `main`.
  - **GĐ3 – Đếm rep, set**: Completed (`assembleDebug` and `test` passing; ready to merge).

## Environment & Technical Decisions
1. **Descent-Start Duration Tracking (`RepCounter`)**: `potentialDescentStartMs` captures when the angle drops below `upThresholdDeg` before crossing `downThresholdDeg`, so full rep duration (not just bottom dwell time) is checked against `minRepDurationMs` while idle pauses above `upThresholdDeg` do not inflate duration.
2. **Inactivity Set Boundary & Mid-Rep Guard**: No movement (`< 5°`) or missing pose for `setInactivityTimeoutMs` (default 8s) abandons any incomplete `DOWN` rep without false counting and closes out any completed reps into a `CompletedSet`.
3. **Rest Duration Definition**: Measured from `lastSetEndMs` (manual end or last movement before auto-set end) to `firstRepStartMs` of the next set.

## Remaining Issues / Notes
- Ready to implement GĐ4 (`FormAnalyzer` data-driven rules, rep scoring, >=30% set-level prioritization, error markers on video timeline).
