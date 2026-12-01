package com.vigo.photostudio.feature.freeedit

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vigo.photostudio.core.common.HistoryStack
import com.vigo.photostudio.core.image.FrameGeometry
import com.vigo.photostudio.core.image.Renderers
import com.vigo.photostudio.data.repository.Workspace
import com.vigo.photostudio.domain.models.FreeEditParams
import com.vigo.photostudio.domain.models.NormRect
import com.vigo.photostudio.domain.models.OverlayLayer
import com.vigo.photostudio.domain.models.PixelSize
import com.vigo.photostudio.domain.usecases.LoadImageUseCase
import com.vigo.photostudio.domain.usecases.RenderFreeEditUseCase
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
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class FreeTab(val label: String) { CROP("Cắt"), ROTATE("Xoay & lật"), RESIZE("Kích thước"), LAYERS("Chèn ảnh"), BACKGROUND("Nền") }

/** Tỷ lệ cắt; null = tự do. */
enum class CropRatio(val label: String, val ratio: Float?) {
    FREE("Tự do", null), R1_1("1:1", 1f), R3_4("3:4", 3f / 4f), R4_3("4:3", 4f / 3f),
    R2_3("2:3", 2f / 3f), R3_2("3:2", 3f / 2f), R9_16("9:16", 9f / 16f), R16_9("16:9", 16f / 9f);

    /** Tỷ lệ tương ứng sau khi xoay 90° (3:4 ↔ 4:3…). */
    fun rotated(): CropRatio = when (this) {
        R3_4 -> R4_3; R4_3 -> R3_4; R2_3 -> R3_2; R3_2 -> R2_3; R9_16 -> R16_9; R16_9 -> R9_16
        else -> this
    }
}

data class FreeEditUiState(
    val source: Bitmap? = null,
    val fullWidth: Int = 0,
    val fullHeight: Int = 0,
    val params: FreeEditParams = FreeEditParams(),
    val canvasPreview: Bitmap? = null,
    val rendered: Bitmap? = null,
    /** Thông số mà [rendered] đang thể hiện. */
    val renderedFor: FreeEditParams? = null,
    val layerPreviews: Map<Long, Bitmap> = emptyMap(),
    val selectedLayer: Long? = null,
    val tab: FreeTab = FreeTab.CROP,
    val ratio: CropRatio = CropRatio.FREE,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val busy: String? = null,
    val error: String? = null,
) {
    /** Kích thước đầu ra tính trên ảnh đầy đủ. */
    val outputSize: PixelSize
        get() = params.outputSize ?: Renderers.freeEditCropSize(fullWidth.coerceAtLeast(1), fullHeight.coerceAtLeast(1), params)
            .let { PixelSize(it.first, it.second) }
}

