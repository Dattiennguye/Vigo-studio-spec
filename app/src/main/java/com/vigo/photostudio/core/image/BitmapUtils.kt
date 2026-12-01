package com.vigo.photostudio.core.image

import android.graphics.Bitmap
import android.graphics.Matrix
import kotlin.math.max
import kotlin.math.roundToInt

object BitmapUtils {

    fun Bitmap.toPixels(): IntArray {
        val arr = IntArray(width * height)
        getPixels(arr, 0, width, 0, 0, width, height)
        return arr
    }

    fun IntArray.toBitmap(width: Int, height: Int, hasAlpha: Boolean = false): Bitmap {
        val b = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        b.setPixels(this, 0, width, 0, 0, width, height)
        b.setHasAlpha(hasAlpha)
        return b
    }

    /**
     * Thu nhỏ chất lượng cao: giảm một nửa liên tiếp rồi lọc song tuyến bước cuối,
     * tránh răng cưa/moire khi thu nhỏ nhiều lần. Không bao giờ phóng to ở đây.
     */
    fun scaleHighQuality(src: Bitmap, targetW: Int, targetH: Int): Bitmap {
        if (targetW >= src.width && targetH >= src.height) {
            return if (targetW == src.width && targetH == src.height) src
            else Bitmap.createScaledBitmap(src, targetW, targetH, true)
        }
        var cur = src
        while (cur.width / 2 >= targetW && cur.height / 2 >= targetH && cur.width >= 4 && cur.height >= 4) {
            val next = Bitmap.createScaledBitmap(cur, cur.width / 2, cur.height / 2, true)
            if (cur !== src) cur.recycle()
            cur = next
        }
        if (cur.width == targetW && cur.height == targetH) return cur
        val out = Bitmap.createScaledBitmap(cur, targetW, targetH, true)
        if (cur !== src && cur !== out) cur.recycle()
        return out
    }

    /** Thay đổi kích thước bất kể hướng: thu nhỏ chất lượng cao, phóng to song tuyến. */
    fun resize(src: Bitmap, targetW: Int, targetH: Int): Bitmap =
        if (targetW <= src.width && targetH <= src.height) scaleHighQuality(src, targetW, targetH)
        else Bitmap.createScaledBitmap(src, targetW, targetH, true)

    fun fitLongEdge(src: Bitmap, longEdge: Int): Bitmap {
        val l = max(src.width, src.height)
        if (l <= longEdge) return src
        val s = longEdge.toFloat() / l
        return scaleHighQuality(src, (src.width * s).roundToInt().coerceAtLeast(1), (src.height * s).roundToInt().coerceAtLeast(1))
    }

    fun rotateFlip(src: Bitmap, rotation90: Int, flipH: Boolean): Bitmap {
        val r = ((rotation90 % 4) + 4) % 4
        if (r == 0 && !flipH) return src
        val m = Matrix()
        if (flipH) m.postScale(-1f, 1f)
        if (r != 0) m.postRotate(90f * r)
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
    }

    fun bytesFor(width: Int, height: Int): Long = width.toLong() * height * 4L

    /** Còn đủ bộ nhớ để cấp phát [bytes] (giữ lại 15% dự phòng)? */
    fun canAllocate(bytes: Long): Boolean {
        val rt = Runtime.getRuntime()
        val used = rt.totalMemory() - rt.freeMemory()
        val free = rt.maxMemory() - used
        return bytes < free * 0.85
    }
}
