package com.vigo.photostudio.core.image

import com.vigo.photostudio.domain.models.PhysicalSize
import kotlin.math.floor
import kotlin.math.max

/** Một ô ảnh trên trang in, đơn vị mm, gốc tọa độ ở góc trên trái của giấy. */
data class PrintSlot(
    val index: Int,
    val xMm: Double,
    val yMm: Double,
    val widthMm: Double,
    val heightMm: Double,
    val rotated: Boolean,
)

data class PrintLayout(
    val paper: PhysicalSize,
    val photo: PhysicalSize,
    val columns: Int,
    val rows: Int,
    val rotated: Boolean,
    val slots: List<PrintSlot>,
) {
    val capacity: Int get() = columns * rows
}

/**
 * Print Layout Engine.
 *
 * Số ảnh theo một hướng: N = ⌊(W − 2M + G)/(w + G)⌋ × ⌊(H − 2M + G)/(h + G)⌋
 * Tính cả hướng ảnh gốc và ảnh xoay 90°, chọn phương án hợp lệ có nhiều ảnh hơn
 * (bằng nhau thì giữ hướng gốc). Không bao giờ thay đổi kích thước ảnh đã chọn.
 * Lưới được căn giữa trong vùng in để lề hai bên đều nhau.
 */
object PrintLayoutEngine {
    private const val EPS = 1e-6

    fun countAlong(paper: Double, margin: Double, gap: Double, photo: Double): Int {
        if (photo <= 0) return 0
        val usable = paper - 2 * margin
        if (usable + EPS < photo) return 0
        return max(0, floor((usable + gap + EPS) / (photo + gap)).toInt())
    }

    fun gridFor(paper: PhysicalSize, photo: PhysicalSize, margin: Double, gap: Double): Pair<Int, Int> =
        countAlong(paper.widthMm, margin, gap, photo.widthMm) to countAlong(paper.heightMm, margin, gap, photo.heightMm)

    fun compute(
        paper: PhysicalSize,
        photo: PhysicalSize,
        marginMm: Double,
        gapMm: Double,
        allowRotate: Boolean = true,
    ): PrintLayout {
        require(marginMm >= 0 && gapMm >= 0) { "Lề và khoảng cách không được âm" }
        val (c0, r0) = gridFor(paper, photo, marginMm, gapMm)
        var cols = c0
        var rows = r0
        var rotated = false
        if (allowRotate) {
            val (c1, r1) = gridFor(paper, photo.rotated(), marginMm, gapMm)
            if (c1 * r1 > c0 * r0) {
                cols = c1; rows = r1; rotated = true
            }
        }
        val cell = if (rotated) photo.rotated() else photo
        val gridW = if (cols > 0) cols * cell.widthMm + (cols - 1) * gapMm else 0.0
        val gridH = if (rows > 0) rows * cell.heightMm + (rows - 1) * gapMm else 0.0
        val startX = (paper.widthMm - gridW) / 2.0
        val startY = (paper.heightMm - gridH) / 2.0
        val slots = ArrayList<PrintSlot>(cols * rows)
        var i = 0
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                slots += PrintSlot(
                    index = i++,
                    xMm = startX + c * (cell.widthMm + gapMm),
                    yMm = startY + r * (cell.heightMm + gapMm),
                    widthMm = cell.widthMm,
                    heightMm = cell.heightMm,
                    rotated = rotated,
                )
            }
        }
        return PrintLayout(paper, photo, cols, rows, rotated, slots)
    }

    /** Kiểm tra mọi ô nằm trong vùng in (bên trong lề) và không chồng lấn. */
    fun isValid(layout: PrintLayout, marginMm: Double): Boolean {
        val p = layout.paper
        val inside = layout.slots.all {
            it.xMm >= marginMm - EPS && it.yMm >= marginMm - EPS &&
                it.xMm + it.widthMm <= p.widthMm - marginMm + EPS &&
                it.yMm + it.heightMm <= p.heightMm - marginMm + EPS
        }
        if (!inside) return false
        val s = layout.slots
        for (a in s.indices) for (b in a + 1 until s.size) {
            val x = s[a]; val y = s[b]
            val overlap = x.xMm < y.xMm + y.widthMm - EPS && y.xMm < x.xMm + x.widthMm - EPS &&
                x.yMm < y.yMm + y.heightMm - EPS && y.yMm < x.yMm + x.heightMm - EPS
            if (overlap) return false
        }
        return true
    }
}
