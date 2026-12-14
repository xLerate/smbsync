package com.modernsmbsync.fakes

import com.modernsmbsync.data.smb.RawShare
import com.modernsmbsync.data.smb.RemoteEntry
import com.modernsmbsync.data.smb.RenameOutcome
import com.modernsmbsync.data.smb.SmbGateway
import com.modernsmbsync.data.smb.SmbSession
import com.modernsmbsync.data.smb.visibleShares
import com.modernsmbsync.domain.model.ConnectionTestResult
import com.modernsmbsync.domain.model.RemoteFolder
import com.modernsmbsync.domain.model.ShareInfo
import com.modernsmbsync.domain.model.SmbConnection
import com.modernsmbsync.domain.model.SmbCredential
import com.modernsmbsync.domain.model.SmbErrorType
import com.modernsmbsync.domain.model.SmbResult
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull
import java.io.InputStream

/**
 * In-memory SMB share with case-insensitive paths and injectable failures; consumes credentials like SmbjGateway.
 * With [password] set, any other password fails with AUTHENTICATION_FAILED.
 */
class FakeSmbGateway(private val password: String? = null) : SmbGateway {
    private class Node(val path: String, val isDirectory: Boolean, var size: Long = 0, var lastModified: Long = 0)

    private val nodes = mutableMapOf<String, Node>()
    private val pendingFailures = mutableMapOf<String, ArrayDeque<SmbErrorType>>()
    private val shortWrites = mutableMapOf<String, Int>()
    private val callLog = mutableListOf<String>()
    private val openFailures = ArrayDeque<SmbErrorType>()
    private var offline = false
    private var generation = 0
    private var diskLimit = Long.MAX_VALUE
    private var bytesStored = 0L

    /** When true, [testConnection] and [open] never answer (until cancelled). */
    @Volatile
    var unresponsive = false

    /** Virtual time spent per uploaded chunk, to make transfers take time in tests. */
    @Volatile
    var chunkDelayMs = 0L

    /** Runs before each upload starts, e.g. to simulate a network loss mid-run. */
    @Volatile
    var beforeUpload: ((remotePath: String) -> Unit)? = null

    /** Runs before each rename, e.g. to simulate a concurrent writer creating the target. */
    @Volatile
    var beforeRename: ((toPath: String) -> Unit)? = null

    /** Shares as the server's NetrShareEnum reports them (filtered by [listShares] like SmbjGateway). */
    @Volatile
    var serverShares: List<RawShare> = emptyList()

    /** When set, [listShares] fails with this type after a successful login. */
    @Volatile
    var listSharesFailure: SmbErrorType? = null

    /** Sessions returned by [open] that were not closed yet. */
    val openSessions: Int @Synchronized get() = sessionsOpened - sessionsClosed
    private var sessionsOpened = 0
    private var sessionsClosed = 0

    /** Session calls in order, e.g. `upload:a.jpg.smbsync.part`, `rename:a.jpg.smbsync.part->a.jpg`. */
    val calls: List<String> @Synchronized get() = callLog.toList()

    /** Fails the next [times] calls on [path] with [type]. */
    @Synchronized
    fun failNext(path: String, type: SmbErrorType, times: Int = 1) {
        val queue = pendingFailures.getOrPut(key(path)) { ArrayDeque() }
        repeat(times) { queue += type }
    }

    /** The next [times] uploads to [path] store one byte less than they were given. */
    @Synchronized
    fun shortenNextUploads(path: String, times: Int = 1) {
        shortWrites[key(path)] = times
    }

    /** Creates a file (and its parent folders) directly, bypassing sessions and failures. */
    @Synchronized
    fun putFile(path: String, size: Long = 1) {
        val segments = path.split('/')
        for (i in 1 until segments.size) {
            val dir = segments.take(i).joinToString("/")
            nodes.getOrPut(key(dir)) { Node(dir, isDirectory = true) }
        }
        nodes[key(path)] = Node(path, isDirectory = false, size = size)
    }

    /** Last-write time set via [SmbSession.setLastModified]; 0 when never set. */
    @Synchronized
    fun lastModified(path: String): Long = nodes.getValue(key(path)).lastModified

    /** When true, [SmbSession.setLastModified] fails as on a server that rejects it. */
    @Volatile
    var rejectTimestamps = false

    @Synchronized
    fun exists(path: String): Boolean = nodes.containsKey(key(path))

    /** File paths currently stored, in original case. */
    @Synchronized
    fun files(): List<String> = nodes.values.filterNot { it.isDirectory }.map { it.path }.sorted()

    @Synchronized
    private fun record(call: String) {
        callLog += call
    }

