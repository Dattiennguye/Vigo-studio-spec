package com.vigo.photostudio

import com.vigo.photostudio.core.common.HistoryStack
import com.vigo.photostudio.core.common.SizeMath
import com.vigo.photostudio.core.export.DpiMetadata
import com.vigo.photostudio.core.image.ColorEngine
import com.vigo.photostudio.core.image.Mask
import com.vigo.photostudio.core.image.MaskOps
import com.vigo.photostudio.core.image.PrintLayoutEngine
import com.vigo.photostudio.core.image.SpatialFilters
import com.vigo.photostudio.domain.models.Adjustments
import com.vigo.photostudio.domain.models.LengthUnit
import com.vigo.photostudio.domain.models.PhysicalSize
import com.vigo.photostudio.domain.models.SharpenLevel
import com.vigo.photostudio.domain.models.SizeCatalog
import com.vigo.photostudio.domain.models.ratioLabel
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.zip.CRC32

class SizeMathTest {
    @Test fun idPhoto3x4_matchesSpecTable() {
        val s = PhysicalSize.cm(3.0, 4.0)
        assertEquals(177 to 236, SizeMath.toPixels(s, 150).let { it.width to it.height })
        assertEquals(354 to 472, SizeMath.toPixels(s, 300).let { it.width to it.height })
        assertEquals(709 to 945, SizeMath.toPixels(s, 600).let { it.width to it.height })
        assertEquals(1417 to 1890, SizeMath.toPixels(s, 1200).let { it.width to it.height })
    }

    @Test fun cmFormula() {
        assertEquals(354, SizeMath.cmToPx(3.0, 300))
        assertEquals(1181, SizeMath.cmToPx(10.0, 300))
    }

    @Test fun unitRoundTrip() {
        for (u in LengthUnit.values()) {
            val mm = SizeMath.toMm(12.5, u, 300)
            assertEquals(12.5, SizeMath.fromMm(mm, u, 300), 1e-9)
        }
        assertEquals(25.4, SizeMath.toMm(300.0, LengthUnit.PX, 300), 1e-9)
    }

    @Test fun validation() {
        assertTrue(SizeMath.validateCustom(3.5, 4.5, LengthUnit.CM, 300) is SizeMath.Validation.Ok)
        assertTrue(SizeMath.validateCustom(0.0, 4.5, LengthUnit.CM, 300) is SizeMath.Validation.Error)
        assertTrue(SizeMath.validateCustom(3.0, 4.0, LengthUnit.CM, 10) is SizeMath.Validation.Error)
        assertTrue(SizeMath.validateCustom(90.0, 90.0, LengthUnit.CM, 1200) is SizeMath.Validation.Error)
        assertTrue(SizeMath.validateCustom(null, 4.0, LengthUnit.CM, 300) is SizeMath.Validation.Error)
    }

    @Test fun ratios() {
        assertEquals("3:4", ratioLabel(30.0, 40.0))
        assertEquals("13:18", ratioLabel(130.0, 180.0))
        assertEquals("5:7", ratioLabel(150.0, 210.0))
        val labels = SizeCatalog.photoPresets.associate { it.id to it.ratioLabel }
        assertEquals("2:3", labels["4x6"])
        assertEquals("1:1", labels["5x5"])
    }

    @Test fun resolutionWarning() {
        assertEquals(SizeMath.Quality.GOOD, SizeMath.resolutionQuality(1000, 900))
        assertEquals(SizeMath.Quality.LOW, SizeMath.resolutionQuality(300, 945))
    }
}

class PrintLayoutTest {
    private val a4 = PhysicalSize(210.0, 297.0)
    private val photo3x4 = PhysicalSize(30.0, 40.0)

    @Test fun formulaOneDirection() {
        // (210 − 10 + 2)/(30 + 2) = 6.3 → 6 ; (297 − 10 + 2)/(40 + 2) = 6.88 → 6
        assertEquals(6, PrintLayoutEngine.countAlong(210.0, 5.0, 2.0, 30.0))
        assertEquals(6, PrintLayoutEngine.countAlong(297.0, 5.0, 2.0, 40.0))
    }

    @Test fun a4_3x4_is36_andValid() {
        val l = PrintLayoutEngine.compute(a4, photo3x4, 5.0, 2.0)
        assertEquals(36, l.capacity)
        assertTrue(PrintLayoutEngine.isValid(l, 5.0))
        // Ô giữ nguyên kích thước ảnh đã chọn
        l.slots.forEach {
            val w = if (it.rotated) 40.0 else 30.0
            assertEquals(w, it.widthMm, 1e-9)
        }
    }

    @Test fun rotationChosenWhenItFitsMore() {
        // Giấy 10×15, ảnh 4×6, lề 3, khoảng cách 2:
        // gốc: ⌊(100−6+2)/42⌋=2 × ⌊(150−6+2)/62⌋=2 → 4 ; xoay: ⌊96/62⌋=1 × ⌊146/42⌋=3 → 3
        val l = PrintLayoutEngine.compute(PhysicalSize(100.0, 150.0), PhysicalSize(40.0, 60.0), 3.0, 2.0)
        assertEquals(4, l.capacity)
        assertFalse(l.rotated)
        // Ảnh 6×4 trên giấy 10×15: xoay sẽ cho nhiều hơn
        val l2 = PrintLayoutEngine.compute(PhysicalSize(100.0, 150.0), PhysicalSize(60.0, 40.0), 3.0, 2.0)
        assertTrue(l2.rotated)
        assertEquals(4, l2.capacity)
        assertTrue(PrintLayoutEngine.isValid(l2, 3.0))
    }

