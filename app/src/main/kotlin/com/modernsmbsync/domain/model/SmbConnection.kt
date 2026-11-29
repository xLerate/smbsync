package com.modernsmbsync.domain.model

data class SmbConnection(
    val host: String,
    val share: String,
    val domain: String,
    val username: String,
    val remotePath: String,
) {
    fun displayPath(): String = buildString {
        append("\\\\").append(host).append('\\').append(share)
        if (remotePath.isNotEmpty()) append('\\').append(remotePath.replace('/', '\\'))
    }
}
