# GymForm

Ứng dụng Android offline hỗ trợ đánh giá form tập gym, hướng dẫn đặt góc camera, đếm rep/set, đo thời gian nghỉ và theo dõi tiến bộ tập luyện.

> **Lưu ý an toàn:** Các đánh giá và gợi ý kỹ thuật trong ứng dụng chỉ mang tính tham khảo, không thay thế huấn luyện viên chuyên môn. Hãy dừng tập ngay nếu cảm thấy đau hoặc khó chịu.

## Công nghệ sử dụng
- **UI & Kiến trúc:** Kotlin, Jetpack Compose (Material 3), Navigation Compose, Hilt, StateFlow
- **Camera & AI Offline:** CameraX (`Preview`, `ImageAnalysis`, `VideoCapture`), MediaPipe Tasks Vision (`PoseLandmarker` 33 khớp với model `pose_landmarker_lite.task` đóng gói sẵn trong `app/src/main/assets/`)
- **Lưu trữ & Biểu đồ:** Room (KSP), Vico (`compose-m3`)
- **Kiểm thử:** JUnit4, MockK, `kotlinx-coroutines-test`
- **Android SDK:** `minSdk = 26`, `compileSdk = 35`, `targetSdk = 35`

## Cấu trúc thư mục chính (`com.gymform`)
- `camera/`: `CameraController`, `VideoRecorder`, `CameraGuide` (độ sáng, độ nghiêng, khớp bắt buộc, mép khung, ước lượng góc nhìn)
- `pose/`: `PoseDetector`, `VideoFrameReader`, `Smoother` (EMA), `AngleCalculator`
- `exercise/`: `ExerciseModels`, `ExerciseRepository` (dữ liệu Squat, Bench Press, Deadlift), `RepCounter` (máy trạng thái hysteresis + lọc thời lượng + tự nhận set), `FormAnalyzer` (lọc >= 3 frame liên tiếp, chấm điểm rep, ưu tiên lỗi >= 30%)
- `session/`: `RestTimer`
- `data/`: `AppDatabase`, `Entities`, `WorkoutDao`, `WorkoutRepository`
- `ui/`: `home/`, `record/`, `analyze/`, `history/`, `stats/`, `components/`, `navigation/`, `theme/`
- `di/`: `AppModule`, `ExerciseModule`, `DatabaseModule`

## Hướng dẫn Build & Chạy Unit Test

### Yêu cầu môi trường
- JDK 17+ (đã kiểm thử với JDK 21)
- Android SDK Platform 35 & Build-Tools 35.0.0 (`ANDROID_HOME` hoặc `local.properties` với `sdk.dir=...`)

### Lệnh build & test
```bash
# Build bản debug APK
./gradlew assembleDebug

# Chạy toàn bộ unit test
./gradlew test

# Cài đặt trực tiếp lên máy Android thật đang kết nối ADB
./gradlew installDebug
```

## Hướng dẫn kiểm thử trên máy Android thật
1. **Quyền Camera:** Mở mục **Quay tập**, cấp quyền Camera. Thử từ chối quyền để kiểm tra thông báo và nút mở Cài đặt ứng dụng.
2. **Hướng dẫn góc máy & Quay video:**
   - Chọn bài **Squat**, bấm **Góc máy** để xem sơ đồ Canvas đặt máy chéo 45°/ngang hông.
   - Đứng vào khung hình: viền xanh lá khi đủ sáng, đủ khớp, không sát mép và đúng góc quay; viền đỏ kèm dòng gợi ý cụ thể khi chưa đạt.
   - Nhấn **Quay (5s)**, kiểm tra đếm ngược 5 giây và thử hủy giữa chừng; quay một set squat hoàn chỉnh rồi nhấn **Dừng** hoặc **Xong set** để kiểm tra `RestTimer` và lưu vào Room.
3. **Phân tích video có sẵn:** Mở mục **Phân tích**, chọn video vừa quay hoặc video từ thư viện, kiểm tra tiến trình nhận diện khung xương, số rep, điểm từng rep, và chạm vào các mốc đỏ/vàng trên thanh timeline để tua tới đúng thời điểm lỗi.
4. **Lịch sử & Thống kê:**
   - Mở **Lịch sử** để kiểm tra buổi tập đã lưu, sửa mức tạ của từng set và bấm nút phát để xem lại video kèm mốc lỗi.
   - Mở **Thống kê** để xem biểu đồ mức tạ cao nhất theo thời gian (Vico), volume theo tuần và top lỗi hay mắc kèm bài tập bổ trợ.
5. **Xoay màn hình & Nhiệt/Pin:** Thử xoay ngang/dọc ở màn **Quay tập** và **Phân tích**, và thử đưa app xuống nền (`ON_STOP`) để xác nhận camera & `PoseLandmarker` được giải phóng sạch sẽ.
