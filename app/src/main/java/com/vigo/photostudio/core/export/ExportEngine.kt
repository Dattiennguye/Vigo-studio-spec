package com.vigo.photostudio.core.export

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.vigo.photostudio.core.permissions.PermissionPolicy
import com.vigo.photostudio.core.utils.ImageDispatchers
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

enum class ExportFormat(val label: String, val mime: String, val ext: String, val supportsAlpha: Boolean, val lossy: Boolean) {
    JPG("JPG", "image/jpeg", "jpg", false, true),
    PNG("PNG", "image/png", "png", true, false),
    WEBP("WebP", "image/webp", "webp", true, true),
}

data class EncodeOptions(
    val format: ExportFormat,
    val quality: Int,
    val dpi: Int,
    val webpLossless: Boolean = false,
)

data class EncodedImage(val bytes: ByteArray, val format: ExportFormat, val fileName: String, val dpiWritten: Boolean)

/**
 * Engine xuất ảnh: nén, ghi metadata DPI, lưu vào thư viện (MediaStore), lưu vào thư mục
 * do người dùng chọn (Storage Access Framework) hoặc chia sẻ qua FileProvider.
 * Luôn tạo file mới — không bao giờ ghi đè ảnh gốc.
 */
@Singleton
class ExportEngine @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    suspend fun encode(bitmap: Bitmap, opts: EncodeOptions, baseName: String): EncodedImage =
        withContext(ImageDispatchers.compute) {
            val src = if (!opts.format.supportsAlpha && bitmap.hasAlpha()) flattenOnWhite(bitmap) else bitmap
            val bos = ByteArrayOutputStream(src.width * src.height / 3 + 1024)
            val ok = when (opts.format) {
                ExportFormat.JPG -> src.compress(Bitmap.CompressFormat.JPEG, opts.quality.coerceIn(1, 100), bos)
                ExportFormat.PNG -> src.compress(Bitmap.CompressFormat.PNG, 100, bos)
                ExportFormat.WEBP -> src.compress(webpFormat(opts.webpLossless), if (opts.webpLossless) 100 else opts.quality.coerceIn(1, 100), bos)
            }
            if (src !== bitmap) src.recycle()
            if (!ok) throw IllegalStateException("Nén ảnh thất bại")
            var bytes = bos.toByteArray()
            var dpiWritten = false
            when (opts.format) {
                ExportFormat.JPG -> { bytes = DpiMetadata.writeJpegDpi(bytes, opts.dpi); dpiWritten = true }
                ExportFormat.PNG -> { bytes = DpiMetadata.writePngDpi(bytes, opts.dpi); dpiWritten = true }
                ExportFormat.WEBP -> Unit // WebP không có trường DPI chuẩn
            }
            EncodedImage(bytes, opts.format, "${sanitize(baseName)}_${timestamp()}.${opts.format.ext}", dpiWritten)
        }

    @Suppress("DEPRECATION")
    private fun webpFormat(lossless: Boolean): Bitmap.CompressFormat =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (lossless) Bitmap.CompressFormat.WEBP_LOSSLESS else Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            Bitmap.CompressFormat.WEBP
        }

    private fun flattenOnWhite(src: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(out)
        c.drawColor(android.graphics.Color.WHITE)
        c.drawBitmap(src, 0f, 0f, null)
        return out
    }

    /** Lưu vào Pictures/VIGO Photo Studio. Trả về Uri của file mới. */
    suspend fun saveToGallery(img: EncodedImage): Uri = withContext(ImageDispatchers.io) {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, img.fileName)
            put(MediaStore.Images.Media.MIME_TYPE, img.format.mime)
            put(MediaStore.Images.Media.RELATIVE_PATH, PermissionPolicy.GALLERY_RELATIVE_PATH)
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = resolver.insert(collection, values) ?: throw IllegalStateException("Không tạo được file trong thư viện")
        try {
            resolver.openOutputStream(uri)?.use { it.write(img.bytes) } ?: throw IllegalStateException("Không ghi được file")
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
        uri
    }

    /** Ghi vào Uri do người dùng chọn qua Storage Access Framework. */
    suspend fun saveToUri(target: Uri, img: EncodedImage) = withContext(ImageDispatchers.io) {
        context.contentResolver.openOutputStream(target, "w")?.use { it.write(img.bytes) }
            ?: throw IllegalStateException("Không ghi được vào vị trí đã chọn")
    }

    /** Tạo file tạm trong cache để chia sẻ. */
    suspend fun shareableUri(img: EncodedImage): Uri = withContext(ImageDispatchers.io) {
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        dir.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 3_600_000 }?.forEach { it.delete() }
        val f = File(dir, img.fileName)
        f.writeBytes(img.bytes)
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
    }

    private fun sanitize(s: String): String =
        s.substringBeforeLast('.').replace(Regex("[^A-Za-z0-9_-]+"), "_").trim('_').ifBlank { "VIGO" }.take(40)

    private fun timestamp(): String = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
}
