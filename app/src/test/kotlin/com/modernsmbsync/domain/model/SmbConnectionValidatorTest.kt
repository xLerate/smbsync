package com.modernsmbsync.domain.model

import com.modernsmbsync.domain.model.SmbValidationError.Field
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SmbConnectionValidatorTest {
    private fun connection(
        host: String = "nas.local",
        share: String = "data",
        domain: String = "",
        username: String = "user",
        remotePath: String = "backup/photos",
    ) = SmbConnection(host, share, domain, username, remotePath)

    private fun fieldsOf(c: SmbConnection) = SmbConnectionValidator.validate(c).map { it.field }

    @Test
    fun localFolder_rejectsBlankUriAndNegativeStats() {
        assertThrows(IllegalArgumentException::class.java) { LocalFolder(" ", "x") }
        assertThrows(IllegalArgumentException::class.java) { LocalFolderStats(-1, 0) }
        assertThrows(IllegalArgumentException::class.java) { LocalFolderStats(0, -1) }
    }

    @Test
    fun validConnections_haveNoErrors() {
        listOf(
            connection(),
            connection(host = "192.168.1.10"),
            connection(host = "fe80::1"),
            connection(host = "[fd00::2]"),
            connection(host = "NAS-01", remotePath = ""),
            connection(share = "Daten 2024"),
        ).forEach { assertEquals(it.toString(), emptyList<SmbValidationError>(), SmbConnectionValidator.validate(it)) }
    }

    @Test
    fun blankRequiredFields_areReported() {
        assertEquals(listOf(Field.HOST), fieldsOf(connection(host = " ")))
        assertEquals(listOf(Field.SHARE), fieldsOf(connection(share = "")))
        assertEquals(listOf(Field.USERNAME), fieldsOf(connection(username = " ")))
    }

    @Test
    fun host_mustBeRfc1123OrIpLiteral() {
        listOf("-nas", "nas-", "na_s", "a".repeat(64), "nas..local").forEach {
            assertEquals(it, listOf(Field.HOST), fieldsOf(connection(host = it)))
        }
    }

    @Test
    fun host_withSchemeOrUncPrefix_isRejectedWithHintAndCanBeStripped() {
        listOf("smb://nas.local", "\\\\nas.local").forEach {
            val errors = SmbConnectionValidator.validate(connection(host = it))
            assertEquals(listOf(Field.HOST), errors.map { e -> e.field })
            assertTrue(errors.single().message, errors.single().message.contains("nas.local"))
            assertEquals("nas.local", SmbConnectionValidator.normalizeHost(it))
        }
        assertEquals("nas.local", SmbConnectionValidator.normalizeHost(" smb://nas.local/ "))
    }

    @Test
    fun share_rejectsReservedCharacters() {
        listOf("\\", "/", ":", "*", "?", "\"", "<", ">", "|").forEach {
            assertEquals(it, listOf(Field.SHARE), fieldsOf(connection(share = "da${it}ta")))
        }
    }

    @Test
    fun shareAndRemotePath_rejectControlCharacters() {
        listOf("\u0000", "\n", "\u001f", "\u007f").forEach {
            assertEquals(listOf(Field.SHARE), fieldsOf(connection(share = "da${it}ta")))
            assertEquals(listOf(Field.REMOTE_PATH), fieldsOf(connection(remotePath = "a/b${it}c")))
        }
    }

    @Test
    fun remotePath_isNormalized() {
        assertEquals("a/b/c", SmbConnectionValidator.normalizeRemotePath("/a//b\\c/"))
        assertEquals("", SmbConnectionValidator.normalizeRemotePath(" / "))
    }

    @Test
    fun remotePath_rejectsParentSegments() {
        assertEquals(listOf(Field.REMOTE_PATH), fieldsOf(connection(remotePath = "a/../b")))
    }

    @Test
    fun displayPath_usesBackslashes() {
        assertEquals("\\\\nas.local\\data\\backup\\photos", connection().displayPath())
        assertEquals("\\\\nas.local\\data", connection(remotePath = "").displayPath())
    }

    @Test
    fun credential_toStringIsRedactedAndWipeZeroFills() {
        val credential = SmbCredential("secret".toCharArray())
        assertEquals("SmbCredential(****)", credential.toString())
        credential.wipe()
        assertTrue(credential.password.all { it == '\u0000' })
    }

    @Test
    fun copyProgress_percent() {
        fun progress(processed: Int, total: Int) =
            CopyProgress("op", CopyPhase.COPYING, null, processed, total, 0, 0, 0, null, 0)
        assertEquals(100, progress(0, 0).percent)
        assertEquals(33, progress(1, 3).percent)
    }
}
