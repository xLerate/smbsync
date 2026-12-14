package com.modernsmbsync.ui.about

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AboutScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val opened = mutableListOf<String>()
    private var backs = 0

    private fun show(browserAvailable: Boolean = true) = compose.setContent {
        AboutScreen(
            versionName = "0.9.0",
            openUrl = {
                opened += it
                browserAvailable
            },
            onBack = { backs++ },
        )
    }

    @Test
    fun showsNameVersionAndLicense() {
        show()

        compose.onNodeWithText("Simple SMB Sync").assertExists()
        compose.onNodeWithTag("about_version").assertTextEquals("Version 0.9.0")
        compose.onNodeWithText("Apache License 2.0").assertExists()
    }

    @Test
    fun sourceAndPrivacyRowsOpenTheirUrls() {
        show()

        compose.onNodeWithTag("about_source").performClick()
        compose.onNodeWithTag("about_privacy").performClick()

        assertEquals(
            listOf("https://github.com/xLerate/smbsync", "https://github.com/xLerate/smbsync/blob/main/PRIVACY.md"),
            opened,
        )
    }

    @Test
    fun withoutABrowserASnackbarExplains() {
        show(browserAvailable = false)

        compose.onNodeWithTag("about_source").performClick()

        compose.onNodeWithText("No app to open links").assertExists()
    }

    @Test
    fun backReturns() {
        show()

        compose.onNodeWithContentDescription("Back").performClick()

        assertTrue(backs == 1)
    }
}
