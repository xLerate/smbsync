package com.modernsmbsync.data.credentials

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** contracts/repository-interfaces.md › CredentialRepository; shared by the fake, JVM and device tests. */
abstract class CredentialRepositoryContract {
    abstract fun newRepository(): CredentialRepository

    @Test
    fun savedPasswordRoundTrips() = runTest {
        val repo = newRepository()
        repo.savePassword("pä55wörd!".toCharArray())
        assertTrue(repo.hasPassword())
        assertArrayEquals("pä55wörd!".toCharArray(), repo.loadPassword()!!.password)
    }

    @Test
    fun loadedCredentialIsRedacted() = runTest {
        val repo = newRepository()
        repo.savePassword("secret".toCharArray())
        assertEquals("SmbCredential(****)", repo.loadPassword().toString())
    }

    @Test
    fun clearRemovesThePassword() = runTest {
        val repo = newRepository()
        repo.savePassword("secret".toCharArray())
        repo.clear()
        assertFalse(repo.hasPassword())
        assertNull(repo.loadPassword())
    }
}
