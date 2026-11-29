package com.modernsmbsync.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(entities = [OperationLogEntity::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun operationLogDao(): OperationLogDao

    companion object {
        const val NAME = "modernsmbsync_database"
    }
}
