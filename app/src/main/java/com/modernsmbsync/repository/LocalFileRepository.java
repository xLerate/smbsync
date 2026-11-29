package com.modernsmbsync.repository;

import android.net.Uri;
import com.modernsmbsync.data.model.FileItem;
import com.modernsmbsync.data.model.LocalFolder;
import java.io.InputStream;
import java.util.List;
import java.util.concurrent.CompletableFuture;

public interface LocalFileRepository {
    
    CompletableFuture<LocalFolder> getFolderInfo(Uri folderUri);
    
    CompletableFuture<List<FileItem>> listFilesRecursively(Uri folderUri);
    
    CompletableFuture<InputStream> openFileInputStream(Uri fileUri);
    
    CompletableFuture<String> getDisplayPath(Uri folderUri);
    
    CompletableFuture<Long> getTotalSize(Uri folderUri);
    
    CompletableFuture<Integer> getFileCount(Uri folderUri);
    
    void takePersistablePermission(Uri uri);
}
