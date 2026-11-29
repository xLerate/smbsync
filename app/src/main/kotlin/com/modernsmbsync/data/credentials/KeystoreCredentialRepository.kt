package com.modernsmbsync.data.credentials

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.modernsmbsync.domain.model.SmbCredential
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.CharBuffer

/** Excluded from backup via res/xml/backup_rules.xml and data_extraction_rules.xml. */
val Context.credentialsDataStore: DataStore<Preferences> by preferencesDataStore(name = "credentials")

class KeystoreCredentialRepository(
    private val dataStore: DataStore<Preferences>,
    private val cipher: KeystoreCipher,
    private val cryptoDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : CredentialRepository {
    private val passwordKey = stringPreferencesKey("smb_password_enc")

    override suspend fun savePassword(password: CharArray) {
        val plain = Charsets.UTF_8.encode(CharBuffer.wrap(password)).toByteArray()
        try {
            val blob = withContext(cryptoDispatcher) { cipher.encrypt(plain) }
            dataStore.edit { it[passwordKey] = blob }
        } finally {
            plain.fill(0)
        }
    }

    override suspend fun loadPassword(): SmbCredential? {
        val blob = dataStore.data.first()[passwordKey] ?: return null
        val plain = withContext(cryptoDispatcher) { runCatching { cipher.decrypt(blob) }.getOrNull() } ?: return null
        return try {
            SmbCredential(Charsets.UTF_8.decode(ByteBuffer.wrap(plain)).toCharArray())
        } finally {
            plain.fill(0)
        }
    }

    override suspend fun hasPassword(): Boolean = dataStore.data.first()[passwordKey] != null

    override suspend fun clear() {
        dataStore.edit { it.remove(passwordKey) }
    }

    private fun ByteBuffer.toByteArray(): ByteArray = ByteArray(remaining()).also { get(it) }

    private fun CharBuffer.toCharArray(): CharArray = CharArray(remaining()).also { get(it) }
}
