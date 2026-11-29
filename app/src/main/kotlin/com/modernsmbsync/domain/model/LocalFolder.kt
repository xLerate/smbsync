package com.modernsmbsync.domain.model

data class LocalFolder(val treeUri: String, val displayPath: String) {
    init {
        require(treeUri.isNotBlank()) { "treeUri must not be blank" }
    }
}

data class LocalFolderStats(val fileCount: Int, val totalSizeBytes: Long) {
    init {
        require(fileCount >= 0) { "fileCount must not be negative" }
        require(totalSizeBytes >= 0) { "totalSizeBytes must not be negative" }
    }
}
