package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AudioChannelMode
import com.example.data.model.AudioFormat
import com.example.data.model.LanguageMode
import com.example.data.model.NamingPattern
import com.example.data.model.RecordingSettings
import com.example.data.model.StorageMode
import com.example.data.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.sadaDataStore: DataStore<Preferences> by preferencesDataStore(name = "sada_settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val FORMAT = stringPreferencesKey("audio_format")
        val SAMPLE_RATE = intPreferencesKey("sample_rate")
        val BITRATE = intPreferencesKey("bitrate")
        val CHANNELS = intPreferencesKey("channels")
        val STORAGE_MODE = stringPreferencesKey("storage_mode")
        val SAF_TREE_URI = stringPreferencesKey("saf_tree_uri")
        val SAF_DISPLAY_NAME = stringPreferencesKey("saf_display_name")
        val NAMING_PATTERN = stringPreferencesKey("naming_pattern")
        val NAMING_PREFIX = stringPreferencesKey("naming_prefix")
        val NEXT_SEQ = intPreferencesKey("next_sequence_number")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val HAPTICS = booleanPreferencesKey("haptics_enabled")
        val LANGUAGE = stringPreferencesKey("language_mode")
    }

    val settingsFlow: Flow<RecordingSettings> = context.sadaDataStore.data
        .catch { ex ->
            if (ex is IOException) emit(emptyPreferences()) else throw ex
        }
        .map { prefs ->
            RecordingSettings(
                format = AudioFormat.fromName(prefs[Keys.FORMAT]),
                sampleRate = prefs[Keys.SAMPLE_RATE] ?: 44100,
                bitrate = prefs[Keys.BITRATE] ?: 128000,
                channelMode = AudioChannelMode.fromCount(prefs[Keys.CHANNELS] ?: 1),
                storageMode = StorageMode.fromName(prefs[Keys.STORAGE_MODE]),
                safTreeUri = prefs[Keys.SAF_TREE_URI],
                safDisplayName = prefs[Keys.SAF_DISPLAY_NAME],
                namingPattern = NamingPattern.fromName(prefs[Keys.NAMING_PATTERN]),
                namingPrefix = prefs[Keys.NAMING_PREFIX]?.ifBlank { "Sada" } ?: "Sada",
                nextSequenceNumber = prefs[Keys.NEXT_SEQ] ?: 1,
                themeMode = ThemeMode.fromName(prefs[Keys.THEME_MODE]),
                dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: false,
                hapticsEnabled = prefs[Keys.HAPTICS] ?: true,
                languageMode = LanguageMode.fromName(prefs[Keys.LANGUAGE])
            )
        }

    suspend fun getCurrentSettings(): RecordingSettings = settingsFlow.first()

    suspend fun setFormat(format: AudioFormat) {
        context.sadaDataStore.edit { it[Keys.FORMAT] = format.name }
    }

    suspend fun setSampleRate(sampleRate: Int) {
        context.sadaDataStore.edit { it[Keys.SAMPLE_RATE] = sampleRate }
    }

    suspend fun setBitrate(bitrate: Int) {
        context.sadaDataStore.edit { it[Keys.BITRATE] = bitrate }
    }

    suspend fun setChannelMode(mode: AudioChannelMode) {
        context.sadaDataStore.edit { it[Keys.CHANNELS] = mode.count }
    }

    suspend fun setStorageMode(mode: StorageMode) {
        context.sadaDataStore.edit { it[Keys.STORAGE_MODE] = mode.name }
    }

    suspend fun setSafFolder(uriString: String?, displayName: String?) {
        context.sadaDataStore.edit {
            if (uriString != null) {
                it[Keys.SAF_TREE_URI] = uriString
                it[Keys.SAF_DISPLAY_NAME] = displayName ?: uriString
                it[Keys.STORAGE_MODE] = StorageMode.SAF.name
            } else {
                it.remove(Keys.SAF_TREE_URI)
                it.remove(Keys.SAF_DISPLAY_NAME)
                if (StorageMode.fromName(it[Keys.STORAGE_MODE]) == StorageMode.SAF) {
                    it[Keys.STORAGE_MODE] = StorageMode.INTERNAL.name
                }
            }
        }
    }

    suspend fun setNamingPattern(pattern: NamingPattern) {
        context.sadaDataStore.edit { it[Keys.NAMING_PATTERN] = pattern.name }
    }

    suspend fun setNamingPrefix(prefix: String) {
        val sanitized = prefix.trim().take(24).ifBlank { "Sada" }
        context.sadaDataStore.edit { it[Keys.NAMING_PREFIX] = sanitized }
    }

    suspend fun consumeNextSequenceNumber(): Int {
        var current = 1
        context.sadaDataStore.edit { prefs ->
            current = prefs[Keys.NEXT_SEQ] ?: 1
            prefs[Keys.NEXT_SEQ] = current + 1
        }
        return current
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.sadaDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.sadaDataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        context.sadaDataStore.edit { it[Keys.HAPTICS] = enabled }
    }

    suspend fun setLanguageMode(mode: LanguageMode) {
        context.sadaDataStore.edit { it[Keys.LANGUAGE] = mode.name }
    }
}
