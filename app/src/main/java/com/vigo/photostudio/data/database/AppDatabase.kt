package com.vigo.photostudio.data.database

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

/** Lịch sử các file đã xuất (chỉ lưu thông tin, không sao chép ảnh). */
@Entity(tableName = "export_history")
data class ExportRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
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

/** Kích thước ảnh tùy chỉnh người dùng lưu lại. */
@Entity(tableName = "custom_sizes")
data class CustomSizeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val widthMm: Double,
    val heightMm: Double,
    val createdAt: Long,
)

@Dao
interface ExportHistoryDao {
    @Query("SELECT * FROM export_history ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<ExportRecordEntity>>

    @Insert
    suspend fun insert(e: ExportRecordEntity): Long

    @Query("DELETE FROM export_history WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM export_history")
    suspend fun clear()
}

@Dao
interface CustomSizeDao {
    @Query("SELECT * FROM custom_sizes ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<CustomSizeEntity>>

    @Insert
    suspend fun insert(e: CustomSizeEntity): Long

    @Query("DELETE FROM custom_sizes WHERE id = :id")
    suspend fun delete(id: Long)
}

@Database(entities = [ExportRecordEntity::class, CustomSizeEntity::class], version = 1, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun exportHistoryDao(): ExportHistoryDao
    abstract fun customSizeDao(): CustomSizeDao
}
