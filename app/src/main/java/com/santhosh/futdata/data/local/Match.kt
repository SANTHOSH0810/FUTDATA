package com.santhosh.futdata.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "matches")
data class Match(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fileName: String,
    val homeTeam: String,
    val awayTeam: String,
    val importedAt: Long,
    @ColumnInfo(defaultValue = "statsbomb") val source: String = "statsbomb"
)
