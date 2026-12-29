package com.hesam.megadownloader.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.hesam.megadownloader.R
import com.hesam.megadownloader.data.model.EngineComponentVersions
import com.hesam.megadownloader.data.model.EngineUpdateState
import com.hesam.megadownloader.data.model.FormatUtils
import com.hesam.megadownloader.data.model.NetworkPolicy
import com.hesam.megadownloader.data.model.SpeedUnit
import com.hesam.megadownloader.data.model.ThemeMode
import com.hesam.megadownloader.data.preferences.AppSettings
import com.hesam.megadownloader.ui.components.GlassCard
import com.hesam.megadownloader.ui.theme.LocalMegaColors
import kotlinx.coroutines.delay

/**
 * Streamlined SettingsScreen:
 * - Keeps About and Clear History removed per user preference.
 * - Features a per-component Engine & Libraries card (yt-dlp, FFmpeg, ffprobe, active ABI)
 *   with SHA-256 verified update stages, rollback status, update history summary, and retry.
 */
@Composable
fun SettingsScreen(
    settings: AppSettings,
    folderName: String,
    folderAccessValid: Boolean,
    isDownloadActive: Boolean,
    installedYtDlpVersion: String,
    componentVersions: EngineComponentVersions,
    engineUpdateState: EngineUpdateState,
    runnerLogLines: List<String>,
    onSelectFolder: (Uri) -> Boolean,
    onSetVideoQuality: (String) -> Unit,
    onSetAudioQuality: (String) -> Unit,
    onSetSpeedUnit: (SpeedUnit) -> Unit,
    onSetNetworkPolicy: (NetworkPolicy) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetAnimateBackground: (Boolean) -> Unit,
    onSetShowDebugRunnerLog: (Boolean) -> Unit,
    onUpdateLibraries: () -> Unit,
    onClearRunnerLogs: () -> Unit,
    onLogCopiedMessage: () -> Unit,
    onBack: () -> Unit
) {
    val megaColors = LocalMegaColors.current
    val context = LocalContext.current

    var showVideoDialog by remember { mutableStateOf(false) }
    var showAudioDialog by remember { mutableStateOf(false) }
    var showSpeedUnitDialog by remember { mutableStateOf(false) }
    var showNetworkDialog by remember { mutableStateOf(false) }
    var showLogDialog by remember { mutableStateOf(false) }

    var revealSections by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(60)
        revealSections = true
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) onSelectFolder(uri)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = CircleShape,
                    color = megaColors.glassSurface,
                    border = BorderStroke(1.dp, megaColors.glassBorder)
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                )
                Spacer(modifier = Modifier.size(48.dp))
            }

            Spacer(modifier = Modifier.height(6.dp))

            AnimatedVisibility(
                visible = revealSections,
                modifier = Modifier.weight(1f),
                enter = fadeIn(tween(300)) + slideInVertically(
                    spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)
                ) { it / 8 }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Engine & Library Updates with rich Success / Error states
                    SettingsSectionHeader(stringResource(R.string.settings_section_engine))
                    LibraryUpdaterCard(
                        settings = settings,
                        installedYtDlpVersion = installedYtDlpVersion,
                        componentVersions = componentVersions,
                        engineUpdateState = engineUpdateState,
                        isDownloadActive = isDownloadActive,
                        onUpdateLibraries = onUpdateLibraries,
                        onSetShowDebugRunnerLog = onSetShowDebugRunnerLog,
                        onOpenLogViewer = { showLogDialog = true }
                    )

                    // Download Settings
                    SettingsSectionHeader(stringResource(R.string.settings_section_download))
                    GlassCard(
                        shape = RoundedCornerShape(24.dp),
                        contentPadding = 6.dp
                    ) {
                        SettingsRow(
                            title = stringResource(R.string.settings_default_video_quality),
                            subtitle = settings.defaultVideoQuality,
                            icon = Icons.Rounded.HighQuality,
                            onClick = { showVideoDialog = true },
                            modifier = Modifier.testTag("setting_video_quality")
                        )
                        HorizontalDivider(color = megaColors.glassBorder)
                        SettingsRow(
                            title = stringResource(R.string.settings_default_audio_quality),
                            subtitle = settings.defaultAudioQuality,
                            icon = Icons.Rounded.GraphicEq,
                            onClick = { showAudioDialog = true },
                            modifier = Modifier.testTag("setting_audio_quality")
                        )
                        HorizontalDivider(color = megaColors.glassBorder)
                        SettingsRow(
                            title = stringResource(R.string.settings_speed_unit),
                            subtitle = if (settings.speedUnit == SpeedUnit.MBPS) {
                                stringResource(R.string.speed_unit_mbps)
                            } else {
                                stringResource(R.string.speed_unit_mb_s)
                            },
                            icon = Icons.Rounded.Speed,
                            onClick = { showSpeedUnitDialog = true },
                            modifier = Modifier.testTag("setting_speed_unit")
                        )
                        HorizontalDivider(color = megaColors.glassBorder)
                        SettingsRow(
                            title = stringResource(R.string.settings_network_policy),
                            subtitle = if (settings.networkPolicy == NetworkPolicy.WIFI_ONLY) {
                                stringResource(R.string.network_wifi_only)
                            } else {
                                stringResource(R.string.network_wifi_and_mobile)
                            },
                            icon = Icons.Rounded.Wifi,
                            onClick = { showNetworkDialog = true },
                            modifier = Modifier.testTag("setting_network_policy")
                        )
                    }

                    // Appearance
                    SettingsSectionHeader(stringResource(R.string.settings_section_appearance))
                    GlassCard(
                        shape = RoundedCornerShape(24.dp),
                        contentPadding = 6.dp
                    ) {
                        val isDark = settings.themeMode == ThemeMode.DARK
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSetThemeMode(if (isDark) ThemeMode.LIGHT else ThemeMode.DARK)
                                }
                                .padding(horizontal = 14.dp, vertical = 14.dp)
                                .testTag("setting_theme_toggle"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = if (isDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                contentDescription = null,
                                tint = if (isDark) megaColors.sunIcon else megaColors.moonIcon
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.settings_theme_mode),
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = if (isDark) stringResource(R.string.theme_dark)
                                    else stringResource(R.string.theme_light),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = isDark,
                                onCheckedChange = {
                                    onSetThemeMode(if (it) ThemeMode.DARK else ThemeMode.LIGHT)
                                },
                                colors = SwitchDefaults.colors(checkedTrackColor = megaColors.brandGreen)
                            )
                        }

                        HorizontalDivider(color = megaColors.glassBorder)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSetAnimateBackground(!settings.animateBackground) }
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = megaColors.brandGreen
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.settings_bg_animation),
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = stringResource(R.string.settings_bg_animation_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = settings.animateBackground,
                                onCheckedChange = onSetAnimateBackground,
                                colors = SwitchDefaults.colors(checkedTrackColor = megaColors.brandGreen)
                            )
                        }
                    }

                    // Storage
                    SettingsSectionHeader(stringResource(R.string.settings_section_storage))
                    GlassCard(
                        shape = RoundedCornerShape(24.dp),
                        contentPadding = 6.dp
                    ) {
                        val subtitle = when {
                            settings.downloadFolderUri.isBlank() -> stringResource(R.string.settings_folder_not_set)
                            !folderAccessValid -> stringResource(R.string.settings_folder_revoked)
                            else -> folderName
                        }
                        SettingsRow(
                            title = stringResource(R.string.settings_folder_title),
                            subtitle = subtitle,
                            icon = Icons.Rounded.FolderOpen,
                            onClick = { folderPickerLauncher.launch(null) },
                            modifier = Modifier.testTag("setting_storage_folder")
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }

    if (showLogDialog) {
        val logText = remember(runnerLogLines) { runnerLogLines.joinToString("\n") }
        AlertDialog(
            onDismissRequest = { showLogDialog = false },
            title = { Text(stringResource(R.string.dialog_runner_log_title)) },
            text = {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp, max = 320.dp)
                ) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        val vScroll = rememberScrollState()
                        val hScroll = rememberScrollState()
                        Text(
                            text = if (logText.isBlank()) {
                                stringResource(R.string.dialog_runner_log_empty)
                            } else {
                                logText
                            },
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace
                            ),
                            modifier = Modifier
                                .verticalScroll(vScroll)
                                .horizontalScroll(hScroll)
                                .padding(12.dp)
                        )
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (runnerLogLines.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                val cm = context.getSystemService(ClipboardManager::class.java)
                                cm?.setPrimaryClip(ClipData.newPlainText("engine_log", logText))
                                onLogCopiedMessage()
                            }
                        ) {
                            Text(stringResource(R.string.btn_copy))
                        }
                        TextButton(onClick = onClearRunnerLogs) {
                            Text(stringResource(R.string.btn_clear))
                        }
                    }
                    TextButton(onClick = { showLogDialog = false }) {
                        Text(stringResource(R.string.dialog_close))
                    }
                }
            }
        )
    }

    if (showVideoDialog) {
        SingleChoiceDialog(
            title = stringResource(R.string.settings_default_video_quality),
            options = FormatUtils.DefaultVideoQualities,
            selected = settings.defaultVideoQuality,
            onSelect = {
                onSetVideoQuality(it)
                showVideoDialog = false
            },
            onDismiss = { showVideoDialog = false }
        )
    }

    if (showAudioDialog) {
        SingleChoiceDialog(
            title = stringResource(R.string.settings_default_audio_quality),
            options = FormatUtils.DefaultAudioQualities,
            selected = settings.defaultAudioQuality,
            onSelect = {
                onSetAudioQuality(it)
                showAudioDialog = false
            },
            onDismiss = { showAudioDialog = false }
        )
    }

    if (showSpeedUnitDialog) {
        val mbPerSecLabel = stringResource(R.string.speed_unit_mb_s)
        val mbpsLabel = stringResource(R.string.speed_unit_mbps)
        SingleChoiceDialog(
            title = stringResource(R.string.settings_speed_unit),
            options = listOf(mbPerSecLabel, mbpsLabel),
            selected = if (settings.speedUnit == SpeedUnit.MBPS) mbpsLabel else mbPerSecLabel,
            onSelect = { choice ->
                onSetSpeedUnit(
                    if (choice == mbpsLabel) SpeedUnit.MBPS
                    else SpeedUnit.MB_PER_SEC
                )
                showSpeedUnitDialog = false
            },
            onDismiss = { showSpeedUnitDialog = false }
        )
    }

    if (showNetworkDialog) {
        val wifiAndMobile = stringResource(R.string.network_wifi_and_mobile)
        val wifiOnly = stringResource(R.string.network_wifi_only)
        SingleChoiceDialog(
            title = stringResource(R.string.settings_network_policy),
            options = listOf(wifiAndMobile, wifiOnly),
            selected = if (settings.networkPolicy == NetworkPolicy.WIFI_ONLY) wifiOnly else wifiAndMobile,
            onSelect = { choice ->
                onSetNetworkPolicy(
                    if (choice == wifiOnly) NetworkPolicy.WIFI_ONLY
                    else NetworkPolicy.WIFI_AND_MOBILE
                )
                showNetworkDialog = false
            },
            onDismiss = { showNetworkDialog = false }
        )
    }
}

