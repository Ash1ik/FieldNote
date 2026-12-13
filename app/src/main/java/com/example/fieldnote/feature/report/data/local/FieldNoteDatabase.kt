package com.example.fieldnote.feature.report.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase


@Database(
    entities = [ReportEntity::class],
    version = 2,
    exportSchema = false
)
abstract class FieldNoteDatabase : RoomDatabase() {
    abstract fun reportDao(): ReportDao
}

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "ALTER TABLE reports ADD COLUMN timeStamp INTEGER NOT NULL DEFAULT 0"
        )
    }
}
