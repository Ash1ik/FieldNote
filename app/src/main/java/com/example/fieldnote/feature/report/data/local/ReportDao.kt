package com.example.fieldnote.feature.report.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ReportDao {
    @Insert
    suspend fun insert(report: ReportEntity): Long

    @Query("SELECT * FROM reports ORDER BY id DESC")
    suspend fun getReportsOnce(): List<ReportEntity>

    @Query("SELECT * FROM reports ORDER BY id DESC")
    fun observeReports(): Flow<List<ReportEntity>>
}