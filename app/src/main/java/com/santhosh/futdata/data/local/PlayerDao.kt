package com.santhosh.futdata.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PlayerDao {
    @Insert
    suspend fun insertPlayer(player: Player): Long

    @Insert
    suspend fun insertPlayers(players: List<Player>)

    @Query("SELECT playerName FROM players WHERE matchId = :matchId")
    suspend fun getPlayerNamesForMatch(matchId: Long): List<String>

    @Query("SELECT * FROM players WHERE matchId = :matchId")
    fun getPlayersForMatch(matchId: Long): Flow<List<Player>>

    @Query("SELECT * FROM players")
    fun getAllPlayers(): Flow<List<Player>>

    @Query("DELETE FROM players WHERE matchId = :matchId")
    suspend fun deletePlayersForMatch(matchId: Long)
}
