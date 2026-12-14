package com.modernsmbsync.credentials

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.modernsmbsync.data.credentials.CredentialRepository
import com.modernsmbsync.data.credentials.CredentialRepositoryContract
import com.modernsmbsync.data.credentials.KeystoreCipher
import com.modernsmbsync.data.credentials.KeystoreCredentialRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.security.KeyStore

@RunWith(AndroidJUnit4::class)
class KeystoreCredentialRepositoryTest : CredentialRepositoryContract() {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val file = File(
        ApplicationProvider.getApplicationContext<android.content.Context>().cacheDir,
        "credentials-test.preferences_pb",
    )
        .also { it.delete() }
    private val dataStore = PreferenceDataStoreFactory.create(scope = scope) { file }

    override fun newRepository(): CredentialRepository = KeystoreCredentialRepository(dataStore, KeystoreCipher())

    @After
    fun tearDown() {
        // DataStore releases the file only once its scope has completed; the next test reuses it.
        runBlocking { scope.coroutineContext.job.cancelAndJoin() }
        file.delete()
    }

    @Test
    fun storedBytesDoNotContainThePlaintext() = runTest {
        newRepository().savePassword("plaintext-secret".toCharArray())
        assertFalse(String(file.readBytes(), Charsets.ISO_8859_1).contains("plaintext-secret"))
    }

    @Test
    fun deletedKeystoreKeyLoadsAsNull() = runTest {
        val repo = newRepository()
        repo.savePassword("secret".toCharArray())
        KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(KeystoreCipher.KEY_ALIAS)
        assertNull(repo.loadPassword())
    }
}
