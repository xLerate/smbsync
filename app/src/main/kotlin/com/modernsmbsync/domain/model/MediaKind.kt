package com.modernsmbsync.domain.model

/** Image/video classification by MIME type, or by file extension when the type is unknown (research.md R6). */
enum class MediaKind {
    IMAGE,
    VIDEO,
    OTHER,
    ;

    companion object {
        private val imageExtensions = setOf("jpg", "jpeg", "heic", "heif", "png", "webp", "dng")
        private val videoExtensions = setOf("mp4", "mov", "3gp", "3g2", "mkv", "m4v", "webm")

        fun of(file: SourceFile): MediaKind {
            val mime = file.mimeType?.lowercase()
            if (mime != null) {
                if (mime.startsWith("image/")) return IMAGE
                if (mime.startsWith("video/")) return VIDEO
                if (mime != "application/octet-stream") return OTHER
            }
            val extension = file.relativePath.substringAfterLast('/').substringAfterLast('.', "").lowercase()
            return when (extension) {
                in imageExtensions -> IMAGE
                in videoExtensions -> VIDEO
                else -> OTHER
            }
        }
    }
}
