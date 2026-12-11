package com.syna.voicelab.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [VoiceProfileEntity::class, InstalledModelEntity::class, GenerationEntity::class, PronunciationRuleEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class SynaDatabase : RoomDatabase() {
    abstract fun voiceProfileDao(): VoiceProfileDao
    abstract fun installedModelDao(): InstalledModelDao
    abstract fun generationDao(): GenerationDao
    abstract fun pronunciationRuleDao(): PronunciationRuleDao
}
