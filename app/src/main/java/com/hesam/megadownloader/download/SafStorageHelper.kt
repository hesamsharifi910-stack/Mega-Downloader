package com.hesam.megadownloader.download

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.StatFs
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import com.hesam.megadownloader.data.model.FormatUtils

object SafStorageHelper {

    fun persistTreePermission(context: Context, treeUri: Uri): Boolean {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or
            Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        return runCatching {
            context.contentResolver.takePersistableUriPermission(treeUri, flags)
            val doc = DocumentFile.fromTreeUri(context, treeUri)
            doc != null && doc.exists() && doc.canWrite()
        }.getOrDefault(false)
    }

    fun hasValidFolderAccess(context: Context, uriString: String): Boolean {
        if (uriString.isBlank()) return false
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return false
        val hasPersisted = context.contentResolver.persistedUriPermissions.any {
            it.uri == uri && it.isReadPermission && it.isWritePermission
        }
        if (!hasPersisted) return false
        val tree = DocumentFile.fromTreeUri(context, uri)
        return tree != null && tree.exists() && tree.canWrite()
    }

    fun getFolderDisplayName(context: Context, uriString: String): String {
        if (uriString.isBlank()) return ""
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return ""
        val fromDoc = runCatching {
            DocumentFile.fromTreeUri(context, uri)?.name
        }.getOrNull()
        if (!fromDoc.isNullOrBlank()) return fromDoc
        return runCatching {
            val docId = DocumentsContract.getTreeDocumentId(uri)
            docId.substringAfter(':').ifBlank { docId }
        }.getOrDefault(uri.lastPathSegment ?: "Download")
    }

    fun createUniqueFile(
        context: Context,
        folderUriString: String,
        desiredName: String,
        mimeType: String
    ): DocumentFile? {
        val treeUri = runCatching { Uri.parse(folderUriString) }.getOrNull() ?: return null
        val tree = DocumentFile.fromTreeUri(context, treeUri) ?: return null
        if (!tree.exists() || !tree.canWrite()) return null

        val safeName = FormatUtils.sanitizeFileName(desiredName, "mega_download")
        val dotIndex = safeName.lastIndexOf('.')
        val baseName = if (dotIndex > 0) safeName.substring(0, dotIndex) else safeName
        val extension = if (dotIndex > 0) safeName.substring(dotIndex) else ""

        var candidate = safeName
        var counter = 1
        while (tree.findFile(candidate) != null && counter <= 999) {
            candidate = "${baseName}_$counter$extension"
            counter++
        }

        val safeMime = mimeType.ifBlank { "application/octet-stream" }
        return runCatching {
            tree.createFile(safeMime, candidate)
        }.getOrNull()
    }

    fun estimateAvailableBytes(context: Context): Long {
        return runCatching {
            val dir = context.getExternalFilesDir(null) ?: context.filesDir
            StatFs(dir.path).availableBytes
        }.getOrDefault(Long.MAX_VALUE)
    }

    fun renameDocument(context: Context, uriString: String, newName: String): Pair<Boolean, String?> {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return false to null
        val doc = DocumentFile.fromSingleUri(context, uri) ?: return false to null
        val sanitized = FormatUtils.sanitizeFileName(newName, "")
        if (sanitized.isBlank()) return false to null
        val ok = runCatching { doc.renameTo(sanitized) }.getOrDefault(false)
        return if (ok) {
            true to (doc.uri.toString())
        } else {
            false to null
        }
    }

    fun deleteDocument(context: Context, uriString: String): Boolean {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return false
        val doc = DocumentFile.fromSingleUri(context, uri) ?: return false
        return if (!doc.exists()) {
            true
        } else {
            runCatching { doc.delete() }.getOrDefault(false)
        }
    }

    fun documentExists(context: Context, uriString: String): Boolean {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return false
        val doc = DocumentFile.fromSingleUri(context, uri) ?: return false
        return runCatching { doc.exists() }.getOrDefault(false)
    }

    fun getDocumentSize(context: Context, uriString: String): Long {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return -1L
        val doc = DocumentFile.fromSingleUri(context, uri) ?: return -1L
        return runCatching { doc.length() }.getOrDefault(-1L)
    }
}
