package com.syna.voicelab.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [VoiceProfileEntity::class, InstalledModelEntity::class, GenerationEntity::class, PronunciationRuleEntity::class],
    version = 2,
    exportSchema = true,
)
abstract class SynaDatabase : RoomDatabase() {
    abstract fun voiceProfileDao(): VoiceProfileDao
    abstract fun installedModelDao(): InstalledModelDao
    abstract fun generationDao(): GenerationDao
    abstract fun pronunciationRuleDao(): PronunciationRuleDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE voice_profiles ADD COLUMN ttsEngine TEXT")
                db.execSQL("ALTER TABLE voice_profiles ADD COLUMN modelVersion TEXT")
                db.execSQL("ALTER TABLE voice_profiles ADD COLUMN validationState TEXT NOT NULL DEFAULT 'validated'")
            }
        }
    }
}
