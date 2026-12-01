package com.vigo.photostudio.feature.background

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vigo.photostudio.core.common.HistoryStack
import com.vigo.photostudio.core.image.BackgroundFill
import com.vigo.photostudio.core.image.BrushMode
import com.vigo.photostudio.core.image.BrushStroke
import com.vigo.photostudio.core.image.Mask
import com.vigo.photostudio.core.image.MaskOps
import com.vigo.photostudio.core.image.MaskRefine
import com.vigo.photostudio.core.utils.ImageDispatchers
import com.vigo.photostudio.data.repository.Workspace
import com.vigo.photostudio.domain.models.BackgroundChoice
import com.vigo.photostudio.domain.models.BackgroundColors
import com.vigo.photostudio.domain.usecases.LoadImageUseCase
import com.vigo.photostudio.domain.usecases.RenderBackgroundUseCase
import com.vigo.photostudio.domain.usecases.SegmentPersonUseCase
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
import javax.inject.Inject
import kotlin.math.max

/** Trạng thái chỉnh sửa có thể hoàn tác (không chứa Bitmap). */
data class BgEdit(
    val refine: MaskRefine = MaskRefine(),
    val strokes: List<BrushStroke> = emptyList(),
    val background: BackgroundChoice = BackgroundChoice.Solid(BackgroundColors.WHITE),
)

enum class BrushTool { NONE, ERASE, RESTORE }

data class BackgroundUiState(
    val source: Bitmap? = null,
    val rawMask: Mask? = null,
    val edit: BgEdit = BgEdit(),
    val bgImagePreview: Bitmap? = null,
    val composite: Bitmap? = null,
    /** Thông số mà [composite] đang thể hiện — khác [edit] nghĩa là đang dựng lại. */
    val compositeFor: BgEdit? = null,
    val brush: BrushTool = BrushTool.NONE,
    val brushSize: Float = 0.04f,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val busy: String? = null,
    val error: String? = null,
    val modelFailed: Boolean = false,
)

