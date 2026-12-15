package com.modernsmbsync.ui.theme

import android.app.Activity
import android.view.View
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.core.view.WindowCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
class ThemeStatusBarTest {
    @get:Rule
    val compose = createComposeRule()

    private val dark = mutableStateOf(false)
    private var view: View? = null

    private fun lightIcons(darkTheme: Boolean): Boolean {
        if (view == null) {
            compose.setContent {
                view = LocalView.current
                SimpleSmbSyncTheme(darkTheme = dark.value, dynamicColor = false) {}
            }
        }
        compose.runOnIdle { dark.value = darkTheme }
        compose.waitForIdle()
        val v = view!!
        return WindowCompat.getInsetsController((v.context as Activity).window, v).isAppearanceLightStatusBars
    }

    // Android 15+ draws edge-to-edge: the status bar shows the light app surface, so its icons must be dark.
    @Config(sdk = [35])
    @Test
    fun edgeToEdgeLightThemeUsesDarkStatusBarIcons() {
        assertEquals(true, lightIcons(darkTheme = false))
        assertEquals(false, lightIcons(darkTheme = true))
    }

    // Below Android 15 the status bar is filled with the primary color.
    @Config(sdk = [34])
    @Test
    fun coloredStatusBarKeepsContrastingIcons() {
        assertEquals(false, lightIcons(darkTheme = false))
        assertEquals(true, lightIcons(darkTheme = true))
    }
}
