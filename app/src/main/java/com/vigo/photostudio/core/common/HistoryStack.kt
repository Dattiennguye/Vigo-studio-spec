package com.vigo.photostudio.core.common

/**
 * Ngăn xếp Undo/Redo cho trạng thái bất biến (non-destructive editing):
 * chỉ lưu thông số chỉnh sửa, không lưu Bitmap.
 */
class HistoryStack<T>(initial: T, private val limit: Int = 100) {
    private val undo = ArrayDeque<T>()
    private val redo = ArrayDeque<T>()

    var current: T = initial
        private set

    val canUndo: Boolean get() = undo.isNotEmpty()
    val canRedo: Boolean get() = redo.isNotEmpty()

    /** Ghi nhận trạng thái mới. Bỏ qua nếu không đổi. */
    fun push(state: T) {
        if (state == current) return
        undo.addLast(current)
        if (undo.size > limit) undo.removeFirst()
        redo.clear()
        current = state
    }

    fun undo(): T {
        if (undo.isEmpty()) return current
        redo.addLast(current)
        current = undo.removeLast()
        return current
    }

    fun redo(): T {
        if (redo.isEmpty()) return current
        undo.addLast(current)
        current = redo.removeLast()
        return current
    }

    fun reset(state: T) {
        undo.clear(); redo.clear(); current = state
    }
}
