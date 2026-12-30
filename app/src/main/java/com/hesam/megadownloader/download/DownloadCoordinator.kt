package com.hesam.megadownloader.download

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import com.hesam.megadownloader.R
import com.hesam.megadownloader.data.local.DownloadRecord
import com.hesam.megadownloader.data.model.ActiveDownloadState
import com.hesam.megadownloader.data.model.AnalyzedMedia
import com.hesam.megadownloader.data.model.BatchItemStatus
import com.hesam.megadownloader.data.model.BatchParseSummary
import com.hesam.megadownloader.data.model.BatchQueueItem
import com.hesam.megadownloader.data.model.ContentType
import com.hesam.megadownloader.data.model.DownloadError
import com.hesam.megadownloader.data.model.DownloadPhase
import com.hesam.megadownloader.data.model.FormatUtils
import com.hesam.megadownloader.data.model.MediaStreamOption
import com.hesam.megadownloader.data.preferences.AppSettings
import com.hesam.megadownloader.data.preferences.SettingsRepository
import com.hesam.megadownloader.data.repository.DownloadRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Locale
import java.util.UUID

/**
 * Coordinates analysis and strictly ONE active real download at a time, supporting both
 * single downloads and a sequential batch download queue.
 * Uses direct OkHttp streaming for images/files and routes streaming media/conversion
 * through the hidden bundled yt-dlp + FFmpeg runner (staging -> verify -> SAF export).
 * Tracks real speed samples (max 24) and real ETA derived strictly from byte transfer callbacks.
 */
