package com.modernsmbsync.data.credentials

import com.modernsmbsync.fakes.FakeCredentialRepository

class FakeCredentialRepositoryTest : CredentialRepositoryContract() {
    override fun newRepository(): CredentialRepository = FakeCredentialRepository()
}
