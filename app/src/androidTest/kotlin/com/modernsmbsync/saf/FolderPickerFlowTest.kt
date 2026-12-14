package com.modernsmbsync.saf

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import com.modernsmbsync.MainActivity
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.regex.Pattern

/** Drives the real system picker (DocumentsUI) against [TestDocuments]. */
@RunWith(AndroidJUnit4::class)
class FolderPickerFlowTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    private val folderName = "PickerFlow"
    private val expectedPath = "${TestDocuments.ROOT_ID}/$folderName"

    @Before
    fun setUp() {
        TestDocuments.createTree(
            context.contentResolver,
            mapOf("a.txt" to "a", "sub/b.txt" to "b"),
            name = folderName,
        )
    }

    @After
    fun releasePermissions() {
        context.contentResolver.persistedUriPermissions
            .filter { it.uri.authority == TestDocuments.AUTHORITY }
            .forEach {
                context.contentResolver.releasePersistableUriPermission(it.uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
    }

    private fun await(selector: BySelector, timeoutMs: Long = TIMEOUT_MS): UiObject2 =
        device.wait(Until.findObject(selector), timeoutMs) ?: throw AssertionError("Not found: $selector")

    /** DocumentsUI re-renders while its drawer animates, so a found node can go stale before the click. */
    private fun click(selector: BySelector) {
        repeat(CLICK_ATTEMPTS - 1) {
            try {
                return await(selector).click()
            } catch (_: StaleObjectException) {
                device.waitForIdle()
            }
        }
        await(selector).click()
    }

    private fun text(regex: String) = By.text(Pattern.compile(regex, Pattern.CASE_INSENSITIVE))

    @Test
    fun pickedFolderIsShownAndSurvivesARelaunch() {
        ActivityScenario.launch(MainActivity::class.java).use {
            click(By.text("1 Local folder"))
            click(By.text("Select folder"))

            click(By.desc(Pattern.compile("Show roots", Pattern.CASE_INSENSITIVE)))
            click(By.text(TestDocuments.ROOT_TITLE))
            click(By.text(folderName))
            click(text("use this folder|select"))
            device.wait(Until.findObject(text("allow")), SHORT_TIMEOUT_MS)?.click()

            await(By.text(expectedPath))
            await(By.text("2 files"))
            device.pressBack()
            await(By.text(expectedPath))
        }

        ActivityScenario.launch(MainActivity::class.java).use {
            await(By.text(expectedPath))
            await(By.text("2 files"))
        }
    }

    private companion object {
        const val TIMEOUT_MS = 10_000L
        const val SHORT_TIMEOUT_MS = 3_000L
        const val CLICK_ATTEMPTS = 3
    }
}
