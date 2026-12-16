# GymForm Project Status

## Current State
- **Active Phase**: GĐ3 – Đếm rep, set (preparing to start)
- **Completed Phases**:
  - **GĐ0 – Khung dự án**: Completed & merged to `main`.
  - **GĐ1 – Camera và hướng dẫn góc quay**: Completed & merged to `main`.
  - **GĐ2 – Nhận diện tư thế**: Completed (`assembleDebug` and `test` passing; ready to merge).

## Environment & Technical Decisions
1. **Offline Pose Model**: Bundled `pose_landmarker_lite.task` (~5.78 MB) in `app/src/main/assets/` with `Delegate.CPU` (`MIN_CONFIDENCE = 0.5f`) for broad offline device compatibility and >= 15 FPS target.
2. **Coordinate Alignment in `SkeletonOverlay`**: Added `OverlayScaleMode.FILL_CENTER` (matching CameraX `PreviewView` + front-camera mirror) and `OverlayScaleMode.FIT_CENTER` (matching `VideoView` playback).
3. **Torso Viewing-Angle Ratio**: `LuminanceAndTiltCalculator.estimateViewingAngle` computes `euclideanDistance(leftShoulder, rightShoulder) / euclideanDistance(midShoulder, midHip)` so both upright (Squat/Deadlift) and horizontal (Bench Press) postures classify accurately.
4. **Sequential Video Analysis**: `VideoFrameReader` steps sequentially at 15 FPS scaled to max 480px on `Dispatchers.Default`, recycling every `Bitmap` immediately and releasing `MediaMetadataRetriever` in `finally`.

## Remaining Issues / Notes
- Ready to implement GĐ3 (`RepCounter`, `RestTimer`, set auto-detection, live/offline rep integration).
