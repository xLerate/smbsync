package com.modernsmbsync.data.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File

class SettingsRepositoryTest : SettingsRepositoryContract() {
    @get:Rule
    val tmp = TemporaryFolder()

    private var scope: CoroutineScope? = null

    private val file: File by lazy { File(tmp.root, "settings.preferences_pb") }

    // DataStore allows one active instance per file, so the previous one is cancelled before re-creating.
    override fun newRepository(): SettingsRepository {
        scope?.cancel()
        val newScope = CoroutineScope(Dispatchers.IO + SupervisorJob()).also { scope = it }
        return DataStoreSettingsRepository(PreferenceDataStoreFactory.create(scope = newScope) { file })
    }

    @After
    fun tearDown() {
        scope?.cancel()
    }
}
