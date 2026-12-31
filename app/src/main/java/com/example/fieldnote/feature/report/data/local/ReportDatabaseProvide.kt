package com.example.fieldnote.feature.report.data.local

import android.content.Context
import androidx.room.Room

object ReportDatabaseProvide {
    private var database : FieldNoteDatabase? = null

    @Synchronized
    fun reportsDatabase(context: Context): FieldNoteDatabase {
        return database ?: Room.databaseBuilder(
            context.applicationContext,
            FieldNoteDatabase::class.java,
            "fieldnote-report-lab.db"
        )
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
            .build().also { database = it }
    }
}