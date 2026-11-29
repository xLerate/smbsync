package com.modernsmbsync.data.db

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.modernsmbsync.data.local.database.AppDatabase
import com.modernsmbsync.data.local.database.entity.OperationLogEntity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OperationLogDaoCharacterizationTest {
    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() = db.close()

    private fun entry(op: String, ts: Long, severity: String, path: String = "f$ts") = OperationLogEntity().apply {
        operationId = op
        timestamp = ts
        this.severity = severity
        filePath = path
        action = "COPIED"
        reason = null
    }

    @Test
    fun getLogsForOperation_returnsOnlyThatOperationOrderedByTimestamp() {
        val dao = db.operationLogDao()
        dao.insert(entry("op1", 300, "INFO"))
        dao.insert(entry("op1", 100, "ERROR"))
        dao.insert(entry("op2", 200, "INFO"))
        assertEquals(listOf(100L, 300L), dao.getLogsForOperation("op1").map { it.timestamp })
    }

    @Test
    fun getLogsBySeverity_andCount() {
        val dao = db.operationLogDao()
        dao.insert(entry("op1", 1, "ERROR"))
        dao.insert(entry("op1", 2, "INFO"))
        dao.insert(entry("op1", 3, "ERROR"))
        dao.insert(entry("op2", 4, "ERROR"))
        assertEquals(listOf(1L, 3L), dao.getLogsBySeverity("ERROR", "op1").map { it.timestamp })
        assertEquals(2, dao.getLogCount("op1", "ERROR"))
        assertEquals(0, dao.getLogCount("op1", "CRITICAL"))
    }

    @Test
    fun deleteOldLogs_removesEntriesBeforeCutoff() {
        val dao = db.operationLogDao()
        dao.insert(entry("op1", 100, "INFO"))
        dao.insert(entry("op1", 200, "INFO"))
        dao.insert(entry("op1", 300, "INFO"))
        assertEquals(1, dao.deleteOldLogs(200))
        assertEquals(listOf(200L, 300L), dao.getLogsForOperation("op1").map { it.timestamp })
    }
}
