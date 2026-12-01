package com.vigo.photostudio.feature.idphoto

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vigo.photostudio.core.common.SizeMath
import com.vigo.photostudio.core.image.BackgroundFill
import com.vigo.photostudio.core.image.FaceLocator
import com.vigo.photostudio.core.image.FrameGeometry
import com.vigo.photostudio.core.image.Mask
import com.vigo.photostudio.core.image.MaskOps
import com.vigo.photostudio.core.image.MaskRefine
import com.vigo.photostudio.core.image.Renderers
import com.vigo.photostudio.core.utils.ImageDispatchers
import com.vigo.photostudio.data.repository.Workspace
import com.vigo.photostudio.domain.interfaces.SizeRepository
import com.vigo.photostudio.domain.models.FitMode
import com.vigo.photostudio.domain.models.FrameTransform
import com.vigo.photostudio.domain.models.GuideProfile
import com.vigo.photostudio.domain.models.LengthUnit
import com.vigo.photostudio.domain.models.PhotoSizePreset
import com.vigo.photostudio.domain.models.SizeCatalog
import com.vigo.photostudio.domain.usecases.RenderIdPhotoUseCase
import com.vigo.photostudio.domain.usecases.SegmentPersonUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class IdPhotoUiState(
    val preview: Bitmap? = null,
    val cutout: Bitmap? = null,
    val fullWidth: Int = 0,
    val fullHeight: Int = 0,
    val sizes: List<PhotoSizePreset> = SizeCatalog.photoPresets.filter { it.isIdPhoto },
    val selected: PhotoSizePreset = SizeCatalog.photoPresets.first { it.id == "3x4" },
    val transform: FrameTransform = FrameTransform(),
    val fitMode: FitMode = FitMode.FILL,
    val guide: GuideProfile = SizeCatalog.guideProfiles.first(),
    val backgroundColor: Int? = null,
    val mask: Mask? = null,
    val busy: String? = null,
    val message: String? = null,
    val error: String? = null,
    val finalPreview: Bitmap? = null,
) {
    val aspect: Float get() = selected.size.aspect.toFloat()

    /** DPI thực tế đạt được ở kích thước in đã chọn, tính trên ảnh đầy đủ. */
    val effectiveDpi: Double
        get() {
            val p = preview ?: return 0.0
            val nativePreview = FrameGeometry.nativeFrameWidthPx(transform, p.width, p.height, aspect)
            val nativeFull = nativePreview * (fullWidth.toDouble() / p.width)
            return SizeMath.effectiveDpi(nativeFull.toInt(), selected.size.widthMm)
        }
}

sealed interface IdPhotoEvent {
    data object GoExport : IdPhotoEvent
    data object GoPrint : IdPhotoEvent
}

