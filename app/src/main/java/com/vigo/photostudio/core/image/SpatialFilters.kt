package com.vigo.photostudio.core.image

import com.vigo.photostudio.domain.models.SharpenLevel
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Bộ lọc không gian: làm mờ hộp tách lớp, làm nét unsharp-mask có ngưỡng và giới hạn halo,
 * giảm nhiễu bảo toàn biên. Bán kính tỉ lệ theo cạnh dài để preview (ảnh nhỏ) và ảnh xuất
 * (ảnh lớn) cho cảm giác giống nhau.
 */
object SpatialFilters {

    fun scaledRadius(base: Float, width: Int, height: Int): Int =
        max(1, (base * max(width, height) / 2000f).roundToInt())

    /** Làm mờ hộp tách lớp (ngang rồi dọc) trên một kênh. O(n) bất kể bán kính. */
    fun boxBlur(src: IntArray, width: Int, height: Int, radius: Int): IntArray {
        if (radius <= 0) return src.copyOf()
        val tmp = IntArray(src.size)
        val out = IntArray(src.size)
        val win = radius * 2 + 1
        for (y in 0 until height) {
            val row = y * width
            var sum = 0
            for (k in -radius..radius) sum += src[row + k.coerceIn(0, width - 1)]
            for (x in 0 until width) {
                tmp[row + x] = sum / win
                val addX = min(width - 1, x + radius + 1)
                val subX = max(0, x - radius)
                sum += src[row + addX] - src[row + subX]
            }
        }
        for (x in 0 until width) {
            var sum = 0
            for (k in -radius..radius) sum += tmp[k.coerceIn(0, height - 1) * width + x]
            for (y in 0 until height) {
                out[y * width + x] = sum / win
                val addY = min(height - 1, y + radius + 1)
                val subY = max(0, y - radius)
                sum += tmp[addY * width + x] - tmp[subY * width + x]
            }
        }
        return out
    }

    private fun luminance(px: IntArray): IntArray = IntArray(px.size) { i ->
        val c = px[i]
        (((c shr 16) and 0xFF) * 54 + ((c shr 8) and 0xFF) * 183 + (c and 0xFF) * 19) shr 8
    }

    /**
     * Unsharp mask trên độ sáng.
     * - Ngưỡng: bỏ qua chênh lệch nhỏ (nhiễu hạt) → không khuếch đại nhiễu.
     * - Giới hạn biên độ: chặn chi tiết cộng thêm ở ±limit → hạn chế viền sáng (halo).
     */
    fun sharpen(px: IntArray, width: Int, height: Int, strength: Float, level: SharpenLevel) {
        val amount = strength / 100f * when (level) {
            SharpenLevel.LIGHT -> 0.8f
            SharpenLevel.MEDIUM -> 1.3f
            SharpenLevel.STRONG -> 1.9f
        }
        if (amount <= 0f) return
        val r = scaledRadius(level.radius, width, height)
        val lum = luminance(px)
        // Hai lần box blur ≈ Gaussian, cho viền mềm hơn.
        val blur = boxBlur(boxBlur(lum, width, height, max(1, r / 2)), width, height, max(1, (r + 1) / 2))
        val limit = when (level) {
            SharpenLevel.LIGHT -> 18
            SharpenLevel.MEDIUM -> 26
            SharpenLevel.STRONG -> 34
        }
        val thr = level.threshold
        for (i in px.indices) {
            var d = lum[i] - blur[i]
            if (abs(d) <= thr) continue
            d = if (d > 0) d - thr else d + thr
            val delta = (d * amount).roundToInt().coerceIn(-limit, limit)
            if (delta == 0) continue
            val c = px[i]
            val rr = (((c shr 16) and 0xFF) + delta).coerceIn(0, 255)
            val gg = (((c shr 8) and 0xFF) + delta).coerceIn(0, 255)
            val bb = ((c and 0xFF) + delta).coerceIn(0, 255)
            px[i] = (c and -0x1000000) or (rr shl 16) or (gg shl 8) or bb
        }
    }

    /**
     * Giảm nhiễu bảo toàn biên: trộn pixel với bản làm mờ theo trọng số Gaussian
     * của độ chênh — vùng phẳng được làm mịn, biên (chênh lớn) gần như giữ nguyên.
     */
    fun denoise(px: IntArray, width: Int, height: Int, strength: Float) {
        val s = (strength / 100f).coerceIn(0f, 1f)
        if (s <= 0f) return
        val r = scaledRadius(1f + s, width, height)
        val ch = Array(3) { k -> IntArray(px.size) { (px[it] shr (16 - 8 * k)) and 0xFF } }
        val blurred = Array(3) { boxBlur(ch[it], width, height, r) }
        val sigma = 6f + 22f * s
        val inv2s2 = 1f / (2f * sigma * sigma)
        val weightLut = FloatArray(256) { d -> s * exp(-(d * d) * inv2s2) }
        for (i in px.indices) {
            val c = px[i]
            val dr = abs(ch[0][i] - blurred[0][i])
            val dg = abs(ch[1][i] - blurred[1][i])
            val db = abs(ch[2][i] - blurred[2][i])
            val w = weightLut[min(255, max(dr, max(dg, db)))]
            val r2 = (ch[0][i] + (blurred[0][i] - ch[0][i]) * w + 0.5f).toInt()
            val g2 = (ch[1][i] + (blurred[1][i] - ch[1][i]) * w + 0.5f).toInt()
            val b2 = (ch[2][i] + (blurred[2][i] - ch[2][i]) * w + 0.5f).toInt()
            px[i] = (c and -0x1000000) or (r2.coerceIn(0, 255) shl 16) or (g2.coerceIn(0, 255) shl 8) or b2.coerceIn(0, 255)
        }
    }
}
