package com.modernsmbsync.ui.home

import android.Manifest
import android.app.Application
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityOptionsCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.modernsmbsync.R
import com.modernsmbsync.domain.filter.FileFilter
import com.modernsmbsync.domain.model.CopyOperation
import com.modernsmbsync.domain.model.OperationStatus
import com.modernsmbsync.domain.model.SmbConnection
import com.modernsmbsync.ui.localfolder.LocalFolderUiState
import com.modernsmbsync.ui.navigation.Routes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w411dp-h891dp")
class HomeScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val routes = mutableListOf<String>()
    private val events = mutableListOf<HomeEvent>()
    private val permissionRequests = mutableListOf<Any?>()

    /** Answers every permission request with "denied". */
    private val registryOwner = object : ActivityResultRegistryOwner {
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(
                requestCode: Int,
                contract: ActivityResultContract<I, O>,
                input: I,
                options: ActivityOptionsCompat?,
            ) {
                permissionRequests += input
                dispatchResult(requestCode, false)
            }
        }
    }

    private val ready = HomeUiState(
        local = LocalFolderUiState.Selected("Internal storage/Pictures", 2, 6),
        smbConnection = SmbConnection("nas", "share", "", "user", "backup"),
        hasPassword = true,
    )

    private fun show(state: HomeUiState) = compose.setContent {
        CompositionLocalProvider(LocalActivityResultRegistryOwner provides registryOwner) {
            HomeScreen(state = state, onNavigate = { routes += it }, onEvent = { events += it })
        }
    }

    private fun grantNotifications() = shadowOf(ApplicationProvider.getApplicationContext<Application>())
        .grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

    @Test
    fun aboutIconOpensAbout() {
        show(ready)

        compose.onNodeWithTag("home_about").assertContentDescriptionEquals("About").performClick()

        assertEquals(listOf(Routes.ABOUT), routes)
    }

    @Test
    fun localFolderCardShowsPathAndCount() {
        show(HomeUiState(local = LocalFolderUiState.Selected("Internal storage/DCIM", 42, 1_000)))

        compose.onNodeWithTag("home_local_path", useUnmergedTree = true).assertTextEquals("Internal storage/DCIM")
        compose.onNodeWithTag("home_local_count", useUnmergedTree = true).assertTextEquals("42 files")
    }

    @Test
    fun noFolderShowsNotSelectedAndOpensThePicker() {
        show(HomeUiState(local = LocalFolderUiState.NotSelected()))

        compose.onNodeWithText("No local folder selected").assertExists()
        compose.onNodeWithText("Select local folder").performClick()

        assertEquals(listOf(Routes.LOCAL_FOLDER), routes)
    }

    @Test
    fun stepsAreInOrderAndTitledWithoutNumbers() {
        show(ready)

        val tops = listOf("step_local", "step_destination", "step_copy").map {
            compose.onNodeWithTag(it).fetchSemanticsNode().boundsInRoot.top
        }
        assertEquals(tops.sorted(), tops)
        compose.onNodeWithText("Local folder").assertExists()
        compose.onNodeWithText("Destination").assertExists()
        compose.onNodeWithText("Copy").assertExists()
        compose.onNodeWithTag("step_state_destination", useUnmergedTree = true).assertContentDescriptionEquals("Ready")
        compose.onNodeWithTag("step_state_copy", useUnmergedTree = true).assertContentDescriptionEquals("Ready")
    }

    @Test
    fun stepsAreAccessibleTouchTargets() {
        show(ready)

        listOf("step_local", "step_destination").forEach {
            compose.onNodeWithTag(it).assertHasClickAction().assertHeightIsAtLeast(48.dp)
        }
        compose.onNodeWithText("Copy now").assertHeightIsAtLeast(48.dp)
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land")
    fun onWideScreensContentAndCopyKeepAReadableWidth() {
        show(ready)

        compose.onNodeWithTag("step_local").assertWidthAtMost(600.dp)
        compose.onNodeWithText("Copy now").assertWidthAtMost(600.dp)
    }

    @Test
    fun unconfiguredDestinationOpensTheDestinationScreen() {
        show(HomeUiState())

        compose.onNodeWithText("Choose server and folder").assertExists()
        compose.onNodeWithTag("step_destination").performClick()

        assertEquals(listOf(Routes.DESTINATION), routes)
        compose.onNodeWithTag(
            "step_state_destination",
            useUnmergedTree = true,
        ).assertContentDescriptionEquals("Not set")
        compose.onNodeWithTag("step_state_copy", useUnmergedTree = true).assertContentDescriptionEquals("Blocked")
    }

    @Test
    fun configuredDestinationShowsShareThenFolderAndOpensTheDestinationScreen() {
        show(ready.copy(smbConnection = SmbConnection("nas", "photos", "", "ronald", "a/b")))

        compose.onNodeWithTag("home_destination_share", useUnmergedTree = true).assertTextEquals("\\\\nas\\photos")
        compose.onNodeWithTag("home_destination_folder", useUnmergedTree = true).assertTextEquals("/a/b")
        compose.onNodeWithTag("step_destination").performClick()

        assertEquals(listOf(Routes.DESTINATION), routes)
    }

    @Test
    fun folderLineCombinesRootFolderAndPatternAsEntered() {
        show(
            HomeUiState(
                smbConnection = SmbConnection("nas", "photos", "", "ronald", "Handy"),
                pathPattern = "{year}/{month}",
            ),
        )

        compose.onNodeWithTag("home_destination_folder", useUnmergedTree = true)
            .assertTextEquals("/Handy/{year}/{month}")
    }

    @Test
    fun restrictiveFilterIsShownAsThirdLine() {
        show(
            HomeUiState(
                smbConnection = SmbConnection("nas", "photos", "", "ronald", "a"),
                fileFilter = FileFilter.NEW_SETUP_DEFAULT,
            ),
        )

        compose.onNodeWithTag("home_destination_filter", useUnmergedTree = true)
            .assertTextEquals("Images, Videos · All time")
    }

    @Test
    fun noFilterLineWhenEverythingIsCopied() {
        show(
            HomeUiState(smbConnection = SmbConnection("nas", "photos", "", "ronald", "a"), fileFilter = FileFilter.ALL),
        )

        compose.onNodeWithTag("home_destination_filter", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun theShareRootShowsASlashAsFolder() {
        show(ready.copy(smbConnection = SmbConnection("nas", "photos", "", "ronald", "")))

        compose.onNodeWithTag("home_destination_share", useUnmergedTree = true).assertTextEquals("\\\\nas\\photos")
        compose.onNodeWithTag("home_destination_folder", useUnmergedTree = true).assertTextEquals("/")
    }

    @Test
    fun aResetFolderAsksForAFolderAndBlocksCopy() {
        show(ready.copy(smbConnection = SmbConnection("nas", "media", "", "ronald", "", remoteFolderSelected = false)))

        compose.onNodeWithTag("home_destination_share", useUnmergedTree = true).assertTextEquals("\\\\nas\\media")
        compose.onNodeWithTag("home_destination_folder", useUnmergedTree = true).assertTextEquals("Select a folder")
        compose.onNodeWithTag("step_state_destination", useUnmergedTree = true)
            .assertContentDescriptionEquals("Needs attention")
        compose.onNodeWithText("Select a remote folder first").assertExists()
        compose.onNodeWithText("Copy now").assertIsNotEnabled()
        compose.onNodeWithTag("step_destination").performClick()

        assertEquals(listOf(Routes.DESTINATION), routes)
    }

    @Test
    fun aMissingPasswordNeedsAttention() {
        show(ready.copy(hasPassword = false))

        compose.onNodeWithText("Password missing").assertExists()
    }

    @Test
    fun copyNowSendsTheEvent() {
        show(ready)

        compose.onNodeWithText("Copy now").performClick()

        assertEquals(listOf<HomeEvent>(HomeEvent.CopyNow), events)
    }

    @Test
    fun blockersAreListedAndDisableCopyNow() {
        show(ready.copy(hasPassword = false, isOnline = false))

        compose.onNodeWithText("Save the server password").assertExists()
        compose.onNodeWithText("No network connection").assertExists()
        compose.onNodeWithText("Copy now").assertIsNotEnabled()
    }

    @Test
    fun thePreflightShowsAProgressIndicator() {
        show(ready.copy(copyStep = CopyStep.Checking))

        compose.onNodeWithTag("home_copy_checking").assertExists()
        compose.onNodeWithText("Checking server…").assertExists()
    }

    @Test
    fun aFailedPreflightShowsTheTypedMessage() {
        show(ready.copy(copyStep = CopyStep.Failed(R.string.smb_error_path_not_found)))

        compose.onNodeWithTag("home_copy_error", useUnmergedTree = true).assertTextEquals("Remote folder not found")
    }

    @Test
    fun anEmptyFolderShowsTheExactMessage() {
        show(ready.copy(copyStep = CopyStep.Failed(R.string.home_copy_empty)))

        compose.onNodeWithTag("home_copy_error", useUnmergedTree = true).assertTextEquals(
            "No files found in selected folder or subfolders. Please select a different folder or add files.",
        )
    }

    @Test
    fun theConfirmationShowsOnlyTheTargetAndConfirms() {
        grantNotifications()
        show(ready.copy(copyStep = CopyStep.Confirm))

        compose.onNodeWithText("Copy to \\\\nas\\share\\backup?").assertExists()
        compose.onNodeWithText("Start copy").performClick()

        assertEquals(listOf<HomeEvent>(HomeEvent.Confirm), events)
        assertEquals(emptyList<Any?>(), permissionRequests)
    }

    @Test
    fun theConfirmationNamesTheTargetFolderWithThePattern() {
        grantNotifications()
        show(ready.copy(copyStep = CopyStep.Confirm, pathPattern = "Photos/{year}"))

        compose.onNodeWithText("Copy to \\\\nas\\share\\backup\\Photos\\{year}?").assertExists()
    }

    @Test
    fun undecidedNotificationsShowTheRationaleThenAskAndStillStartWhenDenied() {
        show(ready.copy(copyStep = CopyStep.Confirm))

        compose.onNodeWithText("Start copy").performClick()
        compose.onNodeWithText("Copy notifications").assertExists()
        assertEquals(emptyList<HomeEvent>(), events)

        compose.onNodeWithText("Continue").performClick()

        assertEquals(listOf<Any?>(Manifest.permission.POST_NOTIFICATIONS), permissionRequests)
        assertEquals(listOf<HomeEvent>(HomeEvent.Confirm), events)
        compose.onNodeWithText("Notifications are off. The copy runs anyway; open the app to see its result.")
            .assertExists()
    }

    @Test
    fun aRunningCopyOpensTheProgress() {
        show(ready.copy(isRunning = true))

        compose.onNodeWithText("Copy in progress").performClick()

        assertEquals(listOf(Routes.COPY_PROGRESS), routes)
        assertEquals(emptyList<HomeEvent>(), events)
    }

    @Test
    fun anInterruptedLastCopyShowsTheBannerWithItsLog() {
        val interrupted = CopyOperation("op-9", 1, 2, OperationStatus.INTERRUPTED, "src", "dst", 2, 6, 1, 0, 0, 4)
        show(ready.copy(lastOperation = interrupted))

        compose.onNodeWithText("Last copy was interrupted").assertExists()
        compose.onNodeWithText("View log").performClick()

        assertEquals(listOf(Routes.logs("op-9")), routes)
    }

    private fun SemanticsNodeInteraction.assertWidthAtMost(max: Dp) {
        val bounds = getBoundsInRoot()
        assertTrue("width ${bounds.right - bounds.left} > $max", bounds.right - bounds.left <= max)
    }
}
