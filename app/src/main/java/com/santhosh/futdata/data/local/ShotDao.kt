package com.santhosh.futdata.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ShotDao {
    @Insert
    suspend fun insertShot(shot: Shot): Long

    @Insert
    suspend fun insertShots(shots: List<Shot>)

    @Update
    suspend fun updateShots(shots: List<Shot>)

    @Query("SELECT * FROM shots WHERE matchId = :matchId ORDER BY minute ASC")
    fun getShotsForMatch(matchId: Long): Flow<List<Shot>>

    @Query("SELECT * FROM shots")
    fun getAllShots(): Flow<List<Shot>>

    @Query("SELECT * FROM shots")
    suspend fun getAllShotsOnce(): List<Shot>

    @Query("DELETE FROM shots WHERE id = :id")
    suspend fun deleteShotById(id: Long)

    @Query("DELETE FROM shots WHERE matchId = :matchId")
    suspend fun deleteShotsForMatch(matchId: Long)
}
