package com.modernsmbsync.saf

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import com.modernsmbsync.MainActivity
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.regex.Pattern

/** Drives the real system picker (DocumentsUI) against [TempDirDocumentsProvider]. */
@RunWith(AndroidJUnit4::class)
class FolderPickerFlowTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    private val folderName = "PickerFlow"
    private val expectedPath = "${TempDirDocumentsProvider.ROOT_ID}/$folderName"

    @Before
    fun setUp() {
        TempDirDocumentsProvider.createTree(
            context.contentResolver,
            mapOf("a.txt" to "a", "sub/b.txt" to "b"),
            name = folderName,
        )
    }

    @After
    fun releasePermissions() {
        context.contentResolver.persistedUriPermissions
            .filter { it.uri.authority == TempDirDocumentsProvider.AUTHORITY }
            .forEach {
                context.contentResolver.releasePersistableUriPermission(it.uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
    }

    private fun await(selector: BySelector, timeoutMs: Long = TIMEOUT_MS): UiObject2 =
        assertNotNull("Not found: $selector", device.wait(Until.findObject(selector), timeoutMs)).let { it!! }

    private fun text(regex: String) = By.text(Pattern.compile(regex, Pattern.CASE_INSENSITIVE))

    @Test
    fun pickedFolderIsShownAndSurvivesARelaunch() {
        ActivityScenario.launch(MainActivity::class.java).use {
            await(By.text("Local folder")).click()
            await(By.text("Select folder")).click()

            await(By.desc(Pattern.compile("Show roots", Pattern.CASE_INSENSITIVE))).click()
            await(By.text(TempDirDocumentsProvider.ROOT_TITLE)).click()
            await(By.text(folderName)).click()
            await(text("use this folder|select")).click()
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
    }
}
