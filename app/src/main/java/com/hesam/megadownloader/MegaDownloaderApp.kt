package com.hesam.megadownloader

import android.app.Application
import androidx.room.Room
import com.hesam.megadownloader.data.local.AppDatabase
import com.hesam.megadownloader.data.preferences.SettingsRepository
import com.hesam.megadownloader.data.repository.DownloadRepository
import com.hesam.megadownloader.download.DownloadCoordinator
import com.hesam.megadownloader.download.HiddenEngineRunner
import com.hesam.megadownloader.download.HttpMediaAnalyzer
import com.hesam.megadownloader.download.UpdateManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class AppContainer(application: Application) {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    val database: AppDatabase = Room.databaseBuilder(
        application,
        AppDatabase::class.java,
        "mega_downloader.db"
    )
        .addMigrations(AppDatabase.MIGRATION_1_2)
        .build()

    val settingsRepository = SettingsRepository(application)
    val downloadRepository = DownloadRepository(application, database.downloadDao())
    val mediaAnalyzer = HttpMediaAnalyzer(okHttpClient)
    val hiddenEngineRunner = HiddenEngineRunner(application)
    val updateManager = UpdateManager(
        context = application,
        hiddenEngineRunner = hiddenEngineRunner,
        baseOkHttpClient = okHttpClient
    )
    val downloadCoordinator = DownloadCoordinator(
        context = application,
        okHttpClient = okHttpClient,
        mediaAnalyzer = mediaAnalyzer,
        hiddenEngineRunner = hiddenEngineRunner,
        downloadRepository = downloadRepository,
        settingsRepository = settingsRepository
    )

    init {
        appScope.launch {
            val ready = hiddenEngineRunner.ensureInitialized()
            if (ready) {
                val versions = hiddenEngineRunner.componentVersions.value
                settingsRepository.setComponentVersions(
                    ytDlpVersion = versions.ytDlpVersion,
                    ffmpegVersion = versions.ffmpegVersion,
                    ffprobeVersion = versions.ffprobeVersion
                )
            }
            downloadCoordinator.reconcileInterruptedOperations()
        }
    }
}

class MegaDownloaderApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
