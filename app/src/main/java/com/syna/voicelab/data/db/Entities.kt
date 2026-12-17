package com.syna.voicelab.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "voice_profiles")
data class VoiceProfileEntity(
    @PrimaryKey val id: String,
    val displayName: String,
    val samplePath: String,
    val originalSamplePath: String?,
    val sampleRateHz: Int,
    val durationMs: Long,
    val transcript: String?,
    val languageCode: String,
    val consentConfirmed: Boolean,
    val createdAtEpochMs: Long,
    /** TTS engine this language-specific profile was validated for. */
    val ttsEngine: String? = null,
    /** Model revision active when the profile was validated, when available. */
    val modelVersion: String? = null,
    /** Local validation state (validated, needs_transcript, unvalidated). */
    val validationState: String = "validated",
)

@Entity(tableName = "installed_models")
data class InstalledModelEntity(
    @PrimaryKey val id: String,
    val manifestJson: String,
    val directoryPath: String,
    val installedAtEpochMs: Long,
    val isActive: Boolean,
)

@Entity(tableName = "generation_history")
data class GenerationEntity(
    @PrimaryKey val id: String,
    val text: String,
    val normalizedText: String,
    val languageCode: String,
    val modelId: String,
    val voiceProfileId: String,
    val outputPath: String,
    val durationMs: Long,
    val createdAtEpochMs: Long,
)

@Entity(tableName = "pronunciation_rules")
data class PronunciationRuleEntity(
    @PrimaryKey val id: String,
    val languageCode: String,
    val source: String,
    val replacement: String,
    val enabled: Boolean,
    val caseInsensitive: Boolean,
)
