package com.santhosh.futdata.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "import_logs")
data class ImportLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fileName: String,
    val importedAt: Long,
    val shotsImported: Int,
    val status: String,
    val errorMessage: String?
)
