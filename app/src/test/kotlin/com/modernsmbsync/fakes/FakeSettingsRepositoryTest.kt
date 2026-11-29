package com.modernsmbsync.fakes

import com.modernsmbsync.data.settings.SettingsRepository
import com.modernsmbsync.data.settings.SettingsRepositoryContract

class FakeSettingsRepositoryTest : SettingsRepositoryContract() {
    private val fake = FakeSettingsRepository()

    // The fake holds its state in memory, so "re-creating" it returns the same instance.
    override fun newRepository(): SettingsRepository = fake
}
