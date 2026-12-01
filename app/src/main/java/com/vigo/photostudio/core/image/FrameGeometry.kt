package com.vigo.photostudio.core.image

import com.vigo.photostudio.domain.models.FitMode
import com.vigo.photostudio.domain.models.FrameTransform
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Phép biến đổi ảnh nguồn → khung đầu ra: X = sx·s + tx, Y = sy·s + ty (đồng tỷ lệ, không méo). */
data class Placement(val scale: Float, val tx: Float, val ty: Float)

/**
 * Hình học khung ảnh thẻ. Khung có bề rộng 1, chiều cao 1/aspect.
 * Vì zoom tính tương đối so với mức Fill của chính ảnh nguồn, cùng một [FrameTransform]
 * cho kết quả bố cục giống hệt nhau trên ảnh xem trước và ảnh độ phân giải đầy đủ.
 */
object FrameGeometry {

    fun fillScale(iw: Int, ih: Int, aspect: Float): Float = max(1f / iw, (1f / aspect) / ih)
    fun fitScale(iw: Int, ih: Int, aspect: Float): Float = min(1f / iw, (1f / aspect) / ih)

    fun minZoom(iw: Int, ih: Int, aspect: Float, mode: FitMode): Float =
        if (mode == FitMode.FILL) 1f else fitScale(iw, ih, aspect) / fillScale(iw, ih, aspect)

    const val MAX_ZOOM = 8f

    fun clamp(t: FrameTransform, iw: Int, ih: Int, aspect: Float, mode: FitMode): FrameTransform {
        val zoom = t.zoom.coerceIn(minZoom(iw, ih, aspect, mode), MAX_ZOOM)
        val k = fillScale(iw, ih, aspect) * zoom
        val hw = iw * k / 2f
        val hh = ih * k / 2f
        val fw2 = 0.5f
        val fh2 = 0.5f / aspect
        val maxX = if (mode == FitMode.FILL) max(0f, hw - fw2) else abs(hw - fw2)
        val maxY = if (mode == FitMode.FILL) max(0f, hh - fh2) else abs(hh - fh2)
        return FrameTransform(zoom, t.offsetX.coerceIn(-maxX, maxX), t.offsetY.coerceIn(-maxY, maxY))
    }

    /** Vị trí ảnh nguồn trong khung đầu ra rộng [outW] pixel. */
    fun placement(t: FrameTransform, iw: Int, ih: Int, aspect: Float, outW: Float): Placement {
        val k = fillScale(iw, ih, aspect) * t.zoom
        val s = k * outW
        val tx = (t.offsetX + 0.5f) * outW - iw / 2f * s
        val ty = (t.offsetY + 0.5f / aspect) * outW - ih / 2f * s
        return Placement(s, tx, ty)
    }

    /** Số pixel nguồn thực sự nằm trên bề rộng khung — độ phân giải gốc của ảnh thẻ. */
    fun nativeFrameWidthPx(t: FrameTransform, iw: Int, ih: Int, aspect: Float): Float =
        1f / (fillScale(iw, ih, aspect) * t.zoom)

    /**
     * Căn giữa theo khung mặt (chuẩn hóa) và hồ sơ hướng dẫn: đặt chiều cao đầu ước lượng
     * (từ khung mặt) vào khoảng đỉnh đầu → cằm của hồ sơ. Hệ số 1.35 ước lượng phần tóc
     * phía trên khung mặt do detector trả về.
     */
    fun autoCenter(
        face: FloatArray, // left, top, right, bottom (0..1)
        iw: Int, ih: Int, aspect: Float, headTop: Float, chin: Float, mode: FitMode,
    ): FrameTransform {
        val faceH = (face[3] - face[1]) * ih
        val headH = faceH * 1.35f
        val frameH = 1f / aspect
        val targetHeadH = (chin - headTop) * frameH
        val k = targetHeadH / max(1f, headH)
        val zoom = k / fillScale(iw, ih, aspect)
        val faceCx = (face[0] + face[2]) / 2f * iw
        val chinY = face[3] * ih
        // Đặt tâm mặt vào giữa khung, cằm vào đường cằm
        val cx = -(faceCx - iw / 2f) * k
        val cy = chin * frameH - frameH / 2f - (chinY - ih / 2f) * k
        return clamp(FrameTransform(zoom, cx, cy), iw, ih, aspect, mode)
    }

    /** Khung bao của ảnh sau khi xoay [degrees]. */
    fun rotatedBounds(iw: Int, ih: Int, degrees: Float): Pair<Float, Float> {
        val r = Math.toRadians(degrees.toDouble())
        val c = abs(cos(r)).toFloat()
        val s = abs(sin(r)).toFloat()
        return (iw * c + ih * s) to (iw * s + ih * c)
    }
}
