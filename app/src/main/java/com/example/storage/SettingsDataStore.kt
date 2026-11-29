package com.example.storage

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemePreference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.pdfMasterSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "pdf_master_settings"
)

enum class CompressionLevel(
    val label: String,
    val description: String,
    val jpegQuality: Float,
    val maxImageDimension: Int
) {
    LOW("Low Compression", "Best visual quality, gentle image optimization", 0.85f, 2000),
    MEDIUM("Recommended", "Balanced clarity and significant size savings", 0.65f, 1400),
    HIGH("Extreme", "Maximum size reduction for compact sharing", 0.42f, 960)
}

data class UserSettings(
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val defaultCompression: CompressionLevel = CompressionLevel.MEDIUM,
    val autoCleanCache: Boolean = true
)

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val THEME = stringPreferencesKey("theme_preference")
        val DEFAULT_COMPRESSION = stringPreferencesKey("default_compression")
        val AUTO_CLEAN_CACHE = booleanPreferencesKey("auto_clean_cache")
    }

    val settingsFlow: Flow<UserSettings> = context.pdfMasterSettingsDataStore.data.map { prefs ->
        val theme = prefs[Keys.THEME]?.let {
            runCatching { ThemePreference.valueOf(it) }.getOrDefault(ThemePreference.SYSTEM)
        } ?: ThemePreference.SYSTEM

        val compression = prefs[Keys.DEFAULT_COMPRESSION]?.let {
            runCatching { CompressionLevel.valueOf(it) }.getOrDefault(CompressionLevel.MEDIUM)
        } ?: CompressionLevel.MEDIUM

        val autoClean = prefs[Keys.AUTO_CLEAN_CACHE] ?: true
        UserSettings(
            themePreference = theme,
            defaultCompression = compression,
            autoCleanCache = autoClean
        )
    }

    suspend fun setThemePreference(theme: ThemePreference) {
        context.pdfMasterSettingsDataStore.edit { it[Keys.THEME] = theme.name }
    }

    suspend fun setDefaultCompression(level: CompressionLevel) {
        context.pdfMasterSettingsDataStore.edit { it[Keys.DEFAULT_COMPRESSION] = level.name }
    }

    suspend fun setAutoCleanCache(enabled: Boolean) {
        context.pdfMasterSettingsDataStore.edit { it[Keys.AUTO_CLEAN_CACHE] = enabled }
    }
}
