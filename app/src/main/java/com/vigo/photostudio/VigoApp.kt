package com.vigo.photostudio

import android.app.Application
import android.content.ComponentCallbacks2
import com.vigo.photostudio.core.image.FaceLocator
import com.vigo.photostudio.core.image.SegmentationEngine
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class VigoApp : Application() {
    @Inject lateinit var segmentation: SegmentationEngine
    @Inject lateinit var faces: FaceLocator

    /** Hệ thống báo thiếu bộ nhớ → giải phóng model ML (sẽ tự tạo lại khi cần). */
    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
            segmentation.release()
            faces.release()
        }
    }
}
