package com.modernsmbsync.util

object FileUtils {
    private const val KB = 1024L
    private const val MB = KB * 1024
    private const val GB = MB * 1024

    fun formatFileSize(bytes: Long): String = when {
        bytes < KB -> "$bytes B"
        bytes < MB -> "%.2f KB".format(bytes / KB.toDouble())
        bytes < GB -> "%.2f MB".format(bytes / MB.toDouble())
        else -> "%.2f GB".format(bytes / GB.toDouble())
    }

    fun getRelativePath(basePath: String, fullPath: String): String =
        if (fullPath.startsWith(basePath)) fullPath.substring(basePath.length).removePrefix("/") else fullPath
}