@OptIn(FlowPreview::class)
@HiltViewModel
class FreeEditViewModel @Inject constructor(
    private val workspace: Workspace,
    private val render: RenderFreeEditUseCase,
    private val loadImage: LoadImageUseCase,
) : ViewModel() {
    private val _state = MutableStateFlow(FreeEditUiState())
    /** Ảnh nguồn của module — giữ riêng để lần Lưu thứ hai không render chồng lên kết quả cũ. */
    private var sourceImage: com.vigo.photostudio.domain.models.WorkImage? = null
    val state: StateFlow<FreeEditUiState> = _state.asStateFlow()
    private val history = HistoryStack(FreeEditParams())
    private val layerUris = mutableMapOf<Long, Uri>()
    private val _done = MutableStateFlow(false)
    val done: StateFlow<Boolean> = _done.asStateFlow()

    init {
        workspace.current.value?.let { load() }
        // Khung toàn bộ để cắt: chỉ phụ thuộc xoay / lật / nền — kéo khung cắt không dựng lại.
        viewModelScope.launch {
            _state.map { it.source to it.params.copy(crop = NormRect(), outputSize = null, layers = emptyList()) }
                .distinctUntilChanged()
                .debounce(30)
                .collectLatest { (src, p) ->
                    if (src == null) return@collectLatest
                    val canvas = runCatching { render(src, p, emptyMap()) }.getOrNull()
                    _state.update { it.copy(canvasPreview = canvas ?: it.canvasPreview) }
                }
        }
        // Kết quả cuối: chỉ dựng khi không ở tab Cắt (tab Cắt hiển thị khung toàn bộ).
        viewModelScope.launch {
            _state.map { Triple(it.source, it.params, it.layerPreviews) to (it.tab == FreeTab.CROP) }
                .distinctUntilChanged()
                .debounce(30)
                .collectLatest { (t, inCrop) ->
                    val (src, p, layers) = t
                    if (src == null || inCrop) return@collectLatest
                    val out = runCatching { render(src, p, layers, previewScaleHint(p)) }.getOrNull()
                    _state.update { if (out != null) it.copy(rendered = out, renderedFor = p) else it }
                }
        }
    }

    /** Giới hạn ảnh xem trước khoảng 1600 px khi người dùng đặt kích thước đầu ra lớn. */
    private fun previewScaleHint(p: FreeEditParams): Float {
        val o = p.outputSize ?: return 1f
        return min(1f, 1600f / max(o.width, o.height))
    }

    fun pick(uri: Uri) {
        workspace.setSource(uri)
        history.reset(FreeEditParams())
        layerUris.clear()
        _state.update { FreeEditUiState() }
        load()
    }

    private fun load() {
        val img = workspace.current.value ?: return
        sourceImage = img
        viewModelScope.launch {
            _state.update { it.copy(busy = "Đang mở ảnh…") }
            runCatching { workspace.loadPreview(img) }
                .onSuccess { d -> _state.update { it.copy(source = d.bitmap, fullWidth = d.originalWidth, fullHeight = d.originalHeight, busy = null) } }
                .onFailure { e -> _state.update { it.copy(busy = null, error = e.message) } }
        }
    }

    private fun commit(p: FreeEditParams) {
        history.push(p)
        _state.update { it.copy(params = p, canUndo = history.canUndo, canRedo = history.canRedo) }
    }

    /** Thay đổi liên tục (kéo) — gọi [commitCurrent] khi thả tay. */
    fun preview(p: FreeEditParams) = _state.update { it.copy(params = p) }
    fun commitCurrent() = commit(_state.value.params)

    fun undo() { val p = history.undo(); _state.update { it.copy(params = p, canUndo = history.canUndo, canRedo = history.canRedo) } }
    fun redo() { val p = history.redo(); _state.update { it.copy(params = p, canUndo = history.canUndo, canRedo = history.canRedo) } }

    fun setTab(t: FreeTab) = _state.update { it.copy(tab = t) }

    fun setRatio(r: CropRatio) {
        _state.update { it.copy(ratio = r) }
        val s = _state.value
        val ratio = r.ratio ?: return commit(s.params.copy(crop = NormRect()))
        val (bw, bh) = FrameGeometry.rotatedBounds(max(1, s.fullWidth), max(1, s.fullHeight), s.params.rotation)
        // Hình chữ nhật lớn nhất có tỷ lệ [ratio], căn giữa
        var w = bw
        var h = bw / ratio
        if (h > bh) { h = bh; w = bh * ratio }
        val nw = w / bw
        val nh = h / bh
        commit(s.params.copy(crop = NormRect((1 - nw) / 2, (1 - nh) / 2, (1 + nw) / 2, (1 + nh) / 2)))
    }

    /** Xoay ±90°: xoay luôn vùng cắt theo ảnh để không mất phần người dùng đã cắt. */
    fun rotateBy(deg: Float) {
        val p = _state.value.params
        var r = p.rotation + deg
        while (r > 180f) r -= 360f
        while (r <= -180f) r += 360f
        val c = p.crop
        val crop = when (deg) {
            90f -> NormRect(1f - c.bottom, c.left, 1f - c.top, c.right)
            -90f -> NormRect(c.top, 1f - c.right, c.bottom, 1f - c.left)
            else -> NormRect()
        }
        commit(p.copy(rotation = r, crop = crop))
        _state.update { st -> st.copy(ratio = st.ratio.rotated()) }
    }

    /** Lật: phản chiếu vùng cắt theo trục tương ứng trên khung đã xoay. */
    private fun flip(horizontalInSource: Boolean) {
        val p = _state.value.params
        val quarter = Math.round(p.rotation / 90f).let { ((it % 2) + 2) % 2 }
        val rightAngle = abs(p.rotation - Math.round(p.rotation / 90f) * 90f) < 0.01f
        // Lật ngang ảnh gốc = phản chiếu ngang khung khi xoay 0/180°, phản chiếu dọc khi xoay ±90°
        val mirrorX = horizontalInSource == (quarter == 0)
        val c = p.crop
        val crop = when {
            !rightAngle -> c
            mirrorX -> NormRect(1f - c.right, c.top, 1f - c.left, c.bottom)
            else -> NormRect(c.left, 1f - c.bottom, c.right, 1f - c.top)
        }
        commit(
            if (horizontalInSource) p.copy(flipHorizontal = !p.flipHorizontal, crop = crop)
            else p.copy(flipVertical = !p.flipVertical, crop = crop)
        )
    }

    fun setFineRotation(base: Float, fine: Float) = preview(_state.value.params.copy(rotation = base + fine, crop = NormRect()))

    fun flipH() = flip(horizontalInSource = true)
    fun flipV() = flip(horizontalInSource = false)

    fun applyResize(w: Int?, h: Int?): String? {
        if (w == null || h == null || w <= 0 || h <= 0) return "Kích thước không hợp lệ"
        if (w > 12000 || h > 12000) return "Tối đa 12000 px mỗi cạnh"
        if (w.toLong() * h > 60_000_000L) return "Ảnh quá lớn (tối đa 60 MP)"
        commit(_state.value.params.copy(outputSize = PixelSize(w, h)))
        return null
    }

    fun clearResize() = commit(_state.value.params.copy(outputSize = null))

    fun setBackgroundColor(c: Int) = commit(_state.value.params.copy(backgroundColor = c, transparentBackground = false))
    fun setTransparent() = commit(_state.value.params.copy(transparentBackground = true))

    fun addLayer(uri: Uri) {
        viewModelScope.launch {
            val bmp = runCatching { loadImage(uri, 1200).bitmap }.getOrNull()
            if (bmp == null) {
                _state.update { it.copy(error = "Không mở được ảnh phụ") }
                return@launch
            }
            val id = System.nanoTime()
            layerUris[id] = uri
            _state.update { it.copy(layerPreviews = it.layerPreviews + (id to bmp), selectedLayer = id) }
            commit(_state.value.params.let { it.copy(layers = it.layers + OverlayLayer(id, uri)) })
        }
    }

    fun selectLayer(id: Long?) = _state.update { it.copy(selectedLayer = id) }

    fun updateLayer(id: Long, commitNow: Boolean, f: (OverlayLayer) -> OverlayLayer) {
        val p = _state.value.params
        val np = p.copy(layers = p.layers.map { if (it.id == id) f(it) else it })
        if (commitNow) commit(np) else preview(np)
    }

    fun deleteLayer(id: Long) {
        commit(_state.value.params.let { p -> p.copy(layers = p.layers.filterNot { it.id == id }) })
        _state.update { it.copy(selectedLayer = null) }
    }

    fun dismissError() = _state.update { it.copy(error = null) }
    fun consumeDone() { _done.value = false }

    fun finish() {
        if (_state.value.busy != null) return
        val img = sourceImage ?: return
        val p = _state.value.params
        viewModelScope.launch {
            _state.update { it.copy(busy = "Đang render độ phân giải đầy đủ…") }
            runCatching {
                val full = workspace.loadFull(img).bitmap
                val layers = p.layers.associate { l -> l.id to loadImage(l.uri, 3000).bitmap }
                render(full, p, layers)
            }.onSuccess { out ->
                workspace.setResult(out, img.displayName + "_free", "Free Edit", null, p.transparentBackground)
                _state.update { it.copy(busy = null) }
                _done.value = true
            }.onFailure { e ->
                _state.update { it.copy(busy = null, error = if (e is OutOfMemoryError) "Không đủ bộ nhớ cho kích thước này." else e.message) }
            }
        }
    }
}
