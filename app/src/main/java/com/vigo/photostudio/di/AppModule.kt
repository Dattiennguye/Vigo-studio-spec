package com.vigo.photostudio.di

import android.content.Context
import androidx.room.Room
import com.vigo.photostudio.data.database.AppDatabase
import com.vigo.photostudio.data.database.CustomSizeDao
import com.vigo.photostudio.data.database.ExportHistoryDao
import com.vigo.photostudio.data.preferences.SettingsStore
import com.vigo.photostudio.data.repository.HistoryRepositoryImpl
import com.vigo.photostudio.data.repository.SizeRepositoryImpl
import com.vigo.photostudio.domain.interfaces.HistoryRepository
import com.vigo.photostudio.domain.interfaces.SettingsRepository
import com.vigo.photostudio.domain.interfaces.SizeRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, "vigo_photo_studio.db").build()

    @Provides
    fun provideHistoryDao(db: AppDatabase): ExportHistoryDao = db.exportHistoryDao()

    @Provides
    fun provideCustomSizeDao(db: AppDatabase): CustomSizeDao = db.customSizeDao()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
    @Binds
    abstract fun bindHistory(impl: HistoryRepositoryImpl): HistoryRepository

    @Binds
    abstract fun bindSizes(impl: SizeRepositoryImpl): SizeRepository

    @Binds
    abstract fun bindSettings(impl: SettingsStore): SettingsRepository
}
