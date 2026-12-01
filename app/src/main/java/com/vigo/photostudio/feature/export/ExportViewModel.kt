package com.vigo.photostudio.feature.export

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vigo.photostudio.core.common.SizeMath
import com.vigo.photostudio.core.export.EncodeOptions
import com.vigo.photostudio.core.export.ExportFormat
import com.vigo.photostudio.core.image.BitmapUtils
import com.vigo.photostudio.core.utils.ImageDispatchers
import com.vigo.photostudio.data.repository.Workspace
import com.vigo.photostudio.domain.interfaces.ExportPreferences
import com.vigo.photostudio.domain.interfaces.SettingsRepository
import com.vigo.photostudio.domain.models.PixelSize
import com.vigo.photostudio.domain.models.WorkImage
import com.vigo.photostudio.domain.usecases.ExportImageUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import kotlin.math.max
import kotlin.math.roundToInt

enum class SizeMode(val label: String) { ORIGINAL("Giữ nguyên"), PRINT("Theo kích thước in"), LONG_EDGE("Cạnh dài (px)") }

data class ExportUiState(
    val work: WorkImage? = null,
    val thumb: Bitmap? = null,
    val sourceWidth: Int = 0,
    val sourceHeight: Int = 0,
    val format: ExportFormat = ExportFormat.JPG,
    val quality: Int = 95,
    val dpi: Int = 300,
    val webpLossless: Boolean = false,
    val sizeMode: SizeMode = SizeMode.ORIGINAL,
    val longEdge: Int = 2048,
    val busy: String? = null,
    val error: String? = null,
    val savedName: String? = null,
) {
    val target: PixelSize
        get() {
            val ps = work?.physicalSize
            return when {
                sizeMode == SizeMode.PRINT && ps != null -> SizeMath.toPixels(ps, dpi)
                sizeMode == SizeMode.LONG_EDGE && sourceWidth > 0 -> {
                    val s = longEdge.toFloat() / max(sourceWidth, sourceHeight)
                    PixelSize(max(1, (sourceWidth * s).roundToInt()), max(1, (sourceHeight * s).roundToInt()))
                }
                else -> PixelSize(sourceWidth, sourceHeight)
            }
        }

    val isUpscale: Boolean get() = target.width > sourceWidth * 1.01 || target.height > sourceHeight * 1.01

    /** DPI in thực tế của pixel nguồn khi in ở kích thước vật lý đã biết. */
    val sourceDpi: Double? get() = work?.physicalSize?.let { SizeMath.effectiveDpi(sourceWidth, it.widthMm) }
}

sealed interface ExportEvent {
    data class Share(val uri: Uri, val mime: String) : ExportEvent
    data object Saved : ExportEvent
}

