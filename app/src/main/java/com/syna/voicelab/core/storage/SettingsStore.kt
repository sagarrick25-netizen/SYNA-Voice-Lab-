package com.syna.voicelab.core.storage

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "syna_settings")

data class AppSettings(
    val appLanguage: String = "en",
    val hapticsEnabled: Boolean = true,
    val autoSaveHistory: Boolean = true,
    val reduceMotion: Boolean = false,
    val activeVoiceId: String? = null,
    val inferenceThreads: Int = 2,
    val lowMemoryMode: Boolean = true,
    val dhvaaniSteps: Int = 8,
)

class SettingsStore(private val context: Context) {
    private object Keys {
        val appLanguage = stringPreferencesKey("app_language")
        val haptics = booleanPreferencesKey("haptics_enabled")
        val autoSaveHistory = booleanPreferencesKey("auto_save_history")
        val reduceMotion = booleanPreferencesKey("reduce_motion")
        val activeVoiceId = stringPreferencesKey("active_voice_id")
        val inferenceThreads = intPreferencesKey("inference_threads")
        val lowMemoryMode = booleanPreferencesKey("low_memory_mode")
        val dhvaaniSteps = intPreferencesKey("dhvaani_steps")
    }

    val settings: Flow<AppSettings> = context.settingsDataStore.data.map { p ->
        AppSettings(
            appLanguage = p[Keys.appLanguage] ?: "en",
            hapticsEnabled = p[Keys.haptics] ?: true,
            autoSaveHistory = p[Keys.autoSaveHistory] ?: true,
            reduceMotion = p[Keys.reduceMotion] ?: false,
            activeVoiceId = p[Keys.activeVoiceId],
            inferenceThreads = (p[Keys.inferenceThreads] ?: 2).coerceIn(1, 4),
            lowMemoryMode = p[Keys.lowMemoryMode] ?: true,
            dhvaaniSteps = (p[Keys.dhvaaniSteps] ?: 8).coerceIn(1, 50),
        )
    }

    suspend fun setLanguage(value: String) = context.settingsDataStore.edit { it[Keys.appLanguage] = value }
    suspend fun setHaptics(value: Boolean) = context.settingsDataStore.edit { it[Keys.haptics] = value }
    suspend fun setAutoSaveHistory(value: Boolean) = context.settingsDataStore.edit { it[Keys.autoSaveHistory] = value }
    suspend fun setReduceMotion(value: Boolean) = context.settingsDataStore.edit { it[Keys.reduceMotion] = value }
    suspend fun setInferenceThreads(value: Int) = context.settingsDataStore.edit {
        it[Keys.inferenceThreads] = value.coerceIn(1, 4)
    }
    suspend fun setLowMemoryMode(value: Boolean) = context.settingsDataStore.edit { it[Keys.lowMemoryMode] = value }
    suspend fun setDhvaaniSteps(value: Int) = context.settingsDataStore.edit {
        it[Keys.dhvaaniSteps] = value.coerceIn(1, 50)
    }
    suspend fun setActiveVoiceId(value: String?) = context.settingsDataStore.edit {
        if (value == null) it.remove(Keys.activeVoiceId) else it[Keys.activeVoiceId] = value
    }
}
