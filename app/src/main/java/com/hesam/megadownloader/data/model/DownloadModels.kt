package com.hesam.megadownloader.data.model

import android.net.Uri
import androidx.annotation.StringRes
import com.hesam.megadownloader.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ContentType {
    VIDEO,
    AUDIO,
    IMAGE,
    FILE;

    @StringRes
    fun labelRes(): Int = when (this) {
        VIDEO -> R.string.content_type_video
        AUDIO -> R.string.content_type_audio
        IMAGE -> R.string.content_type_image
        FILE -> R.string.content_type_file
    }
}

enum class SortMode {
    DATE,
    SIZE,
    NAME;

    fun next(): SortMode = when (this) {
        DATE -> SIZE
        SIZE -> NAME
        NAME -> DATE
    }

    @StringRes
    fun labelRes(): Int = when (this) {
        DATE -> R.string.sort_date
        SIZE -> R.string.sort_size
        NAME -> R.string.sort_name
    }
}

enum class NetworkPolicy {
    WIFI_AND_MOBILE,
    WIFI_ONLY
}

enum class ThemeMode {
    LIGHT,
    DARK
}

enum class SpeedUnit {
    MB_PER_SEC,
    MBPS;

    fun next(): SpeedUnit = when (this) {
        MB_PER_SEC -> MBPS
        MBPS -> MB_PER_SEC
    }

    fun shortLabel(): String = when (this) {
        MB_PER_SEC -> "MB/s"
        MBPS -> "Mbps"
    }
}

enum class DownloadPhase {
    IDLE,
    VALIDATING,
    ANALYZING,
    READY,
    PREPARING,
    DOWNLOADING,
    PROCESSING,
    VERIFYING,
    COMPLETED,
    FAILED,
    CANCELLED
}

enum class BatchItemStatus {
    PENDING,
    VALIDATING,
    ANALYZING,
    PREPARING,
    DOWNLOADING,
    PROCESSING,
    VERIFYING,
    COMPLETED,
    FAILED,
    CANCELLED;

    val isActive: Boolean
        get() = this == VALIDATING ||
            this == ANALYZING ||
            this == PREPARING ||
            this == DOWNLOADING ||
            this == PROCESSING ||
            this == VERIFYING

    val isFinished: Boolean
        get() = this == COMPLETED || this == FAILED || this == CANCELLED
}

data class BatchQueueItem(
    val id: String,
    val originalUrl: String,
    val hostDomain: String,
    val title: String = "",
    val fileName: String = "",
    val status: BatchItemStatus = BatchItemStatus.PENDING,
    val percent: Int = -1,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = -1L,
    val speedBytesPerSec: Long = 0L,
    val etaSeconds: Long? = null,
    val error: DownloadError? = null,
    val completedUri: String? = null,
    val completedMimeType: String? = null
)

data class BatchParseSummary(
    val validUrls: List<String>,
    val invalidCount: Int,
    val duplicateCount: Int
)

data class MediaStreamOption(
    val id: String,
    val format: String,
    val quality: String,
    val downloadUrl: String,
    val mimeType: String,
    val sizeBytes: Long? = null,
    val useYtDlp: Boolean = false,
    val ytDlpFormatSelector: String? = null,
    val extractAudioFormat: String? = null,
    val audioBitrateKbps: Int? = null
)

sealed interface EngineUpdateState {
    data object Idle : EngineUpdateState
    data object CheckingMetadata : EngineUpdateState
    data class DownloadingArtifact(val percent: Int) : EngineUpdateState
    data object VerifyingChecksum : EngineUpdateState
    data object ValidatingEngine : EngineUpdateState
    data object UpToDate : EngineUpdateState
    data class Updated(
        val component: String,
        val fromVersion: String,
        val toVersion: String
    ) : EngineUpdateState
    data object UnsupportedAbi : EngineUpdateState
    data object VerificationFailed : EngineUpdateState
    data class Failed(@StringRes val messageRes: Int) : EngineUpdateState

    val isInProgress: Boolean
        get() = this is CheckingMetadata ||
            this is DownloadingArtifact ||
            this is VerifyingChecksum ||
            this is ValidatingEngine
}

data class EngineComponentVersions(
    val ytDlpVersion: String = "",
    val ffmpegVersion: String = "",
    val ffprobeVersion: String = "",
    val activeAbi: String = "",
    val ffmpegSourceOnlyNotice: Boolean = true
)

data class UpdateHistoryEntry(
    val component: String,
    val fromVersion: String,
    val toVersion: String,
    val timestampMillis: Long,
    val result: String,
    val note: String = ""
)

data class AnalyzedMedia(
    val originalUrl: String,
    val title: String,
    val suggestedFileName: String,
    val contentType: ContentType,
    val thumbnailUrl: String? = null,
    val hostDomain: String,
    val options: List<MediaStreamOption>,
    val primarySizeBytes: Long? = null,
    val durationSeconds: Long? = null
)

