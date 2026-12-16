# GymForm Project Status

## Current State
- **Active Phase**: GĐ5 – Lưu trữ và theo dõi (preparing to start)
- **Completed Phases**:
  - **GĐ0 – Khung dự án**: Completed & merged to `main`.
  - **GĐ1 – Camera và hướng dẫn góc quay**: Completed & merged to `main`.
  - **GĐ2 – Nhận diện tư thế**: Completed & merged to `main`.
  - **GĐ3 – Đếm rep, set**: Completed & merged to `main`.
  - **GĐ4 – Phát hiện lỗi form**: Completed & merged to `main` (`assembleDebug` and all 29 unit tests pass).

## Environment & Technical Decisions
1. **Consecutive-Frame Debouncing vs Rep-Summary Rules (`FormAnalyzer`)**: Per-frame rules require >= 3 consecutive visible (`>= 0.5`) violating frames, whereas `MinAngleGreaterThan` and `EndAngleLessThan` evaluate rep bottom/end angles while still requiring >= 3 visible frames in the rep.
2. **Deadlift Baseline (`findLowestHipAndShoulderY`)**: Anchors hip and shoulder Y at the lowest hip position (bottom of lift) rather than frame 0 so `HipRisesBeforeShoulder` accurately tracks upward pull.
3. **Timeline Scrubbing (`AnalyzeScreen`)**: Interactive `ErrorTimelineBar` plots errors color-coded by severity (`HIGH` red, others amber) and snaps taps within 4% to the exact error timestamp, seeking `VideoView` directly.

## Remaining Issues / Notes
- Ready to implement GĐ5 (`Room` 4 tables, weight input/edit per set, History + video replay, Stats with Vico chart and top errors).
