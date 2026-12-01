package com.vigo.photostudio.core.export

import java.io.ByteArrayOutputStream
import java.util.zip.CRC32
import kotlin.math.roundToLong

/**
 * Ghi metadata DPI vào file đã nén. Chỉ thay đổi thông tin mật độ — KHÔNG thay đổi pixel,
 * không làm tăng chi tiết ảnh.
 *  - JPEG: sửa trường mật độ trong APP0 JFIF (hoặc chèn APP0 nếu chưa có).
 *  - PNG: chèn/thay chunk pHYs (pixel trên mét).
 *  - WebP: không có trường DPI chuẩn → trả lại nguyên vẹn.
 */
object DpiMetadata {

    fun writeJpegDpi(jpeg: ByteArray, dpi: Int): ByteArray {
        require(jpeg.size > 4 && jpeg[0] == 0xFF.toByte() && jpeg[1] == 0xD8.toByte()) { "Không phải JPEG" }
        val d = dpi.coerceIn(1, 65535)
        val hasJfif = jpeg.size > 18 &&
            jpeg[2] == 0xFF.toByte() && jpeg[3] == 0xE0.toByte() &&
            jpeg[6] == 'J'.code.toByte() && jpeg[7] == 'F'.code.toByte() &&
            jpeg[8] == 'I'.code.toByte() && jpeg[9] == 'F'.code.toByte() && jpeg[10] == 0.toByte()
        if (hasJfif) {
            val out = jpeg.copyOf()
            out[13] = 1 // đơn vị: điểm/inch
            out[14] = (d shr 8).toByte(); out[15] = d.toByte()
            out[16] = (d shr 8).toByte(); out[17] = d.toByte()
            return out
        }
        val app0 = byteArrayOf(
            0xFF.toByte(), 0xE0.toByte(), 0x00, 0x10,
            'J'.code.toByte(), 'F'.code.toByte(), 'I'.code.toByte(), 'F'.code.toByte(), 0x00,
            0x01, 0x01, 0x01,
            (d shr 8).toByte(), d.toByte(), (d shr 8).toByte(), d.toByte(),
            0x00, 0x00,
        )
        val bos = ByteArrayOutputStream(jpeg.size + app0.size)
        bos.write(jpeg, 0, 2)
        bos.write(app0)
        bos.write(jpeg, 2, jpeg.size - 2)
        return bos.toByteArray()
    }

    fun readJpegDpi(jpeg: ByteArray): Int? {
        if (jpeg.size < 18 || jpeg[3] != 0xE0.toByte() || jpeg[6] != 'J'.code.toByte()) return null
        if (jpeg[13].toInt() != 1) return null
        return ((jpeg[14].toInt() and 0xFF) shl 8) or (jpeg[15].toInt() and 0xFF)
    }

    private val PNG_SIG = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)

    fun writePngDpi(png: ByteArray, dpi: Int): ByteArray {
        require(png.size > 33 && png.copyOfRange(0, 8).contentEquals(PNG_SIG)) { "Không phải PNG" }
        val ppm = (dpi / 0.0254).roundToLong().toInt()
        val data = ByteArray(9).also {
            putInt(it, 0, ppm); putInt(it, 4, ppm); it[8] = 1 // đơn vị: mét
        }
        val chunk = makeChunk("pHYs", data)
        val bos = ByteArrayOutputStream(png.size + chunk.size)
        bos.write(png, 0, 8)
        var pos = 8
        var inserted = false
        while (pos + 8 <= png.size) {
            val len = getInt(png, pos)
            val type = String(png, pos + 4, 4, Charsets.US_ASCII)
            val total = 12 + len
            if (type == "pHYs") { pos += total; continue } // bỏ chunk cũ
            bos.write(png, pos, total)
            pos += total
            if (type == "IHDR" && !inserted) { bos.write(chunk); inserted = true }
        }
        return bos.toByteArray()
    }

    fun readPngDpi(png: ByteArray): Int? {
        var pos = 8
        while (pos + 8 <= png.size) {
            val len = getInt(png, pos)
            val type = String(png, pos + 4, 4, Charsets.US_ASCII)
            if (type == "pHYs" && png[pos + 16].toInt() == 1) {
                return (getInt(png, pos + 8) * 0.0254).let { Math.round(it).toInt() }
            }
            pos += 12 + len
        }
        return null
    }

    private fun makeChunk(type: String, data: ByteArray): ByteArray {
        val typeBytes = type.toByteArray(Charsets.US_ASCII)
        val out = ByteArray(12 + data.size)
        putInt(out, 0, data.size)
        System.arraycopy(typeBytes, 0, out, 4, 4)
        System.arraycopy(data, 0, out, 8, data.size)
        val crc = CRC32().apply { update(typeBytes); update(data) }.value
        putInt(out, 8 + data.size, crc.toInt())
        return out
    }

    private fun putInt(b: ByteArray, off: Int, v: Int) {
        b[off] = (v ushr 24).toByte(); b[off + 1] = (v ushr 16).toByte()
        b[off + 2] = (v ushr 8).toByte(); b[off + 3] = v.toByte()
    }

    private fun getInt(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0xFF) shl 24) or ((b[off + 1].toInt() and 0xFF) shl 16) or
            ((b[off + 2].toInt() and 0xFF) shl 8) or (b[off + 3].toInt() and 0xFF)
}
