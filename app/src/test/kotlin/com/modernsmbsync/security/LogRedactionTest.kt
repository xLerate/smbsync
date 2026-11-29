package com.modernsmbsync.security

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.modernsmbsync.domain.copy.CopyEngineHarness
import com.modernsmbsync.domain.copy.CopyEngineHarness.Companion.OP
import com.modernsmbsync.domain.copy.CopyEngineHarness.Companion.files
import com.modernsmbsync.domain.copy.CopyEngineHarness.Companion.part
import com.modernsmbsync.domain.copy.CopyTimeLimitException
import com.modernsmbsync.domain.model.SmbErrorType
import com.modernsmbsync.service.CopyNotifications
import kotlinx.coroutines.async
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream

/** FR-008 / contract behavior 13: the password never reaches logs, progress, notifications, exceptions or exports. */
@RunWith(AndroidJUnit4::class)
class LogRedactionTest {
    private val canary = "CANARY-pw-7f3a"
    private val notifications = CopyNotifications(ApplicationProvider.getApplicationContext())

    private suspend fun TestScope.assertNoCanary(setup: (CopyEngineHarness) -> Unit = {}, cancelAfterMs: Long? = null) {
        val h = CopyEngineHarness(this, files(3, size = 4 * 64 * 1024), password = canary)
        setup(h)
        val run = async { runCatching { h.run() } }
        if (cancelAfterMs != null) {
            advanceTimeBy(cancelAfterMs)
            run.cancel(CopyTimeLimitException())
        }
        val outcome = runCatching { run.await().getOrThrow() }
        val export = ByteArrayOutputStream().also { h.logs.export(OP, it) }.toString(Charsets.UTF_8)

        val surfaces = buildList {
            h.logs.all.forEach { add(it.toString()) }
            h.progress.forEach {
                add(it.second.toString())
                add(notifications.progressText(it.second))
            }
            add(outcome.toString())
            generateSequence(outcome.exceptionOrNull()) { it.cause }.forEach { add(it.message.orEmpty()) }
            add(export)
            add(h.operations.get(OP).toString())
            add(notifications.completionText(checkNotNull(h.operations.get(OP))).also { check(it.isNotBlank()) })
        }
        surfaces.forEach { assertFalse(it, it.contains(canary)) }
        if (cancelAfterMs == null) outcome.getOrThrow()
    }

    @Test
    fun happyPath() = runTest { assertNoCanary() }

    @Test
    fun retries() = runTest {
        assertNoCanary({ it.gateway.failNext(part("f1.jpg"), SmbErrorType.TIMEOUT, times = 2) })
    }

    @Test
    fun failures() = runTest {
        assertNoCanary({ it.gateway.failNext(part("f2.jpg"), SmbErrorType.AUTHENTICATION_FAILED) })
    }

    @Test
    fun diskFull() = runTest { assertNoCanary({ it.gateway.diskFullAfterBytes(300 * 1024) }) }

    @Test
    fun cancellation() = runTest {
        assertNoCanary({ it.gateway.chunkDelayMs = 100 }, cancelAfterMs = 250)
    }
}
