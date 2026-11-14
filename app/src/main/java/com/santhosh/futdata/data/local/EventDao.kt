package com.santhosh.futdata.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface EventDao {
    @Insert
    suspend fun insertEvents(events: List<Event>)

    @Query("SELECT * FROM events WHERE matchId = :matchId ORDER BY minute ASC, second ASC")
    fun getEventsForMatch(matchId: Long): Flow<List<Event>>

    @Query("SELECT * FROM events")
    fun getAllEvents(): Flow<List<Event>>

    @Query("DELETE FROM events WHERE matchId = :matchId")
    suspend fun deleteEventsForMatch(matchId: Long)

    /** Used to detect a re-import of the same StatsBomb match: any overlapping event id means it's the same match. */
    @Query("SELECT DISTINCT matchId FROM events WHERE statsbombEventId IN (:statsbombEventIds) LIMIT 1")
    suspend fun findMatchIdByAnyEventId(statsbombEventIds: List<String>): Long?
}
