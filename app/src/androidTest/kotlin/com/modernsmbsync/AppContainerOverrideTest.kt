package com.modernsmbsync

import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.modernsmbsync.fakes.FakeCredentialRepository
import com.modernsmbsync.fakes.FakeNetworkMonitor
import com.modernsmbsync.fakes.FakeSettingsRepository
import com.modernsmbsync.fakes.FakeSmbGateway
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppContainerOverrideTest {
    @Test
    fun mainActivityUsesTheAssignedContainer() {
        val app = ApplicationProvider.getApplicationContext<ModernSmbSyncApp>()
        val container = AppContainer(
            app,
            settingsRepository = FakeSettingsRepository(),
            credentialRepository = FakeCredentialRepository(),
            smbGateway = FakeSmbGateway(),
            networkMonitor = FakeNetworkMonitor(),
        )
        app.container = container

        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { assertSame(container, it.container) }
        }
    }
}
