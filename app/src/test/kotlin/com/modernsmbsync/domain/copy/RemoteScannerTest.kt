package com.modernsmbsync.domain.copy

import com.modernsmbsync.data.smb.SmbSession
import com.modernsmbsync.domain.model.LogAction
import com.modernsmbsync.domain.model.LogSeverity
import com.modernsmbsync.domain.model.SmbConnection
import com.modernsmbsync.domain.model.SmbCredential
import com.modernsmbsync.domain.model.SmbResult
import com.modernsmbsync.fakes.FakeClock
import com.modernsmbsync.fakes.FakeLogRepository
import com.modernsmbsync.fakes.FakeSmbGateway
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteScannerTest {
    private val logs = FakeLogRepository()

    private suspend fun session(): SmbSession {
        val result = FakeSmbGateway().open(SmbConnection("h", "s", "", "u", ""), SmbCredential("p".toCharArray()))
        return (result as SmbResult.Ok).value
    }

    private suspend fun SmbSession.put(path: String) {
        ensureDirectories(path.substringBeforeLast('/', ""))
        upload("x".byteInputStream(), path) {}
    }

    @Test
    fun removesPartFilesAndIndexesTheRest() = runTest {
        val session = session()
        listOf(
            "backup/a.jpg",
            "backup/sub/b.jpg",
            "backup/sub/b.jpg.smbsync.part",
            "backup/c.SMBSYNC.PART",
            "other/d.jpg",
        ).forEach { session.put(it) }
        val logger = OperationLogger(logs, FakeClock(), backgroundScope)

        val index = (RemoteScanner(logger).scan(session, "op", "backup") as SmbResult.Ok).value
        logger.flush()

        assertTrue(index.contains("a.jpg"))
        assertTrue(index.contains("SUB/B.JPG"))
        assertFalse(index.contains("sub/b.jpg.smbsync.part"))
        assertFalse(index.contains("d.jpg"))
        assertEquals(2, index.partFilesRemoved)
        val remaining = (session.listTree("") as SmbResult.Ok).value.filterNot { it.isDirectory }.map { it.path }
        assertEquals(setOf("backup/a.jpg", "backup/sub/b.jpg", "other/d.jpg"), remaining.toSet())
        assertEquals(
            setOf("sub/b.jpg.smbsync.part", "c.SMBSYNC.PART"),
            logs.all.map { it.filePath }.toSet(),
        )
        assertTrue(logs.all.all { it.severity == LogSeverity.INFO && it.action == LogAction.PART_FILE_REMOVED })
    }

    @Test
    fun scansTheShareRoot() = runTest {
        val session = session()
        session.put("a/b.txt")
        val logger = OperationLogger(logs, FakeClock(), backgroundScope)

        val index = (RemoteScanner(logger).scan(session, "op", "") as SmbResult.Ok).value

        assertTrue(index.contains("a/b.txt"))
    }

    @Test
    fun missingTargetGivesAnEmptyIndex() = runTest {
        val logger = OperationLogger(logs, FakeClock(), backgroundScope)

        val index = (RemoteScanner(logger).scan(session(), "op", "missing/target") as SmbResult.Ok).value

        assertFalse(index.contains("a.jpg"))
        assertEquals(0, index.partFilesRemoved)
    }

    @Test
    fun indexesSizesAndFolders() = runTest {
        val session = session()
        session.put("backup/sub/b.jpg")
        session.upload("12345".byteInputStream(), "backup/sub/c.jpg") {}
        session.ensureDirectories("backup/empty/deeper")
        val logger = OperationLogger(logs, FakeClock(), backgroundScope)

        val index = (RemoteScanner(logger).scan(session, "op", "backup") as SmbResult.Ok).value

        assertEquals(1L, index.sizeOf("SUB/B.JPG"))
        assertEquals(5L, index.sizeOf("sub/c.jpg"))
        assertNull(index.sizeOf("sub/missing.jpg"))
        assertTrue(index.containsFolder("Sub"))
        assertTrue(index.containsFolder("empty/DEEPER"))
        assertFalse(index.containsFolder("sub/b.jpg"))
    }

    @Test
    fun addKeepsTheSize() {
        val index = RemoteIndex(mapOf("a.jpg" to 3L))
        index.add("Photos/2025/New.jpg", 7)
        index.addFolder("Photos/2025")

        assertEquals(3L, index.sizeOf("A.jpg"))
        assertEquals(7L, index.sizeOf("photos/2025/new.jpg"))
        assertTrue(index.contains("photos/2025/new.jpg"))
        assertTrue(index.containsFolder("PHOTOS/2025"))
        assertTrue("ancestors are folders too", index.containsFolder("Photos"))
        assertFalse(index.containsFolder("Photos/2024"))
    }

    @Test
    fun addedPathsAreFound() {
        val index = RemoteIndex(listOf("a.jpg"))
        index.add("Sub/New.jpg")
        assertTrue(index.contains("sub/new.JPG"))
    }
}
