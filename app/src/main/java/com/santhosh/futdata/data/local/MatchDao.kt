package com.santhosh.futdata.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MatchDao {
    @Insert
    suspend fun insertMatch(match: Match): Long

    @Query("SELECT * FROM matches ORDER BY importedAt DESC")
    fun getAllMatches(): Flow<List<Match>>

    /** Fallback match for re-imports of files that predate the events table (no events to match on yet). */
    @Query("SELECT id FROM matches WHERE fileName = :fileName LIMIT 1")
    suspend fun findIdByFileName(fileName: String): Long?

    @Query("DELETE FROM matches WHERE id = :matchId")
    suspend fun deleteMatchById(matchId: Long)
}
