package com.modernsmbsync.domain.model

data class SmbValidationError(val field: Field, val message: String) {
    enum class Field { HOST, SHARE, USERNAME, REMOTE_PATH }
}

object SmbConnectionValidator {
    private val hostLabel = Regex("^[A-Za-z0-9]([A-Za-z0-9-]{0,61}[A-Za-z0-9])?$")
    private val ipv6Literal = Regex("^\\[?[0-9A-Fa-f:.]*:[0-9A-Fa-f:.]*(%[A-Za-z0-9]+)?]?$")
    private val shareReserved = charArrayOf('\\', '/', ':', '*', '?', '"', '<', '>', '|')
    private val hostPrefixes = listOf("smb://", "\\\\", "//")

    fun validate(connection: SmbConnection): List<SmbValidationError> = buildList {
        hostError(connection.host)?.let { add(SmbValidationError(SmbValidationError.Field.HOST, it)) }
        shareError(connection.share)?.let { add(SmbValidationError(SmbValidationError.Field.SHARE, it)) }
        if (connection.username.isBlank()) {
            add(SmbValidationError(SmbValidationError.Field.USERNAME, "Enter a username"))
        }
        remotePathError(connection.remotePath)?.let {
            add(SmbValidationError(SmbValidationError.Field.REMOTE_PATH, it))
        }
    }

    /** Strips a `smb://` or UNC prefix and trailing separators the user may have pasted. */
    fun normalizeHost(raw: String): String {
        var host = raw.trim()
        hostPrefixes.firstOrNull { host.startsWith(it, ignoreCase = true) }?.let { host = host.substring(it.length) }
        return host.trimEnd('/', '\\')
    }

    /** Normalizes to `a/b/c`: backslashes become `/`, empty segments and outer separators are dropped. */
    fun normalizeRemotePath(raw: String): String =
        raw.trim().split('/', '\\').filter { it.isNotBlank() }.joinToString("/")

    private fun hostError(host: String): String? {
        val trimmed = host.trim()
        return when {
            trimmed.isEmpty() -> "Enter the server name or IP address"

            hostPrefixes.any { trimmed.startsWith(it, ignoreCase = true) } ->
                "Enter only the server name, e.g. \"${normalizeHost(trimmed)}\""

            !isValidHost(trimmed) -> "\"$trimmed\" is not a valid server name or IP address"

            else -> null
        }
    }

    private fun isValidHost(host: String): Boolean {
        if (host.contains(':')) return ipv6Literal.matches(host)
        if (host.length > 253) return false
        return host.removeSuffix(".").split('.').all { hostLabel.matches(it) }
    }

    private fun shareError(share: String): String? = when {
        share.isBlank() -> "Enter a share name"
        share.any { it in shareReserved } -> "The share name must not contain \\ / : * ? \" < > |"
        share.any(Char::isISOControl) -> "The share name must not contain control characters"
        else -> null
    }

    private fun remotePathError(path: String): String? = when {
        path.split('/', '\\').any { it == ".." } -> "The remote folder must not contain \"..\""
        path.any(Char::isISOControl) -> "The remote folder must not contain control characters"
        else -> null
    }
}
