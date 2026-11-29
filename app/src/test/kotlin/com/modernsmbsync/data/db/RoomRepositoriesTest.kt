package com.modernsmbsync.data.db

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.runner.RunWith

private fun inMemoryDatabase(): AppDatabase =
    Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
        .allowMainThreadQueries()
        .build()

@RunWith(AndroidJUnit4::class)
class RoomOperationRepositoryTest : OperationRepositoryContract() {
    private val db = inMemoryDatabase()
    override val operations: OperationRepository = RoomOperationRepository(db)
    override val logs: LogRepository = RoomLogRepository(db, Dispatchers.IO)

    @After
    fun tearDown() = db.close()
}

@RunWith(AndroidJUnit4::class)
class RoomLogRepositoryTest : LogRepositoryContract() {
    private val db = inMemoryDatabase()
    override val operations: OperationRepository = RoomOperationRepository(db)
    override val logs: LogRepository = RoomLogRepository(db, Dispatchers.IO)

    @After
    fun tearDown() = db.close()
}
