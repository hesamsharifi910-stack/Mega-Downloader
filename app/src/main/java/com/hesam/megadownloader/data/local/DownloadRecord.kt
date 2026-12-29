package com.hesam.megadownloader.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.hesam.megadownloader.data.model.ContentType

@Entity(tableName = "downloads")
data class DownloadRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val fileName: String,
    val localUri: String,
    val localPathDisplay: String,
    val originalUrl: String,
    val mimeType: String,
    val contentType: ContentType,
    val format: String,
    val quality: String,
    val sizeBytes: Long,
    val downloadDateMillis: Long,
    val thumbnailUrl: String? = null,
    val status: String = "COMPLETED",
    val operationId: String? = null,
    val engineVersion: String? = null,
    val verified: Boolean = true,
    val durationSeconds: Long? = null
)
