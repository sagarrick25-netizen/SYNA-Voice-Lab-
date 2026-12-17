package com.syna.voicelab.data.repository

import com.syna.voicelab.data.db.GenerationDao
import com.syna.voicelab.data.db.GenerationEntity
import com.syna.voicelab.data.db.InstalledModelDao
import com.syna.voicelab.data.db.InstalledModelEntity
import com.syna.voicelab.data.db.PronunciationRuleDao
import com.syna.voicelab.data.db.PronunciationRuleEntity
import com.syna.voicelab.data.db.VoiceProfileDao
import com.syna.voicelab.data.db.VoiceProfileEntity
import com.syna.voicelab.domain.model.InstalledModel
import com.syna.voicelab.domain.model.ModelManifest
import com.syna.voicelab.domain.model.TtsEngineType
import com.syna.voicelab.domain.model.VoiceProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class VoiceRepository(
    private val profiles: VoiceProfileDao,
    private val models: InstalledModelDao,
    private val history: GenerationDao,
    private val rules: PronunciationRuleDao,
    private val json: Json,
) {
    fun observeProfiles(): Flow<List<VoiceProfile>> = profiles.observeAll().map { rows -> rows.map { it.toDomain() } }
    fun observeModels(): Flow<List<InstalledModel>> = models.observeAll().map { rows -> rows.mapNotNull { it.toDomainOrNull() } }
    fun observeHistory(): Flow<List<GenerationEntity>> = history.observeRecent()
    fun observeRules(): Flow<List<PronunciationRuleEntity>> = rules.observeAll()
    suspend fun profile(id: String): VoiceProfile? = profiles.get(id)?.toDomain()
    suspend fun activeModel(): InstalledModel? = models.getActive()?.toDomainOrNull()
    suspend fun saveProfile(profile: VoiceProfile) = profiles.upsert(profile.toEntity())
    suspend fun deleteProfile(id: String) = profiles.delete(id)
    suspend fun renameProfile(id: String, name: String) {
        val current = profiles.get(id) ?: error("Voice profile no longer exists.")
        profiles.upsert(current.copy(displayName = name))
    }
    suspend fun saveModel(model: InstalledModel) = models.upsert(model.toEntity())
    suspend fun activateModel(id: String) { models.clearActive(); models.setActive(id) }
    suspend fun deleteModel(id: String) = models.delete(id)
    suspend fun saveRule(rule: PronunciationRuleEntity) = rules.upsert(rule)
    suspend fun deleteRule(id: String) = rules.delete(id)
    suspend fun saveHistory(item: GenerationEntity) = history.insert(item)
    suspend fun historyForProfile(profileId: String): List<GenerationEntity> = history.getForProfile(profileId)
    suspend fun deleteHistoryForProfile(profileId: String) = history.deleteForProfile(profileId)
    suspend fun deleteHistory(id: String) = history.delete(id)
    suspend fun clearHistory() = history.clear()

    private fun VoiceProfileEntity.toDomain() = VoiceProfile(
        id = id,
        displayName = displayName,
        samplePath = samplePath,
        originalSamplePath = originalSamplePath,
        sampleRateHz = sampleRateHz,
        durationMs = durationMs,
        transcript = transcript,
        languageCode = languageCode,
        consentConfirmed = consentConfirmed,
        createdAtEpochMs = createdAtEpochMs,
        ttsEngine = ttsEngine?.let { value -> runCatching { TtsEngineType.valueOf(value) }.getOrNull() },
        modelVersion = modelVersion,
        validationState = validationState,
    )

    private fun VoiceProfile.toEntity() = VoiceProfileEntity(
        id = id,
        displayName = displayName,
        samplePath = samplePath,
        originalSamplePath = originalSamplePath,
        sampleRateHz = sampleRateHz,
        durationMs = durationMs,
        transcript = transcript,
        languageCode = languageCode,
        consentConfirmed = consentConfirmed,
        createdAtEpochMs = createdAtEpochMs,
        ttsEngine = ttsEngine?.name,
        modelVersion = modelVersion,
        validationState = validationState,
    )

    private fun InstalledModelEntity.toDomainOrNull(): InstalledModel? = runCatching {
        InstalledModel(json.decodeFromString<ModelManifest>(manifestJson), directoryPath, installedAtEpochMs, isActive)
    }.getOrNull()

    private fun InstalledModel.toEntity() = InstalledModelEntity(manifest.id, json.encodeToString(ModelManifest.serializer(), manifest), directoryPath, installedAtEpochMs, isActive)
}
