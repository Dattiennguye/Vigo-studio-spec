package com.vigo.photostudio.data.repository

import com.vigo.photostudio.data.database.CustomSizeDao
import com.vigo.photostudio.data.database.CustomSizeEntity
import com.vigo.photostudio.data.database.ExportHistoryDao
import com.vigo.photostudio.data.database.ExportRecordEntity
import com.vigo.photostudio.domain.interfaces.ExportRecord
import com.vigo.photostudio.domain.interfaces.HistoryRepository
import com.vigo.photostudio.domain.interfaces.SizeRepository
import com.vigo.photostudio.domain.models.PhotoSizePreset
import com.vigo.photostudio.domain.models.PhysicalSize
import com.vigo.photostudio.domain.models.SizeCatalog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class HistoryRepositoryImpl @Inject constructor(
    private val dao: ExportHistoryDao,
) : HistoryRepository {
    override fun observe(): Flow<List<ExportRecord>> = dao.observeAll().map { list ->
        list.map {
            ExportRecord(it.id, it.uri, it.fileName, it.mime, it.width, it.height, it.dpi, it.sizeBytes, it.module, it.createdAt)
        }
    }

    override suspend fun add(record: ExportRecord) {
        dao.insert(
            ExportRecordEntity(
                uri = record.uri, fileName = record.fileName, mime = record.mime,
                width = record.width, height = record.height, dpi = record.dpi,
                sizeBytes = record.sizeBytes, module = record.module, createdAt = record.createdAt,
            )
        )
    }

    override suspend fun delete(id: Long) = dao.delete(id)
    override suspend fun clear() = dao.clear()
}

@Singleton
class SizeRepositoryImpl @Inject constructor(
    private val dao: CustomSizeDao,
) : SizeRepository {
    override fun observePhotoSizes(): Flow<List<PhotoSizePreset>> = dao.observeAll().map { custom ->
        SizeCatalog.photoPresets + custom.map {
            PhotoSizePreset(
                id = "custom_${it.id}",
                name = it.name,
                size = PhysicalSize(it.widthMm, it.heightMm),
                isIdPhoto = true,
                isCustom = true,
            )
        }
    }

    override suspend fun saveCustom(name: String, size: PhysicalSize) {
        dao.insert(CustomSizeEntity(name = name, widthMm = size.widthMm, heightMm = size.heightMm, createdAt = System.currentTimeMillis()))
    }

    override suspend fun deleteCustom(presetId: String) {
        presetId.removePrefix("custom_").toLongOrNull()?.let { dao.delete(it) }
    }
}
