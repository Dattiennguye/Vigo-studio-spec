package com.vigo.photostudio.domain.models

import android.graphics.Bitmap
import android.net.Uri

enum class FitMode(val label: String) { FILL("Fill"), FIT("Fit") }

/** Vị trí ảnh trong khung ảnh thẻ: zoom so với mức Fill, độ lệch tâm tính theo bề rộng khung. */
data class FrameTransform(val zoom: Float = 1f, val offsetX: Float = 0f, val offsetY: Float = 0f)

/** Hình chữ nhật chuẩn hóa 0..1. */
data class NormRect(val left: Float = 0f, val top: Float = 0f, val right: Float = 1f, val bottom: Float = 1f) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
}

/** Lựa chọn nền. */
sealed interface BackgroundChoice {
    data object Original : BackgroundChoice
    data object Transparent : BackgroundChoice
    data class Solid(val argb: Int) : BackgroundChoice
    data class Image(val uri: Uri) : BackgroundChoice
}

object BackgroundColors {
    const val WHITE = 0xFFFFFFFF.toInt()
    const val BLUE = 0xFF3B7DD8.toInt()
    const val RED = 0xFFD9363E.toInt()
    const val GRAY = 0xFFB9BCC2.toInt()
    val presets = listOf("Trắng" to WHITE, "Xanh dương" to BLUE, "Đỏ" to RED, "Xám" to GRAY)
}

/** Ảnh phụ chèn vào Free Edit; vị trí chuẩn hóa theo ảnh đầu ra. */
data class OverlayLayer(
    val id: Long,
    val uri: Uri,
    val centerX: Float = 0.5f,
    val centerY: Float = 0.5f,
    val widthFraction: Float = 0.35f,
    val opacity: Float = 1f,
    val rotation: Float = 0f,
)

data class FreeEditParams(
    val rotation: Float = 0f,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val crop: NormRect = NormRect(),
    val outputSize: PixelSize? = null,
    val backgroundColor: Int = BackgroundColors.WHITE,
    val transparentBackground: Boolean = false,
    val layers: List<OverlayLayer> = emptyList(),
)

/**
 * Ảnh đang làm việc được chia sẻ giữa các module.
 * - [uri]: ảnh gốc do người dùng chọn (không bao giờ bị ghi đè).
 * - [bitmap]: kết quả độ phân giải đầy đủ do module trước tạo ra (nếu có).
 * - [physicalSize]: kích thước in dự kiến (ảnh thẻ, trang in) để Export tính pixel theo DPI.
 */
data class WorkImage(
    val uri: Uri?,
    val bitmap: Bitmap?,
    val displayName: String,
    val physicalSize: PhysicalSize? = null,
    val hasAlpha: Boolean = false,
    val origin: String = "Ảnh gốc",
    val version: Long = System.nanoTime(),
)
