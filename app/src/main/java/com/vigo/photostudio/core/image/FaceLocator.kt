package com.vigo.photostudio.core.image

import android.graphics.Bitmap
import android.graphics.RectF
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetector
import com.google.mlkit.vision.face.FaceDetectorOptions
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Định vị khuôn mặt (ML Kit Face Detection, offline) — CHỈ dùng để căn giữa tự động.
 * Không chỉnh sửa, biến dạng hay thay đổi khuôn mặt.
 */
@Singleton
class FaceLocator @Inject constructor() {
    private var detector: FaceDetector? = null

    private fun client(): FaceDetector = detector ?: FaceDetection.getClient(
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_NONE)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_NONE)
            .build()
    ).also { detector = it }

    /** Trả về khung mặt lớn nhất ở tọa độ chuẩn hóa 0..1, hoặc null nếu không thấy. */
    suspend fun locateLargestFace(bitmap: Bitmap): RectF? = runCatching {
        val faces = client().process(InputImage.fromBitmap(bitmap, 0)).await()
        val f = faces.maxByOrNull { it.boundingBox.width() * it.boundingBox.height() } ?: return@runCatching null
        val b = f.boundingBox
        RectF(
            b.left / bitmap.width.toFloat(),
            b.top / bitmap.height.toFloat(),
            b.right / bitmap.width.toFloat(),
            b.bottom / bitmap.height.toFloat(),
        )
    }.getOrNull()

    fun release() {
        detector?.close()
        detector = null
    }
}
