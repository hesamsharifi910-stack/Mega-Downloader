package com.hesam.megadownloader.data.repository

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.hesam.megadownloader.data.local.DownloadDao
import com.hesam.megadownloader.data.local.DownloadRecord
import com.hesam.megadownloader.download.SafStorageHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

sealed interface FileActionResult {
    data object Success : FileActionResult
    data class Failure(val reason: FileActionFailure) : FileActionResult
}

enum class FileActionFailure {
    INVALID_NAME,
    FILE_MISSING,
    RENAME_FAILED,
    DELETE_FAILED,
    NO_APP_TO_OPEN
}

class DownloadRepository(
    private val context: Context,
    private val downloadDao: DownloadDao
) {
    val allDownloads: Flow<List<DownloadRecord>> = downloadDao.observeAll()

    suspend fun insertRecord(record: DownloadRecord): Long = withContext(Dispatchers.IO) {
        downloadDao.insert(record)
    }

    suspend fun clearHistory() = withContext(Dispatchers.IO) {
        downloadDao.clearAll()
    }

    suspend fun renameFile(record: DownloadRecord, rawNewName: String): FileActionResult =
        withContext(Dispatchers.IO) {
            val trimmed = rawNewName.trim()
            if (trimmed.isBlank() || trimmed.contains('/') || trimmed.contains('\\')) {
                return@withContext FileActionResult.Failure(FileActionFailure.INVALID_NAME)
            }
            val finalName = if (!trimmed.contains('.') && record.fileName.contains('.')) {
                val ext = record.fileName.substringAfterLast('.')
                "$trimmed.$ext"
            } else {
                trimmed
            }

            if (!SafStorageHelper.documentExists(context, record.localUri)) {
                return@withContext FileActionResult.Failure(FileActionFailure.FILE_MISSING)
            }

            val (renamed, updatedUri) = SafStorageHelper.renameDocument(context, record.localUri, finalName)
            if (!renamed || updatedUri == null) {
                return@withContext FileActionResult.Failure(FileActionFailure.RENAME_FAILED)
            }

            val updatedPath = record.localPathDisplay.substringBeforeLast('/', "")
                .let { parent -> if (parent.isNotBlank()) "$parent/$finalName" else finalName }

            downloadDao.update(
                record.copy(
                    fileName = finalName,
                    localUri = updatedUri,
                    localPathDisplay = updatedPath
                )
            )
            FileActionResult.Success
        }

    suspend fun deleteFile(record: DownloadRecord): FileActionResult =
        withContext(Dispatchers.IO) {
            val deleted = SafStorageHelper.deleteDocument(context, record.localUri)
            if (!deleted) {
                return@withContext FileActionResult.Failure(FileActionFailure.DELETE_FAILED)
            }
            downloadDao.deleteById(record.id)
            FileActionResult.Success
        }

    fun openFile(uriString: String, mimeType: String): FileActionResult {
        if (!SafStorageHelper.documentExists(context, uriString)) {
            return FileActionResult.Failure(FileActionFailure.FILE_MISSING)
        }
        val uri = runCatching { Uri.parse(uriString) }.getOrNull()
            ?: return FileActionResult.Failure(FileActionFailure.FILE_MISSING)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType.ifBlank { "*/*" })
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            FileActionResult.Success
        }.getOrElse {
            FileActionResult.Failure(FileActionFailure.NO_APP_TO_OPEN)
        }
    }

    fun shareFile(record: DownloadRecord): FileActionResult {
        if (!SafStorageHelper.documentExists(context, record.localUri)) {
            return FileActionResult.Failure(FileActionFailure.FILE_MISSING)
        }
        val uri = runCatching { Uri.parse(record.localUri) }.getOrNull()
            ?: return FileActionResult.Failure(FileActionFailure.FILE_MISSING)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = record.mimeType.ifBlank { "*/*" }
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TITLE, record.fileName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(sendIntent, record.fileName).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(chooser)
            FileActionResult.Success
        }.getOrElse {
            FileActionResult.Failure(FileActionFailure.NO_APP_TO_OPEN)
        }
    }
}
