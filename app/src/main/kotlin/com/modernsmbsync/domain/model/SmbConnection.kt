package com.modernsmbsync.domain.model

/**
 * [remoteFolderSelected] is false after a server or share change until the user picks a folder again
 * (FR-012); [remotePath] is then the share root but must not be used as a copy target.
 */
data class SmbConnection(
    val host: String,
    val share: String,
    val domain: String,
    val username: String,
    val remotePath: String,
    val remoteFolderSelected: Boolean = true,
) {
    fun displayPath(): String = buildString {
        append("\\\\").append(host).append('\\').append(share)
        if (remotePath.isNotEmpty()) append('\\').append(remotePath.replace('/', '\\'))
    }

    /** Applies edited server fields; a different host or share resets the remote folder (FR-012, FR-014). */
    fun withServer(host: String, share: String, domain: String, username: String): SmbConnection {
        val sameTarget = this.host.equals(host, ignoreCase = true) && this.share.equals(share, ignoreCase = true)
        return if (sameTarget) {
            copy(host = host, share = share, domain = domain, username = username)
        } else {
            SmbConnection(host, share, domain, username, remotePath = "", remoteFolderSelected = false)
        }
    }
}