@OptIn(FlowPreview::class)
@HiltViewModel
class BackgroundViewModel @Inject constructor(
    private val workspace: Workspace,
    private val segment: SegmentPersonUseCase,
    private val render: RenderBackgroundUseCase,
    private val loadImage: LoadImageUseCase,
) : ViewModel() {
    private val _state = MutableStateFlow(BackgroundUiState())
    /** Ảnh nguồn của module — giữ riêng để lần Lưu thứ hai không render chồng lên kết quả cũ. */
    private var sourceImage: com.vigo.photostudio.domain.models.WorkImage? = null
    val state: StateFlow<BackgroundUiState> = _state.asStateFlow()
    private val history = HistoryStack(BgEdit())
    private var bgImageUri: Uri? = null
    private val _done = MutableStateFlow(false)
    val done: StateFlow<Boolean> = _done.asStateFlow()

    init {
        workspace.current.value?.let { load() }
        viewModelScope.launch {
            _state.map { Triple(it.rawMask, it.edit, it.bgImagePreview) }
                .distinctUntilChanged()
                .debounce(30)
                .collectLatest { (raw, edit, bgImg) ->
                    val src = _state.value.source ?: return@collectLatest
                    if (raw == null) return@collectLatest
                    val mask = buildMask(raw, edit)
                    val out = runCatching { render(src, mask, fillFor(edit.background, bgImg)) }.getOrNull()
                    _state.update { if (out != null) it.copy(composite = out, compositeFor = edit) else it }
                }
        }
    }

    private suspend fun buildMask(raw: Mask, edit: BgEdit): Mask = withContext(ImageDispatchers.compute) {
        val m = MaskOps.refine(raw, edit.refine)
        MaskOps.applyStrokes(m, edit.strokes)
        m
    }

    private fun fillFor(choice: BackgroundChoice, bgImage: Bitmap?): BackgroundFill = when (choice) {
        is BackgroundChoice.Solid -> BackgroundFill(color = choice.argb)
        is BackgroundChoice.Image -> BackgroundFill(image = bgImage, color = if (bgImage == null) BackgroundColors.WHITE else null)
        BackgroundChoice.Transparent -> BackgroundFill()
        BackgroundChoice.Original -> BackgroundFill()
    }

    fun pick(uri: Uri) {
        workspace.setSource(uri)
        history.reset(BgEdit())
        _state.update { BackgroundUiState() }
        load()
    }

    private fun load() {
        val img = workspace.current.value ?: return
        sourceImage = img
        viewModelScope.launch {
            _state.update { it.copy(busy = "Đang mở ảnh…") }
            val decoded = runCatching { workspace.loadPreview(img) }.getOrElse { e ->
                _state.update { it.copy(busy = null, error = e.message) }
                return@launch
            }
            // Xem trước ở ~1 MP cho mượt; ảnh xuất vẫn render từ ảnh đầy đủ
            val live = withContext(ImageDispatchers.compute) { com.vigo.photostudio.core.image.BitmapUtils.fitLongEdge(decoded.bitmap, 1080) }
            _state.update { it.copy(source = live, busy = "Đang tách người khỏi nền (offline)…") }
            segment(live)
                .onSuccess { m -> _state.update { it.copy(rawMask = m, busy = null) } }
                .onFailure { e -> _state.update { it.copy(busy = null, error = e.message, modelFailed = true) } }
        }
    }

    private fun applyEdit(e: BgEdit) {
        history.push(e)
        _state.update { it.copy(edit = e, canUndo = history.canUndo, canRedo = history.canRedo) }
    }

    /** Thay đổi thanh trượt liên tục (chưa ghi lịch sử). */
    fun previewRefine(r: MaskRefine) = _state.update { it.copy(edit = it.edit.copy(refine = r)) }
    fun commitRefine() = applyEdit(_state.value.edit)

    fun setBackground(c: BackgroundChoice) {
        if (c is BackgroundChoice.Image) {
            bgImageUri = c.uri
            viewModelScope.launch {
                val p = runCatching { loadImage(c.uri, 1800).bitmap }.getOrNull()
                if (p == null) {
                    _state.update { it.copy(error = "Không mở được ảnh nền") }
                    return@launch
                }
                _state.update { it.copy(bgImagePreview = p) }
                applyEdit(_state.value.edit.copy(background = c))
            }
        } else {
            applyEdit(_state.value.edit.copy(background = c))
        }
    }

    fun setBrush(b: BrushTool) = _state.update { it.copy(brush = b) }
    fun setBrushSize(v: Float) = _state.update { it.copy(brushSize = v) }

    fun addStroke(points: List<Pair<Float, Float>>) {
        val s = _state.value
        val mode = when (s.brush) {
            BrushTool.ERASE -> BrushMode.ERASE
            BrushTool.RESTORE -> BrushMode.RESTORE
            BrushTool.NONE -> return
        }
        if (points.isEmpty()) return
        applyEdit(s.edit.copy(strokes = s.edit.strokes + BrushStroke(mode, s.brushSize, 0.55f, points)))
    }

    fun undo() {
        val e = history.undo()
        _state.update { it.copy(edit = e, canUndo = history.canUndo, canRedo = history.canRedo) }
    }

    fun redo() {
        val e = history.redo()
        _state.update { it.copy(edit = e, canUndo = history.canUndo, canRedo = history.canRedo) }
    }

    fun clearStrokes() = applyEdit(_state.value.edit.copy(strokes = emptyList()))
    fun dismissError() = _state.update { it.copy(error = null) }
    fun consumeDone() { _done.value = false }

    fun finish() {
        if (_state.value.busy != null) return
        val img = sourceImage ?: return
        val s = _state.value
        val raw = s.rawMask ?: return
        viewModelScope.launch {
            _state.update { it.copy(busy = "Đang render độ phân giải đầy đủ…") }
            runCatching {
                val full = workspace.loadFull(img).bitmap
                val mask = buildMask(raw, s.edit)
                val bgFull = (s.edit.background as? BackgroundChoice.Image)?.let {
                    loadImage(it.uri, max(full.width, full.height)).bitmap
                }
                render(full, mask, fillFor(s.edit.background, bgFull))
            }.onSuccess { out ->
                val transparent = s.edit.background is BackgroundChoice.Transparent
                workspace.setResult(out, img.displayName + "_nen", "Đã thay nền", img.physicalSize, hasAlpha = transparent)
                _state.update { it.copy(busy = null) }
                _done.value = true
            }.onFailure { e ->
                _state.update { it.copy(busy = null, error = if (e is OutOfMemoryError) "Không đủ bộ nhớ cho ảnh này." else e.message) }
            }
        }
    }
}