    @Synchronized
    fun goOffline() {
        offline = true
    }

    @Synchronized
    fun goOnline() {
        offline = false
    }

    /** Kills the connection of every session opened so far (as an idle drop does); new sessions work. */
    @Synchronized
    fun dropOpenSessions() {
        generation++
    }

    @Synchronized
    fun diskFullAfterBytes(n: Long) {
        diskLimit = n
    }

    override suspend fun testConnection(connection: SmbConnection, credential: SmbCredential): ConnectionTestResult =
        when (val failure = connectFailure(credential)) {
            null -> ConnectionTestResult.Success(DIALECT, signed = false, encrypted = true)
            else -> ConnectionTestResult.Failure(failure, message(failure))
        }

    override suspend fun open(connection: SmbConnection, credential: SmbCredential): SmbResult<SmbSession> {
        record("open")
        return connectFailure(credential)?.let(::err)
            ?: SmbResult.Ok(
                synchronized(this) {
                    sessionsOpened++
                    Session()
                },
            )
    }

    override suspend fun listShares(
        host: String,
        domain: String,
        username: String,
        credential: SmbCredential,
    ): SmbResult<List<ShareInfo>> {
        record("listShares:$host")
        return withTimeoutOrNull(LIST_SHARES_TIMEOUT_MS) {
            val failure = connectFailure(credential) ?: listSharesFailure
            if (failure != null) err(failure) else SmbResult.Ok(serverShares.visibleShares())
        } ?: err(SmbErrorType.TIMEOUT)
    }

    /** Makes the next [times] [open] calls fail with [type]. */
    @Synchronized
    fun failNextOpen(type: SmbErrorType, times: Int = 1) {
        repeat(times) { openFailures += type }
    }

    private suspend fun connectFailure(credential: SmbCredential): SmbErrorType? {
        val wrongPassword = password != null && !credential.password.contentEquals(password.toCharArray())
        credential.wipe()
        if (unresponsive) awaitCancellation()
        return when {
            isOffline() -> SmbErrorType.NETWORK_UNREACHABLE
            wrongPassword -> SmbErrorType.AUTHENTICATION_FAILED
            else -> synchronized(this) { openFailures.removeFirstOrNull() }
        }
    }

    @Synchronized
    private fun isOffline() = offline

