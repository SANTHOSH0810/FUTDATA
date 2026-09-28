package com.santhosh.futdata.data.local

import androidx.room.Dao
import androidx.room.Insert

@Dao
interface ImportLogDao {
    @Insert
    suspend fun insertLog(log: ImportLog): Long
}
