package com.vigo.photostudio.core.common

import com.vigo.photostudio.domain.models.LengthUnit
import com.vigo.photostudio.domain.models.PhysicalSize
import com.vigo.photostudio.domain.models.PixelSize
import kotlin.math.roundToInt

/**
 * Chuyển đổi kích thước vật lý ↔ pixel.
 * Công thức bắt buộc: Pixel = cm / 2.54 × DPI. Làm tròn nhất quán: half-up (roundToInt).
 */
object SizeMath {
    const val MM_PER_INCH = 25.4
    const val MIN_DPI = 50
    const val MAX_DPI = 2400

    /** Giới hạn cạnh và tổng pixel để không vượt bộ nhớ khi tạo Bitmap ARGB_8888. */
    const val MAX_EDGE_PX = 16_000
    const val MAX_TOTAL_PX = 80_000_000L

    fun cmToPx(cm: Double, dpi: Int): Int = (cm / 2.54 * dpi).roundToInt()

    fun mmToPx(mm: Double, dpi: Int): Int = (mm / MM_PER_INCH * dpi).roundToInt()

    fun toPixels(size: PhysicalSize, dpi: Int): PixelSize =
        PixelSize(mmToPx(size.widthMm, dpi), mmToPx(size.heightMm, dpi))

    fun toMm(value: Double, unit: LengthUnit, dpi: Int): Double = when (unit) {
        LengthUnit.CM -> value * 10.0
        LengthUnit.MM -> value
        LengthUnit.INCH -> value * MM_PER_INCH
        LengthUnit.PX -> value / dpi * MM_PER_INCH
    }

    fun fromMm(mm: Double, unit: LengthUnit, dpi: Int): Double = when (unit) {
        LengthUnit.CM -> mm / 10.0
        LengthUnit.MM -> mm
        LengthUnit.INCH -> mm / MM_PER_INCH
        LengthUnit.PX -> mm / MM_PER_INCH * dpi
    }

    /** DPI hiệu dụng khi in [pixels] điểm ảnh trên chiều dài [mm]. */
    fun effectiveDpi(pixels: Int, mm: Double): Double = if (mm <= 0) 0.0 else pixels / (mm / MM_PER_INCH)

    sealed interface Validation {
        data class Ok(val size: PhysicalSize, val pixels: PixelSize) : Validation
        data class Error(val message: String) : Validation
    }

    /** Kiểm tra giá trị người dùng nhập cho kích thước tùy chỉnh. */
    fun validateCustom(width: Double?, height: Double?, unit: LengthUnit, dpi: Int?): Validation {
        if (dpi == null || dpi < MIN_DPI || dpi > MAX_DPI) {
            return Validation.Error("DPI phải trong khoảng $MIN_DPI–$MAX_DPI")
        }
        if (width == null || height == null || width.isNaN() || height.isNaN()) {
            return Validation.Error("Vui lòng nhập chiều rộng và chiều cao")
        }
        if (width <= 0 || height <= 0) return Validation.Error("Kích thước phải lớn hơn 0")
        val size = PhysicalSize(toMm(width, unit, dpi), toMm(height, unit, dpi))
        if (size.widthMm < 5 || size.heightMm < 5) return Validation.Error("Kích thước tối thiểu 5 mm")
        if (size.widthMm > 1000 || size.heightMm > 1000) return Validation.Error("Kích thước tối đa 100 cm mỗi cạnh")
        val px = toPixels(size, dpi)
        if (px.width > MAX_EDGE_PX || px.height > MAX_EDGE_PX) {
            return Validation.Error("Vượt giới hạn $MAX_EDGE_PX px mỗi cạnh — hãy giảm DPI hoặc kích thước")
        }
        if (px.width.toLong() * px.height > MAX_TOTAL_PX) {
            return Validation.Error("Ảnh quá lớn (${"%.0f".format(px.megapixels)} MP) — hãy giảm DPI")
        }
        return Validation.Ok(size, px)
    }

    /** Đánh giá độ phân giải nguồn so với yêu cầu in. */
    enum class Quality { GOOD, ACCEPTABLE, LOW }

    fun resolutionQuality(sourcePx: Int, targetPx: Int): Quality {
        if (targetPx <= 0) return Quality.GOOD
        val r = sourcePx.toDouble() / targetPx
        return when {
            r >= 0.98 -> Quality.GOOD
            r >= 0.66 -> Quality.ACCEPTABLE
            else -> Quality.LOW
        }
    }
}
