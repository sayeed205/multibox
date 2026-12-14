package com.hitarashi.multibox.data.database

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface TransitionDao {

    @Upsert
    suspend fun setRule(rule: TransitionRuleEntity)

    @Upsert
    suspend fun setRules(rules: List<TransitionRuleEntity>)

    @Query("SELECT * FROM transition_rules WHERE playlistId = :playlistId AND fromTrackId IS NULL AND toTrackId IS NULL")
    fun getPlaylistDefaultRule(playlistId: String): Flow<TransitionRuleEntity?>

    @Query("SELECT * FROM transition_rules WHERE playlistId = :playlistId AND fromTrackId = :fromTrackId AND toTrackId = :toTrackId")
    fun getSpecificRule(playlistId: String, fromTrackId: String, toTrackId: String): Flow<TransitionRuleEntity?>

    @Query("SELECT * FROM transition_rules WHERE playlistId = :playlistId")
    fun getAllRulesForPlaylist(playlistId: String): Flow<List<TransitionRuleEntity>>

    @Query("DELETE FROM transition_rules WHERE id = :ruleId")
    suspend fun deleteRule(ruleId: Long)

    @Query("DELETE FROM transition_rules WHERE playlistId = :playlistId AND fromTrackId IS NULL AND toTrackId IS NULL")
    suspend fun deletePlaylistDefaultRule(playlistId: String)

    @Query("DELETE FROM transition_rules WHERE playlistId = :playlistId")
    suspend fun deleteRulesForPlaylist(playlistId: String)

    @Query("DELETE FROM transition_rules WHERE playlistId = :playlistId AND (fromTrackId = :trackId OR toTrackId = :trackId)")
    suspend fun deleteRulesForTrack(playlistId: String, trackId: String)

    @Query("SELECT * FROM transition_rules")
    suspend fun getAllRulesOnce(): List<TransitionRuleEntity>

    @Query("DELETE FROM transition_rules")
    suspend fun clearAllRules()

    @Transaction
    suspend fun replaceAllRules(rules: List<TransitionRuleEntity>) {
        clearAllRules()
        if (rules.isNotEmpty()) setRules(rules)
    }
}