@HiltViewModel
class ExportViewModel @Inject constructor(
    private val workspace: Workspace,
    private val settings: SettingsRepository,
    private val export: ExportImageUseCase,
) : ViewModel() {
    private val _state = MutableStateFlow(ExportUiState())
    val state: StateFlow<ExportUiState> = _state.asStateFlow()
    private val _event = MutableStateFlow<ExportEvent?>(null)
    val event: StateFlow<ExportEvent?> = _event.asStateFlow()

    init {
        viewModelScope.launch {
            val p = settings.exportPreferences.first()
            _state.update { it.copy(format = p.format, quality = p.quality, dpi = p.dpi) }
        }
        workspace.current.value?.let { load(it) }
    }

    fun pick(uri: Uri) {
        workspace.setSource(uri)
        workspace.current.value?.let { load(it) }
    }

    /** Ảnh độ phân giải đầy đủ — giải mã một lần, dùng lại cho mọi lần lưu / chia sẻ. */
    private var full: Bitmap? = null

    private fun load(img: WorkImage) {
        full = null
        viewModelScope.launch {
            _state.update { it.copy(busy = "Đang chuẩn bị…", work = img, savedName = null) }
            runCatching {
                val bmp = workspace.loadFull(img).bitmap
                full = bmp
                val thumb = withContext(ImageDispatchers.compute) { BitmapUtils.fitLongEdge(bmp, 900) }
                Triple(thumb, bmp.width, bmp.height)
            }.onSuccess { (thumb, w, h) ->
                val mode = if (img.physicalSize != null) SizeMode.PRINT else SizeMode.ORIGINAL
                _state.update {
                    it.copy(
                        thumb = thumb, sourceWidth = w, sourceHeight = h, busy = null, sizeMode = mode,
                        format = if (img.hasAlpha && !it.format.supportsAlpha) ExportFormat.PNG else it.format,
                        longEdge = max(w, h),
                    )
                }
            }.onFailure { e ->
                _state.update { it.copy(busy = null, error = if (e is OutOfMemoryError) "Không đủ bộ nhớ để mở ảnh này." else e.message) }
            }
        }
    }

    fun setFormat(f: ExportFormat) { _state.update { it.copy(format = f) }; persist() }
    fun setQuality(q: Int) = _state.update { it.copy(quality = q.coerceIn(10, 100)) }
    fun commitQuality() = persist()
    fun setDpi(d: Int) { _state.update { it.copy(dpi = d.coerceIn(SizeMath.MIN_DPI, SizeMath.MAX_DPI)) }; persist() }
    fun setWebpLossless(b: Boolean) = _state.update { it.copy(webpLossless = b) }
    fun setSizeMode(m: SizeMode) = _state.update { it.copy(sizeMode = m) }
    fun setLongEdge(px: Int) = _state.update { it.copy(longEdge = px.coerceIn(16, 16000)) }
    fun dismiss() = _state.update { it.copy(error = null, savedName = null) }
    fun consumeEvent() { _event.value = null }

    private fun persist() {
        val s = _state.value
        viewModelScope.launch { settings.saveExportPreferences(ExportPreferences(s.format, s.quality, s.dpi)) }
    }

    fun suggestedFileName(): String {
        val s = _state.value
        return "${s.work?.displayName?.substringBeforeLast('.') ?: "VIGO"}.${s.format.ext}"
    }

    /** Render lại ảnh xuất từ ảnh làm việc độ phân giải đầy đủ theo kích thước đích. */
    private suspend fun renderTarget(): Pair<Bitmap, PixelSize> {
        val s = _state.value
        val img = s.work ?: throw IllegalStateException("Chưa có ảnh")
        val t = s.target
        if (t.width.toLong() * t.height > SizeMath.MAX_TOTAL_PX) throw IllegalStateException("Kích thước xuất quá lớn")
        val src = this.full ?: workspace.loadFull(img).bitmap.also { this.full = it }
        val out = withContext(ImageDispatchers.compute) {
            if (src.width == t.width && src.height == t.height) src else BitmapUtils.resize(src, t.width, t.height)
        }
        return out to t
    }

    private fun opts(s: ExportUiState) = EncodeOptions(s.format, s.quality, s.dpi, s.webpLossless)

    private fun moduleName(): String = _state.value.work?.origin ?: "Export"

    fun saveToGallery() = launchTask("Đang lưu vào thư viện…") {
        val s = _state.value
        val (bmp, t) = renderTarget()
        val enc = export.encode(bmp, opts(s), s.work?.displayName ?: "VIGO")
        val r = export.save(enc, t.width, t.height, s.dpi, moduleName(), ExportImageUseCase.Destination.GALLERY)
        _event.value = ExportEvent.Saved
        _state.update { it.copy(savedName = "Đã lưu ${r.encoded.fileName}\n${t.width}×${t.height} px · ${s.format.label}" + (if (enc.dpiWritten) " · ${s.dpi} DPI" else " · WebP không lưu thông tin DPI") + "\nThư mục: Pictures/VIGO Photo Studio") }
    }

    fun saveToPicked(target: Uri) = launchTask("Đang lưu…") {
        val s = _state.value
        val (bmp, t) = renderTarget()
        val enc = export.encode(bmp, opts(s), s.work?.displayName ?: "VIGO")
        export.saveToPickedUri(target, enc, t.width, t.height, s.dpi, moduleName())
        _event.value = ExportEvent.Saved
        _state.update { it.copy(savedName = "Đã lưu vào vị trí bạn chọn\n${t.width}×${t.height} px · ${s.format.label}") }
    }

    fun share() = launchTask("Đang chuẩn bị chia sẻ…") {
        val s = _state.value
        val (bmp, t) = renderTarget()
        val enc = export.encode(bmp, opts(s), s.work?.displayName ?: "VIGO")
        val r = export.save(enc, t.width, t.height, s.dpi, moduleName(), ExportImageUseCase.Destination.SHARE)
        _event.value = ExportEvent.Share(r.uri, enc.format.mime)
    }

    private fun launchTask(label: String, block: suspend () -> Unit) {
        if (_state.value.busy != null) return   // bỏ qua bấm lặp khi đang xử lý
        viewModelScope.launch {
            _state.update { it.copy(busy = label) }
            runCatching { block() }
                .onFailure { e -> _state.update { it.copy(error = if (e is OutOfMemoryError) "Không đủ bộ nhớ cho kích thước này." else (e.message ?: "Lỗi xuất ảnh")) } }
            _state.update { it.copy(busy = null) }
        }
    }
}
