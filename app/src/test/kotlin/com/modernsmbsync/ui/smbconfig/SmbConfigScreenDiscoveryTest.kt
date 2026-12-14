package com.modernsmbsync.ui.smbconfig

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.modernsmbsync.data.discovery.DiscoveredServer
import com.modernsmbsync.data.discovery.DiscoveryProtocol
import com.modernsmbsync.data.discovery.DiscoveryUnavailableReason
import com.modernsmbsync.domain.model.ShareInfo
import com.modernsmbsync.domain.model.SmbErrorType
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SmbConfigScreenDiscoveryTest {
    @get:Rule
    val compose = createComposeRule()

    private val events = mutableListOf<SmbConfigEvent>()
    private val valid = SmbConfigUiState(
        host = "nas",
        share = "photos",
        username = "ronald",
        password = "secret",
        isLoading = false,
    )
    private val nas = DiscoveredServer("192.168.1.20", "NAS-Wohnzimmer", DiscoveryProtocol.DNS_SD, isCurrent = true)
    private val desktop = DiscoveredServer("192.168.1.35", "DESKTOP-RONALD", DiscoveryProtocol.WS_DISCOVERY)

    private fun show(state: SmbConfigUiState) = compose.setContent {
        SmbConfigScreen(state = state, onEvent = { events += it })
    }

    @Test
    fun bothListIconsOpenTheirPicker() {
        show(valid)

        compose.onNodeWithTag("smb_find_servers").assertIsEnabled().performClick()
        compose.onNodeWithTag("smb_choose_share").assertIsEnabled().performClick()
        compose.onNodeWithContentDescription("Choose server").assertExists()
        compose.onNodeWithContentDescription("Choose share").assertExists()

        assertEquals(listOf(SmbConfigEvent.FindServers, SmbConfigEvent.ChooseShare), events)
    }

    @Test
    fun chooseShareIsDisabledWithAHintWithoutCredentials() {
        show(valid.copy(password = ""))

        compose.onNodeWithTag("smb_choose_share").assertIsNotEnabled()
        compose.onNodeWithText("Enter server, user name and password to list shares").assertExists()
    }

    @Test
    fun scanningShowsTheGrowingListFullScreenAndStop() {
        show(valid.copy(discovery = DiscoveryState.Scanning(listOf(nas.copy(isCurrent = false), desktop))))

        compose.onNodeWithTag("picker_server").assertIsDisplayed()
        compose.onNodeWithTag("smb_host").assertDoesNotExist()
        compose.onNodeWithTag("picker_status").assertTextContains("Searching for servers", substring = true)
        compose.onNodeWithText("DESKTOP-RONALD").assertExists()
        compose.onNodeWithTag("picker_refresh").assertDoesNotExist()
        compose.onNodeWithTag("picker_stop").performClick()
        compose.onNodeWithTag("discovery_item_192.168.1.35").performClick()

        assertEquals(listOf(SmbConfigEvent.StopDiscovery, SmbConfigEvent.ServerPicked("192.168.1.35")), events)
    }

    @Test
    fun finishedMarksTheCurrentServerAndOffersRefresh() {
        show(valid.copy(discovery = DiscoveryState.Finished(listOf(nas, desktop))))

        compose.onNodeWithContentDescription("Current", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("192.168.1.20").assertExists()
        compose.onNodeWithTag("picker_stop").assertDoesNotExist()
        compose.onNodeWithTag("picker_refresh").performClick()
        compose.onNodeWithTag("nav_back").performClick()

        assertEquals(listOf(SmbConfigEvent.FindServers, SmbConfigEvent.DismissDiscovery), events)
    }

    @Test
    fun emptyResultExplainsAndAllowsManualEntry() {
        show(valid.copy(discovery = DiscoveryState.Finished(emptyList())))

        compose.onNodeWithText(
            "No servers found. Some servers don't announce themselves – enter the address manually.",
        ).assertExists()
        compose.onNodeWithTag("picker_refresh").assertExists()
        compose.onNodeWithTag("picker_manual").performClick()

        assertEquals(listOf<SmbConfigEvent>(SmbConfigEvent.DismissDiscovery), events)
    }

    @Test
    fun noNetworkIsExplained() {
        show(valid.copy(discovery = DiscoveryState.Unavailable(DiscoveryUnavailableReason.NO_LOCAL_NETWORK)))

        compose.onNodeWithText("Connect to Wi-Fi or a local network to find servers.").assertExists()
    }

    @Test
    fun loadedSharesArePickableInTheSameLayout() {
        val shares = listOf(ShareInfo("media", ""), ShareInfo("photos", "Family pics"))
        show(valid.copy(shareList = ShareListState.Loaded(shares)))

        compose.onNodeWithTag("picker_share").assertExists()
        compose.onNodeWithText("Family pics").assertExists()
        compose.onNodeWithContentDescription("Current", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("picker_manual").assertExists()
        compose.onNodeWithTag("share_item_media").performClick()

        assertEquals(listOf<SmbConfigEvent>(SmbConfigEvent.SharePicked("media")), events)
    }

    @Test
    fun loadingSharesCanBeLeftWithBack() {
        show(valid.copy(shareList = ShareListState.Loading))

        compose.onNodeWithTag("picker_status").assertTextContains("Loading shares…", substring = true)
        compose.onNodeWithTag("nav_back").performClick()

        assertEquals(listOf<SmbConfigEvent>(SmbConfigEvent.DismissSharePicker), events)
    }

    @Test
    fun emptyShareListIsExplained() {
        show(valid.copy(shareList = ShareListState.Empty))

        compose.onNodeWithText("No shares available for this user.").assertExists()
    }

    @Test
    fun accessDeniedShowsTheListingMessageAndRetry() {
        show(valid.copy(shareList = ShareListState.Failed(SmbErrorType.ACCESS_DENIED)))

        compose.onNodeWithText("This server does not allow listing shares – enter the share name.").assertExists()
        compose.onNodeWithTag("picker_retry").performClick()
        compose.onNodeWithTag("picker_manual").performClick()

        assertEquals(listOf(SmbConfigEvent.ChooseShare, SmbConfigEvent.DismissSharePicker), events)
    }

    @Test
    fun otherFailuresShowTheTypedMessage() {
        show(valid.copy(shareList = ShareListState.Failed(SmbErrorType.AUTHENTICATION_FAILED)))

        compose.onNodeWithText("Sign-in failed - check username and password").assertExists()
    }
}
