package com.hesam.megadownloader.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.hesam.megadownloader.data.model.NetworkPolicy
import com.hesam.megadownloader.data.model.SortMode
import com.hesam.megadownloader.data.model.SpeedUnit
import com.hesam.megadownloader.data.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.megaDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "mega_downloader_prefs"
)

data class AppSettings(
    val firstSetupCompleted: Boolean = false,
    val userName: String = "",
    val downloadFolderUri: String = "",
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val animateBackground: Boolean = true,
    val networkPolicy: NetworkPolicy = NetworkPolicy.WIFI_AND_MOBILE,
    val defaultVideoQuality: String = "720p",
    val defaultAudioQuality: String = "128 kbps",
    val speedUnit: SpeedUnit = SpeedUnit.MB_PER_SEC,
    val sortMode: SortMode = SortMode.DATE,
    val showDebugRunnerLog: Boolean = false,
    val installedYtDlpVersion: String = "",
    val ffmpegVersion: String = "",
    val ffprobeVersion: String = "",
    val lastLibraryUpdateMillis: Long = 0L,
    val lastUpdateCheckMillis: Long = 0L,
    val lastUpdateSummary: String = "",
    val activeOperationId: String = ""
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val FIRST_SETUP_COMPLETED = booleanPreferencesKey("first_setup_completed")
        val USER_NAME = stringPreferencesKey("user_name")
        val DOWNLOAD_FOLDER_URI = stringPreferencesKey("download_folder_uri")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ANIMATE_BACKGROUND = booleanPreferencesKey("animate_background")
        val NETWORK_POLICY = stringPreferencesKey("network_policy")
        val DEFAULT_VIDEO_QUALITY = stringPreferencesKey("default_video_quality")
        val DEFAULT_AUDIO_QUALITY = stringPreferencesKey("default_audio_quality")
        val SPEED_UNIT = stringPreferencesKey("speed_unit")
        val SORT_MODE = stringPreferencesKey("sort_mode")
        val SHOW_DEBUG_RUNNER_LOG = booleanPreferencesKey("show_debug_runner_log")
        val INSTALLED_YTDLP_VERSION = stringPreferencesKey("installed_ytdlp_version")
        val FFMPEG_VERSION = stringPreferencesKey("ffmpeg_version")
        val FFPROBE_VERSION = stringPreferencesKey("ffprobe_version")
        val LAST_LIBRARY_UPDATE_MILLIS = androidx.datastore.preferences.core.longPreferencesKey("last_library_update_millis")
        val LAST_UPDATE_CHECK_MILLIS = androidx.datastore.preferences.core.longPreferencesKey("last_update_check_millis")
        val LAST_UPDATE_SUMMARY = stringPreferencesKey("last_update_summary")
        val ACTIVE_OPERATION_ID = stringPreferencesKey("active_operation_id")
    }

    val settingsFlow: Flow<AppSettings> = context.megaDataStore.data.map { prefs ->
        AppSettings(
            firstSetupCompleted = prefs[Keys.FIRST_SETUP_COMPLETED] ?: false,
            userName = prefs[Keys.USER_NAME].orEmpty(),
            downloadFolderUri = prefs[Keys.DOWNLOAD_FOLDER_URI].orEmpty(),
            themeMode = runCatching {
                ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.LIGHT.name)
            }.getOrDefault(ThemeMode.LIGHT),
            animateBackground = prefs[Keys.ANIMATE_BACKGROUND] ?: true,
            networkPolicy = runCatching {
                NetworkPolicy.valueOf(
                    prefs[Keys.NETWORK_POLICY] ?: NetworkPolicy.WIFI_AND_MOBILE.name
                )
            }.getOrDefault(NetworkPolicy.WIFI_AND_MOBILE),
            defaultVideoQuality = prefs[Keys.DEFAULT_VIDEO_QUALITY] ?: "720p",
            defaultAudioQuality = prefs[Keys.DEFAULT_AUDIO_QUALITY] ?: "128 kbps",
            speedUnit = runCatching {
                SpeedUnit.valueOf(prefs[Keys.SPEED_UNIT] ?: SpeedUnit.MB_PER_SEC.name)
            }.getOrDefault(SpeedUnit.MB_PER_SEC),
            sortMode = runCatching {
                SortMode.valueOf(prefs[Keys.SORT_MODE] ?: SortMode.DATE.name)
            }.getOrDefault(SortMode.DATE),
            showDebugRunnerLog = prefs[Keys.SHOW_DEBUG_RUNNER_LOG] ?: false,
            installedYtDlpVersion = prefs[Keys.INSTALLED_YTDLP_VERSION].orEmpty(),
            ffmpegVersion = prefs[Keys.FFMPEG_VERSION].orEmpty(),
            ffprobeVersion = prefs[Keys.FFPROBE_VERSION].orEmpty(),
            lastLibraryUpdateMillis = prefs[Keys.LAST_LIBRARY_UPDATE_MILLIS] ?: 0L,
            lastUpdateCheckMillis = prefs[Keys.LAST_UPDATE_CHECK_MILLIS] ?: 0L,
            lastUpdateSummary = prefs[Keys.LAST_UPDATE_SUMMARY].orEmpty(),
            activeOperationId = prefs[Keys.ACTIVE_OPERATION_ID].orEmpty()
        )
    }

    suspend fun completeFirstSetup(userName: String, folderUri: String) {
        context.megaDataStore.edit { prefs ->
            prefs[Keys.USER_NAME] = userName.trim()
            if (folderUri.isNotBlank()) {
                prefs[Keys.DOWNLOAD_FOLDER_URI] = folderUri
            }
            prefs[Keys.FIRST_SETUP_COMPLETED] = true
        }
    }

    suspend fun setDownloadFolderUri(uri: String) {
        context.megaDataStore.edit { it[Keys.DOWNLOAD_FOLDER_URI] = uri }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.megaDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setAnimateBackground(enabled: Boolean) {
        context.megaDataStore.edit { it[Keys.ANIMATE_BACKGROUND] = enabled }
    }

    suspend fun setNetworkPolicy(policy: NetworkPolicy) {
        context.megaDataStore.edit { it[Keys.NETWORK_POLICY] = policy.name }
    }

    suspend fun setDefaultVideoQuality(quality: String) {
        context.megaDataStore.edit { it[Keys.DEFAULT_VIDEO_QUALITY] = quality }
    }

    suspend fun setDefaultAudioQuality(quality: String) {
        context.megaDataStore.edit { it[Keys.DEFAULT_AUDIO_QUALITY] = quality }
    }

    suspend fun setSpeedUnit(unit: SpeedUnit) {
        context.megaDataStore.edit { it[Keys.SPEED_UNIT] = unit.name }
    }

    suspend fun setSortMode(mode: SortMode) {
        context.megaDataStore.edit { it[Keys.SORT_MODE] = mode.name }
    }

    suspend fun setShowDebugRunnerLog(enabled: Boolean) {
        context.megaDataStore.edit { it[Keys.SHOW_DEBUG_RUNNER_LOG] = enabled }
    }

    suspend fun setActiveOperationId(operationId: String) {
        context.megaDataStore.edit { it[Keys.ACTIVE_OPERATION_ID] = operationId }
    }

    suspend fun setComponentVersions(
        ytDlpVersion: String,
        ffmpegVersion: String,
        ffprobeVersion: String
    ) {
        context.megaDataStore.edit { prefs ->
            if (ytDlpVersion.isNotBlank()) prefs[Keys.INSTALLED_YTDLP_VERSION] = ytDlpVersion
            if (ffmpegVersion.isNotBlank()) prefs[Keys.FFMPEG_VERSION] = ffmpegVersion
            if (ffprobeVersion.isNotBlank()) prefs[Keys.FFPROBE_VERSION] = ffprobeVersion
        }
    }

    suspend fun setYtDlpVersionInfo(version: String, updatedAtMillis: Long? = null) {
        context.megaDataStore.edit { prefs ->
            prefs[Keys.INSTALLED_YTDLP_VERSION] = version
            if (updatedAtMillis != null) {
                prefs[Keys.LAST_LIBRARY_UPDATE_MILLIS] = updatedAtMillis
            }
        }
    }

    suspend fun recordUpdateCheck(
        version: String,
        checkedAtMillis: Long,
        summary: String,
        updatedInstalled: Boolean
    ) {
        context.megaDataStore.edit { prefs ->
            if (version.isNotBlank()) prefs[Keys.INSTALLED_YTDLP_VERSION] = version
            prefs[Keys.LAST_UPDATE_CHECK_MILLIS] = checkedAtMillis
            prefs[Keys.LAST_UPDATE_SUMMARY] = summary.take(240)
            if (updatedInstalled) {
                prefs[Keys.LAST_LIBRARY_UPDATE_MILLIS] = checkedAtMillis
            }
        }
    }
}
