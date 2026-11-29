package com.modernsmbsync.fakes

import com.modernsmbsync.data.credentials.CredentialRepository
import com.modernsmbsync.domain.model.SmbCredential

class FakeCredentialRepository(password: String? = null) : CredentialRepository {
    private var stored: CharArray? = password?.toCharArray()

    override suspend fun savePassword(password: CharArray) {
        stored = password.copyOf()
    }

    override suspend fun loadPassword(): SmbCredential? = stored?.let { SmbCredential(it.copyOf()) }

    override suspend fun hasPassword(): Boolean = stored != null

    override suspend fun clear() {
        stored = null
    }
}
