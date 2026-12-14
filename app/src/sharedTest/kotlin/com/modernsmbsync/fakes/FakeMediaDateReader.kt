package com.modernsmbsync.fakes

import com.modernsmbsync.data.media.FileDate
import com.modernsmbsync.data.media.MediaDateReader
import com.modernsmbsync.domain.model.SourceFile
import kotlinx.coroutines.CompletableDeferred

/** Dates by [SourceFile.relativePath]; unknown paths report [FileDate.Unknown]. */
class FakeMediaDateReader(var dates: Map<String, FileDate> = emptyMap()) : MediaDateReader {
    /** Every path asked for, in call order. */
    val requested = mutableListOf<String>()

    /** While set, [dateOf] suspends until it completes. */
    var gate: CompletableDeferred<Unit>? = null

    override suspend fun dateOf(file: SourceFile): FileDate {
        synchronized(requested) { requested += file.relativePath }
        gate?.await()
        return dates[file.relativePath] ?: FileDate.Unknown
    }
}
