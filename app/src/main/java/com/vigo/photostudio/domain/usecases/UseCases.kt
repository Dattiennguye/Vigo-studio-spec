package com.vigo.photostudio.domain.usecases

import android.graphics.Bitmap
import android.net.Uri
import com.vigo.photostudio.core.common.SizeMath
import com.vigo.photostudio.core.export.EncodeOptions
import com.vigo.photostudio.core.export.EncodedImage
import com.vigo.photostudio.core.export.ExportEngine
import com.vigo.photostudio.core.image.BackgroundFill
import com.vigo.photostudio.core.image.BitmapLoader
import com.vigo.photostudio.core.image.BitmapUtils
import com.vigo.photostudio.core.image.FrameGeometry
import com.vigo.photostudio.core.image.Mask
import com.vigo.photostudio.core.image.PrintLayout
import com.vigo.photostudio.core.image.PrintLayoutEngine
import com.vigo.photostudio.core.image.Renderers
import com.vigo.photostudio.core.image.SegmentationEngine
import com.vigo.photostudio.core.utils.ImageDispatchers
import com.vigo.photostudio.domain.interfaces.ExportRecord
import com.vigo.photostudio.domain.interfaces.HistoryRepository
import com.vigo.photostudio.domain.models.Adjustments
import com.vigo.photostudio.domain.models.FreeEditParams
import com.vigo.photostudio.domain.models.FrameTransform
import com.vigo.photostudio.domain.models.PhysicalSize
import kotlinx.coroutines.withContext
import javax.inject.Inject
import kotlin.math.min
import kotlin.math.roundToInt

/** Photo ID: render ảnh thẻ ở độ phân giải gốc của vùng cắt (không phóng to quá 1200 DPI). */
class RenderIdPhotoUseCase @Inject constructor() {
    suspend operator fun invoke(
        source: Bitmap, transform: FrameTransform, size: PhysicalSize, mask: Mask?, bg: BackgroundFill,
        maxDpi: Int = 1200,
    ): Bitmap = withContext(ImageDispatchers.compute) {
        val aspect = size.aspect.toFloat()
        val native = FrameGeometry.nativeFrameWidthPx(transform, source.width, source.height, aspect)
        val cap = SizeMath.mmToPx(size.widthMm, maxDpi)
        val outW = min(native.roundToInt(), cap).coerceAtLeast(16)
        Renderers.renderIdPhoto(source, transform, aspect, outW, mask, bg)
    }
}

/** Photo Editor: render lại từ ảnh nguồn + toàn bộ thông số. */
class RenderAdjustmentsUseCase @Inject constructor() {
    suspend operator fun invoke(source: Bitmap, a: Adjustments): Bitmap =
        withContext(ImageDispatchers.compute) { Renderers.renderAdjusted(source, a) }
}

/** Background Studio: tách nền. */
class SegmentPersonUseCase @Inject constructor(private val engine: SegmentationEngine) {
    suspend operator fun invoke(source: Bitmap): Result<Mask> = engine.segment(source)
}

class RenderBackgroundUseCase @Inject constructor() {
    suspend operator fun invoke(source: Bitmap, mask: Mask, bg: BackgroundFill): Bitmap =
        withContext(ImageDispatchers.compute) { Renderers.renderBackground(source, mask, bg) }
}

/** Free Edit. */
class RenderFreeEditUseCase @Inject constructor() {
    suspend operator fun invoke(source: Bitmap, p: FreeEditParams, layers: Map<Long, Bitmap>, scaleHint: Float = 1f): Bitmap =
        withContext(ImageDispatchers.compute) { Renderers.renderFreeEdit(source, p, layers, scaleHint) }
}

/** Print Studio. */
class CalculatePrintLayoutUseCase @Inject constructor() {
    operator fun invoke(paper: PhysicalSize, photo: PhysicalSize, marginMm: Double, gapMm: Double, allowRotate: Boolean): PrintLayout =
        PrintLayoutEngine.compute(paper, photo, marginMm, gapMm, allowRotate)
}

class RenderPrintSheetUseCase @Inject constructor() {
    sealed interface Outcome {
        data class Ok(val bitmap: Bitmap) : Outcome
        data class TooLarge(val megapixels: Double) : Outcome
    }

    suspend operator fun invoke(layout: PrintLayout, dpi: Int, slotImages: List<Bitmap?>): Outcome =
        withContext(ImageDispatchers.compute) {
            val px = SizeMath.toPixels(layout.paper, dpi)
            if (!BitmapUtils.canAllocate(BitmapUtils.bytesFor(px.width, px.height) * 2)) {
                Outcome.TooLarge(px.megapixels)
            } else {
                Outcome.Ok(Renderers.renderPrintSheet(layout, dpi, slotImages))
            }
        }
}

/** Export Center: nén + lưu + ghi lịch sử. */
class ExportImageUseCase @Inject constructor(
    private val engine: ExportEngine,
    private val history: HistoryRepository,
) {
    enum class Destination { GALLERY, SHARE }

    data class SaveResult(val uri: Uri, val encoded: EncodedImage)

    suspend fun encode(bitmap: Bitmap, opts: EncodeOptions, baseName: String): EncodedImage =
        engine.encode(bitmap, opts, baseName)

    suspend fun save(encoded: EncodedImage, width: Int, height: Int, dpi: Int, module: String, destination: Destination): SaveResult {
        val uri = when (destination) {
            Destination.GALLERY -> engine.saveToGallery(encoded)
            Destination.SHARE -> engine.shareableUri(encoded)
        }
        if (destination == Destination.GALLERY) {
            history.add(
                ExportRecord(0, uri.toString(), encoded.fileName, encoded.format.mime, width, height, dpi,
                    encoded.bytes.size.toLong(), module, System.currentTimeMillis())
            )
        }
        return SaveResult(uri, encoded)
    }

    suspend fun saveToPickedUri(target: Uri, encoded: EncodedImage, width: Int, height: Int, dpi: Int, module: String) {
        engine.saveToUri(target, encoded)
        history.add(
            ExportRecord(0, target.toString(), encoded.fileName, encoded.format.mime, width, height, dpi,
                encoded.bytes.size.toLong(), module, System.currentTimeMillis())
        )
    }
}

/** Tải ảnh phụ / ảnh nền với giới hạn kích thước hợp lý. */
class LoadImageUseCase @Inject constructor(private val loader: BitmapLoader) {
    suspend operator fun invoke(uri: Uri, maxLongEdge: Int? = null) = loader.decode(uri, maxLongEdge)
}
