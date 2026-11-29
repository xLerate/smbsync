package com.modernsmbsync.ui.home

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.modernsmbsync.domain.model.SmbConnection
import com.modernsmbsync.ui.localfolder.LocalFolderUiState
import com.modernsmbsync.ui.navigation.Routes
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HomeScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val routes = mutableListOf<String>()

    private fun show(state: HomeUiState) = compose.setContent {
        HomeScreen(state = state, onNavigate = { routes += it })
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
    fun serverCardShowsTheUncPath() {
        show(HomeUiState(smbConnection = SmbConnection("nas", "photos", "", "ronald", "")))

        compose.onNodeWithTag("home_server_path", useUnmergedTree = true).assertTextEquals("\\\\nas\\photos")
    }

    @Test
    fun unconfiguredServerOpensTheConfiguration() {
        show(HomeUiState())

        compose.onNodeWithText("Server not configured").performClick()

        assertEquals(listOf(Routes.SMB_CONFIG), routes)
    }

    @Test
    fun remoteCardShowsTheFullPathAndOpensTheBrowser() {
        show(HomeUiState(smbConnection = SmbConnection("nas", "photos", "", "ronald", "a/b")))

        compose.onNodeWithTag("home_server_path", useUnmergedTree = true).assertTextEquals("\\\\nas\\photos")
        compose.onNodeWithTag("home_remote_path", useUnmergedTree = true)
            .assertTextEquals("\\\\nas\\photos\\a\\b")
            .performClick()

        assertEquals(listOf(Routes.REMOTE_FOLDER), routes)
    }

    @Test
    fun emptyRemotePathIsTheShareRoot() {
        show(HomeUiState(smbConnection = SmbConnection("nas", "photos", "", "ronald", "")))

        compose.onNodeWithTag("home_remote_path", useUnmergedTree = true).assertTextEquals("Share root")
    }
}
