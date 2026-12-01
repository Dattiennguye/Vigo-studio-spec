package com.vigo.photostudio.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.vigo.photostudio.core.export.ExportFormat
import com.vigo.photostudio.domain.interfaces.ExportPreferences
import com.vigo.photostudio.domain.interfaces.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore by preferencesDataStore(name = "vigo_settings")

@Singleton
class SettingsStore @Inject constructor(
    @ApplicationContext private val context: Context,
) : SettingsRepository {
    private val kFormat = stringPreferencesKey("export_format")
    private val kQuality = intPreferencesKey("export_quality")
    private val kDpi = intPreferencesKey("export_dpi")

    override val exportPreferences: Flow<ExportPreferences> = context.dataStore.data.map { p ->
        ExportPreferences(
            format = p[kFormat]?.let { name -> ExportFormat.values().firstOrNull { it.name == name } } ?: ExportFormat.JPG,
            quality = p[kQuality] ?: 95,
            dpi = p[kDpi] ?: 300,
        )
    }

    override suspend fun saveExportPreferences(p: ExportPreferences) {
        context.dataStore.edit {
            it[kFormat] = p.format.name
            it[kQuality] = p.quality
            it[kDpi] = p.dpi
        }
    }
}
