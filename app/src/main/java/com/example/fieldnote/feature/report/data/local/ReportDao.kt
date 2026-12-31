package com.example.fieldnote.feature.report.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface ReportDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(report: ReportEntity): Long

    @Query("DELETE FROM reports WHERE submissionId = :key AND status = 'DRAFT'")
    suspend fun deleteDraft(key: String): Int

    @Query("SELECT * FROM reports ORDER BY id DESC")
    suspend fun getReportsOnce(): List<ReportEntity>

    @Query("SELECT * FROM reports ORDER BY timeStamp DESC, id DESC")
    fun observeReports(): Flow<List<ReportEntity>>


    @Query("SELECT * FROM reports WHERE submissionId = :key AND status = 'DRAFT' LIMIT 1")
    suspend fun getDraft(key: String): ReportEntity


    @Query(
        """
    UPDATE reports
    SET title = :title,
        location = :location,
        description = :description,
        timeStamp = :timeStamp,
        status = :status
    WHERE submissionId = :key AND status = 'DRAFT'"""
    )
    suspend fun updateDraftRow(
        key: String,
        title: String,
        location: String,
        description: String,
        timeStamp: Long,
        status: String
    ): Int


    @Query("""
        DELETE FROM reports
        WHERE status = 'PENDING' AND submissionId IN (:submissionIds)
    """)
    suspend fun deletePendingBySubmissionIds(submissionIds: List<String>): Int

    @Query("SELECT * FROM reports WHERE id = :reportId AND status = 'PENDING' LIMIT 1")
    suspend fun getPendingReport(reportId: Long): ReportEntity?

    @Query("SELECT id FROM reports WHERE status = 'PENDING'")
    suspend fun getPendingReportIds(): List<Long>

    @Transaction
    suspend fun saveDraft(report: ReportEntity) {
        require(report.title.isNotBlank()) { "Draft title is required" }
        val key = requireNotNull(report.submissionId)
        val updated = report.run {
            updateDraftRow(
                key = key,
                title = title,
                location = location,
                description = description,
                timeStamp = timeStamp,
                status = "DRAFT"
            )
        }
        if (updated == 0) {
            insert(report.copy(status = "DRAFT"))
        }
    }

    @Transaction
    suspend fun submitReport(report: ReportEntity) {
        val key = requireNotNull(report.submissionId)
        val updated = report.run {
            updateDraftRow(
                key = key,
                title = title,
                location = location,
                description = description,
                timeStamp = timeStamp,
                status = "PENDING"
            )
        }
        if (updated == 0) {
            insert(report.copy(status = "PENDING"))
        }
    }

}