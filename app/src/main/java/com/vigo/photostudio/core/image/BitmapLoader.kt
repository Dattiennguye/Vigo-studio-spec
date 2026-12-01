package com.vigo.photostudio.core.image

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.provider.OpenableColumns
import androidx.exifinterface.media.ExifInterface
import com.vigo.photostudio.core.utils.ImageDispatchers
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.sqrt

data class DecodedImage(
    val bitmap: Bitmap,
    val originalWidth: Int,
    val originalHeight: Int,
    val displayName: String,
) {
    val wasDownscaled: Boolean
        get() = max(bitmap.width, bitmap.height) < max(originalWidth, originalHeight)
}

/**
 * Giải mã ảnh từ Uri: đọc đúng EXIF Orientation, giảm mẫu khi giải mã để không tạo Bitmap
 * lớn hơn cần thiết, và giới hạn theo bộ nhớ thực của thiết bị.
 */
@Singleton
class BitmapLoader @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    /** Số pixel tối đa cho ảnh làm việc độ phân giải đầy đủ (ARGB, ~6 bản sao khi xử lý). */
    val fullResPixelBudget: Long by lazy {
        val maxMem = Runtime.getRuntime().maxMemory()
        (maxMem / (4L * 6L)).coerceIn(4_000_000L, 32_000_000L)
    }

    /** Kích thước mà [decode] (không giới hạn cạnh) sẽ tạo ra cho ảnh gốc [w]×[h]. */
    fun expectedFullSize(w: Int, h: Int): Pair<Int, Int> {
        val px = w.toLong() * h
        if (px <= fullResPixelBudget) return w to h
        val k = sqrt(fullResPixelBudget.toDouble() / px)
        return (w * k).toInt().coerceAtLeast(1) to (h * k).toInt().coerceAtLeast(1)
    }

    val isLowEndDevice: Boolean by lazy {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        am.isLowRamDevice || am.largeMemoryClass < 256
    }

    /** Cạnh dài cho ảnh xem trước. */
    val previewLongEdge: Int get() = if (isLowEndDevice) 1280 else 1800

    suspend fun decode(uri: Uri, maxLongEdge: Int? = null): DecodedImage = withContext(ImageDispatchers.io) {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        // Chế độ inJustDecodeBounds luôn trả về null — kích thước nằm trong bounds.outWidth/outHeight.
        val stream = runCatching { resolver.openInputStream(uri) }.getOrNull()
            ?: throw ImageLoadException("Không mở được ảnh (không có quyền truy cập hoặc file không còn tồn tại)")
        stream.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw ImageLoadException("Định dạng ảnh không được hỗ trợ")

        val orientation = runCatching {
            resolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

        val srcW = bounds.outWidth
        val srcH = bounds.outHeight
        val budget = fullResPixelBudget
        val targetLong = maxLongEdge ?: Int.MAX_VALUE
        // Kích thước mục tiêu theo cả giới hạn cạnh và ngân sách pixel
        var scale = 1.0
        if (max(srcW, srcH) > targetLong) scale = targetLong.toDouble() / max(srcW, srcH)
        val px = srcW.toLong() * srcH * scale * scale
        if (px > budget) scale *= sqrt(budget / px)

        var sample = 1
        while (srcW / (sample * 2) >= srcW * scale && srcH / (sample * 2) >= srcH * scale) sample *= 2

        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        var bmp = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            ?: throw ImageLoadException("Giải mã ảnh thất bại")

        val wantW = (srcW * scale).toInt().coerceAtLeast(1)
        val wantH = (srcH * scale).toInt().coerceAtLeast(1)
        if (bmp.width > wantW * 1.02 || bmp.height > wantH * 1.02) {
            val scaled = BitmapUtils.scaleHighQuality(bmp, wantW, wantH)
            if (scaled !== bmp) bmp.recycle()
            bmp = scaled
        }
        bmp = applyOrientation(bmp, orientation)
        val rotated = orientation in listOf(
            ExifInterface.ORIENTATION_ROTATE_90, ExifInterface.ORIENTATION_ROTATE_270,
            ExifInterface.ORIENTATION_TRANSPOSE, ExifInterface.ORIENTATION_TRANSVERSE,
        )
        DecodedImage(
            bitmap = bmp,
            originalWidth = if (rotated) srcH else srcW,
            originalHeight = if (rotated) srcW else srcH,
            displayName = queryName(uri),
        )
    }

    private fun queryName(uri: Uri): String = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: "anh"

    private fun applyOrientation(src: Bitmap, orientation: Int): Bitmap {
        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.setScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { m.setRotate(90f); m.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_90 -> m.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> { m.setRotate(-90f); m.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_270 -> m.setRotate(-90f)
            else -> return src
        }
        val out = Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
        if (out !== src) src.recycle()
        return out
    }
}

class ImageLoadException(message: String) : Exception(message)