@Composable
private fun LibraryUpdaterCard(
    settings: AppSettings,
    installedYtDlpVersion: String,
    componentVersions: EngineComponentVersions,
    engineUpdateState: EngineUpdateState,
    isDownloadActive: Boolean,
    onUpdateLibraries: () -> Unit,
    onSetShowDebugRunnerLog: (Boolean) -> Unit,
    onOpenLogViewer: () -> Unit
) {
    val megaColors = LocalMegaColors.current
    val isUpdating = engineUpdateState.isInProgress
    val ytDlpDisplay = installedYtDlpVersion
        .ifBlank { componentVersions.ytDlpVersion }
        .ifBlank { settings.installedYtDlpVersion }
        .ifBlank { stringResource(R.string.settings_ytdlp_version_unknown) }
    val ffmpegDisplay = componentVersions.ffmpegVersion
        .ifBlank { settings.ffmpegVersion }
        .ifBlank { stringResource(R.string.settings_version_bundled) }
    val ffprobeDisplay = componentVersions.ffprobeVersion
        .ifBlank { settings.ffprobeVersion }
        .ifBlank { stringResource(R.string.settings_version_bundled) }
    val abiDisplay = componentVersions.activeAbi
        .ifBlank { android.os.Build.SUPPORTED_ABIS.firstOrNull().orEmpty() }
        .ifBlank { stringResource(R.string.settings_ytdlp_version_unknown) }

    val progressLabel = when (engineUpdateState) {
        EngineUpdateState.CheckingMetadata -> stringResource(R.string.settings_update_checking)
        is EngineUpdateState.DownloadingArtifact -> stringResource(
            R.string.settings_update_downloading,
            engineUpdateState.percent
        )
        EngineUpdateState.VerifyingChecksum -> stringResource(R.string.settings_update_verifying)
        EngineUpdateState.ValidatingEngine -> stringResource(R.string.settings_update_validating)
        else -> stringResource(R.string.settings_update_checking)
    }

    GlassCard(
        shape = RoundedCornerShape(24.dp),
        contentPadding = 16.dp
    ) {
        // Per-component runtime matrix
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ComponentVersionRow(
                label = stringResource(R.string.settings_ytdlp_version_title),
                value = ytDlpDisplay
            )
            ComponentVersionRow(
                label = stringResource(R.string.settings_ffmpeg_version_title),
                value = ffmpegDisplay
            )
            ComponentVersionRow(
                label = stringResource(R.string.settings_ffprobe_version_title),
                value = ffprobeDisplay
            )
            ComponentVersionRow(
                label = stringResource(R.string.settings_abi_title),
                value = abiDisplay
            )
        }

        if (settings.lastUpdateCheckMillis > 0L) {
            Text(
                text = stringResource(
                    R.string.settings_last_check_time,
                    FormatUtils.formatDate(settings.lastUpdateCheckMillis)
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
        if (settings.lastUpdateSummary.isNotBlank()) {
            Text(
                text = stringResource(
                    R.string.settings_last_update_summary,
                    settings.lastUpdateSummary
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = stringResource(R.string.settings_ffmpeg_source_only_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Button(
            onClick = onUpdateLibraries,
            enabled = !isUpdating && !isDownloadActive,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("update_libraries_button"),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = megaColors.brandGreen)
        ) {
            AnimatedContent(
                targetState = isUpdating,
                transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
                label = "update_btn_content"
            ) { updating ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (updating) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                        Text(progressLabel)
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.SystemUpdate,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (engineUpdateState is EngineUpdateState.UpToDate ||
                                engineUpdateState is EngineUpdateState.Updated
                            ) {
                                stringResource(R.string.settings_update_check_again)
                            } else {
                                stringResource(R.string.settings_update_libraries_btn)
                            },
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = isUpdating,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            val dlPct = (engineUpdateState as? EngineUpdateState.DownloadingArtifact)?.percent
            if (dlPct != null && dlPct in 1..100) {
                LinearProgressIndicator(
                    progress = { dlPct / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                        .height(5.dp)
                        .clip(CircleShape),
                    color = megaColors.brandGreen,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    strokeCap = StrokeCap.Round
                )
            } else {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                        .height(5.dp)
                        .clip(CircleShape),
                    color = megaColors.brandGreen,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    strokeCap = StrokeCap.Round
                )
            }
        }

        AnimatedContent(
            targetState = engineUpdateState,
            transitionSpec = {
                (fadeIn(tween(260)) + expandVertically(tween(260))) togetherWith
                    (fadeOut(tween(160)) + shrinkVertically(tween(160)))
            },
            label = "engine_update_banner"
        ) { state ->
            when (state) {
                EngineUpdateState.UpToDate -> {
                    UpdateResultBanner(
                        icon = Icons.Rounded.Verified,
                        title = stringResource(R.string.settings_update_uptodate_title),
                        message = stringResource(R.string.settings_update_up_to_date),
                        accentColor = megaColors.brandGreen,
                        containerColor = megaColors.brandGreen.copy(alpha = 0.12f),
                        actionLabel = null,
                        onAction = null
                    )
                }
                is EngineUpdateState.Updated -> {
                    UpdateResultBanner(
                        icon = Icons.Rounded.CheckCircle,
                        title = stringResource(R.string.settings_update_success_title),
                        message = stringResource(
                            R.string.settings_update_done,
                            state.component,
                            state.fromVersion,
                            state.toVersion
                        ),
                        accentColor = megaColors.brandGreen,
                        containerColor = megaColors.brandGreen.copy(alpha = 0.16f),
                        actionLabel = null,
                        onAction = null
                    )
                }
                EngineUpdateState.VerificationFailed -> {
                    UpdateResultBanner(
                        icon = Icons.Rounded.ErrorOutline,
                        title = stringResource(R.string.settings_update_verification_title),
                        message = stringResource(R.string.error_update_verification_failed),
                        accentColor = MaterialTheme.colorScheme.error,
                        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f),
                        actionLabel = stringResource(R.string.settings_update_retry_btn),
                        onAction = if (!isDownloadActive) onUpdateLibraries else null
                    )
                }
                EngineUpdateState.UnsupportedAbi -> {
                    UpdateResultBanner(
                        icon = Icons.Rounded.ErrorOutline,
                        title = stringResource(R.string.settings_update_abi_title),
                        message = stringResource(R.string.error_update_unsupported_abi),
                        accentColor = megaColors.sunIcon,
                        containerColor = megaColors.sunIcon.copy(alpha = 0.14f),
                        actionLabel = null,
                        onAction = null
                    )
                }
                is EngineUpdateState.Failed -> {
                    UpdateResultBanner(
                        icon = Icons.Rounded.ErrorOutline,
                        title = stringResource(R.string.settings_update_error_title),
                        message = stringResource(state.messageRes),
                        accentColor = MaterialTheme.colorScheme.error,
                        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f),
                        actionLabel = stringResource(R.string.settings_update_retry_btn),
                        onAction = if (!isDownloadActive) onUpdateLibraries else null
                    )
                }
                else -> Unit
            }
        }

        AnimatedVisibility(visible = isDownloadActive) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = megaColors.sunIcon.copy(alpha = 0.14f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
            ) {
                Text(
                    text = stringResource(R.string.settings_update_blocked_active),
                    style = MaterialTheme.typography.bodySmall,
                    color = megaColors.sunIcon,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }

        HorizontalDivider(
            modifier = Modifier.padding(vertical = 12.dp),
            color = megaColors.glassBorder
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onSetShowDebugRunnerLog(!settings.showDebugRunnerLog) }
                .padding(vertical = 4.dp)
                .testTag("setting_debug_log_toggle"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Terminal,
                contentDescription = null,
                tint = megaColors.brandGreen
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.settings_debug_log_toggle),
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = stringResource(R.string.settings_debug_log_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = settings.showDebugRunnerLog,
                onCheckedChange = onSetShowDebugRunnerLog,
                colors = SwitchDefaults.colors(checkedTrackColor = megaColors.brandGreen)
            )
        }

        AnimatedVisibility(
            visible = settings.showDebugRunnerLog,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            OutlinedButton(
                onClick = onOpenLogViewer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
                    .height(48.dp)
                    .testTag("view_runner_log_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Terminal,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.settings_view_log_btn))
            }
        }
    }
}

@Composable
private fun UpdateResultBanner(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    message: String,
    accentColor: androidx.compose.ui.graphics.Color,
    containerColor: androidx.compose.ui.graphics.Color,
    actionLabel: String?,
    onAction: (() -> Unit)?
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.42f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = accentColor
                    )
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onAction,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("retry_update_libraries_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.6f))
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = actionLabel,
                        color = accentColor
                    )
                }
            }
        }
    }
}

@Composable
private fun ComponentVersionRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
        color = LocalMegaColors.current.brandGreen,
        modifier = Modifier.padding(horizontal = 6.dp)
    )
}

@Composable
private fun SettingsRow(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = LocalMegaColors.current.brandGreen
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SingleChoiceDialog(
    title: String,
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val megaColors = LocalMegaColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                options.forEach { option ->
                    val isSelected = option == selected
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(option) }
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = isSelected,
                            onClick = { onSelect(option) },
                            colors = RadioButtonDefaults.colors(selectedColor = megaColors.brandGreen)
                        )
                        Text(
                            text = option,
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.dialog_close))
            }
        }
    )
}
