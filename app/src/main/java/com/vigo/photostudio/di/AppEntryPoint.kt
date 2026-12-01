package com.vigo.photostudio.di

import com.vigo.photostudio.core.export.ExportEngine
import com.vigo.photostudio.core.image.BitmapLoader
import com.vigo.photostudio.core.image.SegmentationEngine
import com.vigo.photostudio.data.repository.Workspace
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Truy cập các singleton từ nơi không được Hilt inject (kiểm thử trên thiết bị). */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface AppEntryPoint {
    fun workspace(): Workspace
    fun bitmapLoader(): BitmapLoader
    fun exportEngine(): ExportEngine
    fun segmentation(): SegmentationEngine
}
