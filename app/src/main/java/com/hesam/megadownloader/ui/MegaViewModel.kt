package com.hesam.megadownloader.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.hesam.megadownloader.AppContainer
import com.hesam.megadownloader.R
import com.hesam.megadownloader.data.local.DownloadRecord
import com.hesam.megadownloader.data.model.ActiveDownloadState
import com.hesam.megadownloader.data.model.BatchQueueItem
import com.hesam.megadownloader.data.model.ContentType
import com.hesam.megadownloader.data.model.EngineComponentVersions
import com.hesam.megadownloader.data.model.EngineUpdateState
import com.hesam.megadownloader.data.model.FormatUtils
import com.hesam.megadownloader.data.model.MediaStreamOption
import com.hesam.megadownloader.data.model.NetworkPolicy
import com.hesam.megadownloader.data.model.SortMode
import com.hesam.megadownloader.data.model.SpeedUnit
import com.hesam.megadownloader.data.model.ThemeMode
import com.hesam.megadownloader.data.preferences.AppSettings
import com.hesam.megadownloader.data.repository.FileActionFailure
import com.hesam.megadownloader.data.repository.FileActionResult
import com.hesam.megadownloader.download.SafStorageHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MegaViewModel(
    private val appContext: android.content.Context,
    private val container: AppContainer
) : ViewModel() {

    val settings: StateFlow<AppSettings?> = container.settingsRepository.settingsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = null
        )

    val downloadState: StateFlow<ActiveDownloadState> = container.downloadCoordinator.state
    val batchQueue: StateFlow<List<BatchQueueItem>> = container.downloadCoordinator.batchQueue
    val isBatchRunning: StateFlow<Boolean> = container.downloadCoordinator.isBatchRunning

    val runnerLogLines: StateFlow<List<String>> = container.hiddenEngineRunner.logLines

    private val _engineUpdateState = MutableStateFlow<EngineUpdateState>(EngineUpdateState.Idle)
    val engineUpdateState: StateFlow<EngineUpdateState> = _engineUpdateState.asStateFlow()

    val installedYtDlpVersion: StateFlow<String> = container.hiddenEngineRunner.installedVersion
    val componentVersions: StateFlow<EngineComponentVersions> = container.hiddenEngineRunner.componentVersions

    private val _missingRecordIds = MutableStateFlow<Set<Long>>(emptySet())
    val missingRecordIds: StateFlow<Set<Long>> = _missingRecordIds.asStateFlow()

    private val _urlInput = MutableStateFlow("")
    val urlInput: StateFlow<String> = _urlInput.asStateFlow()

    private val _batchInput = MutableStateFlow("")
    val batchInput: StateFlow<String> = _batchInput.asStateFlow()

    private val _isBatchMode = MutableStateFlow(false)
    val isBatchMode: StateFlow<Boolean> = _isBatchMode.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedCategory = MutableStateFlow<ContentType?>(null)
    val selectedCategory: StateFlow<ContentType?> = _selectedCategory.asStateFlow()

    private val _themeWaveTrigger = MutableStateFlow(0)
    val themeWaveTrigger: StateFlow<Int> = _themeWaveTrigger.asStateFlow()

    private val _messages = MutableSharedFlow<Int>(extraBufferCapacity = 4)
    val messages: SharedFlow<Int> = _messages.asSharedFlow()

    val allDownloads: StateFlow<List<DownloadRecord>> = container.downloadRepository.allDownloads
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    @OptIn(FlowPreview::class)
    val filteredDownloads: StateFlow<List<DownloadRecord>> = combine(
        container.downloadRepository.allDownloads,
        _searchQuery.debounce(300L),
        _selectedCategory,
        container.settingsRepository.settingsFlow
    ) { items, query, category, prefs ->
        val trimmed = query.trim()
        val filtered = items.filter { record ->
            val matchesCategory = category == null || record.contentType == category
            val matchesQuery = trimmed.isEmpty() ||
                record.fileName.contains(trimmed, ignoreCase = true)
            matchesCategory && matchesQuery
        }
        when (prefs.sortMode) {
            SortMode.DATE -> filtered.sortedByDescending { it.downloadDateMillis }
            SortMode.SIZE -> filtered.sortedByDescending { it.sizeBytes }
            SortMode.NAME -> filtered.sortedBy { it.fileName.lowercase() }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    fun reconcileDownloadedFiles() {
        viewModelScope.launch {
            val currentItems = allDownloads.value
            if (currentItems.isEmpty()) {
                _missingRecordIds.value = emptySet()
                return@launch
            }
            val missing = withContext(Dispatchers.IO) {
                currentItems.filter { record ->
                    !SafStorageHelper.documentExists(appContext, record.localUri)
                }.map { it.id }.toSet()
            }
            _missingRecordIds.value = missing
        }
    }

    fun updateUrlInput(value: String) {
        _urlInput.value = value
    }

    fun updateBatchInput(value: String) {
        _batchInput.value = value
    }

    fun setBatchMode(enabled: Boolean) {
        _isBatchMode.value = enabled
    }

    fun addBatchUrlsToQueue() {
        val summary = container.downloadCoordinator.addBatchUrls(_batchInput.value)
        if (summary.validUrls.isNotEmpty()) {
            _batchInput.value = ""
            _messages.tryEmit(R.string.batch_added_toast)
        } else {
            _messages.tryEmit(R.string.batch_no_valid_urls)
        }
    }

    fun startBatchQueue() {
        if (downloadState.value.isActiveTransfer && !isBatchRunning.value) {
            _messages.tryEmit(R.string.batch_locked_by_single)
            return
        }
        container.downloadCoordinator.startBatchQueue()
    }

    fun stopBatchQueue() {
        container.downloadCoordinator.cancelBatchQueue()
    }

    fun skipCurrentBatchItem() {
        container.downloadCoordinator.skipCurrentBatchItem()
    }

    fun removeBatchItem(itemId: String) {
        container.downloadCoordinator.removeBatchItem(itemId)
    }

    fun retryBatchItem(itemId: String) {
        container.downloadCoordinator.retryBatchItem(itemId)
    }

    fun clearFinishedBatchItems() {
        container.downloadCoordinator.clearFinishedBatchItems()
    }

    fun startAnalysis() {
        if (isBatchRunning.value) {
            _messages.tryEmit(R.string.batch_locked_by_queue)
            return
        }
        val current = downloadState.value
        if (current.isActiveTransfer) {
            _messages.tryEmit(R.string.active_download_locked)
            return
        }
        container.downloadCoordinator.analyzeAndPrepare(_urlInput.value)
    }

    fun retryLastDownload() {
        val retryUrl = downloadState.value.lastRetryUrl ?: _urlInput.value
        if (retryUrl.isNotBlank()) {
            _urlInput.value = retryUrl
            container.downloadCoordinator.analyzeAndPrepare(retryUrl)
        }
    }

    fun selectMediaOption(option: MediaStreamOption) {
        container.downloadCoordinator.selectOption(option)
    }

    fun confirmDownload() {
        container.downloadCoordinator.confirmDownload()
    }

    fun cancelActiveDownload() {
        container.downloadCoordinator.cancelActiveDownload()
    }

    fun startNewDownload() {
        _urlInput.value = ""
        container.downloadCoordinator.resetToIdle()
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectCategory(category: ContentType?) {
        _selectedCategory.value = category
    }

    fun cycleSortMode() {
        val current = settings.value?.sortMode ?: SortMode.DATE
        viewModelScope.launch {
            container.settingsRepository.setSortMode(current.next())
        }
    }

    fun toggleTheme() {
        val current = settings.value?.themeMode ?: ThemeMode.LIGHT
        val next = if (current == ThemeMode.LIGHT) ThemeMode.DARK else ThemeMode.LIGHT
        _themeWaveTrigger.value += 1
        viewModelScope.launch {
            container.settingsRepository.setThemeMode(next)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        if (settings.value?.themeMode == mode) return
        _themeWaveTrigger.value += 1
        viewModelScope.launch {
            container.settingsRepository.setThemeMode(mode)
        }
    }

    fun setAnimateBackground(enabled: Boolean) {
        viewModelScope.launch {
            container.settingsRepository.setAnimateBackground(enabled)
        }
    }

    fun setShowDebugRunnerLog(enabled: Boolean) {
        viewModelScope.launch {
            container.settingsRepository.setShowDebugRunnerLog(enabled)
        }
    }

    fun clearRunnerLogs() {
        container.hiddenEngineRunner.clearLogs()
    }

    fun updateYtDlpLibraries() {
        if (downloadState.value.isActiveTransfer) {
            _messages.tryEmit(R.string.settings_update_blocked_active)
            return
        }
        if (_engineUpdateState.value.isInProgress) return

        viewModelScope.launch {
            _engineUpdateState.value = EngineUpdateState.CheckingMetadata
            val result = container.updateManager.checkAndUpdateYtDlp { progressState ->
                _engineUpdateState.value = progressState
            }
            _engineUpdateState.value = result
            val versions = container.hiddenEngineRunner.componentVersions.value
            val now = System.currentTimeMillis()
            val summary = when (result) {
                EngineUpdateState.UpToDate ->
                    "yt-dlp ${versions.ytDlpVersion.ifBlank { "bundled" }} • ${FormatUtils.formatDate(now)} • به‌روز"
                is EngineUpdateState.Updated ->
                    "yt-dlp ${result.fromVersion} → ${result.toVersion} • ${FormatUtils.formatDate(now)} • تأیید‌شده"
                EngineUpdateState.VerificationFailed ->
                    "yt-dlp • ${FormatUtils.formatDate(now)} • خطای اعتبارسنجی SHA-256"
                EngineUpdateState.UnsupportedAbi ->
                    "ABI ${versions.activeAbi} • ${FormatUtils.formatDate(now)} • نسخه سازگار موجود نیست"
                is EngineUpdateState.Failed ->
                    "yt-dlp • ${FormatUtils.formatDate(now)} • ناموفق (نسخه قبلی حفظ شد)"
                else -> ""
            }
            container.settingsRepository.setComponentVersions(
                ytDlpVersion = versions.ytDlpVersion,
                ffmpegVersion = versions.ffmpegVersion,
                ffprobeVersion = versions.ffprobeVersion
            )
            container.settingsRepository.recordUpdateCheck(
                version = versions.ytDlpVersion,
                checkedAtMillis = now,
                summary = summary,
                updatedInstalled = result is EngineUpdateState.Updated
            )
            when (result) {
                EngineUpdateState.UpToDate -> _messages.tryEmit(R.string.settings_update_up_to_date)
                EngineUpdateState.VerificationFailed -> _messages.tryEmit(R.string.error_update_verification_failed)
                EngineUpdateState.UnsupportedAbi -> _messages.tryEmit(R.string.error_update_unsupported_abi)
                is EngineUpdateState.Failed -> _messages.tryEmit(result.messageRes)
                else -> Unit
            }
        }
    }

    fun setNetworkPolicy(policy: NetworkPolicy) {
        viewModelScope.launch {
            container.settingsRepository.setNetworkPolicy(policy)
        }
    }

    fun setDefaultVideoQuality(quality: String) {
        viewModelScope.launch {
            container.settingsRepository.setDefaultVideoQuality(quality)
        }
    }

    fun setDefaultAudioQuality(quality: String) {
        viewModelScope.launch {
            container.settingsRepository.setDefaultAudioQuality(quality)
        }
    }

    fun setSpeedUnit(unit: SpeedUnit) {
        viewModelScope.launch {
            container.settingsRepository.setSpeedUnit(unit)
        }
    }

    fun toggleSpeedUnit() {
        val current = settings.value?.speedUnit ?: SpeedUnit.MB_PER_SEC
        viewModelScope.launch {
            container.settingsRepository.setSpeedUnit(current.next())
        }
    }

    fun saveDownloadFolder(uri: Uri): Boolean {
        val ok = SafStorageHelper.persistTreePermission(appContext, uri)
        if (ok) {
            viewModelScope.launch {
                container.settingsRepository.setDownloadFolderUri(uri.toString())
            }
        } else {
            _messages.tryEmit(R.string.setup_folder_error_restricted)
        }
        return ok
    }

    fun completeFirstSetup(userName: String, folderUriString: String) {
        viewModelScope.launch {
            container.settingsRepository.completeFirstSetup(userName, folderUriString)
        }
    }

    fun folderDisplayName(uriString: String): String {
        return SafStorageHelper.getFolderDisplayName(appContext, uriString)
    }

    fun hasValidFolderAccess(uriString: String): Boolean {
        return SafStorageHelper.hasValidFolderAccess(appContext, uriString)
    }

    fun openDownloadedFile(uriString: String, mimeType: String) {
        val result = container.downloadRepository.openFile(uriString, mimeType)
        emitIfFailed(result)
    }

    fun shareRecord(record: DownloadRecord) {
        val result = container.downloadRepository.shareFile(record)
        emitIfFailed(result)
    }

    fun renameRecord(record: DownloadRecord, newName: String) {
        viewModelScope.launch {
            val result = container.downloadRepository.renameFile(record, newName)
            emitIfFailed(result)
        }
    }

    fun deleteRecord(record: DownloadRecord) {
        viewModelScope.launch {
            val result = container.downloadRepository.deleteFile(record)
            emitIfFailed(result)
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            container.downloadRepository.clearHistory()
            _messages.tryEmit(R.string.msg_history_cleared)
        }
    }

    fun notifyMessage(resId: Int) {
        _messages.tryEmit(resId)
    }

    private fun emitIfFailed(result: FileActionResult) {
        if (result is FileActionResult.Failure) {
            val msgRes = when (result.reason) {
                FileActionFailure.INVALID_NAME -> R.string.error_rename_invalid
                FileActionFailure.FILE_MISSING -> R.string.error_file_missing
                FileActionFailure.RENAME_FAILED -> R.string.error_rename_failed
                FileActionFailure.DELETE_FAILED -> R.string.error_delete_failed
                FileActionFailure.NO_APP_TO_OPEN -> R.string.error_no_app_to_open
            }
            _messages.tryEmit(msgRes)
        }
    }

    class Factory(
        private val appContext: android.content.Context,
        private val container: AppContainer
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MegaViewModel(appContext, container) as T
        }
    }
}
