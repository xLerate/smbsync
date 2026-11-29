package com.modernsmbsync.domain.naming

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FileNameSanitizerTest {
    @Test
    fun legacySanitizeCasesStillHold() {
        listOf(
            "a:b.txt" to "a_b.txt",
            "a?b.txt" to "a_b.txt",
            "a\\b/c*d\"e<f>g|h.txt" to "a_b_c_d_e_f_g_h.txt",
            "Grüße_日本語.txt" to "Grüße_日本語.txt",
            "" to "unnamed",
        ).forEach { (input, expected) -> assertEquals(input, expected, FileNameSanitizer.sanitize(input)) }
    }

    @Test
    fun replacesControlCharacters() {
        assertEquals("a_b_c_.txt", FileNameSanitizer.sanitize("a\u0000b\tc\u001F.txt"))
    }

    @Test
    fun trimsTrailingDotsAndSpaces() {
        assertEquals("name", FileNameSanitizer.sanitize("name. . "))
        assertEquals("file.txt", FileNameSanitizer.sanitize("file.txt..."))
        assertEquals(" lead", FileNameSanitizer.sanitize(" lead"))
        assertEquals("unnamed", FileNameSanitizer.sanitize(". ."))
    }

    @Test
    fun prefixesWindowsReservedBaseNames() {
        listOf("CON", "prn", "Aux", "NUL", "COM1", "com9", "LPT1", "LPT9").forEach {
            assertEquals("_$it", FileNameSanitizer.sanitize(it))
        }
        assertEquals("_con.txt", FileNameSanitizer.sanitize("con.txt"))
        assertEquals("_COM1.tar.gz", FileNameSanitizer.sanitize("COM1.tar.gz"))
        listOf("CONSOLE.txt", "COM0", "LPT10", "xCON").forEach { assertEquals(it, FileNameSanitizer.sanitize(it)) }
    }

    @Test
    fun truncatesTo255CodeUnitsKeepingTheExtension() {
        assertEquals("a".repeat(251) + ".jpg", FileNameSanitizer.sanitize("a".repeat(300) + ".jpg"))
        assertEquals("b".repeat(255), FileNameSanitizer.sanitize("b".repeat(256)))
    }

    @Test
    fun truncationNeverSplitsASurrogatePair() {
        val result = FileNameSanitizer.sanitize("😀".repeat(200) + ".txt")
        assertTrue(result.length <= 255)
        assertTrue(result.endsWith(".txt"))
        assertTrue(result.removeSuffix(".txt").chunked(2).all { it == "😀" })
    }

    @Test
    fun unicodeNamesStayUnchanged() {
        listOf("Ünïcödé ñame.pdf", "фото.jpg", "写真 2024.png", "emoji 😀.txt").forEach {
            assertEquals(it, FileNameSanitizer.sanitize(it))
        }
    }
}
