package com.modernsmbsync.data.db

import com.modernsmbsync.fakes.FakeLogRepository
import com.modernsmbsync.fakes.FakeOperationRepository

class FakeOperationRepositoryTest : OperationRepositoryContract() {
    override val logs = FakeLogRepository()
    override val operations = FakeOperationRepository(logs)
}

class FakeLogRepositoryTest : LogRepositoryContract() {
    override val logs = FakeLogRepository()
    override val operations = FakeOperationRepository(logs)
}
