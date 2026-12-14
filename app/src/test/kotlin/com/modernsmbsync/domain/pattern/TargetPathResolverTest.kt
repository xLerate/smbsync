package com.modernsmbsync.domain.pattern

import com.modernsmbsync.data.media.DateSource
import com.modernsmbsync.data.media.FileDate
import com.modernsmbsync.domain.model.SourceFile
import com.modernsmbsync.fakes.FakeMediaDateReader
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class TargetPathResolverTest {
    private val march = FileDate.Known(LocalDate.of(2025, 3, 7), DateSource.EXIF)
    private val reader = FakeMediaDateReader(mapOf("sub/IMG_1.jpg" to march))
    private val resolver = TargetPathResolver(reader)

    private fun pattern(text: String) = (PathPattern.parse(text) as PatternResult.Valid).pattern

    private fun file(path: String) = SourceFile("content://t/document/$path", path, 1)

    @Test
    fun resolvesTheFolderFromTheFileDate() = runTest {
        val target = resolver.resolve(pattern("Photos/{year}/{month}"), file("sub/IMG_1.jpg"))

        assertEquals(ResolvedTarget("Photos/2025/03", march, emptyList()), target)
        assertEquals(listOf("sub/IMG_1.jpg"), reader.requested)
    }

    @Test
    fun unknownDateUsesTheUnknownDateFolder() = runTest {
        val target = resolver.resolve(pattern("Photos/{year}/{month}"), file("scan.pdf"))

        assertEquals(ResolvedTarget("Photos/Unknown date", FileDate.Unknown, emptyList()), target)
    }

    @Test
    fun sanitizesSegmentsAndReportsEachChange() = runTest {
        val target = resolver.resolve(pattern("Photos: {year}/CON/{month}?. "), file("sub/IMG_1.jpg"))

        assertEquals("Photos_ 2025/_CON/03_", target.folder)
        assertEquals(
            listOf("Photos: 2025" to "Photos_ 2025", "CON" to "_CON", "03?. " to "03_"),
            target.sanitizedSegments,
        )
    }

    @Test
    fun targetForIsPure() {
        val target = TargetPathResolver.targetFor(pattern("{year}-{month}-{day}"), march)

        assertEquals("2025-03-07", target.folder)
    }
}
