package com.hesam.megadownloader.ui.screens

import android.Manifest
import android.content.ClipboardManager
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.hesam.megadownloader.R
import com.hesam.megadownloader.data.model.ActiveDownloadState
import com.hesam.megadownloader.data.model.BatchQueueItem
import com.hesam.megadownloader.data.model.ContentType
import com.hesam.megadownloader.data.model.DownloadPhase
import com.hesam.megadownloader.data.model.FormatUtils
import com.hesam.megadownloader.data.model.MediaStreamOption
import com.hesam.megadownloader.data.model.SpeedUnit
import com.hesam.megadownloader.ui.components.BatchInputSection
import com.hesam.megadownloader.ui.components.BatchQueueCard
import com.hesam.megadownloader.ui.components.DownloadModeToggle
import com.hesam.megadownloader.ui.components.GlassCard
import com.hesam.megadownloader.ui.components.SpeedSparklineChart
import com.hesam.megadownloader.ui.components.SpeedUnitTogglePill
import com.hesam.megadownloader.ui.theme.BlobBlue
import com.hesam.megadownloader.ui.theme.HesamGreen
import com.hesam.megadownloader.ui.theme.HesamGreenBright
import com.hesam.megadownloader.ui.theme.LocalMegaColors
import com.hesam.megadownloader.ui.theme.PlatformFacebook
import com.hesam.megadownloader.ui.theme.PlatformInstagram
import com.hesam.megadownloader.ui.theme.PlatformSoundCloud
import com.hesam.megadownloader.ui.theme.PlatformYouTube
import com.hesam.megadownloader.ui.theme.VazirmatnFamily
import kotlinx.coroutines.delay

/**
 * Refreshed, icon-free modern home screen following Section 5 hierarchy:
 * - Top bar: Settings | DOWNLOADER BY HESAM (green HESAM) + v1 | Blue Moon / Amber Sun
 * - Hero card: Clean typographic prompt, subtle media-type pills, glass URL field, gradient Start button
 * - Same-page dynamic analysis/options/progress/completion/failure area
 * - Lower section: Bento Downloader & Downloads cards positioned ABOVE Exit & Help pills
 */
