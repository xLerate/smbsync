package com.modernsmbsync.data.smb

import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.msdtyp.FileTime
import com.hierynomus.msfscc.FileAttributes
import com.hierynomus.msfscc.fileinformation.FileBasicInformation
import com.hierynomus.msfscc.fileinformation.FileBasicInformation.DONT_SET
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2CreateOptions
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.mssmb2.SMBApiException
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.share.DiskShare
import com.modernsmbsync.domain.model.RemoteFolder
import com.modernsmbsync.domain.model.SmbErrorType
import com.modernsmbsync.domain.model.SmbResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import java.io.InputStream

/** A directory entry name a server may return; false for `.`, `..` and names with path separators. */
internal fun isPlainEntryName(name: String): Boolean = name != "." && name != ".." && '/' !in name && '\\' !in name

internal class SmbjSession(
    private val client: SMBClient,
    private val share: DiskShare,
    override val dialect: String,
    override val signed: Boolean,
    override val encrypted: Boolean,
    private val errorMapper: SmbErrorMapper,
    private val io: CoroutineDispatcher,
) : SmbSession {
    override suspend fun listFolders(path: String) = call {
        share.list(smb(path))
            .filter { it.isVisibleDirectory() }
            .map { RemoteFolder(join(path, it.fileName), it.fileName) }
    }

    override suspend fun listTree(rootPath: String) = call {
        val result = mutableListOf<RemoteEntry>()
        val pending = ArrayDeque(listOf(rootPath))
        while (pending.isNotEmpty()) {
            val dir = pending.removeFirst()
            for (info in share.list(smb(dir))) {
                if (!isPlainEntryName(info.fileName)) continue
                val path = join(dir, info.fileName)
                val isDirectory = info.has(FileAttributes.FILE_ATTRIBUTE_DIRECTORY)
                result += RemoteEntry(path, isDirectory, if (isDirectory) 0 else info.endOfFile)
                if (isDirectory) pending += path
            }
        }
        result
    }

    override suspend fun ensureDirectories(path: String) = call {
        var current = ""
        for (segment in path.split('/').filter { it.isNotEmpty() }) {
            current = join(current, segment)
            try {
                share.mkdir(smb(current))
            } catch (e: SMBApiException) {
                if (e.statusCode != STATUS_OBJECT_NAME_COLLISION) throw e
            }
        }
    }

    override suspend fun upload(input: InputStream, remotePath: String, onBytes: (Long) -> Unit): SmbResult<Long> {
        val file = when (val opened = call { openForWrite(remotePath) }) {
            is SmbResult.Ok -> opened.value
            is SmbResult.Err -> return opened
        }
        try {
            val buffer = ByteArray(BUFFER_SIZE)
            var offset = 0L
            while (true) {
                currentCoroutineContext().ensureActive()
                val n = runInterruptible(io) { input.read(buffer) }
                if (n < 0) break
                runInterruptible(io) { file.write(buffer, offset, 0, n) }
                offset += n
                onBytes(offset)
            }
            return SmbResult.Ok(offset)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return errorMapper.toErr(e)
        } finally {
            withContext(NonCancellable + io) { runCatching { file.close() } }
        }
    }

    override suspend fun size(remotePath: String) = call {
        share.getFileInformation(smb(remotePath)).standardInformation.endOfFile
    }

    // Set on a fresh handle after the write handle is closed, so the server cannot bump the time on close.
    // Attributes 0 and DONT_SET leave everything except the last-write time unchanged (MS-FSCC 2.4.7).
    override suspend fun setLastModified(remotePath: String, epochMs: Long) = call {
        share.setFileInformation(
            smb(remotePath),
            FileBasicInformation(DONT_SET, DONT_SET, FileTime.ofEpochMillis(epochMs), DONT_SET, 0),
        )
    }

    override suspend fun rename(fromPath: String, toPath: String) = call {
        share.open(
            smb(fromPath),
            setOf(AccessMask.DELETE, AccessMask.FILE_READ_ATTRIBUTES),
            null,
            SMB2ShareAccess.ALL,
            SMB2CreateDisposition.FILE_OPEN,
            null,
        ).use { entry ->
            try {
                entry.rename(smb(toPath), false)
                RenameOutcome.RENAMED
            } catch (e: SMBApiException) {
                if (e.statusCode == STATUS_OBJECT_NAME_COLLISION) RenameOutcome.TARGET_EXISTS else throw e
            }
        }
    }

    override suspend fun delete(remotePath: String) = call { share.rm(smb(remotePath)) }

    override fun close() {
        runCatching { share.close() }
        runCatching { share.treeConnect.session.close() }
        client.close()
    }

    // Full sharing: a handle orphaned by a dropped connection stays open on the server until it times out,
    // and must not block the retry from overwriting, renaming or deleting the .part file.
    private fun openForWrite(remotePath: String) = share.openFile(
        smb(remotePath),
        setOf(AccessMask.GENERIC_WRITE),
        setOf(FileAttributes.FILE_ATTRIBUTE_NORMAL),
        SMB2ShareAccess.ALL,
        SMB2CreateDisposition.FILE_OVERWRITE_IF,
        setOf(SMB2CreateOptions.FILE_NON_DIRECTORY_FILE),
    )

    private suspend fun <T> call(block: () -> T): SmbResult<T> = try {
        SmbResult.Ok(runInterruptible(io) { block() })
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // smbj closes the share when the server drops the connection; later calls then fail without a cause.
        if (share.isConnected) {
            errorMapper.toErr(e)
        } else {
            SmbResult.Err(
                SmbErrorType.NETWORK_UNREACHABLE,
                errorMapper.messages.messageFor(SmbErrorType.NETWORK_UNREACHABLE),
            )
        }
    }

    private fun com.hierynomus.msfscc.fileinformation.FileIdBothDirectoryInformation.has(attribute: FileAttributes) =
        fileAttributes and attribute.value != 0L

    private fun com.hierynomus.msfscc.fileinformation.FileIdBothDirectoryInformation.isVisibleDirectory() =
        isPlainEntryName(fileName) &&
            has(FileAttributes.FILE_ATTRIBUTE_DIRECTORY) &&
            !has(FileAttributes.FILE_ATTRIBUTE_HIDDEN) &&
            !has(FileAttributes.FILE_ATTRIBUTE_SYSTEM)

    private companion object {
        const val BUFFER_SIZE = 1024 * 1024
        const val STATUS_OBJECT_NAME_COLLISION = 0xC0000035L

        fun smb(path: String) = path.trim('/').replace('/', '\\')

        fun join(parent: String, name: String) = if (parent.trim('/').isEmpty()) name else "${parent.trim('/')}/$name"
    }
}
