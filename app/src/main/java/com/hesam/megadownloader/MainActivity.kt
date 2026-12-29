package com.hesam.megadownloader

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.hesam.megadownloader.data.model.ThemeMode
import com.hesam.megadownloader.ui.MegaViewModel
import com.hesam.megadownloader.ui.components.AmbientLightingBackground
import com.hesam.megadownloader.ui.components.ThemeWaveOverlay
import com.hesam.megadownloader.ui.screens.DownloaderScreen
import com.hesam.megadownloader.ui.screens.DownloadsScreen
import com.hesam.megadownloader.ui.screens.FirstLaunchSetupScreen
import com.hesam.megadownloader.ui.screens.HelpScreen
import com.hesam.megadownloader.ui.screens.SettingsScreen
import com.hesam.megadownloader.ui.screens.SplashScreen
import com.hesam.megadownloader.ui.theme.HesamGreenBright
import com.hesam.megadownloader.ui.theme.MegaDownloaderTheme
import com.hesam.megadownloader.ui.theme.MoonBlue
import com.hesam.megadownloader.ui.theme.SunAmber
import kotlinx.serialization.Serializable

@Serializable
private object RouteSplash

@Serializable
private object RouteSetup

@Serializable
private object RouteDownloader

@Serializable
private object RouteDownloads

@Serializable
private object RouteSettings

@Serializable
private object RouteHelp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val appContainer = (application as MegaDownloaderApp).container

        setContent {
            val viewModel: MegaViewModel = viewModel(
                factory = MegaViewModel.Factory(applicationContext, appContainer)
            )
            MegaDownloaderRoot(
                viewModel = viewModel,
                onExitApp = {
                    // Closes UI without cancelling any active foreground download service (Section 32)
                    finish()
                }
            )
        }
    }
}

