package com.santhosh.futdata.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "shots")
data class Shot(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val matchId: Long,
    val playerName: String,
    val team: String,
    val minute: Int,
    val x: Float,
    val y: Float,
    val bodyPart: String,
    val shotType: String,
    val isGoal: Boolean,
    val statsbombXg: Float?,
    val myXg: Float?,
    val keyPassId: String? = null
)
