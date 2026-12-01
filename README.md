# VIGO Photo Studio

Ứng dụng chỉnh sửa ảnh Android (Kotlin, Jetpack Compose) — làm ảnh thẻ, ghép ảnh in, tách/thay nền, chỉnh màu, chỉnh sửa tự do và xuất ảnh chất lượng cao. Xử lý hoàn toàn trên máy, không cần tài khoản, không cần Internet.

- Package: `com.vigo.photostudio` · Phiên bản 1.0.0 · Android 10+ (minSdk 29, targetSdk 35)

## Tải APK

Mỗi lần đẩy code lên nhánh `main`, GitHub Actions chạy unit test rồi build APK:

1. Vào tab **Actions** → workflow **Build VIGO Photo Studio APK** → lần chạy mới nhất.
2. Tải artifact **VIGO-Photo-Studio-apk**, giải nén, cài `VIGO-Photo-Studio.apk` (cho phép cài từ nguồn không xác định).

Chạy lại thủ công: Actions → Build VIGO Photo Studio APK → **Run workflow**.

APK ký bằng khóa debug để cài trực tiếp. Khi phát hành Google Play cần tạo khóa riêng (`signingConfigs`).

## Build trên máy

Yêu cầu JDK 17 và Android SDK 35.

```bash
gradle :app:testReleaseUnitTest   # unit test lõi xử lý
gradle :app:assembleRelease       # APK: app/build/outputs/apk/release/
```

## Kiến trúc

Clean Architecture + MVVM, Hilt, StateFlow, Room + DataStore, Coroutines.

```
core/       image (decoder, color/sharpen engine, mask, layout, renderers, ML), export, common, permissions, utils
data/       database (Room), preferences (DataStore), repository (+ Workspace dùng chung giữa module)
domain/     models, usecases (mỗi tính năng một use case), interfaces
feature/    home, idphoto, editor, background, freeedit, printstudio, export, history
navigation/ di/ ui/
```

Nguyên tắc: UI không xử lý ảnh nặng (mọi xử lý chạy trên `ImageDispatchers`, giới hạn 2 luồng); chỉnh sửa non-destructive (chỉ lưu thông số, Undo/Redo bằng `HistoryStack`); preview dùng ảnh giảm kích thước, khi xuất luôn render lại từ ảnh nguồn; không bao giờ ghi đè ảnh gốc.

Chi tiết tính năng và giới hạn: [docs/TINH_NANG.md](docs/TINH_NANG.md).
