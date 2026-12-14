package com.modernsmbsync.domain.filter

import com.modernsmbsync.data.media.DateSource
import com.modernsmbsync.data.media.FileDate
import com.modernsmbsync.domain.model.MediaKind
import com.modernsmbsync.domain.model.SourceFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class FileFilterTest {
    private val today = LocalDate.of(2026, 12, 14)
    private val imagesAndVideos = TypeSelection.Selected(setOf(MediaKind.IMAGE, MediaKind.VIDEO), emptySet())

    private fun selected(vararg kinds: MediaKind, extensions: Set<String> = emptySet()) =
        FileFilter(TypeSelection.Selected(kinds.toSet(), extensions), TimeRange.All)

    private fun file(path: String, mime: String? = null) = SourceFile("content://doc/$path", path, 1, 0, mime)

    private fun known(date: LocalDate) = FileDate.Known(date, DateSource.EXIF)

    @Test
    fun aSelectionNeedsAKindOrAnExtension() {
        assertEquals(FilterError.NoType, selected().validate())
        assertNull(selected(MediaKind.IMAGE).validate())
        assertNull(selected(extensions = setOf("pdf")).validate())
        assertNull(FileFilter.ALL.validate())
    }

    @Test
    fun extensionsMustBeShortAlphanumericAfterNormalization() {
        assertNull(selected(extensions = setOf(".PDF", "mp3")).validate())
        assertEquals(FilterError.InvalidExtension("a/b"), selected(extensions = setOf("pdf", "a/b")).validate())
        assertEquals(FilterError.InvalidExtension("a\\b"), selected(extensions = setOf("a\\b")).validate())
        assertEquals(FilterError.InvalidExtension("*"), selected(extensions = setOf("*")).validate())
        assertEquals(FilterError.InvalidExtension("tar.gz"), selected(extensions = setOf("tar.gz")).validate())
        assertEquals(
            FilterError.InvalidExtension("abcdefghijk"),
            selected(extensions = setOf("abcdefghijk")).validate(),
        )
        assertNull(selected(extensions = setOf("abcdefghij")).validate())
    }

    @Test
    fun aCustomRangeNeedsFromNotAfterTo() {
        val day = LocalDate.of(2025, 4, 1)
        assertNull(FileFilter(TypeSelection.All, TimeRange.Custom(day, day)).validate())
        assertEquals(
            FilterError.RangeOrder,
            FileFilter(TypeSelection.All, TimeRange.Custom(day, day.minusDays(1))).validate(),
        )
    }

    @Test
    fun extensionsAreNormalizedAndDeduplicated() {
        assertEquals(listOf("pdf", "mp3"), FileFilter.parseExtensions(" .PDF, mp3,pdf ").toList())
        assertEquals(emptySet<String>(), FileFilter.parseExtensions(" , "))
        assertEquals("pdf, mp3", FileFilter.formatExtensions(FileFilter.parseExtensions(" .PDF, mp3,pdf ")))
    }

    @Test
    fun boundsAreInclusiveDaysResolvedFromToday() {
        fun bounds(range: TimeRange) = FileFilter(TypeSelection.All, range).bounds(today)

        assertNull(bounds(TimeRange.All))
        assertEquals(LocalDate.of(2026, 12, 8)..today, bounds(TimeRange.Last7Days))
        assertEquals(LocalDate.of(2026, 11, 15)..today, bounds(TimeRange.Last30Days))
        assertEquals(LocalDate.of(2026, 1, 1)..LocalDate.of(2026, 12, 31), bounds(TimeRange.ThisYear))
        val from = LocalDate.of(2025, 1, 1)
        val to = LocalDate.of(2025, 3, 31)
        assertEquals(from..to, bounds(TimeRange.Custom(from, to)))
    }

    @Test
    fun typesMatchByMediaKindOrExtension() {
        val filter = FileFilter(TypeSelection.Selected(setOf(MediaKind.IMAGE), setOf("pdf")), TimeRange.All)

        assertTrue(filter.matchesType(file("a/IMG_1.jpg")))
        assertTrue(filter.matchesType(file("photo", mime = "image/heic")))
        assertTrue(filter.matchesType(file("docs/Scan.PDF")))
        assertFalse(filter.matchesType(file("clip.mp4")))
        assertFalse(filter.matchesType(file("notes.txt")))
        assertFalse(filter.matchesType(file("pdf")))
        assertTrue(FileFilter.ALL.matchesType(file("notes.txt")))
        assertTrue(FileFilter(imagesAndVideos, TimeRange.All).matchesType(file("clip.mp4")))
    }

    @Test
    fun datesMatchInsideTheBoundsAndUnknownOnlyForAllTime() {
        val filter = FileFilter(TypeSelection.All, TimeRange.Last7Days)
        val bounds = filter.bounds(today)

        assertTrue(filter.matchesDate(known(today), bounds))
        assertTrue(filter.matchesDate(known(today.minusDays(6)), bounds))
        assertFalse(filter.matchesDate(known(today.minusDays(7)), bounds))
        assertFalse(filter.matchesDate(known(today.plusDays(1)), bounds))
        assertFalse(filter.matchesDate(FileDate.Unknown, bounds))
        assertTrue(FileFilter.ALL.matchesDate(FileDate.Unknown, null))
    }

    @Test
    fun summaryDescribesOnlyRestrictiveFilters() {
        assertNull(FileFilter.ALL.summary())
        assertFalse(FileFilter.ALL.isRestrictive)
        assertTrue(FileFilter.NEW_SETUP_DEFAULT.isRestrictive)
        assertEquals("Images, Videos · Last 30 days", FileFilter(imagesAndVideos, TimeRange.Last30Days).summary())
        assertEquals("Images, Videos · All time", FileFilter.NEW_SETUP_DEFAULT.summary())
        assertEquals(
            "Images, pdf · 2025-01-01 – 2025-03-31",
            FileFilter(
                TypeSelection.Selected(setOf(MediaKind.IMAGE), setOf("pdf")),
                TimeRange.Custom(LocalDate.of(2025, 1, 1), LocalDate.of(2025, 3, 31)),
            ).summary(),
        )
        assertEquals("All file types · This year", FileFilter(TypeSelection.All, TimeRange.ThisYear).summary())
        assertEquals(
            "Videos, mp3 · Last 7 days",
            FileFilter(TypeSelection.Selected(setOf(MediaKind.VIDEO), setOf("mp3")), TimeRange.Last7Days).summary(),
        )
    }

    @Test
    fun newSetupsDefaultToImagesAndVideosForAllTime() {
        assertEquals(FileFilter(imagesAndVideos, TimeRange.All), FileFilter.NEW_SETUP_DEFAULT)
    }
}
