package com.modernsmbsync.ui.navigation

import android.content.Context
import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.app.ActivityOptionsCompat
import androidx.navigation.compose.ComposeNavigator
import androidx.navigation.testing.TestNavHostController
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.modernsmbsync.AppContainer
import com.modernsmbsync.data.db.AppDatabase
import com.modernsmbsync.domain.model.SmbConnection
import com.modernsmbsync.domain.model.SmbCredential
import com.modernsmbsync.domain.model.SmbResult
import com.modernsmbsync.fakes.FakeCredentialRepository
import com.modernsmbsync.fakes.FakeLocalFileRepository
import com.modernsmbsync.fakes.FakeNetworkMonitor
import com.modernsmbsync.fakes.FakeSettingsRepository
import com.modernsmbsync.fakes.FakeSmbGateway
import kotlinx.coroutines.runBlocking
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

    private val pickedTree = "content://com.android.externalstorage.documents/tree/primary%3APictures"
    private val localFiles = FakeLocalFileRepository().apply {
        addTree(pickedTree, mapOf("a.jpg" to "a", "2024/b.jpg" to "b"))
    }

    /** Answers every launched picker with [pickedTree]. */
    private val pickerOwner = object : ActivityResultRegistryOwner {
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(
                requestCode: Int,
                contract: ActivityResultContract<I, O>,
                input: I,
                options: ActivityOptionsCompat?,
            ) {
                dispatchResult(requestCode, Uri.parse(pickedTree))
            }
        }
    }

    private val connection = SmbConnection("nas", "share", "", "user", "")
    private val gateway = FakeSmbGateway().apply {
        runBlocking {
            (open(connection, SmbCredential("pw".toCharArray())) as SmbResult.Ok).value.ensureDirectories("2024")
        }
    }
    private val settings = FakeSettingsRepository(smbConnection = connection)

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
    }

    private fun launch(settings: FakeSettingsRepository = this.settings) {
        val container = AppContainer(
            ApplicationProvider.getApplicationContext(),
            settingsRepository = settings,
            credentialRepository = FakeCredentialRepository("pw"),
            smbGateway = gateway,
            networkMonitor = FakeNetworkMonitor(),
            localFileRepository = localFiles,
            database = database,
        )
        compose.setContent {
            navController = TestNavHostController(LocalContext.current).apply {
                navigatorProvider.addNavigator(ComposeNavigator())
            }
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides pickerOwner) {
                AppNavHost(navController, container)
            }
        }
    }

    @After
    fun tearDown() = database.close()

    private fun currentRoute() = navController.currentDestination?.route

    private fun waitForText(text: String) =
        compose.waitUntil { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    private fun assertOpensAndReturns(entryPoint: String, route: String) {
        launch()
        compose.onNodeWithText(entryPoint).performClick()
        compose.waitForIdle()
        assertEquals(route, currentRoute())

        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitForIdle()
        assertEquals(Routes.HOME, currentRoute())
    }

    @Test
    fun startsAtHome() {
        launch()
        assertEquals(Routes.HOME, currentRoute())
    }

    @Test
    fun localFolderOpensAndReturns() = assertOpensAndReturns("Select local folder", Routes.LOCAL_FOLDER)

    @Test
    fun selectedFolderIsShownOnHomeAfterBack() {
        launch()
        compose.onNodeWithText("Select local folder").performClick()
        compose.onNodeWithText("Select folder").performClick()
        compose.waitUntil { compose.onAllNodesWithText("Internal storage/Pictures").fetchSemanticsNodes().isNotEmpty() }

        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitForIdle()

        assertEquals(Routes.HOME, currentRoute())
        compose.waitUntil { compose.onAllNodesWithText("2 files").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Internal storage/Pictures").assertExists()
    }

    @Test
    fun serverRowOpensAndReturns() = assertOpensAndReturns("Server", Routes.SMB_CONFIG)

    @Test
    fun remoteFolderOpensAndReturns() = assertOpensAndReturns("Remote folder", Routes.REMOTE_FOLDER)

    @Test
    fun savingTheServerOpensTheRemoteFolder() {
        launch()
        compose.onNodeWithText("Server").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Save").performScrollTo().performClick()
        compose.onNodeWithText("Save anyway").performClick()
        compose.waitForIdle()

        assertEquals(Routes.REMOTE_FOLDER, currentRoute())
        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitForIdle()
        assertEquals(Routes.HOME, currentRoute())
    }

    @Test
    fun selectingAFolderReturnsHomeWithThePath() {
        launch()
        compose.onNodeWithText("Remote folder").performClick()
        waitForText("2024")

        compose.onNodeWithText("2024").performClick()
        waitForText("Select this folder")
        compose.waitUntil { compose.onAllNodesWithText("2024").fetchSemanticsNodes().size == 1 }
        compose.onNodeWithText("Select this folder").performClick()
        compose.waitForIdle()

        assertEquals(Routes.HOME, currentRoute())
        waitForText("\\\\nas\\share\\2024")
    }

    @Test
    fun remoteFolderIsNotReachableWithoutAServer() {
        launch(FakeSettingsRepository())

        compose.onNodeWithText("Remote folder").performClick()
        compose.waitForIdle()

        assertEquals(Routes.HOME, currentRoute())
    }
}
