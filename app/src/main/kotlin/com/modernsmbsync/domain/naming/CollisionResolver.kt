package com.modernsmbsync.domain.naming

/**
 * Maps the original names of one directory's entries to unique, sanitized names (research.md R9, FR-036).
 *
 * Names that need no change are claimed first, so a clean name is never renamed to make room for a sanitized
 * one. The rest follow in sorted original-name order; later claimants get `_1`, `_2`, … before the extension.
 */
object CollisionResolver {
    private const val PART_SUFFIX = ".smbsync.part"

    fun resolve(originalNames: Collection<String>): Map<String, String> {
        val sorted = originalNames.distinct().sorted()
        val claimed = HashSet<String>()
        val result = HashMap<String, String>(sorted.size * 2)
        val pending = mutableListOf<String>()
        for (name in sorted) {
            if (safeName(name) == name && claimed.add(name.lowercase())) result[name] = name else pending += name
        }
        for (name in pending) {
            val candidate = safeName(name)
            result[name] = if (claimed.add(candidate.lowercase())) {
                candidate
            } else {
                generateSequence(1) { it + 1 }.map { withSuffix(candidate, it) }.first { claimed.add(it.lowercase()) }
            }
        }
        return result
    }

    private fun safeName(name: String): String {
        val sanitized = FileNameSanitizer.sanitize(name)
        return if (sanitized.endsWith(PART_SUFFIX, ignoreCase = true)) "${sanitized}_" else sanitized
    }

    private fun withSuffix(name: String, n: Int): String {
        val dot = name.lastIndexOf('.')
        val (base, extension) = if (dot > 0) name.substring(0, dot) to name.substring(dot) else name to ""
        val suffix = "_$n"
        val maxBase = FileNameSanitizer.MAX_LENGTH - suffix.length - extension.length
        return FileNameSanitizer.truncate(base, maxBase.coerceAtLeast(1)) + suffix + extension
    }
}