@Composable
private fun MegaDownloaderRoot(
    viewModel: MegaViewModel,
    onExitApp: () -> Unit
) {
    val settingsState by viewModel.settings.collectAsStateWithLifecycle()
    val downloadState by viewModel.downloadState.collectAsStateWithLifecycle()
    val batchQueue by viewModel.batchQueue.collectAsStateWithLifecycle()
    val isBatchRunning by viewModel.isBatchRunning.collectAsStateWithLifecycle()
    val batchInput by viewModel.batchInput.collectAsStateWithLifecycle()
    val isBatchMode by viewModel.isBatchMode.collectAsStateWithLifecycle()
    val urlInput by viewModel.urlInput.collectAsStateWithLifecycle()
    val allDownloads by viewModel.allDownloads.collectAsStateWithLifecycle()
    val filteredDownloads by viewModel.filteredDownloads.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val themeWaveTrigger by viewModel.themeWaveTrigger.collectAsStateWithLifecycle()
    val engineUpdateState by viewModel.engineUpdateState.collectAsStateWithLifecycle()
    val installedYtDlpVersion by viewModel.installedYtDlpVersion.collectAsStateWithLifecycle()
    val componentVersions by viewModel.componentVersions.collectAsStateWithLifecycle()
    val missingRecordIds by viewModel.missingRecordIds.collectAsStateWithLifecycle()
    val runnerLogLines by viewModel.runnerLogLines.collectAsStateWithLifecycle()

    val currentSettings = settingsState
    val speedUnit = currentSettings?.speedUnit ?: com.hesam.megadownloader.data.model.SpeedUnit.MB_PER_SEC
    val isDark = currentSettings?.themeMode == ThemeMode.DARK
    val animateBlobs = currentSettings?.animateBackground ?: true

    val snackbarHostState = remember { SnackbarHostState() }
    val navController = rememberNavController()
    val context = androidx.compose.ui.platform.LocalContext.current

    LaunchedEffect(Unit) {
        viewModel.messages.collect { resId ->
            snackbarHostState.showSnackbar(context.getString(resId))
        }
    }

    MegaDownloaderTheme(darkTheme = isDark) {
        AmbientLightingBackground(
            animateBlobs = animateBlobs,
            isDark = isDark
        ) {
            Scaffold(
                containerColor = Color.Transparent,
                snackbarHost = {
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier.navigationBarsPadding()
                    )
                }
            ) { _ ->
                Box(modifier = Modifier.fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = RouteSplash,
                        enterTransition = {
                            fadeIn(tween(280)) + slideInHorizontally(tween(280)) { it / 12 }
                        },
                        exitTransition = {
                            fadeOut(tween(200)) + slideOutHorizontally(tween(200)) { -it / 14 }
                        },
                        popEnterTransition = {
                            fadeIn(tween(260)) + slideInHorizontally(tween(260)) { -it / 12 }
                        },
                        popExitTransition = {
                            fadeOut(tween(200)) + slideOutHorizontally(tween(200)) { it / 14 }
                        }
                    ) {
                        composable<RouteSplash> {
                            SplashScreen(
                                isReady = currentSettings != null,
                                onFinished = {
                                    val dest: Any = if (currentSettings?.firstSetupCompleted == true) {
                                        RouteDownloader
                                    } else {
                                        RouteSetup
                                    }
                                    navController.navigate(dest) {
                                        popUpTo<RouteSplash> { inclusive = true }
                                    }
                                }
                            )
                        }

                        composable<RouteSetup> {
                            FirstLaunchSetupScreen(
                                onSaveFolder = viewModel::saveDownloadFolder,
                                onFolderDisplayName = viewModel::folderDisplayName,
                                onCompleteSetup = { name, folderUri ->
                                    viewModel.completeFirstSetup(name, folderUri)
                                    navController.navigate(RouteDownloader) {
                                        popUpTo<RouteSetup> { inclusive = true }
                                    }
                                }
                            )
                        }

                        composable<RouteDownloader> {
                            DownloaderScreen(
                                urlInput = urlInput,
                                batchInput = batchInput,
                                isBatchMode = isBatchMode,
                                batchQueue = batchQueue,
                                isBatchRunning = isBatchRunning,
                                speedUnit = speedUnit,
                                downloadState = downloadState,
                                downloadsCount = allDownloads.size,
                                onUrlChange = viewModel::updateUrlInput,
                                onBatchInputChange = viewModel::updateBatchInput,
                                onSelectBatchMode = viewModel::setBatchMode,
                                onAddBatchToQueue = viewModel::addBatchUrlsToQueue,
                                onStartBatchQueue = viewModel::startBatchQueue,
                                onStopBatchQueue = viewModel::stopBatchQueue,
                                onSkipCurrentBatchItem = viewModel::skipCurrentBatchItem,
                                onClearFinishedBatchItems = viewModel::clearFinishedBatchItems,
                                onRemoveBatchItem = viewModel::removeBatchItem,
                                onRetryBatchItem = viewModel::retryBatchItem,
                                onToggleSpeedUnit = viewModel::toggleSpeedUnit,
                                onStartAnalysis = viewModel::startAnalysis,
                                onSelectOption = viewModel::selectMediaOption,
                                onConfirmDownload = viewModel::confirmDownload,
                                onCancelDownload = viewModel::cancelActiveDownload,
                                onRetryDownload = viewModel::retryLastDownload,
                                onNewDownload = viewModel::startNewDownload,
                                onOpenCompletedFile = viewModel::openDownloadedFile,
                                onReauthorizeFolder = viewModel::saveDownloadFolder,
                                onToggleTheme = viewModel::toggleTheme,
                                onOpenDownloads = { navController.navigate(RouteDownloads) },
                                onOpenSettings = { navController.navigate(RouteSettings) },
                                onOpenHelp = { navController.navigate(RouteHelp) },
                                onExitApp = onExitApp
                            )
                        }

                        composable<RouteDownloads> {
                            DownloadsScreen(
                                items = filteredDownloads,
                                totalCount = allDownloads.size,
                                missingRecordIds = missingRecordIds,
                                searchQuery = searchQuery,
                                selectedCategory = selectedCategory,
                                sortMode = currentSettings?.sortMode ?: com.hesam.megadownloader.data.model.SortMode.DATE,
                                onReconcileFiles = viewModel::reconcileDownloadedFiles,
                                onSearchChange = viewModel::updateSearchQuery,
                                onSelectCategory = viewModel::selectCategory,
                                onCycleSortMode = viewModel::cycleSortMode,
                                onOpenFile = { rec ->
                                    viewModel.openDownloadedFile(rec.localUri, rec.mimeType)
                                },
                                onShareFile = viewModel::shareRecord,
                                onRenameFile = viewModel::renameRecord,
                                onDeleteFile = viewModel::deleteRecord,
                                onCopiedMessage = { viewModel.notifyMessage(R.string.msg_url_copied) },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable<RouteSettings> {
                            val prefs = currentSettings ?: com.hesam.megadownloader.data.preferences.AppSettings()
                            SettingsScreen(
                                settings = prefs,
                                folderName = viewModel.folderDisplayName(prefs.downloadFolderUri),
                                folderAccessValid = viewModel.hasValidFolderAccess(prefs.downloadFolderUri),
                                isDownloadActive = downloadState.isActiveTransfer,
                                installedYtDlpVersion = installedYtDlpVersion,
                                componentVersions = componentVersions,
                                engineUpdateState = engineUpdateState,
                                runnerLogLines = runnerLogLines,
                                onSelectFolder = viewModel::saveDownloadFolder,
                                onSetVideoQuality = viewModel::setDefaultVideoQuality,
                                onSetAudioQuality = viewModel::setDefaultAudioQuality,
                                onSetSpeedUnit = viewModel::setSpeedUnit,
                                onSetNetworkPolicy = viewModel::setNetworkPolicy,
                                onSetThemeMode = viewModel::setThemeMode,
                                onSetAnimateBackground = viewModel::setAnimateBackground,
                                onSetShowDebugRunnerLog = viewModel::setShowDebugRunnerLog,
                                onUpdateLibraries = viewModel::updateYtDlpLibraries,
                                onClearRunnerLogs = viewModel::clearRunnerLogs,
                                onLogCopiedMessage = { viewModel.notifyMessage(R.string.msg_log_copied) },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable<RouteHelp> {
                            HelpScreen(onBack = { navController.popBackStack() })
                        }
                    }

                    ThemeWaveOverlay(
                        triggerKey = themeWaveTrigger,
                        waveColor = if (isDark) MoonBlue else SunAmber
                    )
                }
            }
        }
    }
}
