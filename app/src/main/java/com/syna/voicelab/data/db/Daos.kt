package com.syna.voicelab.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface VoiceProfileDao {
    @Query("SELECT * FROM voice_profiles ORDER BY createdAtEpochMs DESC") fun observeAll(): Flow<List<VoiceProfileEntity>>
    @Query("SELECT * FROM voice_profiles WHERE id = :id LIMIT 1") suspend fun get(id: String): VoiceProfileEntity?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsert(profile: VoiceProfileEntity)
    @Query("DELETE FROM voice_profiles WHERE id = :id") suspend fun delete(id: String)
}

@Dao
interface InstalledModelDao {
    @Query("SELECT * FROM installed_models ORDER BY installedAtEpochMs DESC") fun observeAll(): Flow<List<InstalledModelEntity>>
    @Query("SELECT * FROM installed_models WHERE id = :id LIMIT 1") suspend fun get(id: String): InstalledModelEntity?
    @Query("SELECT * FROM installed_models WHERE isActive = 1 LIMIT 1") suspend fun getActive(): InstalledModelEntity?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsert(model: InstalledModelEntity)
    @Query("UPDATE installed_models SET isActive = 0") suspend fun clearActive()
    @Query("UPDATE installed_models SET isActive = 1 WHERE id = :id") suspend fun setActive(id: String)
    @Query("DELETE FROM installed_models WHERE id = :id") suspend fun delete(id: String)
}

@Dao
interface GenerationDao {
    @Query("SELECT * FROM generation_history ORDER BY createdAtEpochMs DESC LIMIT 100") fun observeRecent(): Flow<List<GenerationEntity>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insert(item: GenerationEntity)
    @Query("SELECT * FROM generation_history WHERE voiceProfileId = :profileId") suspend fun getForProfile(profileId: String): List<GenerationEntity>
    @Query("DELETE FROM generation_history WHERE voiceProfileId = :profileId") suspend fun deleteForProfile(profileId: String)
    @Query("DELETE FROM generation_history WHERE id = :id") suspend fun delete(id: String)
    @Query("DELETE FROM generation_history") suspend fun clear()
}

@Dao
interface PronunciationRuleDao {
    @Query("SELECT * FROM pronunciation_rules ORDER BY languageCode, source") fun observeAll(): Flow<List<PronunciationRuleEntity>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsert(rule: PronunciationRuleEntity)
    @Query("DELETE FROM pronunciation_rules WHERE id = :id") suspend fun delete(id: String)
}