@HiltViewModel
class IdPhotoViewModel @Inject constructor(
    private val workspace: Workspace,
    private val sizeRepo: SizeRepository,
    private val renderIdPhoto: RenderIdPhotoUseCase,
    private val segment: SegmentPersonUseCase,
    private val faces: FaceLocator,
) : ViewModel() {
    private val _state = MutableStateFlow(IdPhotoUiState())
    /** Ảnh nguồn của module — giữ riêng để lần Lưu thứ hai không render chồng lên kết quả cũ. */
    private var sourceImage: com.vigo.photostudio.domain.models.WorkImage? = null
    val state: StateFlow<IdPhotoUiState> = _state.asStateFlow()
    private val _events = MutableStateFlow<IdPhotoEvent?>(null)
    val events: StateFlow<IdPhotoEvent?> = _events.asStateFlow()

    init {
        viewModelScope.launch {
            sizeRepo.observePhotoSizes().collect { all ->
                _state.update { s -> s.copy(sizes = all.filter { it.isIdPhoto }) }
            }
        }
        workspace.current.value?.let { load() }
    }

    fun consumeEvent() { _events.value = null }
    fun dismissMessage() = _state.update { it.copy(message = null, error = null) }

    fun pick(uri: Uri) {
        workspace.setSource(uri)
        _state.update { it.copy(mask = null, cutout = null, backgroundColor = null, transform = FrameTransform()) }
        load()
    }

    private fun load() {
        val img = workspace.current.value ?: return
        sourceImage = img
        viewModelScope.launch {
            _state.update { it.copy(busy = "Đang mở ảnh…", error = null) }
            runCatching { workspace.loadPreview(img) }
                .onSuccess { d ->
                    _state.update {
                        it.copy(preview = d.bitmap, fullWidth = d.originalWidth, fullHeight = d.originalHeight, busy = null)
                    }
                    clampTransform()
                }
                .onFailure { e -> _state.update { it.copy(busy = null, error = e.message ?: "Không mở được ảnh") } }
        }
    }

    fun selectSize(p: PhotoSizePreset) {
        _state.update { it.copy(selected = p) }
        clampTransform()
    }

    fun setFitMode(m: FitMode) {
        _state.update { it.copy(fitMode = m, transform = if (m == FitMode.FIT) FrameTransform(zoom = 0f) else FrameTransform()) }
        clampTransform()
    }

    fun setGuide(g: GuideProfile) = _state.update { it.copy(guide = g) }

    /** Cập nhật từ cử chỉ kéo / phóng to — luôn được giới hạn để không làm méo hình. */
    fun gesture(panX: Float, panY: Float, zoomChange: Float, centroidX: Float, centroidY: Float) {
        val s = _state.value
        val p = s.preview ?: return
        val t = s.transform
        val nz = t.zoom * zoomChange
        // Phóng quanh điểm chạm: c + (o − c)·z
        val ox = centroidX + (t.offsetX - centroidX) * zoomChange + panX
        val oy = centroidY + (t.offsetY - centroidY) * zoomChange + panY
        val clamped = FrameGeometry.clamp(FrameTransform(nz, ox, oy), p.width, p.height, s.aspect, s.fitMode)
        _state.update { it.copy(transform = clamped) }
    }

    fun resetPosition() {
        _state.update { it.copy(transform = FrameTransform()) }
        clampTransform()
    }

    private fun clampTransform() {
        val s = _state.value
        val p = s.preview ?: return
        _state.update { it.copy(transform = FrameGeometry.clamp(s.transform, p.width, p.height, s.aspect, s.fitMode)) }
    }

    fun autoCenter() {
        if (_state.value.busy != null) return
        val s = _state.value
        val p = s.preview ?: return
        if (s.guide.headTop < 0) {
            _state.update { it.copy(message = "Hãy chọn một hồ sơ hướng dẫn để căn giữa tự động.") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(busy = "Đang tìm khuôn mặt…") }
            val face = faces.locateLargestFace(p)
            if (face == null) {
                _state.update { it.copy(busy = null, message = "Không tìm thấy khuôn mặt rõ ràng. Hãy căn chỉnh thủ công.") }
                return@launch
            }
            val t = FrameGeometry.autoCenter(
                floatArrayOf(face.left, face.top, face.right, face.bottom),
                p.width, p.height, s.aspect, s.guide.headTop, s.guide.chin, s.fitMode,
            )
            _state.update { it.copy(busy = null, transform = t) }
        }
    }

    fun setBackground(color: Int?) {
        if (_state.value.busy != null) return
        if (color == null) {
            _state.update { it.copy(backgroundColor = null) }
            return
        }
        val s = _state.value
        if (s.mask != null) {
            _state.update { it.copy(backgroundColor = color) }
            return
        }
        val p = s.preview ?: return
        viewModelScope.launch {
            _state.update { it.copy(busy = "Đang tách nền (offline)…") }
            segment(p)
                .onSuccess { raw ->
                    val refined = withContext(ImageDispatchers.compute) { MaskOps.refine(raw, MaskRefine(feather = 25f)) }
                    val cut = withContext(ImageDispatchers.compute) { Renderers.renderBackground(p, refined, BackgroundFill()) }
                    _state.update { it.copy(busy = null, mask = refined, cutout = cut, backgroundColor = color) }
                }
                .onFailure { e -> _state.update { it.copy(busy = null, error = e.message) } }
        }
    }

    fun showFinalPreview() {
        if (_state.value.busy != null) return
        val s = _state.value
        val p = s.preview ?: return
        viewModelScope.launch {
            _state.update { it.copy(busy = "Đang dựng bản xem trước…") }
            val bmp = renderIdPhoto(p, s.transform, s.selected.size, s.mask, BackgroundFill(color = s.backgroundColor ?: android.graphics.Color.WHITE), maxDpi = 300)
            _state.update { it.copy(busy = null, finalPreview = bmp) }
        }
    }

    fun closeFinalPreview() = _state.update { it.copy(finalPreview = null) }

    /** Render lại từ ảnh nguồn độ phân giải đầy đủ rồi chuyển sang Export hoặc Print Studio. */
    fun finish(toPrint: Boolean) {
        if (_state.value.busy != null) return
        val s = _state.value
        val img = sourceImage ?: return
        viewModelScope.launch {
            _state.update { it.copy(busy = "Đang render ảnh chất lượng cao…", finalPreview = null) }
            runCatching {
                val full = workspace.loadFull(img).bitmap
                val bg = BackgroundFill(color = s.backgroundColor ?: android.graphics.Color.WHITE)
                renderIdPhoto(full, s.transform, s.selected.size, s.mask, bg)
            }.onSuccess { out ->
                workspace.setResult(out, "anh_the_${s.selected.id}", "Ảnh thẻ ${s.selected.name}", s.selected.size)
                _state.update { it.copy(busy = null) }
                _events.value = if (toPrint) IdPhotoEvent.GoPrint else IdPhotoEvent.GoExport
            }.onFailure { e ->
                _state.update { it.copy(busy = null, error = if (e is OutOfMemoryError) "Không đủ bộ nhớ để render ảnh này." else e.message) }
            }
        }
    }

    fun saveCustomSize(name: String, w: Double?, h: Double?, unit: LengthUnit, dpi: Int?): String? {
        return when (val v = SizeMath.validateCustom(w, h, unit, dpi)) {
            is SizeMath.Validation.Error -> v.message
            is SizeMath.Validation.Ok -> {
                viewModelScope.launch {
                    val label = name.ifBlank { "%.1f×%.1f cm".format(v.size.widthMm / 10, v.size.heightMm / 10) }
                    sizeRepo.saveCustom(label, v.size)
                    _state.update { it.copy(message = "Đã lưu kích thước \"$label\"") }
                }
                null
            }
        }
    }

    fun deleteCustom(p: PhotoSizePreset) {
        viewModelScope.launch {
            sizeRepo.deleteCustom(p.id)
            if (_state.value.selected.id == p.id) selectSize(SizeCatalog.photoPresets.first { it.id == "3x4" })
        }
    }
}
