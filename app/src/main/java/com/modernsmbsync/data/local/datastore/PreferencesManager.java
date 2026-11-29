package com.modernsmbsync.data.local.datastore;

import android.content.Context;
import androidx.datastore.preferences.core.MutablePreferences;
import androidx.datastore.preferences.core.Preferences;
import androidx.datastore.preferences.core.PreferencesKeys;
import androidx.datastore.preferences.rxjava3.RxPreferenceDataStoreBuilder;
import androidx.datastore.rxjava3.RxDataStore;
import io.reactivex.rxjava3.core.Single;

import java.util.concurrent.CompletableFuture;

public class PreferencesManager {
    
    private final RxDataStore<Preferences> dataStore;
    private final Preferences.Key<String> LOCAL_FOLDER_KEY = PreferencesKeys.stringKey("local_folder");
    private final Preferences.Key<String> SMB_CONNECTION_KEY = PreferencesKeys.stringKey("smb_connection");
    private final Preferences.Key<String> REMOTE_FOLDER_PATH_KEY = PreferencesKeys.stringKey("remote_folder_path");
    
    public PreferencesManager(Context context) {
        this.dataStore = new RxPreferenceDataStoreBuilder(context, "app_preferences").build();
    }
    
    public CompletableFuture<String> getString(String key) {
        Preferences.Key<String> prefKey = PreferencesKeys.stringKey(key);
        return dataStore.data()
            .map(prefs -> prefs.get(prefKey))
            .firstOrError()
            .onErrorReturnItem("")
            .to(single -> CompletableFuture.supplyAsync(() -> {
                try {
                    return single.blockingGet();
                } catch (Exception e) {
                    return "";
                }
            }));
    }
    
    public CompletableFuture<Void> putString(String key, String value) {
        Preferences.Key<String> prefKey = PreferencesKeys.stringKey(key);
        return CompletableFuture.runAsync(() -> {
            try {
                dataStore.updateDataAsync(prefs -> {
                    MutablePreferences mutablePrefs = prefs.toMutablePreferences();
                    mutablePrefs.set(prefKey, value);
                    return Single.just(mutablePrefs);
                }).blockingGet();
            } catch (Exception e) {
                throw new RuntimeException("Failed to save preference", e);
            }
        });
    }
    
    public CompletableFuture<Void> remove(String key) {
        Preferences.Key<String> prefKey = PreferencesKeys.stringKey(key);
        return CompletableFuture.runAsync(() -> {
            try {
                dataStore.updateDataAsync(prefs -> {
                    MutablePreferences mutablePrefs = prefs.toMutablePreferences();
                    mutablePrefs.remove(prefKey);
                    return Single.just(mutablePrefs);
                }).blockingGet();
            } catch (Exception e) {
                throw new RuntimeException("Failed to remove preference", e);
            }
        });
    }
    
    public CompletableFuture<Void> clear() {
        return CompletableFuture.runAsync(() -> {
            try {
                dataStore.updateDataAsync(prefs -> {
                    MutablePreferences mutablePrefs = prefs.toMutablePreferences();
                    mutablePrefs.clear();
                    return Single.just(mutablePrefs);
                }).blockingGet();
            } catch (Exception e) {
                throw new RuntimeException("Failed to clear preferences", e);
            }
        });
    }
}