data class DownloadError(
    @StringRes val messageRes: Int,
    val needsFolderAuth: Boolean = false
)

data class ActiveDownloadState(
    val operationId: String? = null,
    val phase: DownloadPhase = DownloadPhase.IDLE,
    val analyzedMedia: AnalyzedMedia? = null,
    val selectedOption: MediaStreamOption? = null,
    val fileName: String = "",
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = -1L,
    val speedBytesPerSec: Long = 0L,
    val etaSeconds: Long? = null,
    val speedHistory: List<Long> = emptyList(),
    val peakSpeedBytesPerSec: Long = 0L,
    val batchIndex: Int = 0,
    val batchTotal: Int = 0,
    val percent: Int = -1,
    val completedUri: String? = null,
    val completedMimeType: String? = null,
    val error: DownloadError? = null,
    val lastRetryUrl: String? = null
) {
    val isActiveTransfer: Boolean
        get() = phase == DownloadPhase.PREPARING ||
            phase == DownloadPhase.DOWNLOADING ||
            phase == DownloadPhase.PROCESSING ||
            phase == DownloadPhase.VERIFYING
}

object FormatUtils {
    val DefaultVideoQualities = listOf("360p", "470p", "720p", "1080p")
    val DefaultAudioQualities = listOf("64 kbps", "128 kbps", "360 kbps")
    const val WavPcmQualityLabel = "PCM (بدون فشرده‌سازی)"
    const val MaxSpeedSamples = 24
    private val UnsafeSchemes = setOf("file", "javascript", "intent", "content", "data", "blob")

    fun formatDuration(seconds: Long?): String {
        if (seconds == null || seconds <= 0L) return ""
        val hours = seconds / 3600L
        val mins = (seconds % 3600L) / 60L
        val secs = seconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, mins, secs)
        } else {
            String.format(Locale.US, "%02d:%02d", mins, secs)
        }
    }

    fun formatEta(seconds: Long?): String {
        if (seconds == null || seconds <= 0L) return ""
        return formatDuration(seconds)
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 0L) return "نامشخص"
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
        val gb = mb / 1024.0
        return String.format(Locale.US, "%.2f GB", gb)
    }

    fun formatSpeed(bytesPerSec: Long, unit: SpeedUnit = SpeedUnit.MB_PER_SEC): String {
        if (bytesPerSec <= 0L) return ""
        return when (unit) {
            SpeedUnit.MB_PER_SEC -> "${formatBytes(bytesPerSec)}/s"
            SpeedUnit.MBPS -> {
                val bitsPerSec = bytesPerSec * 8.0
                when {
                    bitsPerSec < 1_000.0 -> String.format(Locale.US, "%.0f bps", bitsPerSec)
                    bitsPerSec < 1_000_000.0 -> String.format(Locale.US, "%.0f Kbps", bitsPerSec / 1_000.0)
                    bitsPerSec < 1_000_000_000.0 -> String.format(Locale.US, "%.1f Mbps", bitsPerSec / 1_000_000.0)
                    else -> String.format(Locale.US, "%.2f Gbps", bitsPerSec / 1_000_000_000.0)
                }
            }
        }
    }

    fun parseBatchUrls(
        rawInput: String,
        existingUrls: Set<String> = emptySet()
    ): BatchParseSummary {
        val seen = existingUrls.map { it.trim() }.toMutableSet()
        val valid = mutableListOf<String>()
        var invalidCount = 0
        var duplicateCount = 0

        rawInput.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .forEach { candidate ->
                val uri = runCatching { Uri.parse(candidate) }.getOrNull()
                val scheme = uri?.scheme?.lowercase(Locale.US)
                val host = uri?.host
                val isValid = scheme == "https" && !host.isNullOrBlank() && scheme !in UnsafeSchemes
                if (!isValid) {
                    invalidCount += 1
                } else if (!seen.add(candidate)) {
                    duplicateCount += 1
                } else {
                    valid.add(candidate)
                }
            }

        return BatchParseSummary(
            validUrls = valid,
            invalidCount = invalidCount,
            duplicateCount = duplicateCount
        )
    }

    fun extractHostDomain(url: String): String {
        return runCatching { Uri.parse(url).host.orEmpty() }
            .getOrDefault("")
            .removePrefix("www.")
            .ifBlank { "link" }
    }

    fun formatDate(timestampMillis: Long): String {
        val formatter = SimpleDateFormat("yyyy/MM/dd  HH:mm", Locale.US)
        return formatter.format(Date(timestampMillis))
    }

    fun sanitizeFileName(raw: String, fallback: String = "download"): String {
        val cleaned = raw
            .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
            .replace("..", "_")
            .trim()
            .trim('.')
            .take(120)
        return if (cleaned.isBlank()) fallback else cleaned
    }
}
