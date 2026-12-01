package com.vigo.photostudio

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import androidx.test.platform.app.InstrumentationRegistry
import com.vigo.photostudio.di.AppEntryPoint
import dagger.hilt.android.EntryPointAccessors
import java.io.File

/** Ảnh chân dung tổng hợp dùng cho kiểm thử (không phụ thuộc thư viện ảnh của máy). */
object TestImages {
    fun portraitBitmap(w: Int = 1200, h: Int = 1600): Bitmap {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawColor(Color.rgb(170, 200, 225))
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        // Vai / thân
        p.color = Color.rgb(40, 60, 95)
        c.drawRoundRect(RectF(w * 0.15f, h * 0.62f, w * 0.85f, h * 1.1f), w * 0.2f, w * 0.2f, p)
        // Cổ
        p.color = Color.rgb(222, 180, 150)
        c.drawRect(w * 0.44f, h * 0.48f, w * 0.56f, h * 0.66f, p)
        // Mặt
        c.drawOval(RectF(w * 0.33f, h * 0.22f, w * 0.67f, h * 0.55f), p)
        // Tóc
        p.color = Color.rgb(35, 25, 20)
        c.drawArc(RectF(w * 0.31f, h * 0.18f, w * 0.69f, h * 0.45f), 180f, 180f, true, p)
        // Mắt + miệng
        p.color = Color.rgb(30, 30, 30)
        c.drawCircle(w * 0.43f, h * 0.38f, w * 0.018f, p)
        c.drawCircle(w * 0.57f, h * 0.38f, w * 0.018f, p)
        p.color = Color.rgb(170, 80, 80)
        c.drawRect(w * 0.46f, h * 0.47f, w * 0.54f, h * 0.48f, p)
        return b
    }

    /** Ghi JPEG vào cache; tùy chọn gắn EXIF Orientation. */
    fun jpegUri(context: Context, name: String, w: Int = 1200, h: Int = 1600, orientation: Int? = null): Uri {
        val f = File(context.cacheDir, name)
        f.outputStream().use { portraitBitmap(w, h).compress(Bitmap.CompressFormat.JPEG, 92, it) }
        if (orientation != null) {
            ExifInterface(f.absolutePath).apply {
                setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
                saveAttributes()
            }
        }
        return Uri.fromFile(f)
    }
}

val targetContext: Context get() = InstrumentationRegistry.getInstrumentation().targetContext

val app: AppEntryPoint
    get() = EntryPointAccessors.fromApplication(targetContext.applicationContext, AppEntryPoint::class.java)

/**
 * Chụp màn hình thật của thiết bị và lưu vào Download/vigo-test-screens
 * (MediaStore — file vẫn còn sau khi gỡ app test để CI kéo về).
 */
object Shots {
    fun take(name: String) {
        val bmp = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot() ?: return
        val resolver = targetContext.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, "$name.png")
            put(MediaStore.Downloads.MIME_TYPE, "image/png")
            put(MediaStore.Downloads.RELATIVE_PATH, "Download/vigo-test-screens")
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return
        resolver.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
