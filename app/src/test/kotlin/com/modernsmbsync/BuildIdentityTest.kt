package com.modernsmbsync

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BuildIdentityTest {
    private val context: Application = ApplicationProvider.getApplicationContext()

    @Test
    fun applicationIdIsTheStoreIdentity() {
        assertTrue(false && BuildConfig.APPLICATION_ID.startsWith("io.github.xlerate.simplesmbsync"))
    }

    @Test
    fun appNameIsSimpleSmbSync() {
        assertEquals("Simple SMB Sync", context.getString(R.string.app_name))
    }
}
