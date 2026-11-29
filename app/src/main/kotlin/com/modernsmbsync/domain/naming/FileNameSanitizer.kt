package com.modernsmbsync.domain.naming

/** Makes one path component safe for SMB/Windows servers (research.md R9). */
object FileNameSanitizer {
    const val MAX_LENGTH = 255
    private const val FALLBACK = "unnamed"
    private const val INVALID = "\\/:*?\"<>|"
    private val reserved = Regex("^(CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9])$", RegexOption.IGNORE_CASE)

    fun sanitize(name: String): String {
        val replaced = buildString(name.length) {
            name.forEach { append(if (it < ' ' || it in INVALID) '_' else it) }
        }.trimEnd('.', ' ').ifEmpty { FALLBACK }
        val prefixed = if (reserved.matches(replaced.substringBefore('.'))) "_$replaced" else replaced
        return truncate(prefixed, MAX_LENGTH)
    }

    /** Shortens the base name so the result has at most [max] UTF-16 code units, keeping the extension. */
    fun truncate(name: String, max: Int): String {
        if (name.length <= max) return name
        val dot = name.lastIndexOf('.')
        val extension = if (dot > 0 && name.length - dot < max) name.substring(dot) else ""
        var end = max - extension.length
        if (Character.isHighSurrogate(name[end - 1])) end--
        return name.substring(0, end) + extension
    }
}
