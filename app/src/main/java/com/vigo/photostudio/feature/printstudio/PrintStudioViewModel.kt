package com.vigo.photostudio.feature.printstudio

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vigo.photostudio.core.common.SizeMath
import com.vigo.photostudio.core.image.BitmapUtils
import com.vigo.photostudio.core.image.PrintLayout
import com.vigo.photostudio.data.repository.Workspace
import com.vigo.photostudio.domain.interfaces.SizeRepository
import com.vigo.photostudio.domain.models.PaperPreset
import com.vigo.photostudio.domain.models.PhotoSizePreset
import com.vigo.photostudio.domain.models.PhysicalSize
import com.vigo.photostudio.domain.models.SizeCatalog
import com.vigo.photostudio.domain.usecases.CalculatePrintLayoutUseCase
import com.vigo.photostudio.domain.usecases.LoadImageUseCase
import com.vigo.photostudio.domain.usecases.RenderPrintSheetUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.max

/** Ảnh đưa vào trang in. [full] có sẵn nếu đến từ module trước (độ phân giải đầy đủ). */
data class PrintImage(val id: Long, val thumb: Bitmap, val uri: Uri?, val full: Bitmap?)

data class PrintUiState(
    val images: List<PrintImage> = emptyList(),
    val sizes: List<PhotoSizePreset> = SizeCatalog.photoPresets,
    val photo: PhotoSizePreset = SizeCatalog.photoPresets.first { it.id == "3x4" },
    val paper: PaperPreset = SizeCatalog.papers.first { it.id == "p10x15" },
    val marginMm: Float = 3f,
    val gapMm: Float = 2f,
    val allowRotate: Boolean = true,
    val autoMax: Boolean = true,
    val requestedCount: Int = 6,
    val layout: PrintLayout? = null,
    val slots: List<Int?> = emptyList(),
    val selectedSlot: Int? = null,
    val dpi: Int = 300,
    val busy: String? = null,
    val error: String? = null,
) {
    val filledCount: Int get() = slots.count { it != null }
}