class DownloadCoordinator(
    private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val mediaAnalyzer: MediaExtractorEngine,
    private val hiddenEngineRunner: HiddenEngineRunner,
    private val downloadRepository: DownloadRepository,
    private val settingsRepository: SettingsRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(ActiveDownloadState())
    val state: StateFlow<ActiveDownloadState> = _state.asStateFlow()

    private val _batchQueue = MutableStateFlow<List<BatchQueueItem>>(emptyList())
    val batchQueue: StateFlow<List<BatchQueueItem>> = _batchQueue.asStateFlow()

    private val _isBatchRunning = MutableStateFlow(false)
    val isBatchRunning: StateFlow<Boolean> = _isBatchRunning.asStateFlow()

    @Volatile
    private var activeCall: Call? = null
    @Volatile
    private var activeYtDlpProcessId: String? = null
    @Volatile
    private var activeBatchItemId: String? = null
    @Volatile
    private var stopBatchRequested: Boolean = false
    @Volatile
    private var skipCurrentRequested: Boolean = false

    private var activeJob: Job? = null
    private var batchRunnerJob: Job? = null

    suspend fun reconcileInterruptedOperations() {
        val settings = settingsRepository.settingsFlow.first()
        if (settings.activeOperationId.isNotBlank()) {
            settingsRepository.setActiveOperationId("")
            runCatching {
                File(context.cacheDir, "dl_jobs").takeIf { it.exists() }?.deleteRecursively()
            }
            if (!_state.value.isActiveTransfer) {
                _state.value = ActiveDownloadState(
                    phase = DownloadPhase.FAILED,
                    error = DownloadError(R.string.error_download_failed_restart)
                )
            }
        }
    }

    // -------------------------------------------------------------------------
    // Single Download Flow
    // -------------------------------------------------------------------------

    fun analyzeAndPrepare(rawUrl: String) {
        if (_state.value.isActiveTransfer || _isBatchRunning.value) return

        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            _state.value = ActiveDownloadState(
                phase = DownloadPhase.FAILED,
                error = DownloadError(R.string.error_empty_url)
            )
            return
        }

        activeJob?.cancel()
        activeJob = scope.launch {
            _state.value = ActiveDownloadState(
                phase = DownloadPhase.VALIDATING,
                lastRetryUrl = trimmed
            )

            val urlError = validateHttpsUrl(trimmed)
            if (urlError != null) {
                _state.value = ActiveDownloadState(
                    phase = DownloadPhase.FAILED,
                    error = urlError,
                    lastRetryUrl = trimmed
                )
                return@launch
            }

            val settings = settingsRepository.settingsFlow.first()
            val networkError = checkNetworkPolicyError(settings)
            if (networkError != null) {
                _state.value = ActiveDownloadState(
                    phase = DownloadPhase.FAILED,
                    error = networkError,
                    lastRetryUrl = trimmed
                )
                return@launch
            }

            _state.value = ActiveDownloadState(
                phase = DownloadPhase.ANALYZING,
                lastRetryUrl = trimmed
            )

            when (val finalResult = runAnalysis(trimmed)) {
                is AnalysisResult.Error -> {
                    _state.value = ActiveDownloadState(
                        phase = DownloadPhase.FAILED,
                        error = finalResult.error,
                        lastRetryUrl = trimmed
                    )
                }
                is AnalysisResult.Success -> {
                    val media = finalResult.media
                    val defaultOption = pickPreferredOption(media, settings)

                    if (media.contentType == ContentType.IMAGE || media.contentType == ContentType.FILE) {
                        _state.value = ActiveDownloadState(
                            phase = DownloadPhase.PREPARING,
                            analyzedMedia = media,
                            selectedOption = defaultOption,
                            fileName = media.suggestedFileName,
                            lastRetryUrl = trimmed
                        )
                        startForegroundDownload(media, defaultOption)
                    } else {
                        _state.value = ActiveDownloadState(
                            phase = DownloadPhase.READY,
                            analyzedMedia = media,
                            selectedOption = defaultOption,
                            fileName = media.suggestedFileName,
                            lastRetryUrl = trimmed
                        )
                    }
                }
            }
        }
    }

    fun selectOption(option: MediaStreamOption) {
        _state.update { current ->
            if (current.phase == DownloadPhase.READY) {
                val baseName = current.analyzedMedia?.suggestedFileName?.substringBeforeLast('.')
                    ?: "download"
                val newExt = option.format.lowercase(Locale.US)
                current.copy(
                    selectedOption = option,
                    fileName = FormatUtils.sanitizeFileName("$baseName.$newExt")
                )
            } else {
                current
            }
        }
    }

    fun confirmDownload() {
        val current = _state.value
        if (current.isActiveTransfer || _isBatchRunning.value) return
        val media = current.analyzedMedia ?: return
        val option = current.selectedOption ?: return
        startForegroundDownload(media, option)
    }

    fun resetToIdle() {
        if (_state.value.isActiveTransfer || _isBatchRunning.value) return
        _state.value = ActiveDownloadState(phase = DownloadPhase.IDLE)
    }

    fun cancelActiveDownload() {
        if (_isBatchRunning.value) {
            cancelBatchQueue()
            return
        }
        activeCall?.cancel()
        activeYtDlpProcessId?.let { processId ->
            hiddenEngineRunner.cancelProcess(processId)
        }
        activeJob?.cancel()
        activeCall = null
        activeYtDlpProcessId = null
        val previousUrl = _state.value.lastRetryUrl
        val previousName = _state.value.fileName
        scope.launch { settingsRepository.setActiveOperationId("") }
        _state.value = ActiveDownloadState(
            phase = DownloadPhase.CANCELLED,
            fileName = previousName,
            lastRetryUrl = previousUrl
        )
        stopServiceGracefully()
    }

    // -------------------------------------------------------------------------
    // Sequential Batch Queue Flow
    // -------------------------------------------------------------------------

    fun addBatchUrls(rawInput: String): BatchParseSummary {
        val existingPendingOrActive = _batchQueue.value
            .filter { !it.status.isFinished }
            .map { it.originalUrl }
            .toSet()

        val summary = FormatUtils.parseBatchUrls(rawInput, existingPendingOrActive)
        if (summary.validUrls.isNotEmpty()) {
            val additions = summary.validUrls.map { url ->
                BatchQueueItem(
                    id = "q_${UUID.randomUUID().toString().replace("-", "").take(10)}",
                    originalUrl = url,
                    hostDomain = FormatUtils.extractHostDomain(url)
                )
            }
            _batchQueue.update { it + additions }
        }
        return summary
    }

    fun removeBatchItem(itemId: String) {
        _batchQueue.update { items ->
            items.filterNot { it.id == itemId && !it.status.isActive }
        }
    }

    fun retryBatchItem(itemId: String) {
        _batchQueue.update { items ->
            items.map { item ->
                if (item.id == itemId && (item.status == BatchItemStatus.FAILED || item.status == BatchItemStatus.CANCELLED)) {
                    item.copy(
                        status = BatchItemStatus.PENDING,
                        percent = -1,
                        downloadedBytes = 0L,
                        totalBytes = -1L,
                        speedBytesPerSec = 0L,
                        etaSeconds = null,
                        error = null
                    )
                } else {
                    item
                }
            }
        }
    }

    fun clearFinishedBatchItems() {
        _batchQueue.update { items ->
            items.filterNot { it.status.isFinished }
        }
    }

    fun startBatchQueue() {
        if (_isBatchRunning.value || _state.value.isActiveTransfer) return
        val pendingCount = _batchQueue.value.count { it.status == BatchItemStatus.PENDING }
        if (pendingCount == 0) return

        stopBatchRequested = false
        skipCurrentRequested = false
        _isBatchRunning.value = true

        startForegroundService(initialFileName = "")

        batchRunnerJob?.cancel()
        batchRunnerJob = scope.launch {
            var lastCompletedName = ""
            var lastErrorRes: Int? = null
            var completedInRun = 0
            var failedInRun = 0

            try {
                while (!stopBatchRequested) {
                    val snapshot = _batchQueue.value
                    val nextItem = snapshot.firstOrNull { it.status == BatchItemStatus.PENDING } ?: break
                    val totalItems = snapshot.size
                    val currentPosition = (snapshot.count { it.status.isFinished } + 1)
                        .coerceIn(1, totalItems)

                    activeBatchItemId = nextItem.id
                    skipCurrentRequested = false

                    updateBatchItem(nextItem.id) {
                        it.copy(
                            status = BatchItemStatus.VALIDATING,
                            error = null,
                            percent = -1,
                            speedBytesPerSec = 0L,
                            etaSeconds = null
                        )
                    }
                    _state.value = ActiveDownloadState(
                        phase = DownloadPhase.VALIDATING,
                        fileName = nextItem.title.ifBlank { nextItem.hostDomain },
                        batchIndex = currentPosition,
                        batchTotal = totalItems,
                        lastRetryUrl = nextItem.originalUrl
                    )

                    val urlError = validateHttpsUrl(nextItem.originalUrl)
                    if (urlError != null) {
                        markBatchItemFailed(nextItem.id, urlError)
                        failedInRun += 1
                        lastErrorRes = urlError.messageRes
                        continue
                    }

                    val settings = settingsRepository.settingsFlow.first()
                    val networkError = checkNetworkPolicyError(settings)
                    if (networkError != null) {
                        markBatchItemFailed(nextItem.id, networkError)
                        failedInRun += 1
                        lastErrorRes = networkError.messageRes
                        // Pause remaining queue if network policy blocks downloading
                        stopBatchRequested = true
                        break
                    }

                    updateBatchItem(nextItem.id) { it.copy(status = BatchItemStatus.ANALYZING) }
                    _state.update {
                        it.copy(
                            phase = DownloadPhase.ANALYZING,
                            batchIndex = currentPosition,
                            batchTotal = totalItems
                        )
                    }

                    val analysis = runAnalysis(nextItem.originalUrl)
                    if (stopBatchRequested || skipCurrentRequested) {
                        markBatchItemCancelled(nextItem.id)
                        if (stopBatchRequested) break else continue
                    }

                    when (analysis) {
                        is AnalysisResult.Error -> {
                            markBatchItemFailed(nextItem.id, analysis.error)
                            failedInRun += 1
                            lastErrorRes = analysis.error.messageRes
                        }
                        is AnalysisResult.Success -> {
                            val media = analysis.media
                            val chosenOption = pickPreferredOption(media, settings)
                            val targetName = computeFinalFileName(media, chosenOption)

                            updateBatchItem(nextItem.id) {
                                it.copy(
                                    title = media.title,
                                    fileName = targetName,
                                    status = BatchItemStatus.PREPARING,
                                    totalBytes = chosenOption.sizeBytes ?: media.primarySizeBytes ?: -1L
                                )
                            }

                            val succeeded = if (chosenOption.useYtDlp) {
                                executeYtDlpDownload(
                                    media = media,
                                    option = chosenOption,
                                    batchItemId = nextItem.id,
                                    batchIndex = currentPosition,
                                    batchTotal = totalItems
                                )
                            } else {
                                executeDirectHttpDownload(
                                    media = media,
                                    option = chosenOption,
                                    batchItemId = nextItem.id,
                                    batchIndex = currentPosition,
                                    batchTotal = totalItems
                                )
                            }

                            if (skipCurrentRequested && !stopBatchRequested) {
                                markBatchItemCancelled(nextItem.id)
                                skipCurrentRequested = false
                            } else if (stopBatchRequested) {
                                markBatchItemCancelled(nextItem.id)
                                break
                            } else if (succeeded) {
                                completedInRun += 1
                                lastCompletedName = _batchQueue.value
                                    .firstOrNull { it.id == nextItem.id }?.fileName
                                    .orEmpty()
                                    .ifBlank { targetName }
                            } else {
                                failedInRun += 1
                                lastErrorRes = _batchQueue.value
                                    .firstOrNull { it.id == nextItem.id }?.error?.messageRes
                            }
                        }
                    }
                }
            } catch (_: CancellationException) {
                activeBatchItemId?.let { id -> markBatchItemCancelled(id) }
            } finally {
                val wasStopped = stopBatchRequested
                activeBatchItemId = null
                activeCall = null
                activeYtDlpProcessId = null
                _isBatchRunning.value = false
                settingsRepository.setActiveOperationId("")

                if (wasStopped) {
                    _state.update {
                        it.copy(
                            phase = DownloadPhase.CANCELLED,
                            speedBytesPerSec = 0L,
                            etaSeconds = null,
                            batchIndex = 0,
                            batchTotal = 0
                        )
                    }
                    stopServiceGracefully()
                } else if (completedInRun > 0) {
                    val label = if (completedInRun + failedInRun > 1) {
                        "$completedInRun / ${completedInRun + failedInRun}"
                    } else {
                        lastCompletedName
                    }
                    notifyServiceFinished(completed = true, fileName = label, errorTextRes = null)
                    _state.update { it.copy(batchIndex = 0, batchTotal = 0) }
                } else if (failedInRun > 0) {
                    notifyServiceFinished(
                        completed = false,
                        fileName = lastCompletedName,
                        errorTextRes = lastErrorRes ?: R.string.error_download_failed_restart
                    )
                    _state.update { it.copy(batchIndex = 0, batchTotal = 0) }
                } else {
                    stopServiceGracefully()
                    _state.update { it.copy(batchIndex = 0, batchTotal = 0) }
                }
            }
        }
    }

    fun skipCurrentBatchItem() {
        if (!_isBatchRunning.value) return
        skipCurrentRequested = true
        activeCall?.cancel()
        activeYtDlpProcessId?.let { processId ->
            hiddenEngineRunner.cancelProcess(processId)
        }
    }

    fun cancelBatchQueue() {
        stopBatchRequested = true
        skipCurrentRequested = true
        activeCall?.cancel()
        activeYtDlpProcessId?.let { processId ->
            hiddenEngineRunner.cancelProcess(processId)
        }
        batchRunnerJob?.cancel()
        activeBatchItemId?.let { id -> markBatchItemCancelled(id) }
        activeBatchItemId = null
        activeCall = null
        activeYtDlpProcessId = null
        _isBatchRunning.value = false
        scope.launch { settingsRepository.setActiveOperationId("") }
        _state.update {
            it.copy(
                phase = DownloadPhase.CANCELLED,
                speedBytesPerSec = 0L,
                etaSeconds = null,
                batchIndex = 0,
                batchTotal = 0
            )
        }
        stopServiceGracefully()
    }

    // -------------------------------------------------------------------------
    // Shared Download Execution Engine
    // -------------------------------------------------------------------------

    private fun startForegroundDownload(media: AnalyzedMedia, option: MediaStreamOption) {
        if (activeJob?.isActive == true && _state.value.isActiveTransfer) return

        startForegroundService(initialFileName = computeFinalFileName(media, option))

        activeJob = scope.launch {
            if (option.useYtDlp) {
                executeYtDlpDownload(media, option)
            } else {
                executeDirectHttpDownload(media, option)
            }
        }
    }

    private fun startForegroundService(initialFileName: String) {
        val intent = Intent(context, DownloadForegroundService::class.java).apply {
            action = DownloadForegroundService.ACTION_START_DOWNLOAD
            putExtra(DownloadForegroundService.EXTRA_FILE_NAME, initialFileName)
        }
        runCatching {
            ContextCompat.startForegroundService(context, intent)
        }
    }

    private suspend fun executeYtDlpDownload(
        media: AnalyzedMedia,
        option: MediaStreamOption,
        batchItemId: String? = null,
        batchIndex: Int = 0,
        batchTotal: Int = 0
    ): Boolean {
        val settings = settingsRepository.settingsFlow.first()
        val displayTargetName = computeFinalFileName(media, option)

        if (!validatePreDownloadConditions(settings, media, option, displayTargetName, batchItemId)) {
            return false
        }

        val processId = "dl_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        activeYtDlpProcessId = processId
        settingsRepository.setActiveOperationId(processId)
        val stagingDir = File(context.cacheDir, "dl_jobs/$processId")

        _state.value = ActiveDownloadState(
            operationId = processId,
            phase = DownloadPhase.PREPARING,
            analyzedMedia = media,
            selectedOption = option,
            fileName = displayTargetName,
            totalBytes = option.sizeBytes ?: media.primarySizeBytes ?: -1L,
            speedBytesPerSec = 0L,
            etaSeconds = null,
            speedHistory = emptyList(),
            peakSpeedBytesPerSec = 0L,
            batchIndex = batchIndex,
            batchTotal = batchTotal,
            lastRetryUrl = media.originalUrl
        )

        try {
            val ytResult = hiddenEngineRunner.executeDownload(
                url = option.downloadUrl,
                option = option,
                contentType = media.contentType,
                stagingDir = stagingDir,
                processId = processId
            ) { event ->
                val newPhase = if (event.isProcessing) DownloadPhase.PROCESSING else DownloadPhase.DOWNLOADING
                val newSpeed = if (event.isProcessing) 0L else event.speedBytesPerSec
                val newEta = if (event.isProcessing) null else event.etaSeconds
                _state.update { current ->
                    val nextHistory = if (!event.isProcessing && newSpeed > 0L) {
                        appendSpeedSample(current.speedHistory, newSpeed)
                    } else {
                        current.speedHistory
                    }
                    val nextTotal = if (event.totalBytes > 0L) event.totalBytes else current.totalBytes
                    val nextDownloaded = if (event.downloadedBytes > 0L) event.downloadedBytes else current.downloadedBytes
                    val fallbackEta = newEta ?: computeEta(nextDownloaded, nextTotal, newSpeed)
                    current.copy(
                        phase = newPhase,
                        percent = if (event.isProcessing) 100 else event.percent,
                        downloadedBytes = nextDownloaded,
                        totalBytes = nextTotal,
                        speedBytesPerSec = newSpeed,
                        etaSeconds = if (event.isProcessing) null else fallbackEta,
                        speedHistory = nextHistory,
                        peakSpeedBytesPerSec = maxOf(current.peakSpeedBytesPerSec, newSpeed),
                        batchIndex = batchIndex,
                        batchTotal = batchTotal
                    )
                }
                if (batchItemId != null) {
                    updateBatchItem(batchItemId) { item ->
                        item.copy(
                            status = if (event.isProcessing) BatchItemStatus.PROCESSING else BatchItemStatus.DOWNLOADING,
                            percent = if (event.isProcessing) 100 else event.percent,
                            downloadedBytes = if (event.downloadedBytes > 0L) event.downloadedBytes else item.downloadedBytes,
                            totalBytes = if (event.totalBytes > 0L) event.totalBytes else item.totalBytes,
                            speedBytesPerSec = newSpeed,
                            etaSeconds = if (event.isProcessing) null else newEta
                        )
                    }
                }
            }

            if (skipCurrentRequested || stopBatchRequested) {
                if (batchItemId != null) markBatchItemCancelled(batchItemId)
                return false
            }

            when (ytResult) {
                is YtDlpDownloadResult.Failed -> {
                    failDownload(ytResult.error, media.originalUrl, displayTargetName, batchItemId)
                    return false
                }
                is YtDlpDownloadResult.Success -> {
                    val stagedFile = ytResult.outputFile
                    val finalExtName = FormatUtils.sanitizeFileName(stagedFile.name, displayTargetName)

                    _state.update {
                        it.copy(
                            phase = DownloadPhase.VERIFYING,
                            fileName = finalExtName,
                            percent = 100,
                            speedBytesPerSec = 0L,
                            etaSeconds = null
                        )
                    }
                    if (batchItemId != null) {
                        updateBatchItem(batchItemId) {
                            it.copy(
                                status = BatchItemStatus.VERIFYING,
                                fileName = finalExtName,
                                percent = 100,
                                speedBytesPerSec = 0L,
                                etaSeconds = null
                            )
                        }
                    }

                    val targetDoc = SafStorageHelper.createUniqueFile(
                        context = context,
                        folderUriString = settings.downloadFolderUri,
                        desiredName = finalExtName,
                        mimeType = ytResult.mimeType
                    ) ?: run {
                        failDownload(
                            DownloadError(R.string.error_folder_permission, needsFolderAuth = true),
                            media.originalUrl,
                            finalExtName,
                            batchItemId
                        )
                        return false
                    }

                    var copiedBytes = 0L
                    val exportOk = runCatching {
                        context.contentResolver.openOutputStream(targetDoc.uri, "w")?.use { output ->
                            FileInputStream(stagedFile).use { input ->
                                val buffer = ByteArray(16 * 1024)
                                while (true) {
                                    val read = input.read(buffer)
                                    if (read == -1) break
                                    output.write(buffer, 0, read)
                                    copiedBytes += read
                                }
                            }
                            output.flush()
                            true
                        } ?: false
                    }.onFailure { err ->
                        hiddenEngineRunner.appendExternalLog(
                            "Export to download folder failed: ${err::class.simpleName}: ${err.message.orEmpty()}"
                        )
                    }.getOrDefault(false)

                    val verifiedSize = SafStorageHelper.getDocumentSize(context, targetDoc.uri.toString())
                        .takeIf { it > 0L } ?: copiedBytes
                    if (!exportOk || verifiedSize <= 0L || !SafStorageHelper.documentExists(context, targetDoc.uri.toString())) {
                        cleanupPartial(targetDoc)
                        failDownload(
                            DownloadError(R.string.error_download_failed_restart),
                            media.originalUrl,
                            finalExtName,
                            batchItemId
                        )
                        return false
                    }

                    finalizeSuccessfulDownload(
                        operationId = processId,
                        engineVersion = hiddenEngineRunner.installedVersion.value.ifBlank { "bundled" },
                        media = media,
                        option = option,
                        targetDoc = targetDoc,
                        savedFileName = targetDoc.name ?: finalExtName,
                        folderUri = settings.downloadFolderUri,
                        mimeType = ytResult.mimeType,
                        verifiedSize = verifiedSize,
                        batchItemId = batchItemId,
                        batchIndex = batchIndex,
                        batchTotal = batchTotal
                    )
                    return true
                }
            }
        } catch (cancel: CancellationException) {
            hiddenEngineRunner.cancelProcess(processId)
            throw cancel
        } finally {
            activeYtDlpProcessId = null
            runCatching { stagingDir.deleteRecursively() }
        }
    }

    private suspend fun executeDirectHttpDownload(
        media: AnalyzedMedia,
        option: MediaStreamOption,
        batchItemId: String? = null,
        batchIndex: Int = 0,
        batchTotal: Int = 0
    ): Boolean {
        val settings = settingsRepository.settingsFlow.first()
        val finalName = computeFinalFileName(media, option)

        if (!validatePreDownloadConditions(settings, media, option, finalName, batchItemId)) {
            return false
        }

        val operationId = "http_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        settingsRepository.setActiveOperationId(operationId)
        val expectedBytes = option.sizeBytes ?: media.primarySizeBytes ?: -1L
        _state.value = ActiveDownloadState(
            operationId = operationId,
            phase = DownloadPhase.PREPARING,
            analyzedMedia = media,
            selectedOption = option,
            fileName = finalName,
            totalBytes = expectedBytes,
            speedBytesPerSec = 0L,
            etaSeconds = null,
            speedHistory = emptyList(),
            peakSpeedBytesPerSec = 0L,
            batchIndex = batchIndex,
            batchTotal = batchTotal,
            lastRetryUrl = media.originalUrl
        )

        var createdDoc: DocumentFile? = null
        try {
            val request = Request.Builder()
                .url(option.downloadUrl)
                .get()
                .header("User-Agent", "MegaDownloader/1.0 (Android)")
                .build()

            val call = okHttpClient.newCall(request)
            activeCall = call

            call.execute().use { response ->
                when (response.code) {
                    401, 403 -> {
                        failDownload(DownloadError(R.string.error_private_link), media.originalUrl, finalName, batchItemId)
                        return false
                    }
                    404, 410 -> {
                        failDownload(DownloadError(R.string.error_invalid_url), media.originalUrl, finalName, batchItemId)
                        return false
                    }
                }
                if (!response.isSuccessful) {
                    failDownload(
                        DownloadError(R.string.error_download_failed_restart),
                        media.originalUrl,
                        finalName,
                        batchItemId
                    )
                    return false
                }

                val body = response.body ?: run {
                    failDownload(
                        DownloadError(R.string.error_download_failed_restart),
                        media.originalUrl,
                        finalName,
                        batchItemId
                    )
                    return false
                }

                val responseLength = body.contentLength().takeIf { it > 0L } ?: expectedBytes
                if (responseLength > 0L && responseLength > SafStorageHelper.estimateAvailableBytes(context)) {
                    failDownload(DownloadError(R.string.error_storage_full), media.originalUrl, finalName, batchItemId)
                    return false
                }

                val mimeType = response.header("Content-Type")
                    ?.substringBefore(';')
                    ?.trim()
                    ?.takeIf { it.isNotBlank() && it != "application/octet-stream" }
                    ?: option.mimeType.ifBlank { "application/octet-stream" }

                if (mimeType.contains("text/html", ignoreCase = true) &&
                    media.contentType != ContentType.FILE
                ) {
                    failDownload(
                        DownloadError(R.string.error_unsupported_content),
                        media.originalUrl,
                        finalName,
                        batchItemId
                    )
                    return false
                }

                createdDoc = SafStorageHelper.createUniqueFile(
                    context,
                    settings.downloadFolderUri,
                    finalName,
                    mimeType
                )
                val targetDoc = createdDoc ?: run {
                    failDownload(
                        DownloadError(R.string.error_folder_permission, needsFolderAuth = true),
                        media.originalUrl,
                        finalName,
                        batchItemId
                    )
                    return false
                }

                val savedFileName = targetDoc.name ?: finalName
                var downloadedBytes = 0L
                val buffer = ByteArray(16 * 1024)
                var lastTickTime = System.currentTimeMillis()
                var bytesSinceTick = 0L
                var smoothedSpeed = 0L

                _state.update {
                    it.copy(
                        phase = DownloadPhase.DOWNLOADING,
                        fileName = savedFileName,
                        downloadedBytes = 0L,
                        totalBytes = responseLength,
                        percent = if (responseLength > 0L) 0 else -1
                    )
                }
                if (batchItemId != null) {
                    updateBatchItem(batchItemId) {
                        it.copy(
                            status = BatchItemStatus.DOWNLOADING,
                            fileName = savedFileName,
                            downloadedBytes = 0L,
                            totalBytes = responseLength,
                            percent = if (responseLength > 0L) 0 else -1
                        )
                    }
                }

                context.contentResolver.openOutputStream(targetDoc.uri, "w")?.use { output ->
                    body.byteStream().use { input ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloadedBytes += read
                            bytesSinceTick += read

                            val now = System.currentTimeMillis()
                            val elapsed = now - lastTickTime
                            if (elapsed >= 350L) {
                                val instantSpeed = (bytesSinceTick * 1000L) / elapsed.coerceAtLeast(1L)
                                smoothedSpeed = if (smoothedSpeed == 0L) {
                                    instantSpeed
                                } else {
                                    ((smoothedSpeed * 65L) + (instantSpeed * 35L)) / 100L
                                }
                                bytesSinceTick = 0L
                                lastTickTime = now
                                val pct = if (responseLength > 0L) {
                                    ((downloadedBytes * 100L) / responseLength).toInt().coerceIn(0, 99)
                                } else {
                                    -1
                                }
                                val eta = computeEta(downloadedBytes, responseLength, smoothedSpeed)
                                _state.update {
                                    it.copy(
                                        phase = DownloadPhase.DOWNLOADING,
                                        downloadedBytes = downloadedBytes,
                                        totalBytes = responseLength,
                                        speedBytesPerSec = instantSpeed,
                                        etaSeconds = eta,
                                        speedHistory = appendSpeedSample(it.speedHistory, instantSpeed),
                                        peakSpeedBytesPerSec = maxOf(it.peakSpeedBytesPerSec, instantSpeed),
                                        percent = pct
                                    )
                                }
                                if (batchItemId != null) {
                                    updateBatchItem(batchItemId) { item ->
                                        item.copy(
                                            status = BatchItemStatus.DOWNLOADING,
                                            downloadedBytes = downloadedBytes,
                                            totalBytes = responseLength,
                                            speedBytesPerSec = instantSpeed,
                                            etaSeconds = eta,
                                            percent = pct
                                        )
                                    }
                                }
                            }
                        }
                    }
                    output.flush()
                } ?: run {
                    cleanupPartial(targetDoc)
                    failDownload(
                        DownloadError(R.string.error_folder_permission, needsFolderAuth = true),
                        media.originalUrl,
                        finalName,
                        batchItemId
                    )
                    return false
                }

                _state.update {
                    it.copy(
                        phase = DownloadPhase.VERIFYING,
                        downloadedBytes = downloadedBytes,
                        totalBytes = if (responseLength > 0L) responseLength else downloadedBytes,
                        percent = 100,
                        speedBytesPerSec = 0L,
                        etaSeconds = null
                    )
                }
                if (batchItemId != null) {
                    updateBatchItem(batchItemId) {
                        it.copy(
                            status = BatchItemStatus.VERIFYING,
                            downloadedBytes = downloadedBytes,
                            totalBytes = if (responseLength > 0L) responseLength else downloadedBytes,
                            percent = 100,
                            speedBytesPerSec = 0L,
                            etaSeconds = null
                        )
                    }
                }

                val verifiedSize = SafStorageHelper.getDocumentSize(context, targetDoc.uri.toString())
                    .takeIf { it > 0L } ?: downloadedBytes
                if (!SafStorageHelper.documentExists(context, targetDoc.uri.toString()) || verifiedSize <= 0L) {
                    cleanupPartial(targetDoc)
                    failDownload(
                        DownloadError(R.string.error_download_failed_restart),
                        media.originalUrl,
                        finalName,
                        batchItemId
                    )
                    return false
                }

                if (media.contentType == ContentType.IMAGE && looksLikeHtmlDocument(targetDoc)) {
                    cleanupPartial(targetDoc)
                    failDownload(
                        DownloadError(R.string.error_unsupported_content),
                        media.originalUrl,
                        finalName,
                        batchItemId
                    )
                    return false
                }

                finalizeSuccessfulDownload(
                    operationId = operationId,
                    engineVersion = "OkHttp-Direct",
                    media = media,
                    option = option,
                    targetDoc = targetDoc,
                    savedFileName = savedFileName,
                    folderUri = settings.downloadFolderUri,
                    mimeType = mimeType,
                    verifiedSize = verifiedSize,
                    batchItemId = batchItemId,
                    batchIndex = batchIndex,
                    batchTotal = batchTotal
                )
                return true
            }
        } catch (cancel: CancellationException) {
            cleanupPartial(createdDoc)
            throw cancel
        } catch (e: UnknownHostException) {
            hiddenEngineRunner.appendExternalLog(
                "Direct download DNS failure: ${e::class.simpleName}: ${e.message.orEmpty()}"
            )
            cleanupPartial(createdDoc)
            failDownload(DownloadError(R.string.error_no_internet), media.originalUrl, finalName, batchItemId)
            return false
        } catch (e: SocketTimeoutException) {
            hiddenEngineRunner.appendExternalLog(
                "Direct download timeout: ${e::class.simpleName}: ${e.message.orEmpty()}"
            )
            cleanupPartial(createdDoc)
            failDownload(DownloadError(R.string.error_no_internet), media.originalUrl, finalName, batchItemId)
            return false
        } catch (e: IOException) {
            hiddenEngineRunner.appendExternalLog(
                "Direct download IO failure: ${e::class.simpleName}: ${e.message.orEmpty()}"
            )
            cleanupPartial(createdDoc)
            if (activeCall?.isCanceled() == true || skipCurrentRequested || stopBatchRequested) {
                if (batchItemId != null) markBatchItemCancelled(batchItemId)
                return false
            }
            failDownload(
                DownloadError(R.string.error_download_failed_restart),
                media.originalUrl,
                finalName,
                batchItemId
            )
            return false
        } finally {
            activeCall = null
        }
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private suspend fun runAnalysis(url: String): AnalysisResult {
        val directResult = mediaAnalyzer.analyze(url)
        return when (directResult) {
            is AnalysisResult.Success -> directResult
            is AnalysisResult.Error -> {
                val errRes = directResult.error.messageRes
                // HTTP analysis is only a fast path. Sites that reject plain
                // HEAD/GET (403, no og:video, redirects, ...) must still get a
                // real yt-dlp analysis attempt instead of failing outright.
                if (
                    errRes == R.string.error_invalid_url ||
                    errRes == R.string.error_https_only ||
                    errRes == R.string.error_empty_url
                ) {
                    directResult
                } else {
                    hiddenEngineRunner.appendExternalLog(
                        "HTTP analysis failed (res=$errRes); falling back to yt-dlp analysis."
                    )
                    hiddenEngineRunner.analyzeUrl(url)
                }
            }
        }
    }

    private fun validateHttpsUrl(url: String): DownloadError? {
        val parsedUri = runCatching { Uri.parse(url) }.getOrNull()
        val scheme = parsedUri?.scheme?.lowercase(Locale.US)
        return when {
            scheme in setOf("file", "javascript", "intent", "content", "data", "blob") ->
                DownloadError(R.string.error_invalid_url)
            scheme == "http" ->
                DownloadError(R.string.error_https_only)
            scheme != "https" || parsedUri?.host.isNullOrBlank() ->
                DownloadError(R.string.error_invalid_url)
            else -> null
        }
    }

    private fun checkNetworkPolicyError(settings: AppSettings): DownloadError? {
        return when (NetworkHelper.checkDownloadNetwork(context, settings.networkPolicy)) {
            NetworkCheckResult.NO_INTERNET -> DownloadError(R.string.error_no_internet)
            NetworkCheckResult.WIFI_REQUIRED -> DownloadError(R.string.error_wifi_required)
            NetworkCheckResult.OK -> null
        }
    }

    private suspend fun validatePreDownloadConditions(
        settings: AppSettings,
        media: AnalyzedMedia,
        option: MediaStreamOption,
        finalName: String,
        batchItemId: String?
    ): Boolean {
        checkNetworkPolicyError(settings)?.let { netErr ->
            failDownload(netErr, media.originalUrl, finalName, batchItemId)
            return false
        }
        if (!SafStorageHelper.hasValidFolderAccess(context, settings.downloadFolderUri)) {
            failDownload(
                DownloadError(R.string.error_folder_permission, needsFolderAuth = true),
                media.originalUrl,
                finalName,
                batchItemId
            )
            return false
        }
        val expectedBytes = option.sizeBytes ?: media.primarySizeBytes ?: -1L
        if (expectedBytes > 0L && expectedBytes > SafStorageHelper.estimateAvailableBytes(context)) {
            failDownload(DownloadError(R.string.error_storage_full), media.originalUrl, finalName, batchItemId)
            return false
        }
        return true
    }

    private suspend fun finalizeSuccessfulDownload(
        operationId: String,
        engineVersion: String,
        media: AnalyzedMedia,
        option: MediaStreamOption,
        targetDoc: DocumentFile,
        savedFileName: String,
        folderUri: String,
        mimeType: String,
        verifiedSize: Long,
        batchItemId: String?,
        batchIndex: Int,
        batchTotal: Int
    ) {
        settingsRepository.setActiveOperationId("")
        val folderLabel = SafStorageHelper.getFolderDisplayName(context, folderUri)
        val record = DownloadRecord(
            fileName = savedFileName,
            localUri = targetDoc.uri.toString(),
            localPathDisplay = if (folderLabel.isNotBlank()) "$folderLabel/$savedFileName" else savedFileName,
            originalUrl = media.originalUrl,
            mimeType = mimeType,
            contentType = media.contentType,
            format = option.format,
            quality = option.quality,
            sizeBytes = verifiedSize,
            downloadDateMillis = System.currentTimeMillis(),
            thumbnailUrl = media.thumbnailUrl,
            status = "COMPLETED",
            operationId = operationId,
            engineVersion = engineVersion,
            verified = true,
            durationSeconds = media.durationSeconds
        )
        downloadRepository.insertRecord(record)

        if (batchItemId != null) {
            updateBatchItem(batchItemId) {
                it.copy(
                    fileName = savedFileName,
                    status = BatchItemStatus.COMPLETED,
                    percent = 100,
                    downloadedBytes = verifiedSize,
                    totalBytes = verifiedSize,
                    speedBytesPerSec = 0L,
                    etaSeconds = null,
                    error = null,
                    completedUri = targetDoc.uri.toString(),
                    completedMimeType = mimeType
                )
            }
        }

        _state.value = ActiveDownloadState(
            operationId = operationId,
            phase = DownloadPhase.COMPLETED,
            analyzedMedia = media,
            selectedOption = option,
            fileName = savedFileName,
            downloadedBytes = verifiedSize,
            totalBytes = verifiedSize,
            percent = 100,
            speedBytesPerSec = 0L,
            etaSeconds = null,
            speedHistory = _state.value.speedHistory,
            peakSpeedBytesPerSec = _state.value.peakSpeedBytesPerSec,
            batchIndex = batchIndex,
            batchTotal = batchTotal,
            completedUri = targetDoc.uri.toString(),
            completedMimeType = mimeType,
            lastRetryUrl = media.originalUrl
        )

        if (batchItemId == null) {
            notifyServiceFinished(completed = true, fileName = savedFileName, errorTextRes = null)
        }
    }

    private fun failDownload(
        error: DownloadError,
        retryUrl: String,
        fileName: String,
        batchItemId: String?
    ) {
        scope.launch { settingsRepository.setActiveOperationId("") }
        if (batchItemId != null) {
            markBatchItemFailed(batchItemId, error)
            return
        }
        _state.value = ActiveDownloadState(
            phase = DownloadPhase.FAILED,
            fileName = fileName,
            error = error,
            lastRetryUrl = retryUrl
        )
        notifyServiceFinished(completed = false, fileName = fileName, errorTextRes = error.messageRes)
    }

    private fun markBatchItemFailed(itemId: String, error: DownloadError) {
        updateBatchItem(itemId) {
            it.copy(
                status = BatchItemStatus.FAILED,
                speedBytesPerSec = 0L,
                etaSeconds = null,
                error = error
            )
        }
    }

    private fun markBatchItemCancelled(itemId: String) {
        updateBatchItem(itemId) {
            if (it.status == BatchItemStatus.COMPLETED || it.status == BatchItemStatus.FAILED) {
                it
            } else {
                it.copy(
                    status = BatchItemStatus.CANCELLED,
                    speedBytesPerSec = 0L,
                    etaSeconds = null
                )
            }
        }
    }

    private fun updateBatchItem(itemId: String, transform: (BatchQueueItem) -> BatchQueueItem) {
        _batchQueue.update { items ->
            items.map { item -> if (item.id == itemId) transform(item) else item }
        }
    }

    private fun appendSpeedSample(existing: List<Long>, speedBytesPerSec: Long): List<Long> {
        if (speedBytesPerSec <= 0L) return existing
        val updated = existing + speedBytesPerSec
        return if (updated.size > FormatUtils.MaxSpeedSamples) {
            updated.takeLast(FormatUtils.MaxSpeedSamples)
        } else {
            updated
        }
    }

    private fun computeEta(downloadedBytes: Long, totalBytes: Long, speedBytesPerSec: Long): Long? {
        if (totalBytes <= 0L || speedBytesPerSec <= 0L) return null
        val remaining = totalBytes - downloadedBytes
        if (remaining <= 0L) return null
        return (remaining / speedBytesPerSec).takeIf { it > 0L }
    }

    private fun looksLikeHtmlDocument(doc: DocumentFile): Boolean {
        return runCatching {
            val bytes = context.contentResolver.openInputStream(doc.uri)?.use { input ->
                val buf = ByteArray(128)
                val read = input.read(buf)
                if (read > 0) buf.copyOf(read) else ByteArray(0)
            } ?: return@runCatching false
            val head = String(bytes, Charsets.UTF_8).trimStart().lowercase(Locale.US)
            head.startsWith("<!doctype html") || head.startsWith("<html") || head.startsWith("<head")
        }.getOrDefault(false)
    }

    private fun cleanupPartial(doc: DocumentFile?) {
        if (doc != null) {
            runCatching {
                if (doc.exists()) doc.delete()
            }
        }
    }

    private fun notifyServiceFinished(completed: Boolean, fileName: String, errorTextRes: Int?) {
        val intent = Intent(context, DownloadForegroundService::class.java).apply {
            action = if (completed) {
                DownloadForegroundService.ACTION_NOTIFY_COMPLETE
            } else {
                DownloadForegroundService.ACTION_NOTIFY_FAILED
            }
            putExtra(DownloadForegroundService.EXTRA_FILE_NAME, fileName)
            if (errorTextRes != null) {
                putExtra(DownloadForegroundService.EXTRA_ERROR_RES, errorTextRes)
            }
        }
        runCatching {
            context.startService(intent)
        }
    }

    private fun stopServiceGracefully() {
        val intent = Intent(context, DownloadForegroundService::class.java).apply {
            action = DownloadForegroundService.ACTION_CANCEL
        }
        runCatching {
            context.startService(intent)
        }
    }

    private fun pickPreferredOption(media: AnalyzedMedia, settings: AppSettings): MediaStreamOption {
        val targetQuality = when (media.contentType) {
            ContentType.VIDEO -> settings.defaultVideoQuality
            ContentType.AUDIO -> settings.defaultAudioQuality
            ContentType.IMAGE, ContentType.FILE -> ""
        }
        return media.options.firstOrNull {
            targetQuality.isNotBlank() && it.quality.equals(targetQuality, ignoreCase = true)
        } ?: media.options.first()
    }

    private fun computeFinalFileName(media: AnalyzedMedia, option: MediaStreamOption): String {
        val raw = media.suggestedFileName
        val ext = option.format.lowercase(Locale.US).takeIf { it.isNotBlank() && it != "file" && it != "img" }
        val base = raw.substringBeforeLast('.')
        return if (ext != null && !raw.lowercase(Locale.US).endsWith(".$ext")) {
            FormatUtils.sanitizeFileName("$base.$ext")
        } else {
            FormatUtils.sanitizeFileName(raw)
        }
    }
}
