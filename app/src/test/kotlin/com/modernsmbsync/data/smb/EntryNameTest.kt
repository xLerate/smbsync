package com.modernsmbsync.data.smb

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A hostile server must not steer paths outside the listed folder through entry names (T107). */
class EntryNameTest {
    @Test
    fun separatorsAndDotEntriesAreNotPlainNames() {
        listOf(".", "..", "a\\..\\..\\x", "../x", "a/b", "\\x").forEach { assertFalse(it, isPlainEntryName(it)) }
    }

    @Test
    fun ordinaryNamesArePlain() {
        listOf("Photos", ".hidden", "a..b", "Daten 2024", "x.smbsync.part").forEach {
            assertTrue(it, isPlainEntryName(it))
        }
    }
}
