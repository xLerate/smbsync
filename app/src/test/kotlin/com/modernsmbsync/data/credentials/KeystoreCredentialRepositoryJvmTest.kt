package com.modernsmbsync.data.credentials

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/** Runs the contract against the real repository and cipher, with a software AES key instead of AndroidKeyStore. */
class KeystoreCredentialRepositoryJvmTest : CredentialRepositoryContract() {
    @get:Rule
    val tmp = TemporaryFolder()

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val file: File by lazy { File(tmp.root, "credentials.preferences_pb") }
    private val dataStore by lazy { PreferenceDataStoreFactory.create(scope = scope) { file } }
    private var key: SecretKey = newKey()

    private fun newKey(): SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

    override fun newRepository(): CredentialRepository = KeystoreCredentialRepository(dataStore, KeystoreCipher { key })

    @After
    fun tearDown() = scope.cancel()

    @Test
    fun storedBytesDoNotContainThePlaintext() = runTest {
        newRepository().savePassword("plaintext-secret".toCharArray())
        assertFalse(String(file.readBytes(), Charsets.ISO_8859_1).contains("plaintext-secret"))
    }

    @Test
    fun corruptedBlobLoadsAsNull() = runTest {
        val repo = newRepository()
        repo.savePassword("secret".toCharArray())
        dataStore.edit { it[stringPreferencesKey("smb_password_enc")] = "not-base64-!!" }
        assertNull(repo.loadPassword())
    }

    @Test
    fun lostKeyLoadsAsNull() = runTest {
        val repo = newRepository()
        repo.savePassword("secret".toCharArray())
        key = newKey()
        assertNull(repo.loadPassword())
    }
}
