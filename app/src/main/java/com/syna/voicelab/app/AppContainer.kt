package com.syna.voicelab.app

import android.content.Context
import androidx.room.Room
import com.syna.voicelab.core.audio.AndroidAudioDecoder
import com.syna.voicelab.core.audio.PcmAudioPlayer
import com.syna.voicelab.core.audio.VoiceRecorder
import com.syna.voicelab.core.audio.VoiceSampleManager
import com.syna.voicelab.core.diagnostics.DiagnosticsManager
import com.syna.voicelab.core.model.ModelPackageInstaller
import com.syna.voicelab.core.storage.SettingsStore
import com.syna.voicelab.data.db.SynaDatabase
import com.syna.voicelab.data.repository.VoiceRepository
import com.syna.voicelab.engine.DeviceMemoryGuard
import com.syna.voicelab.engine.VoiceCloningEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.serialization.json.Json

class AppContainer(context: Context) {
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
    val database: SynaDatabase = Room.databaseBuilder(context, SynaDatabase::class.java, "syna_voice_lab.db")
        .addMigrations(SynaDatabase.MIGRATION_1_2)
        .build()
    val repository = VoiceRepository(
        database.voiceProfileDao(), database.installedModelDao(), database.generationDao(), database.pronunciationRuleDao(), json,
    )
    val audioDecoder = AndroidAudioDecoder(context)
    val voiceSamples = VoiceSampleManager(context, audioDecoder)
    val voiceRecorder = VoiceRecorder(context)
    val modelInstaller = ModelPackageInstaller(context, json)
    val settings = SettingsStore(context)
    val diagnostics = DiagnosticsManager(context)
    val memoryGuard = DeviceMemoryGuard(context)
    val engine = VoiceCloningEngine(memoryGuard)
    val player = PcmAudioPlayer()
}
