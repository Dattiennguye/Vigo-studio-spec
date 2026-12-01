package com.vigo.photostudio.core.image

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import com.vigo.photostudio.core.common.SizeMath
import com.vigo.photostudio.core.image.BitmapUtils.toBitmap
import com.vigo.photostudio.core.image.BitmapUtils.toPixels
import com.vigo.photostudio.domain.models.Adjustments
import com.vigo.photostudio.domain.models.FreeEditParams
import com.vigo.photostudio.domain.models.FrameTransform
import kotlin.math.max
import kotlin.math.roundToInt

private val filterPaint get() = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)

/** Nền dùng khi vẽ: màu đặc, ảnh, hoặc trong suốt (cả hai null). */
data class BackgroundFill(val color: Int? = null, val image: Bitmap? = null)

object Renderers {

    /**
     * Vẽ [source] vào khung [outW]×[outH] theo [placement]. Nếu có [mask] thì chỉ giữ phần người
     * (alpha theo mặt nạ, lấy mẫu song tuyến tại vị trí nguồn tương ứng) rồi ghép lên [bg].
     * Không có mask: ảnh giữ nguyên hậu cảnh, [bg] chỉ lấp vùng trống (chế độ Fit).
     */
    fun drawPlaced(
        source: Bitmap,
        placement: Placement,
        outW: Int,
        outH: Int,
        mask: Mask?,
        bg: BackgroundFill,
    ): Bitmap {
        val transparent = bg.color == null && bg.image == null
        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        drawBackground(canvas, outW, outH, bg)
        val m = Matrix().apply {
            setScale(placement.scale, placement.scale)
            postTranslate(placement.tx, placement.ty)
        }
        if (mask == null) {
            canvas.drawBitmap(source, m, filterPaint)
            out.setHasAlpha(transparent)
            return out
        }
        val layer = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        Canvas(layer).drawBitmap(source, m, filterPaint)
        val fg = layer.toPixels()
        layer.recycle()
        val base = out.toPixels()
        val iw = source.width.toFloat()
        val ih = source.height.toFloat()
        val inv = 1f / placement.scale
        for (y in 0 until outH) {
            val v = ((y + 0.5f) - placement.ty) * inv / ih
            val row = y * outW
            for (x in 0 until outW) {
                val i = row + x
                val c = fg[i]
                val la = c ushr 24
                if (la == 0) continue
                val u = ((x + 0.5f) - placement.tx) * inv / iw
                val a = (la / 255f) * mask.sample(u, v).coerceIn(0f, 1f)
                if (a <= 0.002f) continue
                val b = base[i]
                val ba = (b ushr 24) / 255f
                val outA = a + ba * (1f - a)
                if (outA <= 0f) continue
                val wb = ba * (1f - a)
                val invA = 1f / outA
                val r = ((((c shr 16) and 0xFF) * a + ((b shr 16) and 0xFF) * wb) * invA + 0.5f).toInt().coerceIn(0, 255)
                val g = ((((c shr 8) and 0xFF) * a + ((b shr 8) and 0xFF) * wb) * invA + 0.5f).toInt().coerceIn(0, 255)
                val bl = (((c and 0xFF) * a + (b and 0xFF) * wb) * invA + 0.5f).toInt().coerceIn(0, 255)
                base[i] = ((outA * 255f + 0.5f).toInt().coerceIn(0, 255) shl 24) or (r shl 16) or (g shl 8) or bl
            }
        }
        out.setPixels(base, 0, outW, 0, 0, outW, outH)
        out.setHasAlpha(transparent)
        return out
    }

    fun drawBackground(canvas: Canvas, w: Int, h: Int, bg: BackgroundFill) {
        when {
            bg.image != null -> {
                val img = bg.image
                val s = max(w / img.width.toFloat(), h / img.height.toFloat())
                val m = Matrix().apply {
                    setScale(s, s)
                    postTranslate((w - img.width * s) / 2f, (h - img.height * s) / 2f)
                }
                canvas.drawBitmap(img, m, filterPaint)
            }
            bg.color != null -> canvas.drawColor(bg.color)
            else -> canvas.drawColor(Color.TRANSPARENT)
        }
    }

    /** Ảnh thẻ: khung theo tỷ lệ preset, vị trí theo [transform]. */
    fun renderIdPhoto(
        source: Bitmap,
        transform: FrameTransform,
        aspect: Float,
        outW: Int,
        mask: Mask?,
        bg: BackgroundFill,
    ): Bitmap {
        val outH = max(1, (outW / aspect).roundToInt())
        val p = FrameGeometry.placement(transform, source.width, source.height, aspect, outW.toFloat())
        return drawPlaced(source, p, outW, outH, mask, bg)
    }

    /** Background Studio: giữ nguyên khung hình gốc, chỉ thay nền. */
    fun renderBackground(source: Bitmap, mask: Mask, bg: BackgroundFill): Bitmap =
        drawPlaced(source, Placement(1f, 0f, 0f), source.width, source.height, mask, bg)

