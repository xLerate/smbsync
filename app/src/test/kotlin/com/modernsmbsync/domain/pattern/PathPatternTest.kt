package com.modernsmbsync.domain.pattern

import com.modernsmbsync.domain.pattern.PatternPart.Literal
import com.modernsmbsync.domain.pattern.PatternPart.Variable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class PathPatternTest {
    private fun valid(text: String) = (PathPattern.parse(text) as PatternResult.Valid).pattern

    private fun invalid(text: String) = PathPattern.parse(text) as PatternResult.Invalid

    @Test
    fun parsesSegmentsAndVariables() {
        val pattern = valid("Photos/{year}-{month}/{day}{day}")

        assertEquals(
            listOf(
                listOf(Literal("Photos")),
                listOf(Variable(PatternVariable.YEAR), Literal("-"), Variable(PatternVariable.MONTH)),
                listOf(Variable(PatternVariable.DAY), Variable(PatternVariable.DAY)),
            ),
            pattern.segments,
        )
        assertTrue(pattern.hasVariables)
        assertEquals("Photos/{year}-{month}/{day}{day}", pattern.text)
    }

    @Test
    fun emptyTextIsValidWithoutSegments() {
        val pattern = valid("")

        assertEquals(emptyList<List<PatternPart>>(), pattern.segments)
        assertFalse(pattern.hasVariables)
        assertTrue(pattern.isEmpty)
    }

    @Test
    fun fixedTextHasNoVariables() {
        val pattern = valid("Backup/Phone")

        assertFalse(pattern.hasVariables)
        assertEquals(listOf("Backup", "Phone"), pattern.format(LocalDate.of(2025, 3, 7)))
    }

    @Test
    fun unknownOrMisspelledVariablesAreRejectedWithTheirName() {
        assertEquals(PatternResult.Invalid(PatternError.UnknownVariable("hour"), 7), invalid("Photos/{hour}"))
        assertEquals(PatternResult.Invalid(PatternError.UnknownVariable("Year"), 0), invalid("{Year}"))
        assertEquals(PatternResult.Invalid(PatternError.UnknownVariable(""), 2), invalid("a/{}"))
    }

    @Test
    fun unbalancedBracesAreRejected() {
        assertEquals(PatternResult.Invalid(PatternError.UnbalancedBrace, 7), invalid("Photos/{year"))
        assertEquals(PatternResult.Invalid(PatternError.UnbalancedBrace, 11), invalid("Photos/year}"))
        assertEquals(PatternResult.Invalid(PatternError.UnbalancedBrace, 0), invalid("{ye{ar}"))
        assertEquals(PatternResult.Invalid(PatternError.UnbalancedBrace, 0), invalid("{year/x}"))
    }

    @Test
    fun emptySegmentsAreRejected() {
        assertEquals(PatternResult.Invalid(PatternError.EmptySegment, 2), invalid("a//b"))
        assertEquals(PatternResult.Invalid(PatternError.EmptySegment, 0), invalid("/a"))
        assertEquals(PatternResult.Invalid(PatternError.EmptySegment, 2), invalid("a/"))
        assertEquals(PatternResult.Invalid(PatternError.EmptySegment, 0), invalid("/"))
    }

    @Test
    fun dotSegmentsAreRejected() {
        assertEquals(PatternResult.Invalid(PatternError.DotSegment, 2), invalid("a/../b"))
        assertEquals(PatternResult.Invalid(PatternError.DotSegment, 0), invalid("./{year}"))
        // Dots inside a name are fine.
        valid("a/.hidden/{year}.{month}")
    }

    @Test
    fun backslashIsRejected() {
        assertEquals(PatternResult.Invalid(PatternError.Backslash, 6), invalid("Photos\\{year}"))
    }

    @Test
    fun patternsLongerThan200CharactersAreRejected() {
        valid("a".repeat(PathPattern.MAX_LENGTH))
        assertEquals(
            PatternResult.Invalid(PatternError.TooLong, PathPattern.MAX_LENGTH),
            invalid("a".repeat(PathPattern.MAX_LENGTH + 1)),
        )
    }

    @Test
    fun formatsYearMonthAndDayWithFixedDigits() {
        val pattern = valid("Photos/{year}/{month}/{day}/{year}-{month}-{day}")

        assertEquals(
            listOf("Photos", "2025", "03", "07", "2025-03-07"),
            pattern.format(LocalDate.of(2025, 3, 7)),
        )
        assertEquals(
            listOf("Photos", "1970", "12", "31", "1970-12-31"),
            pattern.format(LocalDate.of(1970, 12, 31)),
        )
    }

    @Test
    fun unknownDateCollapsesVariableSegmentsIntoOneUnknownDateSegment() {
        assertEquals(listOf("Photos", "Unknown date"), valid("Photos/{year}/{month}").format(null))
        assertEquals(listOf("Unknown date", "x"), valid("{year}-{month}/{day}/x").format(null))
        assertEquals(
            listOf("Unknown date", "x", "Unknown date"),
            valid("{year}/x/{month}").format(null),
        )
    }

    @Test
    fun placeholdersAreTheTokensUsersType() {
        assertEquals(listOf("{year}", "{month}", "{day}"), PatternVariable.entries.map { it.placeholder })
    }
}
