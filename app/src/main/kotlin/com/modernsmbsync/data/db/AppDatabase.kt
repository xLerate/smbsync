package com.modernsmbsync.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

/** Schema v1 (data-model.md); later changes need tested migrations, never destructive fallback. */
@Database(entities = [CopyOperationEntity::class, OperationLogEntity::class], version = 1, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun copyOperationDao(): CopyOperationDao

    abstract fun operationLogDao(): OperationLogDao

    companion object {
        const val NAME = "modernsmbsync_database"
    }
}
