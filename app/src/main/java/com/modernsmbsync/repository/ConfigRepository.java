package com.modernsmbsync.repository;

import com.modernsmbsync.domain.model.LocalFolder;
import com.modernsmbsync.domain.model.SmbConnection;
import java.util.concurrent.CompletableFuture;

public interface ConfigRepository {
    
    CompletableFuture<LocalFolder> getLocalFolder();
    
    CompletableFuture<Void> saveLocalFolder(LocalFolder folder);
    
    CompletableFuture<SmbConnection> getSmbConnection();
    
    CompletableFuture<Void> saveSmbConnection(SmbConnection connection);
    
    CompletableFuture<Void> saveSmbPassword(String password);
    
    CompletableFuture<String> getSmbPassword();
    
    CompletableFuture<String> getRemoteFolderPath();
    
    CompletableFuture<Void> saveRemoteFolderPath(String path);
    
    CompletableFuture<Void> clearAllConfiguration();
}
