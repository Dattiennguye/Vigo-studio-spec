package com.vigo.photostudio.domain.models

enum class SharpenLevel(val label: String, val radius: Float, val threshold: Int) {
    LIGHT("Nhẹ", 1.0f, 4),
    MEDIUM("Vừa", 1.5f, 3),
    STRONG("Mạnh", 2.2f, 2),
}

/**
 * Toàn bộ thông số chỉnh sửa (non-destructive). Các giá trị slider nằm trong [-100, 100]
 * hoặc [0, 100] tùy công cụ. Ảnh xuất luôn được render lại từ ảnh nguồn + các thông số này.
 */
data class Adjustments(
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
    val exposure: Float = 0f,
    val highlights: Float = 0f,
    val shadows: Float = 0f,
    val temperature: Float = 0f,
    val tint: Float = 0f,
    val sharpness: Float = 0f,
    val sharpenLevel: SharpenLevel = SharpenLevel.MEDIUM,
    val denoise: Float = 0f,
    val vignette: Float = 0f,
    val grayscale: Boolean = false,
    val rotation90: Int = 0,
    val flipHorizontal: Boolean = false,
) {
    val isIdentity: Boolean get() = this == Adjustments().copy(sharpenLevel = sharpenLevel)
}

enum class AdjustTool(val label: String, val min: Float, val max: Float) {
    BRIGHTNESS("Độ sáng", -100f, 100f),
    CONTRAST("Tương phản", -100f, 100f),
    SATURATION("Bão hòa", -100f, 100f),
    EXPOSURE("Phơi sáng", -100f, 100f),
    HIGHLIGHTS("Vùng sáng", -100f, 100f),
    SHADOWS("Vùng tối", -100f, 100f),
    TEMPERATURE("Nhiệt độ màu", -100f, 100f),
    TINT("Sắc độ", -100f, 100f),
    SHARPNESS("Độ nét", 0f, 100f),
    DENOISE("Giảm nhiễu", 0f, 100f),
    VIGNETTE("Tối viền", -100f, 100f);

    fun get(a: Adjustments): Float = when (this) {
        BRIGHTNESS -> a.brightness
        CONTRAST -> a.contrast
        SATURATION -> a.saturation
        EXPOSURE -> a.exposure
        HIGHLIGHTS -> a.highlights
        SHADOWS -> a.shadows
        TEMPERATURE -> a.temperature
        TINT -> a.tint
        SHARPNESS -> a.sharpness
        DENOISE -> a.denoise
        VIGNETTE -> a.vignette
    }

    fun set(a: Adjustments, v: Float): Adjustments {
        val x = v.coerceIn(min, max)
        return when (this) {
            BRIGHTNESS -> a.copy(brightness = x)
            CONTRAST -> a.copy(contrast = x)
            SATURATION -> a.copy(saturation = x)
            EXPOSURE -> a.copy(exposure = x)
            HIGHLIGHTS -> a.copy(highlights = x)
            SHADOWS -> a.copy(shadows = x)
            TEMPERATURE -> a.copy(temperature = x)
            TINT -> a.copy(tint = x)
            SHARPNESS -> a.copy(sharpness = x)
            DENOISE -> a.copy(denoise = x)
            VIGNETTE -> a.copy(vignette = x)
        }
    }
}
