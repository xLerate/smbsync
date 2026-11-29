package com.modernsmbsync.data.local

import java.net.URLDecoder

private const val EXTERNAL_STORAGE_AUTHORITY = "com.android.externalstorage.documents"
private const val PRIMARY_VOLUME = "primary"
private const val PRIMARY_VOLUME_LABEL = "Internal storage"

/**
 * Human-readable path for a SAF tree URI, e.g. `…/tree/primary%3ADCIM%2FCamera` →
 * "Internal storage/DCIM/Camera". Other providers fall back to the decoded tree document ID.
 */
fun treeDisplayPath(treeUri: String): String {
    val afterTree = treeUri.substringAfter("/tree/", missingDelimiterValue = "")
    if (afterTree.isEmpty()) return treeUri
    // Keep '+' literal: SAF encodes with Uri.encode, not form encoding.
    val documentId = URLDecoder.decode(afterTree.substringBefore('/').replace("+", "%2B"), "UTF-8")
    val authority = treeUri.substringAfter("://").substringBefore('/')
    if (authority != EXTERNAL_STORAGE_AUTHORITY || ':' !in documentId) return documentId

    val volume = documentId.substringBefore(':')
    val path = documentId.substringAfter(':')
    val volumeLabel = if (volume == PRIMARY_VOLUME) PRIMARY_VOLUME_LABEL else volume
    return if (path.isEmpty()) volumeLabel else "$volumeLabel/$path"
}
