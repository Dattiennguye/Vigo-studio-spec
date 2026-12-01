package com.vigo.photostudio.core.image

import com.vigo.photostudio.domain.models.Adjustments
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Engine màu thuần Kotlin trên mảng ARGB (không phụ thuộc Android → kiểm thử được bằng JUnit).
 *
 * Thứ tự: [nhiệt độ/sắc độ → phơi sáng → độ sáng → tương phản] (LUT theo kênh)
 *         → vùng sáng/vùng tối → bão hòa → đen trắng → tối viền
 *         → giảm nhiễu → làm nét (trên độ sáng, tránh viền màu).
 * Kênh alpha luôn được giữ nguyên.
 */
object ColorEngine {

    fun apply(src: IntArray, width: Int, height: Int, a: Adjustments): IntArray {
        require(src.size == width * height)
        val out = src.copyOf()
        applyTone(out, width, height, a)
        if (a.denoise > 0.5f) SpatialFilters.denoise(out, width, height, a.denoise)
        if (a.sharpness > 0.5f) SpatialFilters.sharpen(out, width, height, a.sharpness, a.sharpenLevel)
        return out
    }

    /** LUT 256 phần tử cho từng kênh R, G, B. */
    fun buildLuts(a: Adjustments): Array<IntArray> {
        val t = a.temperature / 100f
        val tn = a.tint / 100f
        val gains = floatArrayOf(
            1f + 0.10f * t + 0.03f * tn,
            1f - 0.07f * tn,
            1f - 0.10f * t + 0.03f * tn,
        )
        val exposureGain = 2.0.pow(a.exposure / 100.0 * 2.0).toFloat() // ±2 EV
        val gamma = 2.0.pow(-a.brightness / 100.0 * 0.85).toFloat()  // >0 làm sáng trung tông, không cháy
        val k = if (a.contrast >= 0) 1f + a.contrast / 100f * 1.2f else 1f + a.contrast / 100f * 0.8f
        return Array(3) { ch ->
            IntArray(256) { i ->
                var v = i / 255f
                v *= gains[ch]
                v *= exposureGain
                v = v.coerceIn(0f, 1f).pow(gamma)
                v = (v - 0.5f) * k + 0.5f
                (v.coerceIn(0f, 1f) * 255f + 0.5f).toInt()
            }
        }
    }

    fun applyTone(px: IntArray, width: Int, height: Int, a: Adjustments) {
        val luts = buildLuts(a)
        val lr = luts[0]; val lg = luts[1]; val lb = luts[2]
        val sh = a.shadows / 100f
        val hi = a.highlights / 100f
        val sat = 1f + a.saturation / 100f
        val vig = a.vignette / 100f
        val doHs = sh != 0f || hi != 0f
        val doSat = sat != 1f
        val doVig = vig != 0f
        val cx = (width - 1) / 2f
        val cy = (height - 1) / 2f
        val invDiag = 1f / max(1f, sqrt(cx * cx + cy * cy))

        for (y in 0 until height) {
            val row = y * width
            val dy = (y - cy) * invDiag
            for (x in 0 until width) {
                val i = row + x
                val c = px[i]
                val alpha = c ushr 24
                var r = lr[(c shr 16) and 0xFF] / 255f
                var g = lg[(c shr 8) and 0xFF] / 255f
                var b = lb[c and 0xFF] / 255f

                if (doHs) {
                    val l = 0.2126f * r + 0.7152f * g + 0.0722f * b
                    val inv = 1f - l
                    // Trọng số mềm: vùng tối ảnh hưởng mạnh ở L thấp, vùng sáng ở L cao.
                    val dl = sh * 0.45f * inv * inv * inv + hi * 0.45f * l * l * l
                    val nl = (l + dl).coerceIn(0f, 1f)
                    if (l > 1e-4f) {
                        val s = nl / l
                        r *= s; g *= s; b *= s
                    } else {
                        r = nl; g = nl; b = nl
                    }
                }
                if (doSat || a.grayscale) {
                    val l = 0.2126f * r + 0.7152f * g + 0.0722f * b
                    if (a.grayscale) {
                        r = l; g = l; b = l
                    } else {
                        r = l + (r - l) * sat
                        g = l + (g - l) * sat
                        b = l + (b - l) * sat
                    }
                }
                if (doVig) {
                    val dx = (x - cx) * invDiag
                    val d = sqrt(dx * dx + dy * dy) // 0 ở tâm → 1 ở góc
                    val f = smoothstep(0.35f, 1.0f, d)
                    val m = 1f - vig * 0.75f * f
                    r *= m; g *= m; b *= m
                }
                px[i] = (alpha shl 24) or (to8(r) shl 16) or (to8(g) shl 8) or to8(b)
            }
        }
    }

    internal fun smoothstep(e0: Float, e1: Float, x: Float): Float {
        val t = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun to8(v: Float): Int = (min(1f, max(0f, v)) * 255f + 0.5f).toInt()
}
