package com.modernsmbsync.domain.model

/** Deliberately not a data class so a generated toString cannot leak the password (FR-008). */
class SmbCredential(val password: CharArray) {
    fun wipe() = password.fill('\u0000')

    override fun toString(): String = "SmbCredential(****)"
}