@HiltViewModel
class PrintStudioViewModel @Inject constructor(
    private val workspace: Workspace,
    private val sizeRepo: SizeRepository,
    private val calc: CalculatePrintLayoutUseCase,
    private val renderSheet: RenderPrintSheetUseCase,
    private val loadImage: LoadImageUseCase,
) : ViewModel() {
    private val _state = MutableStateFlow(PrintUiState())
    val state: StateFlow<PrintUiState> = _state.asStateFlow()
    private val _done = MutableStateFlow(false)
    val done: StateFlow<Boolean> = _done.asStateFlow()

    init {
        viewModelScope.launch { sizeRepo.observePhotoSizes().collect { all -> _state.update { it.copy(sizes = all) } } }
        workspace.current.value?.let { img ->
            viewModelScope.launch {
                runCatching { workspace.loadPreview(img) }.onSuccess { d ->
                    val thumb = BitmapUtils.fitLongEdge(d.bitmap, 600)
                    // Giữ đúng kích thước ảnh thẻ vừa làm; nếu không trùng preset nào thì tạo preset tạm
                    img.physicalSize?.let { ps ->
                        val p = matchPreset(ps) ?: PhotoSizePreset(
                            id = "work_${ps.widthMm}x${ps.heightMm}",
                            name = "%.1f×%.1f cm".format(ps.widthMm / 10, ps.heightMm / 10),
                            size = ps,
                        )
                        _state.update { it.copy(photo = p) }
                    }
                    _state.update { it.copy(images = listOf(PrintImage(1, thumb, img.uri.takeIf { img.bitmap == null }, img.bitmap))) }
                    relayout(resetSlots = true)
                }
            }
        }
        relayout(resetSlots = true)
    }

    private fun matchPreset(ps: PhysicalSize): PhotoSizePreset? =
        _state.value.sizes.firstOrNull { abs(it.size.widthMm - ps.widthMm) < 0.5 && abs(it.size.heightMm - ps.heightMm) < 0.5 }

    fun addImages(uris: List<Uri>) {
        viewModelScope.launch {
            _state.update { it.copy(busy = "Đang mở ảnh…") }
            val added = uris.mapNotNull { u ->
                runCatching { loadImage(u, 600).bitmap }.getOrNull()?.let { PrintImage(System.nanoTime(), it, u, null) }
            }
            _state.update { it.copy(images = it.images + added, busy = null, error = if (added.size < uris.size) "Một số ảnh không mở được" else null) }
            relayout(resetSlots = true)
        }
    }

    fun removeImage(id: Long) {
        _state.update { it.copy(images = it.images.filterNot { im -> im.id == id }) }
        relayout(resetSlots = true)
    }

    fun setPhoto(p: PhotoSizePreset) { _state.update { it.copy(photo = p) }; relayout(true) }
    fun setPaper(p: PaperPreset) { _state.update { it.copy(paper = p) }; relayout(true) }
    fun setMargin(v: Float) { _state.update { it.copy(marginMm = v) }; relayout(true) }
    fun setGap(v: Float) { _state.update { it.copy(gapMm = v) }; relayout(true) }
    fun setAllowRotate(v: Boolean) { _state.update { it.copy(allowRotate = v) }; relayout(true) }
    fun setAutoMax(v: Boolean) { _state.update { it.copy(autoMax = v) }; relayout(true) }
    fun setCount(n: Int) { _state.update { it.copy(requestedCount = n.coerceAtLeast(1)) }; relayout(true) }
    fun setDpi(d: Int) = _state.update { it.copy(dpi = d) }

    fun setCustomPaper(wMm: Double?, hMm: Double?): String? {
        if (wMm == null || hMm == null || wMm < 20 || hMm < 20) return "Kích thước giấy tối thiểu 20 mm"
        if (wMm > 500 || hMm > 500) return "Kích thước giấy tối đa 500 mm"
        setPaper(PaperPreset("custom", "%.0f×%.0f mm".format(wMm, hMm), PhysicalSize(wMm, hMm)))
        return null
    }

    private fun relayout(resetSlots: Boolean) {
        val s = _state.value
        val layout = calc(s.paper.size, s.photo.size, s.marginMm.toDouble(), s.gapMm.toDouble(), s.allowRotate)
        val cap = layout.capacity
        val n = if (s.autoMax) cap else minOf(cap, s.requestedCount)
        val k = s.images.size
        val slots: List<Int?> = if (resetSlots || s.slots.size != cap) {
            List(cap) { i -> if (i < n && k > 0) i % k else null }
        } else s.slots
        _state.update { it.copy(layout = layout, slots = slots, selectedSlot = null) }
    }

    /** Chạm ô: chọn; chạm ô khác khi đang chọn → đổi chỗ hai ô. */
    fun tapSlot(i: Int) {
        val s = _state.value
        val sel = s.selectedSlot
        when {
            sel == null -> _state.update { it.copy(selectedSlot = i) }
            sel == i -> _state.update { it.copy(selectedSlot = null) }
            else -> {
                val list = s.slots.toMutableList()
                val tmp = list[sel]; list[sel] = list[i]; list[i] = tmp
                _state.update { it.copy(slots = list, selectedSlot = null) }
            }
        }
    }

    fun duplicateSelected() {
        val s = _state.value
        val sel = s.selectedSlot ?: return
        val img = s.slots[sel] ?: return
        val empty = s.slots.indexOfFirst { it == null }
        if (empty < 0) {
            _state.update { it.copy(error = "Trang đã đầy — không còn ô trống để nhân bản.") }
            return
        }
        _state.update { it.copy(slots = it.slots.toMutableList().also { l -> l[empty] = img }) }
    }

    fun clearSelected() {
        val sel = _state.value.selectedSlot ?: return
        _state.update { it.copy(slots = it.slots.toMutableList().also { l -> l[sel] = null }, selectedSlot = null) }
    }

    fun cycleSelectedImage() {
        val s = _state.value
        val sel = s.selectedSlot ?: return
        if (s.images.isEmpty()) return
        val next = ((s.slots[sel] ?: -1) + 1) % s.images.size
        _state.update { it.copy(slots = it.slots.toMutableList().also { l -> l[sel] = next }) }
    }

    fun fillAll() {
        val s = _state.value
        if (s.images.isEmpty()) return
        _state.update { it.copy(slots = List(it.slots.size) { i -> i % s.images.size }) }
    }

    fun dismissError() = _state.update { it.copy(error = null) }
    fun consumeDone() { _done.value = false }

    fun finish() {
        if (_state.value.busy != null) return
        val s = _state.value
        val layout = s.layout ?: return
        if (s.filledCount == 0) {
            _state.update { it.copy(error = "Chưa có ảnh nào trên trang in.") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(busy = "Đang dựng trang in ${s.dpi} DPI…") }
            runCatching {
                val slotPx = SizeMath.mmToPx(max(s.photo.size.widthMm, s.photo.size.heightMm), s.dpi)
                // Mỗi ảnh chỉ giải mã một lần, ở độ phân giải vừa đủ cho ô in
                val used = s.slots.filterNotNull().distinct()
                val fulls = used.associateWith { idx ->
                    val im = s.images[idx]
                    im.full ?: im.uri?.let { loadImage(it, slotPx * 2).bitmap } ?: im.thumb
                }
                renderSheet(layout, s.dpi, s.slots.map { it?.let(fulls::get) })
            }.onSuccess { outcome ->
                when (outcome) {
                    is RenderPrintSheetUseCase.Outcome.Ok -> {
                        workspace.setResult(outcome.bitmap, "trang_in_${s.paper.id}", "Trang in ${s.paper.name} · ${s.filledCount} ảnh", s.paper.size)
                        _state.update { it.copy(busy = null) }
                        _done.value = true
                    }
                    is RenderPrintSheetUseCase.Outcome.TooLarge -> _state.update {
                        it.copy(busy = null, error = "Trang ${"%.0f".format(outcome.megapixels)} MP vượt bộ nhớ còn trống của máy. Hãy chọn 300 DPI hoặc khổ giấy nhỏ hơn.")
                    }
                }
            }.onFailure { e ->
                _state.update { it.copy(busy = null, error = if (e is OutOfMemoryError) "Không đủ bộ nhớ. Hãy chọn 300 DPI." else e.message) }
            }
        }
    }
}
