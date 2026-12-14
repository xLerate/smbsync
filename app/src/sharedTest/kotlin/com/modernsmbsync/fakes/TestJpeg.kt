package com.modernsmbsync.fakes

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer

/** Builds a minimal JPEG (SOI, Exif APP1, EOI) whose Exif IFD holds only the given date tags. */
object TestJpeg {
    private const val TAG_EXIF_IFD = 0x8769
    private const val TAG_DATE_TIME_ORIGINAL = 0x9003
    private const val TAG_DATE_TIME_DIGITIZED = 0x9004
    private const val TYPE_ASCII: Short = 2
    private const val TYPE_LONG: Short = 4
    private const val DATE_LENGTH = 20
    private const val IFD0_OFFSET = 8
    private const val ENTRY_SIZE = 12

    /** Dates are Exif strings like `2025:03:07 21:30:00`. */
    fun withExif(dateTimeOriginal: String? = null, dateTimeDigitized: String? = null): ByteArray {
        val dates = listOfNotNull(
            dateTimeOriginal?.let { TAG_DATE_TIME_ORIGINAL to it },
            dateTimeDigitized?.let { TAG_DATE_TIME_DIGITIZED to it },
        )
        val exifIfdOffset = IFD0_OFFSET + 2 + ENTRY_SIZE + 4
        val dataOffset = exifIfdOffset + 2 + ENTRY_SIZE * dates.size + 4
        val tiff = ByteBuffer.allocate(dataOffset + DATE_LENGTH * dates.size).apply {
            put('M'.code.toByte()).put('M'.code.toByte()).putShort(0x2A).putInt(IFD0_OFFSET)
            putShort(1)
            putShort(TAG_EXIF_IFD.toShort()).putShort(TYPE_LONG).putInt(1).putInt(exifIfdOffset)
            putInt(0)
            putShort(dates.size.toShort())
            dates.forEachIndexed { i, (tag, _) ->
                putShort(tag.toShort()).putShort(TYPE_ASCII).putInt(DATE_LENGTH).putInt(dataOffset + i * DATE_LENGTH)
            }
            putInt(0)
            dates.forEach { (_, value) -> put(value.padEnd(DATE_LENGTH, '\u0000').take(DATE_LENGTH).toByteArray()) }
        }.array()
        val app1 = "Exif\u0000\u0000".toByteArray() + tiff
        return ByteArrayOutputStream().apply {
            write(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE1.toByte()))
            val length = app1.size + 2
            write(length shr 8)
            write(length and 0xFF)
            write(app1)
            write(byteArrayOf(0xFF.toByte(), 0xD9.toByte()))
        }.toByteArray()
    }
}
