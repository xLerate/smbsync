package com.modernsmbsync.data.credentials

import com.modernsmbsync.domain.model.SmbCredential

interface CredentialRepository {
    suspend fun savePassword(password: CharArray)

    /** Returns null if no password is stored or it can no longer be decrypted (R2). */
    suspend fun loadPassword(): SmbCredential?

    suspend fun hasPassword(): Boolean

    suspend fun clear()
}