    private inner class Session : SmbSession {
        private val openedIn = generation

        override val dialect = DIALECT
        override val signed = false
        override val encrypted = true

        override suspend fun listFolders(path: String) = guarded("listFolders", path) {
            if (!isDir(path)) return@guarded err(SmbErrorType.PATH_NOT_FOUND)
            SmbResult.Ok(
                children(path).filter { it.isDirectory && !name(it.path).startsWith(".") }
                    .map { RemoteFolder(it.path, name(it.path)) },
            )
        }

        override suspend fun listTree(rootPath: String) = guarded("listTree", rootPath) {
            if (!isDir(rootPath)) return@guarded err(SmbErrorType.PATH_NOT_FOUND)
            val prefix = if (rootPath.isEmpty()) "" else key(rootPath) + "/"
            SmbResult.Ok(
                nodes.filterKeys { it.startsWith(prefix) }.values
                    .map { RemoteEntry(it.path, it.isDirectory, if (it.isDirectory) 0 else it.size) },
            )
        }

        override suspend fun ensureDirectories(path: String) = guarded("ensureDirectories", path) {
            val segments = path.split('/').filter { it.isNotEmpty() }
            for (i in segments.indices) {
                val dir = segments.take(i + 1).joinToString("/")
                val existing = nodes[key(dir)]
                if (existing != null && !existing.isDirectory) return@guarded err(SmbErrorType.UNKNOWN)
                if (existing == null) nodes[key(dir)] = Node(dir, isDirectory = true)
            }
            SmbResult.Ok(Unit)
        }

        override suspend fun upload(input: InputStream, remotePath: String, onBytes: (Long) -> Unit): SmbResult<Long> {
            record("upload:$remotePath")
            beforeUpload?.invoke(remotePath)
            val node = synchronized(this@FakeSmbGateway) {
                precheck(remotePath)?.let { return it }
                if (!isDir(parent(remotePath))) return err(SmbErrorType.PATH_NOT_FOUND)
                nodes[key(remotePath)]?.let { bytesStored -= it.size }
                Node(remotePath, isDirectory = false).also { nodes[key(remotePath)] = it }
            }
            val buffer = ByteArray(BUFFER_SIZE)
            var written = 0L
            while (true) {
                currentCoroutineContext().ensureActive()
                if (chunkDelayMs > 0) delay(chunkDelayMs)
                val n = input.read(buffer)
                if (n < 0) break
                synchronized(this@FakeSmbGateway) {
                    if (isOffline()) return err(SmbErrorType.NETWORK_UNREACHABLE)
                    if (bytesStored + n > diskLimit) return err(SmbErrorType.DISK_FULL)
                    bytesStored += n
                    node.size += n
                }
                written += n
                onBytes(written)
            }
            synchronized(this@FakeSmbGateway) {
                val short = shortWrites[key(remotePath)] ?: 0
                if (short > 0 && node.size > 0) {
                    shortWrites[key(remotePath)] = short - 1
                    node.size -= 1
                    bytesStored -= 1
                }
            }
            return SmbResult.Ok(written)
        }

        override suspend fun size(remotePath: String) = guarded("size", remotePath) {
            val node = nodes[key(remotePath)]
            if (node == null || node.isDirectory) err(SmbErrorType.PATH_NOT_FOUND) else SmbResult.Ok(node.size)
        }

        override suspend fun setLastModified(remotePath: String, epochMs: Long) =
            guarded("setLastModified", remotePath) {
                val node = nodes[key(remotePath)]
                when {
                    node == null || node.isDirectory -> err(SmbErrorType.PATH_NOT_FOUND)

                    rejectTimestamps -> err(SmbErrorType.ACCESS_DENIED)

                    else -> {
                        node.lastModified = epochMs
                        SmbResult.Ok(Unit)
                    }
                }
            }

        override suspend fun rename(fromPath: String, toPath: String): SmbResult<RenameOutcome> {
            beforeRename?.invoke(toPath)
            return rename0(fromPath, toPath)
        }

        private fun rename0(fromPath: String, toPath: String) = guarded("rename", fromPath, "$fromPath->$toPath") {
            val node = nodes[key(fromPath)] ?: return@guarded err(SmbErrorType.PATH_NOT_FOUND)
            when {
                nodes.containsKey(key(toPath)) -> SmbResult.Ok(RenameOutcome.TARGET_EXISTS)

                !isDir(parent(toPath)) -> err(SmbErrorType.PATH_NOT_FOUND)

                else -> {
                    nodes.remove(key(fromPath))
                    nodes[key(toPath)] = Node(toPath, node.isDirectory, node.size, node.lastModified)
                    SmbResult.Ok(RenameOutcome.RENAMED)
                }
            }
        }

        override suspend fun delete(remotePath: String) = guarded("delete", remotePath) {
            val node = nodes.remove(key(remotePath)) ?: return@guarded err(SmbErrorType.PATH_NOT_FOUND)
            bytesStored -= node.size
            SmbResult.Ok(Unit)
        }

        private var closed = false

        private fun <T> guarded(
            call: String,
            path: String,
            logged: String = path,
            block: () -> SmbResult<T>,
        ): SmbResult<T> = synchronized(this@FakeSmbGateway) {
            if (openedIn != generation) {
                record("$call:$logged")
                err(SmbErrorType.NETWORK_UNREACHABLE)
            } else {
                this@FakeSmbGateway.guarded(call, path, logged, block)
            }
        }

        override fun close() = synchronized(this@FakeSmbGateway) {
            if (!closed) sessionsClosed++
            closed = true
        }
    }

    private fun <T> guarded(
        call: String,
        path: String,
        logged: String = path,
        block: () -> SmbResult<T>,
    ): SmbResult<T> = synchronized(this) {
        record("$call:$logged")
        precheck(path) ?: block()
    }

    private fun precheck(path: String): SmbResult.Err? = when {
        offline -> err(SmbErrorType.NETWORK_UNREACHABLE)
        else -> pendingFailures[key(path)]?.removeFirstOrNull()?.let(::err)
    }

    private fun children(path: String): List<Node> {
        val parentKey = key(path)
        return nodes.values.filter { key(parent(it.path)) == parentKey }
    }

    private fun isDir(path: String) = path.isEmpty() || nodes[key(path)]?.isDirectory == true

    private companion object {
        const val DIALECT = "SMB_3_1_1"
        const val LIST_SHARES_TIMEOUT_MS = 10_000L
        const val BUFFER_SIZE = 64 * 1024

        fun key(path: String) = path.trim('/').lowercase()

        fun parent(path: String) = path.trim('/').substringBeforeLast('/', "")

        fun name(path: String) = path.trim('/').substringAfterLast('/')

        fun message(type: SmbErrorType) = "fake: $type"

        fun err(type: SmbErrorType) = SmbResult.Err(type, message(type))
    }
}
