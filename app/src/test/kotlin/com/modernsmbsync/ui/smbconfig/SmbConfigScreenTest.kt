package com.modernsmbsync.ui.smbconfig

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.modernsmbsync.domain.model.SmbErrorType
import com.modernsmbsync.domain.model.SmbValidationError.Field
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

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

    private fun renderedPassword(): String {
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithTag("smb_password").performSemanticsAction(SemanticsActions.GetTextLayoutResult) {
            it(layouts)
        }
        return layouts.first().layoutInput.text.text
    }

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

        assertEquals("••••••", renderedPassword())
        compose.onNodeWithTag("smb_password").performScrollTo()
        compose.onNodeWithContentDescription("Show password").performClick()
        compose.onNodeWithContentDescription("Hide password").assertExists()
        assertEquals("secret", renderedPassword())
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
    fun thePreviewIsHiddenUntilAServerIsEntered() {
        show(SmbConfigUiState(isLoading = false))

        compose.onNodeWithTag("smb_preview").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land")
    fun onWideScreensFieldsAndSaveKeepAReadableWidth() {
        show(valid)

        compose.onNodeWithTag("smb_host").assertWidthAtMost(600.dp)
        compose.onNodeWithTag("editor_save").assertWidthAtMost(600.dp)
    }

    @Test
    fun testingShowsAnIndicator() {
        show(valid.copy(test = ConnectionTestState.Testing))

        compose.onNodeWithTag("smb_testing").assertExists()
    }

    @Test
    fun successShowsDialectAndBadges() {
        show(valid.copy(test = ConnectionTestState.Success("SMB_3_1_1", signed = true, encrypted = true)))

        compose.onNodeWithText("Connected (SMB 3.1.1)").assertExists()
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

        compose.onNodeWithText("Test connection").performScrollTo().performClick()
        compose.onNodeWithTag("editor_save").assertTextEquals("Save").performClick()

        assertEquals(listOf(SmbConfigEvent.TestConnection, SmbConfigEvent.Save), events)
    }

    @Test
    fun saveNeedsAChange() {
        show(valid.copy(original = valid.toConnection()))

        compose.onNodeWithTag("editor_save").assertIsNotEnabled()
        compose.onNodeWithTag("nav_back").performClick()
        compose.onNodeWithTag("discard_dialog").assertDoesNotExist()
    }

    @Test
    fun untestedWarningConfirmsSave() {
        show(valid.copy(showUntestedWarning = true))

        compose.onNodeWithText("Connection was not tested").assertExists()
        compose.onNodeWithText("Save anyway").performClick()

        assertEquals(listOf<SmbConfigEvent>(SmbConfigEvent.ConfirmSave), events)
    }

    private fun SemanticsNodeInteraction.assertWidthAtMost(max: Dp) {
        val bounds = getBoundsInRoot()
        assertTrue("width ${bounds.right - bounds.left} > $max", bounds.right - bounds.left <= max)
    }
}