    /** Photo Editor: xoay/lật nhanh + toàn bộ thông số màu, làm nét, giảm nhiễu. */
    fun renderAdjusted(source: Bitmap, a: Adjustments): Bitmap {
        val oriented = BitmapUtils.rotateFlip(source, a.rotation90, a.flipHorizontal)
        val px = oriented.toPixels()
        val out = ColorEngine.apply(px, oriented.width, oriented.height, a)
        val bmp = out.toBitmap(oriented.width, oriented.height, source.hasAlpha())
        if (oriented !== source) oriented.recycle()
        return bmp
    }

    /** Kích thước ảnh đầu ra của Free Edit (trước khi resize). */
    fun freeEditCropSize(iw: Int, ih: Int, p: FreeEditParams): Pair<Int, Int> {
        val (bw, bh) = FrameGeometry.rotatedBounds(iw, ih, p.rotation)
        return max(1, (p.crop.width * bw).roundToInt()) to max(1, (p.crop.height * bh).roundToInt())
    }

    /**
     * Free Edit: xoay góc tùy ý, lật, cắt (theo khung bao sau xoay), đổi kích thước pixel,
     * nền màu cho vùng lộ ra, và các lớp ảnh phụ. [layerBitmaps] ánh xạ id lớp → Bitmap.
     */
    fun renderFreeEdit(source: Bitmap, p: FreeEditParams, layerBitmaps: Map<Long, Bitmap>, scaleHint: Float = 1f): Bitmap {
        val iw = source.width
        val ih = source.height
        val (bw, bh) = FrameGeometry.rotatedBounds(iw, ih, p.rotation)
        val cl = p.crop.left * bw
        val ct = p.crop.top * bh
        val (cw, ch) = freeEditCropSize(iw, ih, p)
        val target = p.outputSize
        val outW = target?.let { max(1, (it.width * scaleHint).roundToInt()) } ?: cw
        val outH = target?.let { max(1, (it.height * scaleHint).roundToInt()) } ?: ch
        val sx = outW / cw.toFloat()
        val sy = outH / ch.toFloat()
        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        if (!p.transparentBackground) canvas.drawColor(p.backgroundColor)
        val m = Matrix().apply {
            setTranslate(-iw / 2f, -ih / 2f)
            postScale(if (p.flipHorizontal) -1f else 1f, if (p.flipVertical) -1f else 1f)
            postRotate(p.rotation)
            postTranslate(bw / 2f - cl, bh / 2f - ct)
            postScale(sx, sy)
        }
        canvas.drawBitmap(source, m, filterPaint)
        for (layer in p.layers) {
            val lb = layerBitmaps[layer.id] ?: continue
            val tw = layer.widthFraction * outW
            val s = tw / lb.width
            val lm = Matrix().apply {
                setTranslate(-lb.width / 2f, -lb.height / 2f)
                postScale(s, s)
                postRotate(layer.rotation)
                postTranslate(layer.centerX * outW, layer.centerY * outH)
            }
            val paint = filterPaint.apply { alpha = (layer.opacity.coerceIn(0f, 1f) * 255).roundToInt() }
            canvas.drawBitmap(lb, lm, paint)
        }
        out.setHasAlpha(p.transparentBackground)
        return out
    }

    /**
     * Trang in: giấy trắng, mỗi ô vẽ ảnh phủ kín ô (cắt giữa nếu lệch tỷ lệ, không kéo giãn),
     * xoay 90° nếu bố cục xoay. Không thêm viền vào ảnh.
     */
    fun renderPrintSheet(
        layout: PrintLayout,
        dpi: Int,
        slotImages: List<Bitmap?>,
    ): Bitmap {
        val pw = SizeMath.mmToPx(layout.paper.widthMm, dpi)
        val ph = SizeMath.mmToPx(layout.paper.heightMm, dpi)
        val out = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)
        val pxPerMm = dpi / SizeMath.MM_PER_INCH
        layout.slots.forEachIndexed { idx, slot ->
            val img = slotImages.getOrNull(idx) ?: return@forEachIndexed
            val l = (slot.xMm * pxPerMm).roundToInt().toFloat()
            val t = (slot.yMm * pxPerMm).roundToInt().toFloat()
            val r = ((slot.xMm + slot.widthMm) * pxPerMm).roundToInt().toFloat()
            val b = ((slot.yMm + slot.heightMm) * pxPerMm).roundToInt().toFloat()
            val dest = RectF(l, t, r, b)
            val tw = if (slot.rotated) dest.height() else dest.width()
            val th = if (slot.rotated) dest.width() else dest.height()
            val s = max(tw / img.width, th / img.height)
            val m = Matrix().apply {
                setTranslate(-img.width / 2f, -img.height / 2f)
                postScale(s, s)
                if (slot.rotated) postRotate(90f)
                postTranslate(dest.centerX(), dest.centerY())
            }
            canvas.save()
            canvas.clipRect(dest)
            canvas.drawBitmap(img, m, filterPaint)
            canvas.restore()
        }
        return out
    }
}
