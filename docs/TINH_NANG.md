# VIGO Photo Studio — Tính năng đã triển khai và giới hạn

## 01. Photo ID
- Preset 2×3, 3×4, 4×6, 5×5 cm + kích thước tùy chỉnh (cm / mm / inch / px, DPI, khóa tỷ lệ), lưu vào Room. Danh mục kích thước là dữ liệu (`SizeCatalog`), không viết cứng trong giao diện.
- Khung đúng tỷ lệ; kéo để di chuyển, chụm 2 ngón để phóng to quanh điểm chạm. Chế độ Fill (phủ kín) và Fit (hiện toàn bộ, phần trống lấp màu nền). Không bao giờ kéo giãn — chỉ phóng đồng tỷ lệ.
- Đường hướng dẫn: tâm dọc, đỉnh đầu, cằm, vai, oval mặt, vùng an toàn. Có 2 hồ sơ tham khảo + tắt. **Chỉ mang tính hỗ trợ**, không khẳng định đạt quy chuẩn giấy tờ nào.
- Căn giữa tự động (tùy chọn): ML Kit Face Detection (offline) chỉ để định vị, không chỉnh sửa khuôn mặt.
- Nền trắng / xanh / đỏ / xám bằng tách nền ML Kit.
- Hiển thị DPI thực tế đạt được và cảnh báo khi ảnh gốc không đủ độ phân giải.
- Ảnh thẻ được render ở độ phân giải gốc của vùng cắt (tối đa tương đương 1200 DPI), không phóng to giả.

## 02. Print Studio
- Giấy 10×15, 13×18, A5, A4 + tùy chỉnh (mm). Chọn kích thước ảnh, lề, khoảng cách (điều khiển độc lập).
- Print Layout Engine: `N = ⌊(W−2M+G)/(w+G)⌋ × ⌊(H−2M+G)/(h+G)⌋`, tính cả hướng xoay 90° và chọn phương án nhiều ảnh hơn; lưới căn giữa; kiểm tra không vượt vùng in, không chồng lấn (có unit test). Không đổi kích thước ảnh đã chọn.
- Tự động xếp tối đa hoặc nhập số lượng. Nhiều ảnh khác nhau trên một trang.
- Chạm ô để chọn → nhân bản, đổi ảnh, xóa; chạm ô khác để đổi chỗ.
- Xuất 300 hoặc 600 DPI; kiểm tra bộ nhớ trước khi dựng trang lớn. Không thêm viền vào ảnh.

## 03. Photo Editor
- Brightness, Contrast, Saturation, Exposure, Highlights, Shadows, Temperature, Tint, Sharpness (3 mức Nhẹ/Vừa/Mạnh + cường độ), Denoise, Vignette, Grayscale; xoay 90°, lật.
- Reset từng thông số, Reset toàn bộ, giữ để so sánh trước/sau, Undo/Redo.
- Làm nét: unsharp mask trên độ sáng, có ngưỡng chống khuếch đại nhiễu và giới hạn biên độ chống viền sáng (halo). Không dùng AI Upscale.
- Giảm nhiễu: làm mịn bảo toàn biên.

## 04. Background Studio
- Tách người khỏi nền bằng **ML Kit Selfie Segmentation** — model TFLite đóng gói trong APK, chạy offline, tạo một lần và dùng lại, giải phóng khi hệ thống thiếu bộ nhớ. Thiết bị yếu chạy model ở 640 px thay vì 1024 px.
- Feather, co/giãn biên, biên chống răng cưa (smoothstep).
- Cọ Xóa / Khôi phục thủ công (lưu dạng nét vector chuẩn hóa nên hoàn tác được và không phụ thuộc độ phân giải).
- Nền trắng, xanh, đỏ, xám, màu tùy chọn (RGB), ảnh khác làm nền, trong suốt (PNG/WebP).
- Nếu model không chạy được: thông báo rõ, không tạo kết quả giả.

## 05. Free Edit
- Cắt tự do hoặc theo tỷ lệ (1:1, 3:4, 4:3, 2:3, 3:2, 9:16, 16:9), xoay ±90° và tinh chỉnh ±45°, lật ngang/dọc.
- Resize theo pixel (khóa/mở khóa tỷ lệ, cảnh báo khi phóng to hoặc kéo giãn).
- Chèn ảnh phụ: di chuyển, kích thước, độ trong suốt, xoay; xóa lớp.
- Nền màu hoặc trong suốt cho vùng lộ ra. Undo/Redo. Lưu thành bản chỉnh sửa mới.

## 06. Export Center
- JPG, PNG, WebP (lossy/lossless). Chất lượng 10–100.
- DPI 72/150/300/600/1200 hoặc nhập tay. Ghi DPI vào JPEG (JFIF) và PNG (pHYs). WebP không có trường DPI chuẩn — ứng dụng báo rõ.
- Độ phân giải: giữ nguyên, theo kích thước in (ảnh thẻ, trang in — pixel = cm / 2.54 × DPI), hoặc cạnh dài.
- Cảnh báo phóng to (không tạo thêm chi tiết), DPI nguồn thấp, JPG làm mất trong suốt.
- Lưu vào `Pictures/VIGO Photo Studio` (MediaStore), lưu vào thư mục tự chọn (Storage Access Framework), chia sẻ.
- Lịch sử xuất (Room): mở, chỉnh tiếp, xóa khỏi lịch sử.

## Hiệu ứng
- Màn mở app: khung ảnh thẻ tự vẽ viền, chân dung bật lên, chữ VIGO trượt vào (chạm để bỏ qua).
- Chuyển màn hình trượt + mờ + phóng nhẹ; thẻ trang chủ xuất hiện lần lượt (chỉ lần đầu).
- Nhấn nút/thẻ co giãn kiểu lò xo kèm rung nhẹ; lưu thành công có dấu tick tự vẽ + rung xác nhận.
- Khung ảnh thẻ co giãn mượt khi đổi kích thước, nền chuyển màu dần; kết quả tách nền hiện dần;
  trang in "chia ảnh" lần lượt; lớp đang xử lý hiện dần và chặn thao tác lặp.
- Khi người dùng tắt hiệu ứng trong Cài đặt hệ thống, mọi hiệu ứng tự tắt (hiện ngay trạng thái cuối).

## Bộ nhớ
- Giải mã có giảm mẫu, đọc EXIF Orientation; ảnh làm việc giới hạn theo `maxMemory` thực tế (tối đa 32 MP).
- Chỉ giữ một Bitmap kết quả độ phân giải đầy đủ trong Workspace.

## Chưa có trong bản 1.0 (giai đoạn mở rộng)
- Xuất PDF in ấn.
- Tách nền chất lượng tóc chi tiết như mô hình matting chuyên dụng: model selfie cho viền tốt ở vai/đầu nhưng tóc rời có thể chưa hoàn hảo — dùng cọ Khôi phục/Xóa để sửa.
- Tăng tốc GPU (OpenGL ES/Vulkan): engine hiện chạy CPU đa luồng; đủ nhanh cho preview ~1.8 MP.
