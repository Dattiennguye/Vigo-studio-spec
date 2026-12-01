package com.vigo.photostudio

import android.graphics.Color
import androidx.exifinterface.media.ExifInterface
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vigo.photostudio.core.export.DpiMetadata
import com.vigo.photostudio.core.export.EncodeOptions
import com.vigo.photostudio.core.export.ExportFormat
import com.vigo.photostudio.core.image.BackgroundFill
import com.vigo.photostudio.core.image.PrintLayoutEngine
import com.vigo.photostudio.domain.models.FrameTransform
import com.vigo.photostudio.domain.models.PhysicalSize
import com.vigo.photostudio.domain.usecases.RenderIdPhotoUseCase
import com.vigo.photostudio.domain.usecases.RenderPrintSheetUseCase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs
import kotlin.math.max

/** Kiểm thử engine trên thiết bị thật / máy ảo (BitmapFactory, MediaStore, ML Kit thật). */
@RunWith(AndroidJUnit4::class)
class DeviceEngineTest {

    @Test
    fun decode_appliesExifOrientation() = runBlocking {
        val uri = TestImages.jpegUri(targetContext, "exif90.jpg", 800, 600, ExifInterface.ORIENTATION_ROTATE_90)
        val d = app.bitmapLoader().decode(uri)
        assertEquals("ảnh xoay 90° phải đổi chiều", 600, d.bitmap.width)
        assertEquals(800, d.bitmap.height)
        assertEquals(600, d.originalWidth)
    }

    @Test
    fun decode_previewIsDownscaled() = runBlocking {
        val uri = TestImages.jpegUri(targetContext, "big.jpg", 3000, 4000)
        val d = app.bitmapLoader().decode(uri, 500)
        assertTrue("cạnh dài ${max(d.bitmap.width, d.bitmap.height)}", max(d.bitmap.width, d.bitmap.height) <= 500)
        assertEquals(3000, d.originalWidth)
    }

    @Test
    fun export_jpgAndPng_writeDpiAndSaveToGallery() = runBlocking {
        val bmp = TestImages.portraitBitmap(354, 472)
        val engine = app.exportEngine()
        val resolver = targetContext.contentResolver

        val jpg = engine.encode(bmp, EncodeOptions(ExportFormat.JPG, 95, 300), "test_dpi")
        val jUri = engine.saveToGallery(jpg)
        val jBytes = resolver.openInputStream(jUri)!!.use { it.readBytes() }
        assertEquals(300, DpiMetadata.readJpegDpi(jBytes))
        resolver.delete(jUri, null, null)

        val png = engine.encode(bmp, EncodeOptions(ExportFormat.PNG, 100, 600), "test_dpi")
        val pUri = engine.saveToGallery(png)
        val pBytes = resolver.openInputStream(pUri)!!.use { it.readBytes() }
        assertEquals(600, DpiMetadata.readPngDpi(pBytes))
        resolver.delete(pUri, null, null)
        Unit
    }

    @Test
    fun segmentation_runsOfflineAndReturnsMask() = runBlocking {
        val r = app.segmentation().segment(TestImages.portraitBitmap(900, 1200))
        assertTrue("tách nền lỗi: ${r.exceptionOrNull()?.message}", r.isSuccess)
        val m = r.getOrThrow()
        assertTrue(m.width > 0 && m.height > 0)
        assertTrue("mặt nạ phải nằm trong 0..1", m.data.all { it in 0f..1f })
    }

    @Test
    fun idPhoto_hasExactAspectAndNoUpscale() = runBlocking {
        val src = TestImages.portraitBitmap(1200, 1600)
        val size = PhysicalSize.cm(3.0, 4.0)
        val out = RenderIdPhotoUseCase()(src, FrameTransform(), size, null, BackgroundFill(Color.WHITE))
        assertTrue("tỷ lệ ${out.width}x${out.height}", abs(out.width * 4 - out.height * 3) <= 4)
        assertTrue("không được phóng to quá nguồn", out.width <= src.width)
    }

    @Test
    fun printSheet_a4At300dpi_hasExactPixels() = runBlocking {
        val layout = PrintLayoutEngine.compute(PhysicalSize(210.0, 297.0), PhysicalSize.cm(3.0, 4.0), 5.0, 2.0)
        val img = TestImages.portraitBitmap(354, 472)
        val r = RenderPrintSheetUseCase()(layout, 300, List(layout.capacity) { img })
        assertTrue(r is RenderPrintSheetUseCase.Outcome.Ok)
        val b = (r as RenderPrintSheetUseCase.Outcome.Ok).bitmap
        assertEquals(2480, b.width)
        assertEquals(3508, b.height)
    }
}
