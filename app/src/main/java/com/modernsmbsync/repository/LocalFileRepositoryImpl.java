package com.modernsmbsync.repository;

import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import androidx.documentfile.provider.DocumentFile;
import com.modernsmbsync.data.model.FileItem;
import com.modernsmbsync.data.model.LocalFolder;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

public class LocalFileRepositoryImpl implements LocalFileRepository {
    
    private final Context context;
    private final Executor executor;
    
    public LocalFileRepositoryImpl(Context context) {
        this.context = context;
        this.executor = Executors.newCachedThreadPool();
    }
    
    @Override
    public CompletableFuture<LocalFolder> getFolderInfo(Uri folderUri) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                String displayPath = getDisplayPathSync(folderUri);
                int fileCount = getFileCountSync(folderUri);
                long totalSize = getTotalSizeSync(folderUri);
                
                return new LocalFolder(
                    folderUri.toString(),
                    displayPath,
                    fileCount,
                    totalSize
                );
            } catch (Exception e) {
                return LocalFolder.empty();
            }
        }, executor);
    }
    
    @Override
    public CompletableFuture<List<FileItem>> listFilesRecursively(Uri folderUri) {
        return CompletableFuture.supplyAsync(() -> {
            List<FileItem> files = new ArrayList<>();
            DocumentFile folder = DocumentFile.fromTreeUri(context, folderUri);
            
            if (folder != null && folder.isDirectory()) {
                listFilesRecursivelySync(folder, "", files);
            }
            
            return files;
        }, executor);
    }
    
    private void listFilesRecursivelySync(DocumentFile folder, String relativePath, List<FileItem> files) {
        DocumentFile[] children = folder.listFiles();
        
        for (DocumentFile child : children) {
            if (child.isFile()) {
                String childPath = relativePath.isEmpty() 
                    ? child.getName() 
                    : relativePath + "/" + child.getName();
                
                FileItem fileItem = new FileItem(
                    childPath,           // relativePath
                    child.getName(),     // fileName
                    child.length(),      // sizeBytes
                    FileItem.FileStatus.PENDING,  // status
                    null                 // failureReason
                );
                files.add(fileItem);
                
            } else if (child.isDirectory()) {
                String childPath = relativePath.isEmpty()
                    ? child.getName()
                    : relativePath + "/" + child.getName();
                
                listFilesRecursivelySync(child, childPath, files);
            }
        }
    }
    
    @Override
    public CompletableFuture<InputStream> openFileInputStream(Uri fileUri) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return context.getContentResolver().openInputStream(fileUri);
            } catch (Exception e) {
                throw new RuntimeException("Failed to open file input stream: " + e.getMessage(), e);
            }
        }, executor);
    }
    
    @Override
    public CompletableFuture<String> getDisplayPath(Uri folderUri) {
        return CompletableFuture.supplyAsync(() -> {
            return getDisplayPathSync(folderUri);
        }, executor);
    }
    
    private String getDisplayPathSync(Uri folderUri) {
        try {
            DocumentFile folder = DocumentFile.fromTreeUri(context, folderUri);
            if (folder != null) {
                return folder.getName();
            }
            
            // Fallback: try to extract from URI
            String path = folderUri.getPath();
            if (path != null) {
                int lastSlash = path.lastIndexOf('/');
                if (lastSlash >= 0 && lastSlash < path.length() - 1) {
                    return path.substring(lastSlash + 1);
                }
            }
            
            return folderUri.toString();
        } catch (Exception e) {
            return "Unknown folder";
        }
    }
    
    @Override
    public CompletableFuture<Long> getTotalSize(Uri folderUri) {
        return CompletableFuture.supplyAsync(() -> {
            return getTotalSizeSync(folderUri);
        }, executor);
    }
    
    private long getTotalSizeSync(Uri folderUri) {
        long totalSize = 0;
        DocumentFile folder = DocumentFile.fromTreeUri(context, folderUri);
        
        if (folder != null && folder.isDirectory()) {
            totalSize = calculateSizeRecursive(folder);
        }
        
        return totalSize;
    }
    
    private long calculateSizeRecursive(DocumentFile folder) {
        long size = 0;
        DocumentFile[] children = folder.listFiles();
        
        for (DocumentFile child : children) {
            if (child.isFile()) {
                size += child.length();
            } else if (child.isDirectory()) {
                size += calculateSizeRecursive(child);
            }
        }
        
        return size;
    }
    
    @Override
    public CompletableFuture<Integer> getFileCount(Uri folderUri) {
        return CompletableFuture.supplyAsync(() -> {
            return getFileCountSync(folderUri);
        }, executor);
    }
    
    private int getFileCountSync(Uri folderUri) {
        int count = 0;
        DocumentFile folder = DocumentFile.fromTreeUri(context, folderUri);
        
        if (folder != null && folder.isDirectory()) {
            count = countFilesRecursive(folder);
        }
        
        return count;
    }
    
    private int countFilesRecursive(DocumentFile folder) {
        int count = 0;
        DocumentFile[] children = folder.listFiles();
        
        for (DocumentFile child : children) {
            if (child.isFile()) {
                count++;
            } else if (child.isDirectory()) {
                count += countFilesRecursive(child);
            }
        }
        
        return count;
    }
    
    @Override
    public void takePersistablePermission(Uri uri) {
        try {
            context.getContentResolver().takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            );
        } catch (SecurityException e) {
            throw new RuntimeException("Failed to take persistable permission: " + e.getMessage(), e);
        }
    }
}
