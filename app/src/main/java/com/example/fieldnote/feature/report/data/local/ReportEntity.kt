package com.example.fieldnote.feature.report.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "reports",
    indices = [Index(value = ["submissionId"], unique = true)]
)
data class ReportEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val status: String = "PENDING",
    @ColumnInfo(defaultValue = "0")
    val timeStamp: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "''")
    val location: String = "",
    @ColumnInfo(defaultValue = "''")
    val description: String = "",
    val submissionId: String? = null,
    @ColumnInfo(defaultValue = "''")
    val photoPaths: String = ""
)