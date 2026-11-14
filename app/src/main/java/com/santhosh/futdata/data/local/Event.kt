package com.santhosh.futdata.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "events", indices = [Index(value = ["matchId"])])
data class Event(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val matchId: Long,
    val statsbombEventId: String,
    val type: String,
    val team: String,
    val playerName: String,
    val minute: Int,
    val second: Int,
    val x: Float,
    val y: Float,
    val endX: Float?,
    val endY: Float?,
    val outcome: String?,
    val recipientName: String?,
    val possessionTeam: String,
    val isShotAssist: Boolean,
    val isGoalAssist: Boolean
)
