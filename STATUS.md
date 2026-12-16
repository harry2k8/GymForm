# GymForm Project Status

## Current State
- **Active Phase**: GĐ6 – Hoàn thiện và kiểm thử (preparing to start)
- **Completed Phases**:
  - **GĐ0 – Khung dự án**: Completed & merged to `main`.
  - **GĐ1 – Camera và hướng dẫn góc quay**: Completed & merged to `main`.
  - **GĐ2 – Nhận diện tư thế**: Completed & merged to `main`.
  - **GĐ3 – Đếm rep, set**: Completed & merged to `main`.
  - **GĐ4 – Phát hiện lỗi form**: Completed & merged to `main`.
  - **GĐ5 – Lưu trữ và theo dõi**: Completed & merged to `main` (`assembleDebug` and `test` pass).

## Environment & Technical Decisions
1. **Room 4-Table Schema (`data/Entities.kt`)**: `WorkoutEntity`, `ExerciseLogEntity`, `SetLogEntity`, `FormErrorEntity` with `CASCADE` foreign keys and indexed join columns. Same-day workouts and exercise logs are reused automatically when saving sets, while each set retains its own `weightKg`, `restSeconds`, and `videoPath`.
2. **Vico `2.0.1` Chart (`ui/stats/StatsScreen.kt`)**: Uses `CartesianChartHost` + `rememberLineCartesianLayer` + `CartesianChartModelProducer` (`lineSeries`) with `CartesianValueFormatter` mapping point indices to `dd/MM` date labels.
3. **Shared `ErrorTimelineBar`**: Extracted into `ui/components/ErrorTimelineBar.kt` so both `AnalyzeScreen` and `HistoryScreen`'s `SetVideoReplayDialog` share identical timeline marker rendering and tap-to-seek behavior.

## Remaining Issues / Notes
- Ready for GĐ6: audit camera/detector/bitmap memory leaks, rotation handling, battery/thermal optimization, fill any remaining unit test gaps, and write `README.md`.
