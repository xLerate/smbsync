package com.modernsmbsync.util;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.security.crypto.EncryptedSharedPreferences;
import androidx.security.crypto.MasterKey;
import java.io.IOException;
import java.security.GeneralSecurityException;

public class KeystoreManager {
    
    private final SharedPreferences encryptedPrefs;
    private static final String PREFS_NAME = "secure_prefs";
    private static final String SMB_PASSWORD_KEY = "smb_password";
    
    public KeystoreManager(Context context) {
        try {
            MasterKey masterKey = new MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build();
            
            encryptedPrefs = EncryptedSharedPreferences.create(
                context,
                PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            );
        } catch (GeneralSecurityException | IOException e) {
            throw new RuntimeException("Failed to initialize KeystoreManager", e);
        }
    }
    
    public void saveSmbPassword(String password) {
        encryptedPrefs.edit()
            .putString(SMB_PASSWORD_KEY, password)
            .apply();
    }
    
    public String getSmbPassword() {
        return encryptedPrefs.getString(SMB_PASSWORD_KEY, null);
    }
    
    public void clearSmbPassword() {
        encryptedPrefs.edit()
            .remove(SMB_PASSWORD_KEY)
            .apply();
    }
}
