package com.modernsmbsync.domain.filter

import com.modernsmbsync.data.media.FileDate
import com.modernsmbsync.domain.model.MediaKind
import com.modernsmbsync.domain.model.SourceFile
import java.time.LocalDate

/** Which local files a copy includes (FR-032–FR-036, data-model.md § FileFilter). */
data class FileFilter(val types: TypeSelection, val range: TimeRange) {
    /** False only for All file types and All time; drives the home filter line and the FILTERED log entry. */
    val isRestrictive: Boolean get() = types != TypeSelection.All || range != TimeRange.All

    /** The first problem, or null when the filter can be saved. */
    fun validate(): FilterError? {
        if (types is TypeSelection.Selected) {
            if (types.kinds.isEmpty() && types.extensions.isEmpty()) return FilterError.NoType
            types.extensions.map(::normalize).firstOrNull { !EXTENSION.matches(it) }?.let {
                return FilterError.InvalidExtension(it)
            }
        }
        if (range is TimeRange.Custom && range.from.isAfter(range.to)) return FilterError.RangeOrder
        return null
    }

    /** Inclusive day range for [today], or null for All time. Resolve once per run. */
    fun bounds(today: LocalDate): ClosedRange<LocalDate>? = when (range) {
        TimeRange.All -> null
        TimeRange.Last7Days -> today.minusDays(LAST_7_DAYS_OFFSET)..today
        TimeRange.Last30Days -> today.minusDays(LAST_30_DAYS_OFFSET)..today
        TimeRange.ThisYear -> today.withDayOfYear(1)..today.withDayOfYear(today.lengthOfYear())
        is TimeRange.Custom -> range.from..range.to
    }

    fun matchesType(file: SourceFile): Boolean = when (types) {
        TypeSelection.All -> true

        is TypeSelection.Selected -> MediaKind.of(file) in types.kinds ||
            extensionOf(file)?.let { it in types.extensions.map(::normalize) } == true
    }

    /** Files without a known date match only All time. */
    fun matchesDate(date: FileDate, bounds: ClosedRange<LocalDate>?): Boolean = when {
        bounds == null -> true
        date is FileDate.Known -> date.date in bounds
        else -> false
    }

    /** E.g. `Images, Videos · Last 30 days`; null when nothing is filtered. */
    fun summary(): String? {
        if (!isRestrictive) return null
        val typeText = when (types) {
            TypeSelection.All -> "All file types"

            is TypeSelection.Selected -> (
                MediaKind.entries.filter { it in types.kinds }.map { KIND_LABELS.getValue(it) } +
                    types.extensions.map(::normalize).distinct()
                ).joinToString(", ")
        }
        val rangeText = when (range) {
            TimeRange.All -> "All time"
            TimeRange.Last7Days -> "Last 7 days"
            TimeRange.Last30Days -> "Last 30 days"
            TimeRange.ThisYear -> "This year"
            is TimeRange.Custom -> "${range.from} – ${range.to}"
        }
        return "$typeText · $rangeText"
    }

    companion object {
        val ALL = FileFilter(TypeSelection.All, TimeRange.All)

        /** What [summary] would say for [ALL]. */
        const val ALL_SUMMARY = "All file types · All time"

        /** For setups without any earlier configuration (research R13). */
        val NEW_SETUP_DEFAULT = FileFilter(
            TypeSelection.Selected(setOf(MediaKind.IMAGE, MediaKind.VIDEO), emptySet()),
            TimeRange.All,
        )

        private val EXTENSION = Regex("[a-z0-9]{1,10}")
        private const val LAST_7_DAYS_OFFSET = 6L
        private const val LAST_30_DAYS_OFFSET = 29L
        private val KIND_LABELS = mapOf(MediaKind.IMAGE to "Images", MediaKind.VIDEO to "Videos")

        fun normalize(extension: String): String = extension.trim().removePrefix(".").lowercase()

        /** `" .PDF, mp3,pdf "` → `{pdf, mp3}` in input order; invalid entries are kept for [validate]. */
        fun parseExtensions(text: String): Set<String> =
            text.split(',').map(::normalize).filter { it.isNotEmpty() }.toCollection(LinkedHashSet())

        fun formatExtensions(extensions: Set<String>): String = extensions.joinToString(", ")

        private fun extensionOf(file: SourceFile): String? {
            val name = file.relativePath.substringAfterLast('/')
            val dot = name.lastIndexOf('.')
            return if (dot < 0) null else name.substring(dot + 1).lowercase()
        }
    }
}

sealed interface TypeSelection {
    data object All : TypeSelection

    /** [kinds] holds only IMAGE and VIDEO; [extensions] are extra file name extensions. */
    data class Selected(val kinds: Set<MediaKind>, val extensions: Set<String>) : TypeSelection
}

sealed interface TimeRange {
    val kind: TimeRangeKind

    data object All : TimeRange {
        override val kind get() = TimeRangeKind.ALL
    }

    data object Last7Days : TimeRange {
        override val kind get() = TimeRangeKind.LAST_7_DAYS
    }

    data object Last30Days : TimeRange {
        override val kind get() = TimeRangeKind.LAST_30_DAYS
    }

    data object ThisYear : TimeRange {
        override val kind get() = TimeRangeKind.THIS_YEAR
    }

    /** Both days inclusive. */
    data class Custom(val from: LocalDate, val to: LocalDate) : TimeRange {
        override val kind get() = TimeRangeKind.CUSTOM
    }
}

/** The stored and displayed choice; names are the `filter_range` values and UI tag suffixes. */
enum class TimeRangeKind {
    ALL,
    LAST_7_DAYS,
    LAST_30_DAYS,
    THIS_YEAR,
    CUSTOM,
    ;

    /** The range for this kind; [CUSTOM] needs both days. */
    fun toRange(from: LocalDate? = null, to: LocalDate? = null): TimeRange? = when (this) {
        ALL -> TimeRange.All
        LAST_7_DAYS -> TimeRange.Last7Days
        LAST_30_DAYS -> TimeRange.Last30Days
        THIS_YEAR -> TimeRange.ThisYear
        CUSTOM -> if (from != null && to != null) TimeRange.Custom(from, to) else null
    }
}

sealed interface FilterError {
    data object NoType : FilterError

    /** [extension] is the normalized entry. */
    data class InvalidExtension(val extension: String) : FilterError

    data object RangeOrder : FilterError
}
