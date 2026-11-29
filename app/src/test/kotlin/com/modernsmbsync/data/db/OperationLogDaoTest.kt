package com.modernsmbsync.data.db

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OperationLogDaoTest {
    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() = db.close()

    private fun operation(id: String) = CopyOperationEntity(id, 0, null, "RUNNING", "src", "dst", 0, 0, 0, 0, 0, 0)

    private fun entry(op: String, ts: Long, severity: String) = OperationLogEntity(
        operationId = op,
        timestamp = ts,
        severity = severity,
        action = "COPIED",
        filePath = "f$ts",
        message = "m",
    )

    @Test
    fun entriesReturnsOnlyThatOperationAndSeveritiesOrderedByTimestamp() = runTest {
        db.copyOperationDao().insert(operation("op1"))
        db.copyOperationDao().insert(operation("op2"))
        val dao = db.operationLogDao()
        dao.insertAll(
            listOf(
                entry("op1", 300, "INFO"),
                entry("op1", 100, "ERROR"),
                entry("op1", 200, "ERROR"),
                entry("op2", 50, "ERROR"),
            ),
        )
        assertEquals(listOf(100L, 200L), dao.entries("op1", listOf("ERROR")).first().map { it.timestamp })
        assertEquals(listOf(100L, 200L, 300L), dao.all("op1").map { it.timestamp })
    }

    @Test
    fun deletingAnOperationCascadesToItsLogs() = runTest {
        db.copyOperationDao().insert(operation("op1"))
        db.operationLogDao().insertAll(listOf(entry("op1", 1, "INFO")))
        db.copyOperationDao().pruneKeepingLatest(0)
        assertEquals(emptyList<OperationLogEntity>(), db.operationLogDao().all("op1"))
    }
}
