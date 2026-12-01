package com.vigo.photostudio.core.image

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Mặt nạ độ tin cậy 0..1 (1 = người / giữ lại). */
class Mask(val width: Int, val height: Int, val data: FloatArray) {
    init { require(data.size == width * height) }
    fun copy() = Mask(width, height, data.copyOf())

    /** Lấy mẫu song tuyến tại tọa độ chuẩn hóa (0..1). */
    fun sample(u: Float, v: Float): Float {
        val x = (u * width - 0.5f).coerceIn(0f, (width - 1).toFloat())
        val y = (v * height - 0.5f).coerceIn(0f, (height - 1).toFloat())
        val x0 = floor(x).toInt(); val y0 = floor(y).toInt()
        val x1 = min(width - 1, x0 + 1); val y1 = min(height - 1, y0 + 1)
        val fx = x - x0; val fy = y - y0
        val a = data[y0 * width + x0]; val b = data[y0 * width + x1]
        val c = data[y1 * width + x0]; val d = data[y1 * width + x1]
        val top = a + (b - a) * fx
        val bot = c + (d - c) * fx
        return top + (bot - top) * fy
    }
}

enum class BrushMode { ERASE, RESTORE }

/** Nét cọ lưu bằng tọa độ chuẩn hóa → không phụ thuộc độ phân giải, hoàn tác được. */
data class BrushStroke(
    val mode: BrushMode,
    val radius: Float,            // tính theo tỷ lệ cạnh ngắn của ảnh
    val hardness: Float = 0.6f,
    val points: List<Pair<Float, Float>>,
)

data class MaskRefine(
    val feather: Float = 30f,     // 0..100: làm mềm biên
    val edgeShift: Float = 0f,    // -100..100: âm = co vùng giữ lại, dương = nở ra
)

object MaskOps {

    /** Feather + co/giãn biên, chống răng cưa bằng smoothstep thay vì cắt ngưỡng cứng. */
    fun refine(mask: Mask, refine: MaskRefine): Mask {
        val w = mask.width; val h = mask.height
        val shift = refine.edgeShift / 100f * 0.25f
        val lo = (0.5f - shift - 0.12f).coerceIn(0f, 0.98f)
        val hi = (0.5f - shift + 0.12f).coerceIn(lo + 0.01f, 1f)
        val out = FloatArray(mask.data.size) { ColorEngine.smoothstep(lo, hi, mask.data[it]) }
        val r = (refine.feather / 100f * max(w, h) / 160f).roundToInt()
        if (r < 1) return Mask(w, h, out)
        val asInt = IntArray(out.size) { (out[it] * 1000f).roundToInt() }
        val blurred = SpatialFilters.boxBlur(asInt, w, h, r)
        return Mask(w, h, FloatArray(out.size) { blurred[it] / 1000f })
    }

    /** Áp các nét cọ xóa/khôi phục lên mặt nạ (thao tác tại chỗ). */
    fun applyStrokes(mask: Mask, strokes: List<BrushStroke>) {
        val w = mask.width; val h = mask.height
        val shortEdge = min(w, h).toFloat()
        for (s in strokes) {
            val rad = max(1f, s.radius * shortEdge)
            val target = if (s.mode == BrushMode.RESTORE) 1f else 0f
            val pts = densify(s.points, rad / max(w, h) * 0.35f)
            for ((u, v) in pts) {
                val cx = u * w; val cy = v * h
                val x0 = max(0, (cx - rad).toInt()); val x1 = min(w - 1, (cx + rad).toInt())
                val y0 = max(0, (cy - rad).toInt()); val y1 = min(h - 1, (cy + rad).toInt())
                for (y in y0..y1) for (x in x0..x1) {
                    val dx = x + 0.5f - cx; val dy = y + 0.5f - cy
                    val d = sqrt(dx * dx + dy * dy) / rad
                    if (d > 1f) continue
                    val f = 1f - ColorEngine.smoothstep(s.hardness, 1f, d)
                    val i = y * w + x
                    mask.data[i] = mask.data[i] + (target - mask.data[i]) * f
                }
            }
        }
    }

    /** Chèn thêm điểm giữa để nét cọ liền mạch khi kéo nhanh. */
    fun densify(points: List<Pair<Float, Float>>, step: Float): List<Pair<Float, Float>> {
        if (points.size < 2 || step <= 0f) return points
        val out = ArrayList<Pair<Float, Float>>()
        out += points.first()
        for (i in 1 until points.size) {
            val (ax, ay) = points[i - 1]; val (bx, by) = points[i]
            val dist = sqrt((bx - ax) * (bx - ax) + (by - ay) * (by - ay))
            val n = max(1, (dist / step).toInt())
            for (k in 1..n) {
                val t = k / n.toFloat()
                out += (ax + (bx - ax) * t) to (ay + (by - ay) * t)
            }
        }
        return out
    }

    /**
     * Ghép tiền cảnh với nền theo alpha mặt nạ.
     * [bg] null = nền trong suốt (alpha = mặt nạ).
     */
    fun composite(fg: IntArray, width: Int, height: Int, mask: Mask, bg: IntArray?): IntArray {
        val out = IntArray(fg.size)
        val fullRes = mask.width == width && mask.height == height
        for (y in 0 until height) {
            val v = (y + 0.5f) / height
            for (x in 0 until width) {
                val i = y * width + x
                val a = if (fullRes) mask.data[i] else mask.sample((x + 0.5f) / width, v)
                val c = fg[i]
                val fa = ((c ushr 24) / 255f) * a.coerceIn(0f, 1f)
                if (bg == null) {
                    out[i] = ((fa * 255f + 0.5f).toInt() shl 24) or (c and 0xFFFFFF)
                } else {
                    val b = bg[i]
                    val r = (((c shr 16) and 0xFF) * fa + ((b shr 16) and 0xFF) * (1 - fa) + 0.5f).toInt()
                    val g = (((c shr 8) and 0xFF) * fa + ((b shr 8) and 0xFF) * (1 - fa) + 0.5f).toInt()
                    val bl = ((c and 0xFF) * fa + (b and 0xFF) * (1 - fa) + 0.5f).toInt()
                    out[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or bl
                }
            }
        }
        return out
    }
}
