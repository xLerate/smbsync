package com.modernsmbsync.util

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.util.Locale

class FileUtilsCharacterizationTest {
    companion object {
        /** Legacy `FileUtils.sanitizeFilename` behavior (input to expected); T062 asserts these against FileNameSanitizer. */
        val LEGACY_SANITIZE_CASES = listOf(
            "a:b.txt" to "a_b.txt",
            "a?b.txt" to "a_b.txt",
            "a\\b/c*d\"e<f>g|h.txt" to "a_b_c_d_e_f_g_h.txt",
            "Grüße_日本語.txt" to "Grüße_日本語.txt",
            "" to "unnamed",
        )
    }

    private lateinit var savedLocale: Locale

    @Before
    fun pinLocale() {
        savedLocale = Locale.getDefault()
        Locale.setDefault(Locale.US)
    }

    @After
    fun restoreLocale() = Locale.setDefault(savedLocale)

    @Test
    fun formatFileSize_usesBinaryUnitsWithTwoDecimals() {
        assertEquals("0 B", FileUtils.formatFileSize(0))
        assertEquals("1023 B", FileUtils.formatFileSize(1023))
        assertEquals("1.00 KB", FileUtils.formatFileSize(1024))
        assertEquals("1.50 MB", FileUtils.formatFileSize(1024L * 1024 * 3 / 2))
        assertEquals("1.50 GB", FileUtils.formatFileSize(1024L * 1024 * 1024 * 3 / 2))
    }

    @Test
    fun getRelativePath_stripsBaseAndLeadingSlash() {
        assertEquals("a/b/c.txt", FileUtils.getRelativePath("/root", "/root/a/b/c.txt"))
        assertEquals("a/b/c.txt", FileUtils.getRelativePath("/root/", "/root/a/b/c.txt"))
        assertEquals("", FileUtils.getRelativePath("/root", "/root"))
    }

    @Test
    fun getRelativePath_returnsFullPathWhenNotUnderBase() {
        assertEquals("/other/x.txt", FileUtils.getRelativePath("/root", "/other/x.txt"))
    }
}