@Composable
fun DownloaderScreen(
    urlInput: String,
    batchInput: String,
    isBatchMode: Boolean,
    batchQueue: List<BatchQueueItem>,
    isBatchRunning: Boolean,
    speedUnit: SpeedUnit,
    downloadState: ActiveDownloadState,
    downloadsCount: Int,
    onUrlChange: (String) -> Unit,
    onBatchInputChange: (String) -> Unit,
    onSelectBatchMode: (Boolean) -> Unit,
    onAddBatchToQueue: () -> Unit,
    onStartBatchQueue: () -> Unit,
    onStopBatchQueue: () -> Unit,
    onSkipCurrentBatchItem: () -> Unit,
    onClearFinishedBatchItems: () -> Unit,
    onRemoveBatchItem: (String) -> Unit,
    onRetryBatchItem: (String) -> Unit,
    onToggleSpeedUnit: () -> Unit,
    onStartAnalysis: () -> Unit,
    onSelectOption: (MediaStreamOption) -> Unit,
    onConfirmDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onRetryDownload: () -> Unit,
    onNewDownload: () -> Unit,
    onOpenCompletedFile: (uri: String, mimeType: String) -> Unit,
    onReauthorizeFolder: (Uri) -> Boolean,
    onToggleTheme: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenHelp: () -> Unit,
    onExitApp: () -> Unit
) {
    val context = LocalContext.current
    val megaColors = LocalMegaColors.current

    var showHeader by remember { mutableStateOf(false) }
    var showHero by remember { mutableStateOf(false) }
    var showCards by remember { mutableStateOf(false) }
    var showFooter by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        showHeader = true
        delay(70)
        showHero = true
        delay(90)
        showCards = true
        delay(80)
        showFooter = true
    }

    var notifGranted by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notifGranted = granted
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            onReauthorizeFolder(uri)
        }
    }

    val themeRotation by animateFloatAsState(
        targetValue = if (megaColors.isDark) 180f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "theme_icon_rotation"
    )

    val scrollState = rememberScrollState()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Clean Glass Top Bar (NO app icon!)
            AnimatedVisibility(
                visible = showHeader,
                enter = fadeIn(tween(320)) + slideInVertically(
                    spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)
                ) { -it / 2 }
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
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.testTag("settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = stringResource(R.string.cd_open_settings),
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(50),
                        color = megaColors.glassSurface,
                        border = BorderStroke(1.dp, megaColors.glassBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PulsingDot(
                                active = downloadState.isActiveTransfer ||
                                    downloadState.phase == DownloadPhase.VALIDATING ||
                                    downloadState.phase == DownloadPhase.ANALYZING
                            )
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.header_downloader_by),
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontFamily = VazirmatnFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp
                                        ),
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                    Text(
                                        text = stringResource(R.string.header_hesam),
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontFamily = VazirmatnFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp
                                        ),
                                        color = megaColors.brandGreen
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = megaColors.brandGreen.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = stringResource(R.string.app_version_label),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = VazirmatnFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = megaColors.brandGreen,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = megaColors.glassSurface,
                        border = BorderStroke(1.dp, megaColors.glassBorder)
                    ) {
                        IconButton(
                            onClick = onToggleTheme,
                            modifier = Modifier.testTag("theme_toggle_button")
                        ) {
                            Icon(
                                imageVector = if (megaColors.isDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                contentDescription = stringResource(R.string.cd_toggle_theme),
                                tint = if (megaColors.isDark) megaColors.sunIcon else megaColors.moonIcon,
                                modifier = Modifier.rotate(themeRotation)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(26.dp))

            // Notification permission gentle banner (Section 17.1)
            AnimatedVisibility(
                visible = !notifGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 14.dp),
                    shape = RoundedCornerShape(18.dp),
                    contentPadding = 12.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsOff,
                            contentDescription = null,
                            tint = megaColors.sunIcon,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = stringResource(R.string.label_notif_permission_banner),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        ) {
                            Text(
                                text = stringResource(R.string.btn_grant_notif),
                                color = megaColors.brandGreen
                            )
                        }
                    }
                }
            }

            // Modern Typographic Headline + Sleek Glass URL Input Card
            AnimatedVisibility(
                visible = showHero,
                enter = fadeIn(tween(360)) + slideInVertically(
                    spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)
                ) { it / 5 }
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = stringResource(R.string.url_placeholder),
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontFamily = VazirmatnFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onBackground
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Supported social media platform badges
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PlatformHintBadge(
                                iconRes = R.drawable.ic_platform_instagram,
                                contentDescription = stringResource(R.string.cd_platform_instagram),
                                tint = PlatformInstagram
                            )
                            PlatformHintBadge(
                                iconRes = R.drawable.ic_platform_youtube,
                                contentDescription = stringResource(R.string.cd_platform_youtube),
                                tint = PlatformYouTube
                            )
                            PlatformHintBadge(
                                iconRes = R.drawable.ic_platform_x,
                                contentDescription = stringResource(R.string.cd_platform_x),
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                            PlatformHintBadge(
                                iconRes = R.drawable.ic_platform_tiktok,
                                contentDescription = stringResource(R.string.cd_platform_tiktok),
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                            PlatformHintBadge(
                                iconRes = R.drawable.ic_platform_facebook,
                                contentDescription = stringResource(R.string.cd_platform_facebook),
                                tint = PlatformFacebook
                            )
                            PlatformHintBadge(
                                iconRes = R.drawable.ic_platform_soundcloud,
                                contentDescription = stringResource(R.string.cd_platform_soundcloud),
                                tint = PlatformSoundCloud
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(30.dp),
                        contentPadding = 18.dp
                    ) {
                        DownloadModeToggle(
                            isBatchMode = isBatchMode,
                            onSelectMode = onSelectBatchMode
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        val existingPendingUrls = remember(batchQueue) {
                            batchQueue.filter { !it.status.isFinished }.map { it.originalUrl }.toSet()
                        }

                        AnimatedContent(
                            targetState = isBatchMode,
                            transitionSpec = {
                                (fadeIn(tween(220)) + expandVertically(tween(220))) togetherWith
                                    (fadeOut(tween(160)) + shrinkVertically(tween(160)))
                            },
                            label = "hero_mode_switch"
                        ) { batchModeActive ->
                            if (batchModeActive) {
                                BatchInputSection(
                                    batchInput = batchInput,
                                    existingPendingUrls = existingPendingUrls,
                                    onBatchInputChange = onBatchInputChange,
                                    onAddToQueue = onAddBatchToQueue
                                )
                            } else {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                        OutlinedTextField(
                                            value = urlInput,
                                            onValueChange = onUrlChange,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("url_input_field"),
                                            placeholder = {
                                                Text(
                                                    text = "https://...",
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                                                )
                                            },
                                            singleLine = true,
                                            enabled = !downloadState.isActiveTransfer &&
                                                !isBatchRunning &&
                                                downloadState.phase != DownloadPhase.VALIDATING &&
                                                downloadState.phase != DownloadPhase.ANALYZING,
                                            shape = RoundedCornerShape(20.dp),
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedBorderColor = megaColors.brandGreen,
                                                unfocusedBorderColor = megaColors.glassBorder,
                                                focusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                                                unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.45f)
                                            ),
                                            trailingIcon = {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    if (urlInput.isNotEmpty() && !downloadState.isActiveTransfer && !isBatchRunning) {
                                                        IconButton(
                                                            onClick = { onUrlChange("") },
                                                            modifier = Modifier.testTag("clear_url_button")
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Rounded.Clear,
                                                                contentDescription = stringResource(R.string.cd_clear_url),
                                                                modifier = Modifier.size(20.dp)
                                                            )
                                                        }
                                                    }
                                                    if (!downloadState.isActiveTransfer && !isBatchRunning) {
                                                        IconButton(
                                                            onClick = {
                                                                val cm = context.getSystemService(ClipboardManager::class.java)
                                                                val pasted = cm?.primaryClip?.getItemAt(0)
                                                                    ?.coerceToText(context)?.toString()?.trim()
                                                                if (!pasted.isNullOrBlank()) {
                                                                    onUrlChange(pasted)
                                                                }
                                                            },
                                                            modifier = Modifier.testTag("paste_url_button")
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Rounded.ContentPaste,
                                                                contentDescription = stringResource(R.string.cd_paste_url),
                                                                tint = megaColors.brandGreen,
                                                                modifier = Modifier.size(20.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(14.dp))

                                    val isBusy = downloadState.isActiveTransfer ||
                                        isBatchRunning ||
                                        downloadState.phase == DownloadPhase.VALIDATING ||
                                        downloadState.phase == DownloadPhase.ANALYZING
                                    GradientStartButton(
                                        text = when (downloadState.phase) {
                                            DownloadPhase.VALIDATING -> stringResource(R.string.state_validating)
                                            DownloadPhase.ANALYZING -> stringResource(R.string.state_analyzing)
                                            else -> stringResource(R.string.btn_start)
                                        },
                                        isLoading = downloadState.phase == DownloadPhase.VALIDATING ||
                                            downloadState.phase == DownloadPhase.ANALYZING,
                                        enabled = !isBusy,
                                        onClick = onStartAnalysis,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("start_download_button")
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Same-page dynamic analysis / options / progress / completion / failure state area
            AnimatedContent(
                targetState = downloadState.phase,
                transitionSpec = {
                    (fadeIn(tween(260)) + expandVertically(tween(260))) togetherWith
                        (fadeOut(tween(180)) + shrinkVertically(tween(180)))
                },
                label = "downloader_phase",
                modifier = Modifier.fillMaxWidth()
            ) { phase ->
                when (phase) {
                    DownloadPhase.IDLE -> Spacer(modifier = Modifier.height(4.dp))

                    DownloadPhase.VALIDATING,
                    DownloadPhase.ANALYZING -> {
                        val busyLabel = if (phase == DownloadPhase.VALIDATING) {
                            stringResource(R.string.state_validating)
                        } else {
                            stringResource(R.string.state_analyzing)
                        }
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(26.dp),
                            contentPadding = 20.dp
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(26.dp),
                                    color = megaColors.brandGreen,
                                    strokeWidth = 3.dp
                                )
                                Text(
                                    text = busyLabel,
                                    style = MaterialTheme.typography.titleSmall
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(CircleShape),
                                color = megaColors.brandGreen,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                strokeCap = StrokeCap.Round
                            )
                        }
                    }

                    DownloadPhase.READY -> {
                        if (downloadState.analyzedMedia != null) {
                            MediaSelectionCard(
                                state = downloadState,
                                onSelectOption = onSelectOption,
                                onConfirmDownload = onConfirmDownload,
                                onCancel = onNewDownload
                            )
                        }
                    }

                    DownloadPhase.PREPARING,
                    DownloadPhase.DOWNLOADING,
                    DownloadPhase.PROCESSING,
                    DownloadPhase.VERIFYING -> {
                        ActiveProgressCard(
                            state = downloadState,
                            speedUnit = speedUnit,
                            onToggleSpeedUnit = onToggleSpeedUnit,
                            onCancel = onCancelDownload
                        )
                    }

                    DownloadPhase.COMPLETED -> {
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(26.dp),
                            contentPadding = 20.dp,
                            borderColor = megaColors.brandGreen.copy(alpha = 0.55f),
                            backgroundColor = megaColors.brandGreen.copy(alpha = 0.10f)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(megaColors.brandGreen.copy(alpha = 0.18f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = megaColors.brandGreen,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.state_completed),
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = megaColors.brandGreen
                                    )
                                    Text(
                                        text = downloadState.fileName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                val uri = downloadState.completedUri
                                val mime = downloadState.completedMimeType ?: "*/*"
                                if (uri != null) {
                                    Button(
                                        onClick = { onOpenCompletedFile(uri, mime) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("open_completed_button"),
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = megaColors.brandGreen
                                        )
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.OpenInNew,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(R.string.btn_view_open),
                                            maxLines = 1
                                        )
                                    }
                                }
                                OutlinedButton(
                                    onClick = onNewDownload,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("new_download_button"),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Text(stringResource(R.string.btn_new_download))
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            TextButton(
                                onClick = onOpenDownloads,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("open_downloads_after_complete_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FolderCopy,
                                    contentDescription = null,
                                    tint = megaColors.brandGreen,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.btn_open_downloads),
                                    color = megaColors.brandGreen
                                )
                            }
                        }
                    }

                    DownloadPhase.FAILED -> {
                        val err = downloadState.error
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(26.dp),
                            contentPadding = 20.dp,
                            borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.5f),
                            backgroundColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.error.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ErrorOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Text(
                                    text = if (err != null) stringResource(err.messageRes)
                                    else stringResource(R.string.state_failed),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (err?.needsFolderAuth == true) {
                                    Button(
                                        onClick = { folderPickerLauncher.launch(null) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp),
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = megaColors.brandGreen
                                        )
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.FolderOpen,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(stringResource(R.string.btn_reauthorize_folder))
                                    }
                                } else {
                                    Button(
                                        onClick = onRetryDownload,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("retry_download_button"),
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = megaColors.brandGreen
                                        )
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(stringResource(R.string.btn_retry_from_start))
                                    }
                                }
                                OutlinedButton(
                                    onClick = onNewDownload,
                                    modifier = Modifier.height(48.dp),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Text(stringResource(R.string.btn_cancel))
                                }
                            }
                        }
                    }
                    DownloadPhase.CANCELLED -> {
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(26.dp),
                            contentPadding = 20.dp,
                            borderColor = megaColors.sunIcon.copy(alpha = 0.45f),
                            backgroundColor = megaColors.sunIcon.copy(alpha = 0.08f)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Clear,
                                    contentDescription = null,
                                    tint = megaColors.sunIcon,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    text = stringResource(R.string.state_cancelled),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (!downloadState.lastRetryUrl.isNullOrBlank()) {
                                    Button(
                                        onClick = onRetryDownload,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp),
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = megaColors.brandGreen
                                        )
                                    ) {
                                        Text(stringResource(R.string.btn_retry_from_start))
                                    }
                                }
                                OutlinedButton(
                                    onClick = onNewDownload,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Text(stringResource(R.string.btn_new_download))
                                }
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = batchQueue.isNotEmpty(),
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                BatchQueueCard(
                    items = batchQueue,
                    isBatchRunning = isBatchRunning,
                    isSingleActive = downloadState.isActiveTransfer && !isBatchRunning,
                    speedUnit = speedUnit,
                    onStartQueue = onStartBatchQueue,
                    onStopQueue = onStopBatchQueue,
                    onSkipCurrent = onSkipCurrentBatchItem,
                    onClearFinished = onClearFinishedBatchItems,
                    onRemoveItem = onRemoveBatchItem,
                    onRetryItem = onRetryBatchItem,
                    modifier = Modifier.padding(top = 14.dp)
                )
            }

            Spacer(modifier = Modifier.weight(1f, fill = true))
            Spacer(modifier = Modifier.height(22.dp))

            // Lower Section (Section 5): Modern Bento Option Cards ABOVE Exit & Help
            AnimatedVisibility(
                visible = showCards,
                enter = fadeIn(tween(340)) + slideInVertically(
                    spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)
                ) { it / 3 }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ModernBentoNavCard(
                        title = stringResource(R.string.nav_downloader),
                        icon = Icons.Rounded.Download,
                        accent = megaColors.brandGreen,
                        selected = true,
                        badgeCount = null,
                        onClick = { /* Already on Downloader */ },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("card_downloader")
                    )
                    ModernBentoNavCard(
                        title = stringResource(R.string.nav_downloads),
                        icon = Icons.Rounded.FolderCopy,
                        accent = BlobBlue,
                        selected = false,
                        badgeCount = downloadsCount.takeIf { it > 0 },
                        onClick = onOpenDownloads,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("card_downloads")
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Exit & Help glass pills BELOW Downloader & Downloads cards
            AnimatedVisibility(
                visible = showFooter,
                enter = fadeIn(tween(360)) + slideInVertically(
                    spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)
                ) { it / 2 }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    FooterActionPill(
                        label = stringResource(R.string.nav_exit),
                        icon = Icons.AutoMirrored.Rounded.ExitToApp,
                        onClick = onExitApp,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("exit_button")
                    )
                    FooterActionPill(
                        label = stringResource(R.string.nav_help),
                        icon = Icons.AutoMirrored.Rounded.HelpOutline,
                        onClick = onOpenHelp,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("help_button")
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun PlatformHintBadge(
    @androidx.annotation.DrawableRes iconRes: Int,
    contentDescription: String,
    tint: Color
) {
    Surface(
        shape = CircleShape,
        color = tint.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.28f))
    ) {
        Icon(
            painter = painterResource(id = iconRes),
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier
                .padding(9.dp)
                .size(19.dp)
        )
    }
}

@Composable
private fun GradientStartButton(
    text: String,
    isLoading: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val megaColors = LocalMegaColors.current
    val gradient = Brush.horizontalGradient(
        colors = if (enabled) {
            listOf(HesamGreen, HesamGreenBright)
        } else {
            listOf(
                megaColors.brandGreen.copy(alpha = 0.45f),
                megaColors.brandGreen.copy(alpha = 0.45f)
            )
        }
    )

    Surface(
        modifier = modifier
            .height(54.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(gradient)
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = Color.Transparent
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = Color.White,
                    strokeWidth = 2.5.dp
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.ArrowDownward,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = Color.White
            )
        }
    }
}

