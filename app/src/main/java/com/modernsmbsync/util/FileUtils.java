package com.modernsmbsync.util;

import android.content.Context;
import android.net.Uri;
import android.provider.DocumentsContract;
import androidx.documentfile.provider.DocumentFile;
import java.util.regex.Pattern;

public class FileUtils {
    
    private static final Pattern INVALID_FILENAME_CHARS = Pattern.compile("[\\\\/:*?\"<>|]");
    private static final long KB = 1024;
    private static final long MB = KB * 1024;
    private static final long GB = MB * 1024;
    
    public static String sanitizeFilename(String filename) {
        if (filename == null || filename.isEmpty()) {
            return "unnamed";
        }
        String sanitized = INVALID_FILENAME_CHARS.matcher(filename).replaceAll("_");
        return sanitized.isEmpty() ? "unnamed" : sanitized;
    }
    
    public static String formatFileSize(long bytes) {
        if (bytes < KB) {
            return bytes + " B";
        } else if (bytes < MB) {
            return String.format("%.2f KB", bytes / (double) KB);
        } else if (bytes < GB) {
            return String.format("%.2f MB", bytes / (double) MB);
        } else {
            return String.format("%.2f GB", bytes / (double) GB);
        }
    }
    
    public static String getFileName(Uri uri, Context context) {
        DocumentFile file = DocumentFile.fromSingleUri(context, uri);
        if (file != null && file.getName() != null) {
            return file.getName();
        }
        return uri.getLastPathSegment();
    }
    
    public static long getFileSize(Uri uri, Context context) {
        DocumentFile file = DocumentFile.fromSingleUri(context, uri);
        if (file != null) {
            return file.length();
        }
        return 0;
    }
    
    public static String getRelativePath(String basePath, String fullPath) {
        if (fullPath.startsWith(basePath)) {
            String relative = fullPath.substring(basePath.length());
            if (relative.startsWith("/")) {
                relative = relative.substring(1);
            }
            return relative;
        }
        return fullPath;
    }
}
