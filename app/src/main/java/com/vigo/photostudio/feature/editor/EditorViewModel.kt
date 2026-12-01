package com.vigo.photostudio.feature.editor

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vigo.photostudio.core.common.HistoryStack
import com.vigo.photostudio.data.repository.Workspace
import com.vigo.photostudio.domain.models.AdjustTool
import com.vigo.photostudio.domain.models.Adjustments
import com.vigo.photostudio.domain.models.SharpenLevel
import com.vigo.photostudio.domain.usecases.RenderAdjustmentsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.vigo.photostudio.core.image.BitmapUtils
import com.vigo.photostudio.core.utils.ImageDispatchers
import javax.inject.Inject

data class EditorUiState(
    val source: Bitmap? = null,
    val rendered: Bitmap? = null,
    val adjustments: Adjustments = Adjustments(),
    val tool: AdjustTool = AdjustTool.BRIGHTNESS,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val comparing: Boolean = false,
    val rendering: Boolean = false,
    val busy: String? = null,
    val error: String? = null,
)

@OptIn(FlowPreview::class)
@HiltViewModel
class EditorViewModel @Inject constructor(
    private val workspace: Workspace,
    private val render: RenderAdjustmentsUseCase,
) : ViewModel() {
    private val _state = MutableStateFlow(EditorUiState())
    /** Ảnh nguồn của module — giữ riêng để lần Lưu thứ hai không render chồng lên kết quả cũ. */
    private var sourceImage: com.vigo.photostudio.domain.models.WorkImage? = null
    val state: StateFlow<EditorUiState> = _state.asStateFlow()
    private val history = HistoryStack(Adjustments())
    private val _done = MutableStateFlow(false)
    val done: StateFlow<Boolean> = _done.asStateFlow()

    init {
        workspace.current.value?.let { load() }
        // Preview render trên ảnh giảm kích thước; luôn bỏ lần render cũ khi có thay đổi mới.
        viewModelScope.launch {
            _state.map { it.source to it.adjustments }
                .distinctUntilChanged()
                .debounce(40)
                .collectLatest { (src, adj) ->
                    if (src == null) return@collectLatest
                    _state.update { it.copy(rendering = true) }
                    val out = runCatching { render(src, adj) }.getOrNull()
                    _state.update { it.copy(rendered = out ?: it.rendered, rendering = false) }
                }
        }
    }

    fun pick(uri: Uri) {
        workspace.setSource(uri)
        history.reset(Adjustments())
        _state.update { it.copy(adjustments = Adjustments(), rendered = null) }
        load()
        syncHistory()
    }

    private fun load() {
        val img = workspace.current.value ?: return
        sourceImage = img
        viewModelScope.launch {
            _state.update { it.copy(busy = "Đang mở ảnh…") }
            runCatching { workspace.loadPreview(img) }
                .onSuccess { d ->
                    // Xem trước trực tiếp ở ~1.3 MP để thanh trượt mượt; ảnh xuất vẫn render từ ảnh đầy đủ.
                    val live = withContext(ImageDispatchers.compute) { BitmapUtils.fitLongEdge(d.bitmap, 1280) }
                    _state.update { it.copy(source = live, busy = null) }
                }
                .onFailure { e -> _state.update { it.copy(busy = null, error = e.message) } }
        }
    }

    fun selectTool(t: AdjustTool) = _state.update { it.copy(tool = t) }

    /** Thay đổi liên tục khi kéo — chưa ghi lịch sử. */
    fun setValue(tool: AdjustTool, v: Float) = _state.update { it.copy(adjustments = tool.set(it.adjustments, v)) }

    /** Thả tay khỏi thanh trượt → ghi một bước Undo. */
    fun commit() {
        history.push(_state.value.adjustments)
        syncHistory()
    }

    private fun apply(a: Adjustments) {
        _state.update { it.copy(adjustments = a) }
        commit()
    }

    fun resetTool(tool: AdjustTool) = apply(tool.set(_state.value.adjustments, 0f))
    fun resetAll() = apply(Adjustments())
    fun setSharpenLevel(l: SharpenLevel) = apply(_state.value.adjustments.copy(sharpenLevel = l))
    fun toggleGrayscale() = apply(_state.value.adjustments.let { it.copy(grayscale = !it.grayscale) })
    fun rotate() = apply(_state.value.adjustments.let { it.copy(rotation90 = (it.rotation90 + 1) % 4) })
    fun flip() = apply(_state.value.adjustments.let { it.copy(flipHorizontal = !it.flipHorizontal) })

    fun undo() {
        _state.update { it.copy(adjustments = history.undo()) }
        syncHistory()
    }

    fun redo() {
        _state.update { it.copy(adjustments = history.redo()) }
        syncHistory()
    }

    private fun syncHistory() = _state.update { it.copy(canUndo = history.canUndo, canRedo = history.canRedo) }

    fun setComparing(c: Boolean) = _state.update { it.copy(comparing = c) }
    fun dismissError() = _state.update { it.copy(error = null) }
    fun consumeDone() { _done.value = false }

    /** Xuất: render lại từ ảnh nguồn độ phân giải đầy đủ với toàn bộ thông số. */
    fun finish() {
        if (_state.value.busy != null) return
        val img = sourceImage ?: return
        val adj = _state.value.adjustments
        viewModelScope.launch {
            _state.update { it.copy(busy = "Đang render độ phân giải đầy đủ…") }
            runCatching {
                val full = workspace.loadFull(img)
                render(full.bitmap, adj)
            }.onSuccess { out ->
                workspace.setResult(out, img.displayName + "_edit", "Đã chỉnh màu", img.physicalSize, img.hasAlpha)
                _state.update { it.copy(busy = null) }
                _done.value = true
            }.onFailure { e ->
                _state.update { it.copy(busy = null, error = if (e is OutOfMemoryError) "Không đủ bộ nhớ cho ảnh này." else e.message) }
            }
        }
    }
}
