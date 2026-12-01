package com.vigo.photostudio.data.repository

import android.graphics.Bitmap
import android.net.Uri
import com.vigo.photostudio.core.image.BitmapLoader
import com.vigo.photostudio.core.image.DecodedImage
import com.vigo.photostudio.domain.models.PhysicalSize
import com.vigo.photostudio.domain.models.WorkImage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Ảnh đang làm việc được chia sẻ giữa các module (Photo ID → Print Studio → Export...).
 * Chỉ giữ tối đa MỘT Bitmap độ phân giải đầy đủ để kiểm soát bộ nhớ.
 */
@Singleton
class Workspace @Inject constructor(
    private val loader: BitmapLoader,
) {
    private val _current = MutableStateFlow<WorkImage?>(null)
    val current: StateFlow<WorkImage?> = _current.asStateFlow()

    fun setSource(uri: Uri, name: String = "anh") {
        _current.value = WorkImage(uri = uri, bitmap = null, displayName = name)
    }

    fun setResult(bitmap: Bitmap, name: String, origin: String, physicalSize: PhysicalSize? = null, hasAlpha: Boolean = false) {
        val prevUri = _current.value?.uri
        _current.value = WorkImage(
            uri = prevUri,
            bitmap = bitmap,
            displayName = name,
            physicalSize = physicalSize,
            hasAlpha = hasAlpha,
            origin = origin,
        )
    }

    fun clear() {
        _current.value = null
    }

    /** Ảnh làm việc ở độ phân giải đầy đủ (trong giới hạn bộ nhớ). */
    suspend fun loadFull(img: WorkImage): DecodedImage {
        img.bitmap?.let { return DecodedImage(it, it.width, it.height, img.displayName) }
        val uri = img.uri ?: throw IllegalStateException("Chưa có ảnh")
        return loader.decode(uri)
    }

    /**
     * Bản xem trước giảm kích thước. Không dùng để xuất.
     * originalWidth/Height = kích thước ảnh làm việc đầy đủ thực tế (đã tính giới hạn bộ nhớ).
     */
    suspend fun loadPreview(img: WorkImage): DecodedImage {
        img.bitmap?.let {
            val p = com.vigo.photostudio.core.image.BitmapUtils.fitLongEdge(it, loader.previewLongEdge)
            return DecodedImage(p, it.width, it.height, img.displayName)
        }
        val uri = img.uri ?: throw IllegalStateException("Chưa có ảnh")
        val d = loader.decode(uri, loader.previewLongEdge)
        val (fw, fh) = loader.expectedFullSize(d.originalWidth, d.originalHeight)
        return d.copy(originalWidth = fw, originalHeight = fh)
    }
}
