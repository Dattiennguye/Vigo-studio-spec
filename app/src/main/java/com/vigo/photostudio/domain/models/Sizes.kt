package com.vigo.photostudio.domain.models

/** Đơn vị đo người dùng có thể nhập. */
enum class LengthUnit(val label: String) {
    CM("cm"), MM("mm"), INCH("inch"), PX("px");
}

/**
 * Kích thước vật lý, lưu nội bộ bằng milimét để tránh sai số cộng dồn khi đổi đơn vị.
 */
data class PhysicalSize(val widthMm: Double, val heightMm: Double) {
    val aspect: Double get() = widthMm / heightMm
    fun rotated(): PhysicalSize = PhysicalSize(heightMm, widthMm)

    companion object {
        fun cm(w: Double, h: Double) = PhysicalSize(w * 10.0, h * 10.0)
    }
}

/** Kích thước pixel. */
data class PixelSize(val width: Int, val height: Int) {
    val megapixels: Double get() = width.toDouble() * height / 1_000_000.0
}

/**
 * Preset kích thước hình học (KHÔNG phải quy chuẩn của một loại giấy tờ cụ thể).
 * Được định nghĩa bằng dữ liệu, giao diện chỉ đọc danh sách — không viết cứng từng loại.
 */
data class PhotoSizePreset(
    val id: String,
    val name: String,
    val size: PhysicalSize,
    val isIdPhoto: Boolean = false,
    val isCustom: Boolean = false,
) {
    val ratioLabel: String get() = ratioLabel(size.widthMm, size.heightMm)
}

data class PaperPreset(val id: String, val name: String, val size: PhysicalSize)

/** Hồ sơ đường hướng dẫn căn chỉnh — tỷ lệ tính theo chiều cao khung (0 = mép trên). */
data class GuideProfile(
    val id: String,
    val name: String,
    val headTop: Float,
    val chin: Float,
    val shoulder: Float,
    val safeMargin: Float,
    val note: String,
)

/** Rút gọn tỷ lệ, ví dụ 30×40 → 3:4, 130×180 → 13:18. */
fun ratioLabel(w: Double, h: Double): String {
    val a = Math.round(w * 10).toLong()
    val b = Math.round(h * 10).toLong()
    val g = gcd(a, b).coerceAtLeast(1)
    return "${a / g}:${b / g}"
}

private tailrec fun gcd(a: Long, b: Long): Long = if (b == 0L) a else gcd(b, a % b)

object SizeCatalog {
    val photoPresets: List<PhotoSizePreset> = listOf(
        PhotoSizePreset("2x3", "2×3 cm", PhysicalSize.cm(2.0, 3.0), isIdPhoto = true),
        PhotoSizePreset("3x4", "3×4 cm", PhysicalSize.cm(3.0, 4.0), isIdPhoto = true),
        PhotoSizePreset("4x6", "4×6 cm", PhysicalSize.cm(4.0, 6.0), isIdPhoto = true),
        PhotoSizePreset("5x5", "5×5 cm", PhysicalSize.cm(5.0, 5.0), isIdPhoto = true),
        PhotoSizePreset("6x9", "6×9 cm", PhysicalSize.cm(6.0, 9.0)),
        PhotoSizePreset("9x12", "9×12 cm", PhysicalSize.cm(9.0, 12.0)),
        PhotoSizePreset("10x15", "10×15 cm", PhysicalSize.cm(10.0, 15.0)),
        PhotoSizePreset("13x18", "13×18 cm", PhysicalSize.cm(13.0, 18.0)),
        PhotoSizePreset("15x21", "15×21 cm", PhysicalSize.cm(15.0, 21.0)),
        PhotoSizePreset("20x30", "20×30 cm", PhysicalSize.cm(20.0, 30.0)),
    )

    val papers: List<PaperPreset> = listOf(
        PaperPreset("p10x15", "10×15 cm", PhysicalSize(100.0, 150.0)),
        PaperPreset("p13x18", "13×18 cm", PhysicalSize(130.0, 180.0)),
        PaperPreset("a5", "A5", PhysicalSize(148.0, 210.0)),
        PaperPreset("a4", "A4", PhysicalSize(210.0, 297.0)),
    )

    val guideProfiles: List<GuideProfile> = listOf(
        GuideProfile(
            id = "generic",
            name = "Tham khảo chung",
            headTop = 0.10f, chin = 0.62f, shoulder = 0.80f, safeMargin = 0.05f,
            note = "Đường hướng dẫn chỉ để hỗ trợ căn chỉnh. Hãy đối chiếu quy định của cơ quan nhận hồ sơ.",
        ),
        GuideProfile(
            id = "closeup",
            name = "Cận mặt",
            headTop = 0.07f, chin = 0.72f, shoulder = 0.90f, safeMargin = 0.04f,
            note = "Khuôn mặt chiếm phần lớn khung. Chỉ mang tính tham khảo.",
        ),
        GuideProfile(
            id = "off",
            name = "Tắt hướng dẫn",
            headTop = -1f, chin = -1f, shoulder = -1f, safeMargin = 0f,
            note = "",
        ),
    )

    val dpiOptions = listOf(150, 300, 600, 1200)
}
