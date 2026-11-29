package com.modernsmbsync.data.local

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** contracts/repository-interfaces.md › LocalFileRepository; run against the fake and SAF. */
abstract class LocalFileRepositoryContract {
    abstract val repository: LocalFileRepository

    /** Creates a tree with [files] (relative path → content) and [emptyDirs]; returns its tree URI. */
    abstract fun createTree(files: Map<String, String>, emptyDirs: List<String> = emptyList()): String

    abstract val unknownTreeUri: String

    private suspend fun permittedTree(files: Map<String, String>, emptyDirs: List<String> = emptyList()): String =
        createTree(files, emptyDirs).also { assertTrue(repository.takePersistablePermission(it)) }

    private val nested = mapOf(
        "b/c.txt" to "cc",
        "a.txt" to "a",
        "b-x.txt" to "bx",
        "b/d/e.txt" to "eee",
        "Z.txt" to "zzzz",
        "c.txt" to "c",
    )

    @Test
    fun listsNestedFilesDepthFirstSortedByName() = runTest {
        val tree = permittedTree(nested)

        val files = repository.listFilesRecursive(tree)

        assertEquals(
            listOf("Z.txt", "a.txt", "b/c.txt", "b/d/e.txt", "b-x.txt", "c.txt"),
            files.map { it.relativePath },
        )
        assertEquals(listOf(4L, 1L, 2L, 3L, 2L, 1L), files.map { it.sizeBytes })
    }

    @Test
    fun statsMatchTheRecursiveListing() = runTest {
        val tree = permittedTree(nested)

        val files = repository.listFilesRecursive(tree)
        val stats = repository.stats(tree)

        assertEquals(files.size, stats.fileCount)
        assertEquals(files.sumOf { it.sizeBytes }, stats.totalSizeBytes)
        assertEquals(6, stats.fileCount)
        assertEquals(13L, stats.totalSizeBytes)
    }

    @Test
    fun emptyTreeHasNoFiles() = runTest {
        val tree = permittedTree(emptyMap(), emptyDirs = listOf("empty/inner"))

        assertEquals(0, repository.stats(tree).fileCount)
        assertTrue(repository.listFilesRecursive(tree).isEmpty())
    }

    @Test
    fun takenPermissionIsReported() = runTest {
        val tree = permittedTree(nested)

        assertTrue(repository.hasPermission(tree))
        assertFalse(repository.hasPermission(unknownTreeUri))
    }

    @Test
    fun openInputReadsTheFileContent() = runTest {
        val tree = permittedTree(nested)
        val file = repository.listFilesRecursive(tree).single { it.relativePath == "b/d/e.txt" }

        val content = repository.openInput(file.documentUri).use { it.readBytes().decodeToString() }

        assertEquals("eee", content)
    }
}
