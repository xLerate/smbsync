package com.modernsmbsync.ui.navigation

import android.content.Context
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation.compose.ComposeNavigator
import androidx.navigation.testing.TestNavHostController
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.modernsmbsync.AppContainer
import com.modernsmbsync.data.db.AppDatabase
import com.modernsmbsync.domain.model.SmbConnection
import com.modernsmbsync.fakes.FakeCredentialRepository
import com.modernsmbsync.fakes.FakeNetworkMonitor
import com.modernsmbsync.fakes.FakeSettingsRepository
import com.modernsmbsync.fakes.FakeSmbGateway
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppNavHostTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var navController: TestNavHostController
    private lateinit var database: AppDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        val container = AppContainer(
            context,
            settingsRepository = FakeSettingsRepository(smbConnection = SmbConnection("nas", "share", "", "user", "")),
            credentialRepository = FakeCredentialRepository(),
            smbGateway = FakeSmbGateway(),
            networkMonitor = FakeNetworkMonitor(),
            database = database,
        )
        compose.setContent {
            navController = TestNavHostController(LocalContext.current).apply {
                navigatorProvider.addNavigator(ComposeNavigator())
            }
            AppNavHost(navController, container)
        }
    }

    @After
    fun tearDown() = database.close()

    private fun currentRoute() = navController.currentDestination?.route

    private fun assertOpensAndReturns(entryPoint: String, route: String) {
        compose.onNodeWithText(entryPoint).performClick()
        compose.waitForIdle()
        assertEquals(route, currentRoute())

        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitForIdle()
        assertEquals(Routes.HOME, currentRoute())
    }

    @Test
    fun startsAtHome() = assertEquals(Routes.HOME, currentRoute())

    @Test
    fun localFolderOpensAndReturns() = assertOpensAndReturns("Local Folder", Routes.LOCAL_FOLDER)

    @Test
    fun smbConnectionOpensAndReturns() = assertOpensAndReturns("SMB Connection", Routes.SMB_CONFIG)

    @Test
    fun remoteFolderOpensAndReturns() = assertOpensAndReturns("Remote Folder", Routes.REMOTE_FOLDER)
}
