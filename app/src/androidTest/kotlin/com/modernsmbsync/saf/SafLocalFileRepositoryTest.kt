package com.modernsmbsync.saf

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.modernsmbsync.core.defaultAppDispatchers
import com.modernsmbsync.data.local.LocalFileRepository
import com.modernsmbsync.data.local.LocalFileRepositoryContract
import com.modernsmbsync.data.local.SafLocalFileRepository
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTimedValue

@RunWith(AndroidJUnit4::class)
class SafLocalFileRepositoryTest : LocalFileRepositoryContract() {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val resolver = context.contentResolver

    override val repository: LocalFileRepository = SafLocalFileRepository(resolver, defaultAppDispatchers())

    override val unknownTreeUri = "content://${TestDocuments.AUTHORITY}/tree/root%2Funknown"

    override fun createTree(files: Map<String, String>, emptyDirs: List<String>): String =
        TestDocuments.createTree(resolver, files, emptyDirs, grantTo = context.packageName).toString()

    @After
    fun releasePermissions() {
        resolver.persistedUriPermissions
            .filter { it.uri.authority == TestDocuments.AUTHORITY }
            .forEach { resolver.releasePersistableUriPermission(it.uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    }

    @Test
    fun reportsTheLastModifiedTime() = runTest {
        val before = System.currentTimeMillis() - 2_000
        val tree = createTree(mapOf("a.txt" to "a"), emptyList())
        assertTrue(repository.takePersistablePermission(tree))

        val modified = repository.listFilesRecursive(tree).single().lastModifiedMs

        assertTrue("$modified", modified in before..System.currentTimeMillis() + 2_000)
    }

    @Test
    fun listsFifteenHundredFilesWithinFiveSeconds() = runTest(timeout = 60.seconds) {
        // 3 levels: 10 folders × 10 subfolders × 15 files.
        val files = buildMap {
            for (a in 0 until 10) for (b in 0 until 10) for (c in 0 until 15) put("d$a/s$b/f$c.txt", "x")
        }
        val tree = createTree(files, emptyList())
        assertTrue(repository.takePersistablePermission(tree))

        val (listed, took) = measureTimedValue { repository.listFilesRecursive(tree) }

        assertEquals(1_500, listed.size)
        assertTrue("took $took", took < 5.seconds)
    }
}
