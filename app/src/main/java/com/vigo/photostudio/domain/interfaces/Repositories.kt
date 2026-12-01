package com.vigo.photostudio.domain.interfaces

import com.vigo.photostudio.core.export.ExportFormat
import com.vigo.photostudio.domain.models.PhotoSizePreset
import com.vigo.photostudio.domain.models.PhysicalSize
import kotlinx.coroutines.flow.Flow

data class ExportRecord(
    val id: Long,
    val uri: String,
    val fileName: String,
    val mime: String,
    val width: Int,
    val height: Int,
    val dpi: Int,
    val sizeBytes: Long,
    val module: String,
    val createdAt: Long,
)

data class ExportPreferences(
    val format: ExportFormat = ExportFormat.JPG,
    val quality: Int = 95,
    val dpi: Int = 300,
)

interface HistoryRepository {
    fun observe(): Flow<List<ExportRecord>>
    suspend fun add(record: ExportRecord)
    suspend fun delete(id: Long)
    suspend fun clear()
}

interface SizeRepository {
    /** Preset mặc định + kích thước tùy chỉnh đã lưu. */
    fun observePhotoSizes(): Flow<List<PhotoSizePreset>>
    suspend fun saveCustom(name: String, size: PhysicalSize)
    suspend fun deleteCustom(presetId: String)
}

interface SettingsRepository {
    val exportPreferences: Flow<ExportPreferences>
    suspend fun saveExportPreferences(p: ExportPreferences)
}