    @Test fun photoLargerThanPaper_givesZero() {
        val l = PrintLayoutEngine.compute(PhysicalSize(100.0, 150.0), PhysicalSize(200.0, 300.0), 0.0, 0.0)
        assertEquals(0, l.capacity)
    }

    @Test fun exactFitWithoutMargin() {
        val l = PrintLayoutEngine.compute(PhysicalSize(100.0, 150.0), PhysicalSize(50.0, 50.0), 0.0, 0.0)
        assertEquals(6, l.capacity)
        assertTrue(PrintLayoutEngine.isValid(l, 0.0))
    }
}

class HistoryStackTest {
    @Test fun undoRedo() {
        val h = HistoryStack(0)
        h.push(1); h.push(2); h.push(2)
        assertEquals(1, h.undo())
        assertEquals(0, h.undo())
        assertFalse(h.canUndo)
        assertEquals(1, h.redo())
        h.push(5)
        assertFalse(h.canRedo)
        assertEquals(5, h.current)
    }
}

class ColorEngineTest {
    private fun gray(v: Int) = (0xFF shl 24) or (v shl 16) or (v shl 8) or v

    @Test fun identityIsLossless() {
        val src = IntArray(64) { i -> (0xFF shl 24) or ((i * 3) shl 16) or ((255 - i * 2) shl 8) or (i * 4) }
        val out = ColorEngine.apply(src, 8, 8, Adjustments())
        assertArrayEquals(src, out)
    }

    @Test fun brightnessRaisesMidtonesWithoutClipping() {
        val src = intArrayOf(gray(0), gray(128), gray(255))
        val out = ColorEngine.apply(src, 3, 1, Adjustments(brightness = 50f))
        assertEquals(0, out[0] and 0xFF)
        assertTrue((out[1] and 0xFF) > 128)
        assertEquals(255, out[2] and 0xFF)
    }

    @Test fun alphaPreserved() {
        val src = intArrayOf((0x40 shl 24) or 0x336699)
        val out = ColorEngine.apply(src, 1, 1, Adjustments(contrast = 40f, saturation = 30f))
        assertEquals(0x40, out[0] ushr 24)
    }

    @Test fun grayscaleHasEqualChannels() {
        val src = intArrayOf((0xFF shl 24) or 0xC83214)
        val c = ColorEngine.apply(src, 1, 1, Adjustments(grayscale = true))[0]
        assertEquals((c shr 16) and 0xFF, (c shr 8) and 0xFF)
        assertEquals((c shr 8) and 0xFF, c and 0xFF)
    }

    @Test fun sharpenDoesNotTouchFlatAreas() {
        val src = IntArray(400) { gray(120) }
        val out = src.copyOf()
        SpatialFilters.sharpen(out, 20, 20, 100f, SharpenLevel.STRONG)
        assertArrayEquals(src, out)
    }

    @Test fun sharpenHaloIsLimited() {
        val w = 40
        val src = IntArray(w * 10) { i -> if (i % w < w / 2) gray(60) else gray(190) }
        val out = src.copyOf()
        SpatialFilters.sharpen(out, w, 10, 100f, SharpenLevel.STRONG)
        for (i in src.indices) {
            val d = kotlin.math.abs((out[i] and 0xFF) - (src[i] and 0xFF))
            assertTrue("halo $d", d <= 34)
        }
    }

    @Test fun boxBlurKeepsConstant() {
        val src = IntArray(100) { 77 }
        assertArrayEquals(src, SpatialFilters.boxBlur(src, 10, 10, 3))
    }
}

class MaskAndMetadataTest {
    @Test fun compositeTransparentAndColor() {
        val fg = intArrayOf((0xFF shl 24) or 0xFF0000, (0xFF shl 24) or 0xFF0000)
        val mask = Mask(2, 1, floatArrayOf(1f, 0f))
        val t = MaskOps.composite(fg, 2, 1, mask, null)
        assertEquals(0xFF, t[0] ushr 24)
        assertEquals(0, t[1] ushr 24)
        val white = intArrayOf(-1, -1)
        val c = MaskOps.composite(fg, 2, 1, mask, white)
        assertEquals(0xFFFF0000.toInt(), c[0])
        assertEquals(-1, c[1])
    }

    @Test fun jpegDpiPatch() {
        val fake = byteArrayOf(
            0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0x00, 0x10,
            'J'.code.toByte(), 'F'.code.toByte(), 'I'.code.toByte(), 'F'.code.toByte(), 0x00,
            0x01, 0x01, 0x00, 0x00, 0x01, 0x00, 0x01, 0x00, 0x00, 0xFF.toByte(), 0xD9.toByte(),
        )
        val out = DpiMetadata.writeJpegDpi(fake, 300)
        assertEquals(fake.size, out.size)
        assertEquals(300, DpiMetadata.readJpegDpi(out))
    }

    @Test fun pngDpiChunk() {
        // PNG tối giản: chữ ký + IHDR + IEND (CRC không cần đúng cho IHDR giả này)
        fun chunk(type: String, data: ByteArray): ByteArray {
            val t = type.toByteArray()
            val crc = CRC32().apply { update(t); update(data) }.value.toInt()
            return byteArrayOf(0, 0, 0, data.size.toByte()) + t + data +
                byteArrayOf((crc ushr 24).toByte(), (crc ushr 16).toByte(), (crc ushr 8).toByte(), crc.toByte())
        }
        val sig = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        val png = sig + chunk("IHDR", ByteArray(13)) + chunk("IEND", ByteArray(0))
        val out = DpiMetadata.writePngDpi(png, 300)
        assertEquals(png.size + 21, out.size)
        assertEquals(300, DpiMetadata.readPngDpi(out))
        // Ghi lần hai thay thế, không nhân đôi chunk
        assertEquals(out.size, DpiMetadata.writePngDpi(out, 600).size)
    }
}
