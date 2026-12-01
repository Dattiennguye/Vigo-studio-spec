package com.vigo.photostudio.core.image

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.Segmenter
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import com.vigo.photostudio.core.utils.ImageDispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Tách người khỏi nền bằng ML Kit Selfie Segmentation (model TFLite đóng gói trong APK,
 * chạy hoàn toàn offline). Model được tạo một lần và dùng lại giữa các màn hình;
 * [release] giải phóng khi không còn dùng.
 *
 * Không giả lập kết quả: nếu model không chạy được, trả về lỗi rõ ràng.
 */
@Singleton
class SegmentationEngine @Inject constructor(
    private val loader: BitmapLoader,
) {
    private val mutex = Mutex()
    private var segmenter: Segmenter? = null

    private fun client(): Segmenter = segmenter ?: Segmentation.getClient(
        SelfieSegmenterOptions.Builder()
            .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
            .build()
    ).also { segmenter = it }

    /** Độ phân giải chạy model: thiết bị yếu dùng ảnh nhỏ hơn. */
    private val inferenceLongEdge: Int get() = if (loader.isLowEndDevice) 640 else 1024

    suspend fun segment(source: Bitmap): Result<Mask> = mutex.withLock {
        runCatching {
            val input = withContext(ImageDispatchers.compute) {
                BitmapUtils.fitLongEdge(source, inferenceLongEdge)
            }
            val result = client().process(InputImage.fromBitmap(input, 0)).await()
            val w = result.width
            val h = result.height
            val buffer = result.buffer
            buffer.rewind()
            val data = FloatArray(w * h)
            buffer.asFloatBuffer().get(data)
            if (input !== source) input.recycle()
            Mask(w, h, data)
        }.recoverCatching { e ->
            throw SegmentationException(
                "Không chạy được mô hình tách nền trên thiết bị này (${e.message ?: e.javaClass.simpleName}).",
            )
        }
    }

    fun release() {
        segmenter?.close()
        segmenter = null
    }
}

class SegmentationException(message: String) : Exception(message)
