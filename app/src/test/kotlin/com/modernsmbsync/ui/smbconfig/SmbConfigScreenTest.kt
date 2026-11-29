package com.modernsmbsync.ui.smbconfig

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.modernsmbsync.domain.model.SmbErrorType
import com.modernsmbsync.domain.model.SmbValidationError.Field
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SmbConfigScreenTest {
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

    private fun show(state: SmbConfigUiState) = compose.setContent {
        SmbConfigScreen(state = state, onEvent = { events += it })
    }

    private val isPassword = SemanticsMatcher.keyIsDefined(SemanticsProperties.Password)

    @Test
    fun showsAllFields() {
        show(valid)

        listOf("smb_host", "smb_share", "smb_domain", "smb_username", "smb_password").forEach {
            compose.onNodeWithTag(it).assertExists()
        }
        compose.onNodeWithText("Domain (optional)", useUnmergedTree = true).assertExists()
    }

    @Test
    fun passwordIsMaskedUntilShown() {
        show(valid)

        compose.onNodeWithTag("smb_password").assert(isPassword)
        compose.onNodeWithContentDescription("Show password").performClick()
        compose.onNodeWithTag("smb_password").assert(!isPassword)
        compose.onNodeWithContentDescription("Hide password").assertExists()
    }

    @Test
    fun storedPasswordShowsPlaceholder() {
        show(valid.copy(password = "", hasStoredPassword = true))

        compose.onNodeWithText("••••••", useUnmergedTree = true).assertExists()
    }

    @Test
    fun showsInlineErrors() {
        show(valid.copy(host = "bad host!", touched = setOf(Field.HOST)))

        compose.onNodeWithText("\"bad host!\" is not a valid server name or IP address", useUnmergedTree = true)
            .assertExists()
    }

    @Test
    fun showsThePreview() {
        show(valid)

        compose.onNodeWithTag("smb_preview").assertTextEquals("\\\\nas\\photos")
    }

    @Test
    fun testingShowsAnIndicator() {
        show(valid.copy(test = ConnectionTestState.Testing))

        compose.onNodeWithTag("smb_testing").assertExists()
    }

    @Test
    fun successShowsDialectAndBadges() {
        show(valid.copy(test = ConnectionTestState.Success("SMB_3_1_1", signed = true, encrypted = true)))

        compose.onNodeWithText("SMB_3_1_1", substring = true).assertExists()
        compose.onNodeWithText("Encrypted").assertExists()
        compose.onNodeWithText("Signed").assertExists()
    }

    @Test
    fun failureShowsTheTypedMessage() {
        show(valid.copy(test = ConnectionTestState.Failed(SmbErrorType.AUTHENTICATION_FAILED)))

        compose.onNodeWithText("Sign-in failed - check username and password").assertExists()
    }

    @Test
    fun testAndSaveEmitEvents() {
        show(valid)

        compose.onNodeWithText("Test connection").performClick()
        compose.onNodeWithText("Save").performClick()

        assertEquals(listOf(SmbConfigEvent.TestConnection, SmbConfigEvent.Save), events)
    }

    @Test
    fun untestedWarningConfirmsSave() {
        show(valid.copy(showUntestedWarning = true))

        compose.onNodeWithText("Connection was not tested").assertExists()
        compose.onNodeWithText("Save anyway").performClick()

        assertEquals(listOf<SmbConfigEvent>(SmbConfigEvent.ConfirmSave), events)
    }
}
