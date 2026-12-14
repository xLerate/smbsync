package com.modernsmbsync.domain.pattern

import java.time.LocalDate

enum class PatternVariable(val token: String) {
    YEAR("year"),
    MONTH("month"),
    DAY("day"),
    ;

    val placeholder: String get() = "{$token}"

    fun format(date: LocalDate): String = when (this) {
        YEAR -> "%04d".format(date.year)
        MONTH -> "%02d".format(date.monthValue)
        DAY -> "%02d".format(date.dayOfMonth)
    }
}

sealed interface PatternPart {
    data class Literal(val text: String) : PatternPart

    data class Variable(val variable: PatternVariable) : PatternPart
}

sealed interface PatternError {
    data class UnknownVariable(val name: String) : PatternError

    data object UnbalancedBrace : PatternError

    data object EmptySegment : PatternError

    data object DotSegment : PatternError

    data object Backslash : PatternError

    data object TooLong : PatternError
}

sealed interface PatternResult {
    data class Valid(val pattern: PathPattern) : PatternResult

    /** [position] is the 0-based index in the text where the problem starts. */
    data class Invalid(val error: PatternError, val position: Int) : PatternResult
}

/**
 * A folder pattern such as `Photos/{year}/{month}` (research.md R8, FR-016..FR-019). Segments are separated by `/`;
 * `{year}`, `{month}` and `{day}` are replaced by the file date.
 */
class PathPattern private constructor(val text: String, val segments: List<List<PatternPart>>) {
    val isEmpty: Boolean get() = segments.isEmpty()

    val hasVariables: Boolean = segments.any { segment -> segment.any { it is PatternPart.Variable } }

    /**
     * The unsanitized folder segments for [date]. Without a date every segment that contains a variable becomes
     * [UNKNOWN_DATE], and directly consecutive such segments collapse into one.
     */
    fun format(date: LocalDate?): List<String> {
        val result = mutableListOf<String>()
        var previousUnknown = false
        for (segment in segments) {
            if (date == null && segment.any { it is PatternPart.Variable }) {
                if (!previousUnknown) result += UNKNOWN_DATE
                previousUnknown = true
                continue
            }
            previousUnknown = false
            result += segment.joinToString("") { part ->
                when (part) {
                    is PatternPart.Literal -> part.text
                    is PatternPart.Variable -> part.variable.format(date!!)
                }
            }
        }
        return result
    }

    override fun equals(other: Any?): Boolean = other is PathPattern && other.text == text

    override fun hashCode(): Int = text.hashCode()

    override fun toString(): String = "PathPattern($text)"

    companion object {
        const val MAX_LENGTH = 200
        const val UNKNOWN_DATE = "Unknown date"

        private val variablesByToken = PatternVariable.entries.associateBy { it.token }

        fun parse(text: String): PatternResult {
            if (text.length > MAX_LENGTH) return PatternResult.Invalid(PatternError.TooLong, MAX_LENGTH)
            if (text.isEmpty()) return PatternResult.Valid(PathPattern(text, emptyList()))
            val segments = mutableListOf<List<PatternPart>>()
            var parts = mutableListOf<PatternPart>()
            val literal = StringBuilder()
            var segmentStart = 0
            var segmentText = StringBuilder()

            fun flushLiteral() {
                if (literal.isNotEmpty()) parts += PatternPart.Literal(literal.toString())
                literal.clear()
            }

            fun endSegment(): PatternResult.Invalid? {
                flushLiteral()
                val raw = segmentText.toString()
                if (raw.isEmpty()) return PatternResult.Invalid(PatternError.EmptySegment, segmentStart)
                if (raw == "." || raw == "..") return PatternResult.Invalid(PatternError.DotSegment, segmentStart)
                segments += parts
                parts = mutableListOf()
                segmentText = StringBuilder()
                return null
            }

            var i = 0
            while (i < text.length) {
                when (val c = text[i]) {
                    '\\' -> return PatternResult.Invalid(PatternError.Backslash, i)

                    '}' -> return PatternResult.Invalid(PatternError.UnbalancedBrace, i)

                    '/' -> {
                        endSegment()?.let { return it }
                        segmentStart = i + 1
                    }

                    '{' -> {
                        var j = i + 1
                        while (j < text.length && text[j] != '}') {
                            if (text[j] == '\\') return PatternResult.Invalid(PatternError.Backslash, j)
                            if (text[j] == '{' || text[j] == '/') {
                                return PatternResult.Invalid(PatternError.UnbalancedBrace, i)
                            }
                            j++
                        }
                        if (j == text.length) return PatternResult.Invalid(PatternError.UnbalancedBrace, i)
                        val name = text.substring(i + 1, j)
                        val variable = variablesByToken[name]
                            ?: return PatternResult.Invalid(PatternError.UnknownVariable(name), i)
                        flushLiteral()
                        parts += PatternPart.Variable(variable)
                        segmentText.append(text, i, j + 1)
                        i = j
                    }

                    else -> {
                        literal.append(c)
                        segmentText.append(c)
                    }
                }
                i++
            }
            endSegment()?.let { return it }
            return PatternResult.Valid(PathPattern(text, segments))
        }
    }
}
