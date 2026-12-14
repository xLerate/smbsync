package com.modernsmbsync.ui.navigation

import android.Manifest
import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.core.app.ActivityOptionsCompat
import androidx.navigation.compose.ComposeNavigator
import androidx.navigation.testing.TestNavHostController
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.modernsmbsync.AppContainer
import com.modernsmbsync.data.db.AppDatabase
import com.modernsmbsync.domain.model.CopyOperation
import com.modernsmbsync.domain.model.LocalFolder
import com.modernsmbsync.domain.model.OperationStatus
import com.modernsmbsync.domain.model.SmbConnection
import com.modernsmbsync.domain.model.SmbCredential
import com.modernsmbsync.domain.model.SmbResult
import com.modernsmbsync.fakes.FakeCredentialRepository
import com.modernsmbsync.fakes.FakeLocalFileRepository
import com.modernsmbsync.fakes.FakeNetworkMonitor
import com.modernsmbsync.fakes.FakeSettingsRepository
import com.modernsmbsync.fakes.FakeSmbGateway
import com.modernsmbsync.service.CopyService
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w411dp-h891dp")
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

    private lateinit var container: AppContainer

    private fun launch(settings: FakeSettingsRepository = this.settings, externalRoute: String? = null) {
        container = AppContainer(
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
                AppNavHost(navController, container, externalRoute = externalRoute)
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
    fun aboutOpensAndReturns() {
        launch()
        compose.onNodeWithTag("home_about").performClick()
        compose.waitForIdle()
        assertEquals(Routes.ABOUT, currentRoute())

        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitForIdle()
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
    fun destinationWithoutAServerOpensTheDestinationScreenAndItsShareLinkTheServerForm() {
        launch(FakeSettingsRepository())

        compose.onNodeWithText("Choose server and folder").performClick()
        compose.waitForIdle()
        assertEquals(Routes.DESTINATION, currentRoute())

        compose.onNodeWithTag("dest_share").performClick()
        compose.waitForIdle()
        assertEquals(Routes.SMB_CONFIG, currentRoute())
    }

    @Test
    fun destinationOpensTheDestinationScreenAndReturns() = assertOpensAndReturns("Destination", Routes.DESTINATION)

    @Test
    fun savingTheSameShareReturnsToTheDestinationScreen() {
        launch()
        compose.onNodeWithText("Destination").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("dest_share").performClick()
        compose.waitForIdle()
        assertEquals(Routes.SMB_CONFIG, currentRoute())

        compose.onNodeWithTag("smb_domain").performTextReplacement("HOME")
        compose.onNodeWithTag("editor_save").performClick()
        compose.onNodeWithText("Save anyway").performClick()
        compose.waitForIdle()

        assertEquals(Routes.DESTINATION, currentRoute())
        waitForText("Saved")
        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitForIdle()
        assertEquals(Routes.HOME, currentRoute())
    }

    @Test
    fun anotherShareOpensTheFolderPickerAboveTheDestinationScreen() {
        launch()
        compose.onNodeWithText("Destination").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("dest_share").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("smb_share").performTextReplacement("other")
        compose.onNodeWithTag("editor_save").performClick()
        compose.onNodeWithText("Save anyway").performClick()
        compose.waitForIdle()

        assertEquals(Routes.REMOTE_FOLDER, currentRoute())
        assertEquals(listOf(Routes.HOME, Routes.DESTINATION, Routes.REMOTE_FOLDER), backStack())
        compose.onNodeWithTag("picker_folder").assertExists()
    }

    @Test
    fun selectingAFolderInThePickerShowsItOnTheDestinationScreenAndHome() {
        launch()
        compose.onNodeWithText("Destination").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("dest_folder").performClick()
        compose.waitForIdle()
        assertEquals(Routes.REMOTE_FOLDER, currentRoute())
        waitForText("2024")

        compose.onNodeWithTag("folder_item_2024").performClick()
        compose.waitUntil { compose.onAllNodesWithTag("folder_item_2024").fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithTag("folder_select").performClick()
        compose.waitForIdle()

        assertEquals(Routes.DESTINATION, currentRoute())
        waitForText("/2024")
        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitForIdle()
        assertEquals(Routes.HOME, currentRoute())
        compose.onNodeWithTag(
            "home_destination_folder",
            useUnmergedTree = true,
        ).assertTextContains("/2024", substring = true)
    }

    private fun backStack() = navController.currentBackStack.value.mapNotNull { it.destination.route }

    @Test
    fun copyNowConfirmsThenFollowsProgressToSummaryAndLogs() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        localFiles.grant(pickedTree)
        launch(FakeSettingsRepository(LocalFolder(pickedTree, "Internal storage/Pictures"), connection))
        waitForText("2 files")

        compose.onNodeWithText("Copy Now").performClick()
        waitForText("Start copy")
        compose.onNodeWithText("Start copy").performClick()
        compose.waitForIdle()

        assertEquals(Routes.COPY_PROGRESS, currentRoute())
        val operationId = checkNotNull(container.copyStateHolder.requestedId.value)
        val started = shadowOf(app).nextStartedService
        assertEquals(operationId, started.getStringExtra(CopyService.EXTRA_OPERATION_ID))

        // Stand-in for CopyService: the run starts and ends.
        val result = CopyOperation(operationId, 1, 2, OperationStatus.COMPLETED, "src", "dst", 2, 2, 2, 0, 0, 2)
        runBlocking { container.operationRepository.start(result) }
        container.copyStateHolder.tryStart()
        container.copyStateHolder.finish(result)
        waitForText("View logs")

        assertEquals(Routes.SUMMARY, currentRoute())
        assertEquals(listOf(Routes.HOME, Routes.SUMMARY), backStack())

        compose.onNodeWithText("View logs").performClick()
        compose.waitForIdle()
        assertEquals(Routes.LOGS, currentRoute())

        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitForIdle()
        assertEquals(Routes.SUMMARY, currentRoute())
        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitForIdle()
        assertEquals(Routes.HOME, currentRoute())
    }

    @Test
    fun aNotificationRouteOpensTheSummaryAboveHome() {
        launch(externalRoute = Routes.summary("op-7"))
        compose.waitForIdle()

        assertEquals(Routes.SUMMARY, currentRoute())
        assertEquals("op-7", navController.currentBackStackEntry?.arguments?.getString(Routes.ARG_OPERATION_ID))
        assertEquals(listOf(Routes.HOME, Routes.SUMMARY), backStack())
    }

    @Test
    fun unknownExternalRoutesAreIgnored() {
        launch(externalRoute = Routes.SMB_CONFIG)
        compose.waitForIdle()

        assertEquals(Routes.HOME, currentRoute())
    }
}