@Composable
private fun PulsingDot(active: Boolean) {
    val megaColors = LocalMegaColors.current
    val infiniteTransition = rememberInfiniteTransition(label = "live_dot")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (active) 650 else 1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot_scale"
    )
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (active) 650 else 1800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot_alpha"
    )
    Box(
        modifier = Modifier
            .size(8.dp)
            .scale(pulseScale)
            .alpha(pulseAlpha)
            .clip(CircleShape)
            .background(megaColors.brandGreen)
    )
}

@Composable
private fun FooterActionPill(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val megaColors = LocalMegaColors.current
    Surface(
        modifier = modifier
            .height(52.dp)
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(50),
        color = megaColors.glassSurface,
        border = BorderStroke(1.dp, megaColors.glassBorder)
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun MediaSelectionCard(
    state: ActiveDownloadState,
    onSelectOption: (MediaStreamOption) -> Unit,
    onConfirmDownload: () -> Unit,
    onCancel: () -> Unit
) {
    val media = state.analyzedMedia ?: return
    val megaColors = LocalMegaColors.current
    val selected = state.selectedOption

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        contentPadding = 18.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!media.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = media.thumbnailUrl,
                    contentDescription = media.title,
                    modifier = Modifier
                        .size(66.dp)
                        .clip(RoundedCornerShape(16.dp)),
                    contentScale = ContentScale.Crop
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(megaColors.brandGreen.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = contentIcon(media.contentType),
                        contentDescription = null,
                        tint = megaColors.brandGreen,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = megaColors.brandGreen.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = stringResource(media.contentType.labelRes()),
                        style = MaterialTheme.typography.labelSmall,
                        color = megaColors.brandGreen,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = media.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        append(media.hostDomain)
                        media.primarySizeBytes?.let {
                            append("  •  ")
                            append(FormatUtils.formatBytes(it))
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = "${stringResource(R.string.label_format)} / ${stringResource(R.string.label_quality)}",
            style = MaterialTheme.typography.labelLarge
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.label_available_only_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(10.dp))

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            media.options.forEach { option ->
                val isSelected = selected?.id == option.id
                val bgColor by animateColorAsState(
                    targetValue = if (isSelected) megaColors.brandGreen.copy(alpha = 0.15f)
                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.52f),
                    animationSpec = tween(220),
                    label = "opt_bg"
                )
                val borderColor by animateColorAsState(
                    targetValue = if (isSelected) megaColors.brandGreen else megaColors.glassBorder,
                    animationSpec = tween(220),
                    label = "opt_border"
                )
                val borderWidth by animateDpAsState(
                    targetValue = if (isSelected) 1.5.dp else 1.dp,
                    animationSpec = tween(200),
                    label = "opt_width"
                )
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelectOption(option) }
                        .testTag("option_${option.id}"),
                    shape = RoundedCornerShape(14.dp),
                    color = bgColor,
                    border = BorderStroke(borderWidth, borderColor)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (isSelected) Icons.Rounded.RadioButtonChecked
                            else Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = if (isSelected) stringResource(R.string.label_selected) else null,
                            tint = if (isSelected) megaColors.brandGreen
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${option.format}  •  ${option.quality}",
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        option.sizeBytes?.let { size ->
                            Text(
                                text = FormatUtils.formatBytes(size),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onConfirmDownload,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("confirm_download_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = megaColors.brandGreen)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.btn_start_download))
            }
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier.height(48.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(stringResource(R.string.btn_cancel))
            }
        }
    }
}

@Composable
private fun ActiveProgressCard(
    state: ActiveDownloadState,
    speedUnit: SpeedUnit,
    onToggleSpeedUnit: () -> Unit,
    onCancel: () -> Unit
) {
    val megaColors = LocalMegaColors.current
    val statusText = when (state.phase) {
        DownloadPhase.PREPARING -> stringResource(R.string.state_preparing)
        DownloadPhase.PROCESSING -> stringResource(R.string.state_processing)
        DownloadPhase.VERIFYING -> stringResource(R.string.state_verifying)
        else -> stringResource(R.string.state_downloading)
    }

    val animatedProgress by animateFloatAsState(
        targetValue = (state.percent / 100f).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "dl_progress"
    )

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        contentPadding = 18.dp,
        borderColor = megaColors.brandGreen.copy(alpha = 0.4f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = megaColors.brandGreen
                    )
                    if (state.batchTotal > 0 && state.batchIndex > 0) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = megaColors.brandGreen.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.batch_active_index,
                                    state.batchIndex,
                                    state.batchTotal
                                ),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = megaColors.brandGreen,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                if (state.fileName.isNotBlank()) {
                    Text(
                        text = state.fileName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (state.percent in 0..100) {
                Text(
                    text = "${state.percent}%",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = VazirmatnFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = megaColors.brandGreen
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (state.percent >= 0 && state.phase != DownloadPhase.PREPARING) {
            LinearProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(9.dp)
                    .clip(CircleShape),
                color = megaColors.brandGreen,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                strokeCap = StrokeCap.Round
            )
        } else {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(9.dp)
                    .clip(CircleShape),
                color = megaColors.brandGreen,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                strokeCap = StrokeCap.Round
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Size + ETA row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val sizeLabel = if (state.totalBytes > 0L) {
                "${FormatUtils.formatBytes(state.downloadedBytes)} / ${FormatUtils.formatBytes(state.totalBytes)}"
            } else {
                FormatUtils.formatBytes(state.downloadedBytes)
            }
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                    text = sizeLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            val etaLabel = FormatUtils.formatEta(state.etaSeconds)
            if (etaLabel.isNotBlank() && state.phase == DownloadPhase.DOWNLOADING) {
                Text(
                    text = stringResource(R.string.label_eta, etaLabel),
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Live speed + one-tap unit toggle row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val speedLabel = FormatUtils.formatSpeed(state.speedBytesPerSec, speedUnit)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                    text = speedLabel.ifBlank { "—" },
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = VazirmatnFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            SpeedUnitTogglePill(
                unit = speedUnit,
                onToggle = onToggleSpeedUnit
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Mini real-time speed sparkline chart
        SpeedSparklineChart(
            samples = state.speedHistory,
            peakBytesPerSec = state.peakSpeedBytesPerSec,
            speedUnit = speedUnit,
            isActive = state.phase == DownloadPhase.DOWNLOADING
        )

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedButton(
            onClick = onCancel,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("cancel_active_download_button"),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text(stringResource(R.string.btn_cancel))
        }
    }
}

@Composable
private fun ModernBentoNavCard(
    title: String,
    icon: ImageVector,
    accent: Color,
    selected: Boolean,
    badgeCount: Int?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val megaColors = LocalMegaColors.current
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(26.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(26.dp),
        color = if (selected) accent.copy(alpha = 0.14f) else megaColors.glassSurface,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) accent.copy(alpha = 0.8f) else megaColors.glassBorder
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 20.dp, horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(15.dp))
                        .background(
                            if (selected) accent
                            else accent.copy(alpha = 0.15f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (selected) Color.White else accent,
                        modifier = Modifier.size(23.dp)
                    )
                }
                if (badgeCount != null) {
                    Surface(
                        modifier = Modifier.align(Alignment.TopEnd),
                        shape = CircleShape,
                        color = megaColors.brandGreen
                    ) {
                        Text(
                            text = badgeCount.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun contentIcon(type: ContentType): ImageVector = when (type) {
    ContentType.VIDEO -> Icons.Rounded.VideoLibrary
    ContentType.AUDIO -> Icons.Rounded.AudioFile
    ContentType.IMAGE -> Icons.Rounded.Image
    ContentType.FILE -> Icons.Rounded.InsertDriveFile
}
