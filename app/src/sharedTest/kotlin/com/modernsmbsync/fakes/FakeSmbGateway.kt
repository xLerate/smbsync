package com.modernsmbsync.fakes

import com.modernsmbsync.data.smb.RemoteEntry
import com.modernsmbsync.data.smb.RenameOutcome
import com.modernsmbsync.data.smb.SmbGateway
import com.modernsmbsync.data.smb.SmbSession
import com.modernsmbsync.domain.model.ConnectionTestResult
import com.modernsmbsync.domain.model.RemoteFolder
import com.modernsmbsync.domain.model.SmbConnection
import com.modernsmbsync.domain.model.SmbCredential
import com.modernsmbsync.domain.model.SmbErrorType
import com.modernsmbsync.domain.model.SmbResult
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.InputStream

/**
 * In-memory SMB share with case-insensitive paths and injectable failures; consumes credentials like SmbjGateway.
 * With [password] set, any other password fails with AUTHENTICATION_FAILED.
 */
class FakeSmbGateway(private val password: String? = null) : SmbGateway {
    private class Node(val path: String, val isDirectory: Boolean, var size: Long = 0)

    private val nodes = mutableMapOf<String, Node>()
    private val pendingFailures = mutableMapOf<String, SmbErrorType>()
    private var offline = false
    private var diskLimit = Long.MAX_VALUE
    private var bytesStored = 0L

    /** When true, [testConnection] and [open] never answer (until cancelled). */
    @Volatile
    var unresponsive = false

    @Synchronized
    fun failNext(path: String, type: SmbErrorType) {
        pendingFailures[key(path)] = type
    }

    @Synchronized
    fun goOffline() {
        offline = true
    }

    @Synchronized
    fun goOnline() {
        offline = false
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

    override suspend fun open(connection: SmbConnection, credential: SmbCredential): SmbResult<SmbSession> =
        connectFailure(credential)?.let(::err) ?: SmbResult.Ok(Session())

    private suspend fun connectFailure(credential: SmbCredential): SmbErrorType? {
        val wrongPassword = password != null && !credential.password.contentEquals(password.toCharArray())
        credential.wipe()
        if (unresponsive) awaitCancellation()
        return when {
            isOffline() -> SmbErrorType.NETWORK_UNREACHABLE
            wrongPassword -> SmbErrorType.AUTHENTICATION_FAILED
            else -> null
        }
    }

    @Synchronized
    private fun isOffline() = offline

    private inner class Session : SmbSession {
        override val dialect = DIALECT
        override val signed = false
        override val encrypted = true

        override suspend fun listFolders(path: String) = guarded(path) {
            if (!isDir(path)) return@guarded err(SmbErrorType.PATH_NOT_FOUND)
            SmbResult.Ok(
                children(path).filter { it.isDirectory && !name(it.path).startsWith(".") }
                    .map { RemoteFolder(it.path, name(it.path)) },
            )
        }

        override suspend fun listTree(rootPath: String) = guarded(rootPath) {
            if (!isDir(rootPath)) return@guarded err(SmbErrorType.PATH_NOT_FOUND)
            val prefix = if (rootPath.isEmpty()) "" else key(rootPath) + "/"
            SmbResult.Ok(
                nodes.filterKeys { it.startsWith(prefix) }.values
                    .map { RemoteEntry(it.path, it.isDirectory, if (it.isDirectory) 0 else it.size) },
            )
        }

        override suspend fun ensureDirectories(path: String) = guarded(path) {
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
            synchronized(this@FakeSmbGateway) {
                precheck(remotePath)?.let { return it }
                if (!isDir(parent(remotePath))) return err(SmbErrorType.PATH_NOT_FOUND)
            }
            val buffer = ByteArray(BUFFER_SIZE)
            var written = 0L
            while (true) {
                currentCoroutineContext().ensureActive()
                val n = input.read(buffer)
                if (n < 0) break
                synchronized(this@FakeSmbGateway) {
                    if (isOffline()) return err(SmbErrorType.NETWORK_UNREACHABLE)
                    if (bytesStored + n > diskLimit) return err(SmbErrorType.DISK_FULL)
                    bytesStored += n
                }
                written += n
                onBytes(written)
            }
            synchronized(this@FakeSmbGateway) {
                val previous = nodes[key(remotePath)]
                if (previous != null) bytesStored -= previous.size
                nodes[key(remotePath)] = Node(remotePath, isDirectory = false, size = written)
            }
            return SmbResult.Ok(written)
        }

        override suspend fun size(remotePath: String) = guarded(remotePath) {
            val node = nodes[key(remotePath)]
            if (node == null || node.isDirectory) err(SmbErrorType.PATH_NOT_FOUND) else SmbResult.Ok(node.size)
        }

        override suspend fun rename(fromPath: String, toPath: String) = guarded(fromPath) {
            val node = nodes[key(fromPath)] ?: return@guarded err(SmbErrorType.PATH_NOT_FOUND)
            when {
                nodes.containsKey(key(toPath)) -> SmbResult.Ok(RenameOutcome.TARGET_EXISTS)

                !isDir(parent(toPath)) -> err(SmbErrorType.PATH_NOT_FOUND)

                else -> {
                    nodes.remove(key(fromPath))
                    nodes[key(toPath)] = Node(toPath, node.isDirectory, node.size)
                    SmbResult.Ok(RenameOutcome.RENAMED)
                }
            }
        }

        override suspend fun delete(remotePath: String) = guarded(remotePath) {
            val node = nodes.remove(key(remotePath)) ?: return@guarded err(SmbErrorType.PATH_NOT_FOUND)
            bytesStored -= node.size
            SmbResult.Ok(Unit)
        }

        override fun close() = Unit
    }

    private fun <T> guarded(path: String, block: () -> SmbResult<T>): SmbResult<T> = synchronized(this) {
        precheck(path) ?: block()
    }

    private fun precheck(path: String): SmbResult.Err? = when {
        offline -> err(SmbErrorType.NETWORK_UNREACHABLE)
        else -> pendingFailures.remove(key(path))?.let(::err)
    }

    private fun children(path: String): List<Node> {
        val parentKey = key(path)
        return nodes.values.filter { key(parent(it.path)) == parentKey }
    }

    private fun isDir(path: String) = path.isEmpty() || nodes[key(path)]?.isDirectory == true

    private companion object {
        const val DIALECT = "SMB_3_1_1"
        const val BUFFER_SIZE = 64 * 1024

        fun key(path: String) = path.trim('/').lowercase()

        fun parent(path: String) = path.trim('/').substringBeforeLast('/', "")

        fun name(path: String) = path.trim('/').substringAfterLast('/')

        fun message(type: SmbErrorType) = "fake: $type"

        fun err(type: SmbErrorType) = SmbResult.Err(type, message(type))
    }
}
