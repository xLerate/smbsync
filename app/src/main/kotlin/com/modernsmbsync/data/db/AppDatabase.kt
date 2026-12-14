package com.modernsmbsync.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** Schema v2 (data-model.md); changes need tested migrations, never destructive fallback. */
@Database(entities = [CopyOperationEntity::class, OperationLogEntity::class], version = 2, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun copyOperationDao(): CopyOperationDao

    abstract fun operationLogDao(): OperationLogDao

    companion object {
        const val NAME = "modernsmbsync_database"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE copy_operations ADD COLUMN filtered_files INTEGER NOT NULL DEFAULT 0")
            }
        }
    }
}
