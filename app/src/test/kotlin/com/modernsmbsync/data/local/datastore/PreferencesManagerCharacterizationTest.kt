package com.modernsmbsync.data.local.datastore

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PreferencesManagerCharacterizationTest {
    companion object {
        // Keys and Gson JSON field set (all record components) written by the legacy ConfigRepositoryImpl (read from the Java source).
        const val KEY_LOCAL_FOLDER = "local_folder"
        const val KEY_SMB_CONNECTION = "smb_connection"
        const val KEY_REMOTE_FOLDER_PATH = "remote_folder_path"
        val SMB_CONNECTION_JSON_FIELDS =
            setOf("server", "share", "username", "domain", "remotePath", "connectionState", "lastTested")

        // DataStore allows only one active instance per file in a process.
        private val manager by lazy { PreferencesManager(ApplicationProvider.getApplicationContext()) }
    }

    @Before
    fun clear() {
        manager.clear().get()
    }

    @Test
    fun putAndGet_roundTripsForConfigKeys() {
        val json = """{"server":"nas","share":"data","username":"u","domain":"","remotePath":"a/b"}"""
        manager.putString(KEY_LOCAL_FOLDER, "content://tree/x").get()
        manager.putString(KEY_SMB_CONNECTION, json).get()
        manager.putString(KEY_REMOTE_FOLDER_PATH, "a/b").get()
        assertEquals("content://tree/x", manager.getString(KEY_LOCAL_FOLDER).get())
        assertEquals(json, manager.getString(KEY_SMB_CONNECTION).get())
        assertEquals("a/b", manager.getString(KEY_REMOTE_FOLDER_PATH).get())
    }

    @Test
    fun getString_missingKeyReturnsEmptyString() {
        assertEquals("", manager.getString("missing").get())
    }

    @Test
    fun remove_deletesKey() {
        manager.putString(KEY_REMOTE_FOLDER_PATH, "a").get()
        manager.remove(KEY_REMOTE_FOLDER_PATH).get()
        assertEquals("", manager.getString(KEY_REMOTE_FOLDER_PATH).get())
    }

    @Test
    fun clear_deletesAllKeys() {
        manager.putString(KEY_LOCAL_FOLDER, "x").get()
        manager.putString(KEY_REMOTE_FOLDER_PATH, "y").get()
        manager.clear().get()
        assertEquals("", manager.getString(KEY_LOCAL_FOLDER).get())
        assertEquals("", manager.getString(KEY_REMOTE_FOLDER_PATH).get())
    }
}
