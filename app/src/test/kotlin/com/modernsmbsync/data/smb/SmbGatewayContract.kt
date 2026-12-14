package com.modernsmbsync.data.smb

import com.modernsmbsync.domain.model.RemoteFolder
import com.modernsmbsync.domain.model.ShareInfo
import com.modernsmbsync.domain.model.SmbErrorType
import com.modernsmbsync.domain.model.SmbResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.InputStream

/** Behavior shared by [SmbSession] implementations (contracts/repository-interfaces.md › SmbGateway). */
abstract class SmbGatewayContract {
    protected abstract suspend fun openSession(): SmbSession

    /** A per-test directory below which every case works; must exist and be empty. */
    protected abstract val root: String

    protected lateinit var session: SmbSession

    /** [SmbGateway.listShares] on the test server; `null` uses the correct password. */
    protected abstract suspend fun listShares(password: String? = null): SmbResult<List<ShareInfo>>

    /** Visible disk shares of the test server in the expected order. */
    protected abstract val expectedShares: List<String>

    /** The last-write time of [path] as stored on the server, read outside [session]. */
    protected abstract fun lastModifiedOf(path: String): Long

    @Before
    fun openContractSession() = runBlocking { session = openSession() }

    @After
    fun closeContractSession() = session.close()

    protected fun p(relative: String) = if (root.isEmpty()) relative else "$root/$relative"

    protected fun <T> SmbResult<T>.ok(): T = when (this) {
        is SmbResult.Ok -> value
        is SmbResult.Err -> throw AssertionError("expected Ok but was $this")
    }

    protected suspend fun put(path: String, content: String) = session.upload(content.byteInputStream(), path) {}.ok()

    @Test
    fun listSharesReturnsVisibleDiskSharesSortedCaseInsensitively() = runBlocking {
        val names = listShares().ok().map { it.name }

        assertEquals(expectedShares, names)
        assertTrue(names.none { it.endsWith("$") })
        assertEquals(names.sortedWith(String.CASE_INSENSITIVE_ORDER), names)
    }

    @Test
    fun listSharesWithWrongPasswordIsAuthenticationFailed() = runBlocking {
        val result = listShares(password = "wrong")

        assertEquals(SmbErrorType.AUTHENTICATION_FAILED, (result as SmbResult.Err).type)
    }

    @Test
    fun setLastModifiedIsKeptByRename() = runBlocking {
        put(p("a.part"), "abc")

        session.setLastModified(p("a.part"), PAST_MS).ok()
        session.rename(p("a.part"), p("a.txt")).ok()

        assertEquals(PAST_MS, lastModifiedOf(p("a.txt")))
    }

    @Test
    fun listFoldersReturnsVisibleDirectoriesOnly() = runBlocking {
        session.ensureDirectories(p("Photos")).ok()
        session.ensureDirectories(p("Music")).ok()
        session.ensureDirectories(p(".hidden")).ok()
        put(p("file.txt"), "x")

        val folders = session.listFolders(root).ok().sortedBy { it.name }

        assertEquals(listOf(RemoteFolder(p("Music"), "Music"), RemoteFolder(p("Photos"), "Photos")), folders)
    }

    @Test
    fun listTreeIsRecursive() = runBlocking {
        session.ensureDirectories(p("a/b")).ok()
        put(p("a/one.txt"), "1")
        put(p("a/b/two.txt"), "22")

        val tree = session.listTree(root).ok().sortedBy { it.path }

        assertEquals(
            listOf(
                RemoteEntry(p("a"), isDirectory = true, sizeBytes = 0),
                RemoteEntry(p("a/b"), isDirectory = true, sizeBytes = 0),
                RemoteEntry(p("a/b/two.txt"), isDirectory = false, sizeBytes = 2),
                RemoteEntry(p("a/one.txt"), isDirectory = false, sizeBytes = 1),
            ),
            tree,
        )
    }

    @Test
    fun ensureDirectoriesCreatesNestedPathsIdempotently() = runBlocking {
        session.ensureDirectories(p("x/y/z")).ok()
        session.ensureDirectories(p("x/y/z")).ok()

        assertEquals(listOf(RemoteFolder(p("x/y/z"), "z")), session.listFolders(p("x/y")).ok())
    }

    @Test
    fun uploadCreatesThenOverwritesAndReportsBytes() = runBlocking {
        var reported = 0L
        val written = session.upload("hello world".byteInputStream(), p("f.txt")) { reported = it }.ok()
        assertEquals(11L, written)
        assertEquals(11L, reported)

        assertEquals(3L, put(p("f.txt"), "abc"))
        assertEquals(3L, session.size(p("f.txt")).ok())
    }

    @Test
    fun renameMovesAndNeverOverwrites() = runBlocking {
        put(p("a.part"), "new")
        put(p("taken.txt"), "old!")

        assertEquals(RenameOutcome.TARGET_EXISTS, session.rename(p("a.part"), p("taken.txt")).ok())
        assertEquals(4L, session.size(p("taken.txt")).ok())

        assertEquals(RenameOutcome.RENAMED, session.rename(p("a.part"), p("a.txt")).ok())
        assertEquals(3L, session.size(p("a.txt")).ok())
    }

    @Test
    fun deleteRemovesTheFile() = runBlocking {
        put(p("gone.txt"), "x")

        session.delete(p("gone.txt")).ok()

        assertEquals(emptyList<RemoteEntry>(), session.listTree(root).ok())
    }

    @Test
    fun cancellingUploadStopsReading() = runBlocking {
        val stream = EndlessStream(total = 256L * 1024 * 1024)
        val started = CompletableDeferred<Unit>()
        val job = launch(Dispatchers.IO) { session.upload(stream, p("big.bin")) { started.complete(Unit) } }

        started.await()
        job.cancelAndJoin()
        val readAtCancel = stream.read
        Thread.sleep(200)

        assertEquals(readAtCancel, stream.read)
        assertTrue("read ${stream.read} of ${stream.total}", stream.read < stream.total)
    }

    /** Slow stream (64 KiB per 5 ms) so cancellation lands mid-transfer for fake and real gateways. */
    private class EndlessStream(val total: Long) : InputStream() {
        @Volatile var read = 0L

        override fun read(): Int = if (read >= total) -1 else 0.also { read++ }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (read >= total) return -1
            try {
                Thread.sleep(5)
            } catch (e: InterruptedException) {
                throw java.io.InterruptedIOException(e.message)
            }
            val n = minOf(len.toLong(), CHUNK, total - read).toInt()
            read += n
            return n
        }

        private companion object {
            const val CHUNK = 64L * 1024
        }
    }

    private companion object {
        const val PAST_MS = 1_500_000_000_123L
    }
}
