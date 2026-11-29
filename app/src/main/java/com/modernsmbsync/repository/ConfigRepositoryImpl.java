package com.modernsmbsync.repository;

import android.content.Context;
import androidx.datastore.preferences.core.Preferences;
import androidx.datastore.preferences.core.PreferencesKeys;
import com.modernsmbsync.data.local.datastore.PreferencesManager;
import com.modernsmbsync.data.model.LocalFolder;
import com.modernsmbsync.data.model.SmbConnection;
import com.modernsmbsync.util.KeystoreManager;
import com.google.gson.Gson;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

public class ConfigRepositoryImpl implements ConfigRepository {
    
    private final PreferencesManager preferencesManager;
    private final KeystoreManager keystoreManager;
    private final Gson gson;
    private final Executor executor;
    
    // DataStore keys
    private static final Preferences.Key<String> KEY_LOCAL_FOLDER = PreferencesKeys.stringKey("local_folder");
    private static final Preferences.Key<String> KEY_SMB_CONNECTION = PreferencesKeys.stringKey("smb_connection");
    private static final Preferences.Key<String> KEY_REMOTE_FOLDER_PATH = PreferencesKeys.stringKey("remote_folder_path");
    
    // Keystore key for password
    private static final String KEY_SMB_PASSWORD = "smb_password";
    
    public ConfigRepositoryImpl(Context context) {
        this.preferencesManager = new PreferencesManager(context);
        this.keystoreManager = new KeystoreManager(context);
        this.gson = new Gson();
        this.executor = Executors.newCachedThreadPool();
    }
    
    @Override
    public CompletableFuture<LocalFolder> getLocalFolder() {
        return CompletableFuture.supplyAsync(() -> {
            String json = preferencesManager.getString("local_folder").join();
            if (json == null || json.isEmpty()) {
                return LocalFolder.empty();
            }
            return gson.fromJson(json, LocalFolder.class);
        }, executor);
    }
    
    @Override
    public CompletableFuture<Void> saveLocalFolder(LocalFolder folder) {
        return CompletableFuture.runAsync(() -> {
            String json = gson.toJson(folder);
            preferencesManager.putString("local_folder", json);
        }, executor);
    }
    
    @Override
    public CompletableFuture<SmbConnection> getSmbConnection() {
        return CompletableFuture.supplyAsync(() -> {
            String json = preferencesManager.getString("smb_connection").join();
            if (json == null || json.isEmpty()) {
                return null;
            }
            return gson.fromJson(json, SmbConnection.class);
        }, executor);
    }
    
    @Override
    public CompletableFuture<Void> saveSmbConnection(SmbConnection connection) {
        return CompletableFuture.runAsync(() -> {
            String json = gson.toJson(connection);
            preferencesManager.putString("smb_connection", json);
        }, executor);
    }
    
    @Override
    public CompletableFuture<Void> saveSmbPassword(String password) {
        return CompletableFuture.runAsync(() -> {
            keystoreManager.saveSmbPassword(password);
        }, executor);
    }
    
    @Override
    public CompletableFuture<String> getSmbPassword() {
        return CompletableFuture.supplyAsync(() -> {
            return keystoreManager.getSmbPassword();
        }, executor);
    }
    
    @Override
    public CompletableFuture<String> getRemoteFolderPath() {
        return CompletableFuture.supplyAsync(() -> {
            return preferencesManager.getString("remote_folder_path").join();
        }, executor);
    }
    
    @Override
    public CompletableFuture<Void> saveRemoteFolderPath(String path) {
        return CompletableFuture.runAsync(() -> {
            preferencesManager.putString("remote_folder_path", path);
        }, executor);
    }
    
    @Override
    public CompletableFuture<Void> clearAllConfiguration() {
        return CompletableFuture.runAsync(() -> {
            preferencesManager.clear();
            keystoreManager.clearSmbPassword();
        }, executor);
    }
}
