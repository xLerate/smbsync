package com.modernsmbsync.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ModelsCharacterizationTest {
    @Test
    fun localFolder_rejectsBlankUriAndNegativeCounts() {
        assertThrows(IllegalArgumentException::class.java) { LocalFolder("", "x", 0, 0) }
        assertThrows(IllegalArgumentException::class.java) { LocalFolder("content://x", "x", -1, 0) }
        assertThrows(IllegalArgumentException::class.java) { LocalFolder("content://x", "x", 0, -1) }
    }

    @Test
    fun smbConnection_rejectsBlankRequiredFields() {
        assertThrows(IllegalArgumentException::class.java) { connection(server = " ") }
        assertThrows(IllegalArgumentException::class.java) { connection(share = "") }
        assertThrows(IllegalArgumentException::class.java) { connection(username = " ") }
    }

    @Test
    fun smbConnection_fullSmbPathFormat() {
        assertEquals("smb://nas/data/backup/photos", connection(remotePath = "backup/photos").fullSmbPath)
    }

    @Test
    fun logSeverity_valuesAndDisplayNames() {
        assertEquals(listOf("INFO", "WARNING", "ERROR", "CRITICAL"), LogSeverity.entries.map { it.name })
        assertEquals(listOf("Info", "Warning", "Error", "Critical"), LogSeverity.entries.map { it.displayName })
    }

    private fun connection(
        server: String = "nas",
        share: String = "data",
        username: String = "user",
        remotePath: String = "",
    ) = SmbConnection(server, share, username, "", remotePath, null, null)
}
