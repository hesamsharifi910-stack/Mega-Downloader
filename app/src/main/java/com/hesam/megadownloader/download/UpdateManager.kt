package com.hesam.megadownloader.download

import android.content.Context
import android.os.Build
import com.hesam.megadownloader.R
import com.hesam.megadownloader.data.model.EngineUpdateState
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * yt-dlp updater backed by youtubedl-android's own supported update mechanism
 * ([YoutubeDL.updateYoutubeDL]).
 *
 * Why not download/swap the binary manually? The library tracks the installed
 * yt-dlp version in its own SharedPreferences (`dlpVersion`), and
 * [YoutubeDL.version] only reads that stored value — it never executes the
 * binary. A manual file swap therefore never updates the recorded version:
 * version() stays blank for the bundled build, so any post-swap validation
 * based on version() always "fails" and rolls back, and Settings shows the
 * version as unknown. The library updater downloads the correct
 * lazy-extractors build, installs it where the runtime expects it, and
 * records the new version, so version() and downloads stay consistent.
 *
 * FFmpeg/ffprobe stay bundled; there is no compatible external Android build
 * to update them from, so they are reported honestly as bundled.
 */
class UpdateManager(
    private val context: Context,
    private val hiddenEngineRunner: HiddenEngineRunner,
    @Suppress("UNUSED_PARAMETER") baseOkHttpClient: OkHttpClient
) {

    suspend fun checkAndUpdateYtDlp(
        onState: (EngineUpdateState) -> Unit
    ): EngineUpdateState = withContext(Dispatchers.IO) {
        if (!hiddenEngineRunner.ensureInitialized()) {
            hiddenEngineRunner.appendExternalLog("Updater aborted: runtime failed to initialize.")
            return@withContext EngineUpdateState.Failed(R.string.error_engine_init)
        }

        val activeAbi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty()
        if (activeAbi.isNotBlank() && activeAbi !in SUPPORTED_ABIS) {
            hiddenEngineRunner.appendExternalLog("Updater: ABI $activeAbi not in supported bundle.")
            return@withContext EngineUpdateState.UnsupportedAbi
        }

        val currentVersion = hiddenEngineRunner.readCurrentVersion().trim()

        try {
            onState(EngineUpdateState.CheckingMetadata)
            hiddenEngineRunner.appendExternalLog(
                "Updater: checking for yt-dlp update via youtubedl-android (stable channel), " +
                    "current=${currentVersion.ifBlank { "bundled" }}"
            )
            onState(EngineUpdateState.DownloadingArtifact(0))

            // Blocking network + install work; we are already on Dispatchers.IO.
            // Throws YoutubeDLException (wrapping the real cause) on failure.
            val status = YoutubeDL.getInstance()
                .updateYoutubeDL(context, YoutubeDL.UpdateChannel.STABLE)

            onState(EngineUpdateState.ValidatingEngine)
            val newVersion = hiddenEngineRunner.readCurrentVersion().trim()
            hiddenEngineRunner.refreshComponentVersions()

            when (status) {
                YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE -> {
                    hiddenEngineRunner.appendExternalLog(
                        "Updater: yt-dlp ${newVersion.ifBlank { currentVersion }} is already up to date."
                    )
                    EngineUpdateState.UpToDate
                }
                YoutubeDL.UpdateStatus.DONE -> {
                    hiddenEngineRunner.appendExternalLog(
                        "Updater: updated yt-dlp from ${currentVersion.ifBlank { "bundled" }} " +
                            "to ${newVersion.ifBlank { "latest" }}"
                    )
                    EngineUpdateState.Updated(
                        component = "yt-dlp",
                        fromVersion = currentVersion.ifBlank { "bundled" },
                        toVersion = newVersion.ifBlank { "latest" }
                    )
                }
                else -> {
                    hiddenEngineRunner.appendExternalLog("Updater: unexpected status $status")
                    EngineUpdateState.Failed(R.string.error_update_failed)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: UnknownHostException) {
            hiddenEngineRunner.appendExternalLog(
                "Updater: no internet / host resolution failed: ${e::class.simpleName}: ${e.message.orEmpty()}"
            )
            EngineUpdateState.Failed(R.string.error_no_internet)
        } catch (e: SocketTimeoutException) {
            hiddenEngineRunner.appendExternalLog(
                "Updater: network timeout: ${e::class.simpleName}: ${e.message.orEmpty()}"
            )
            EngineUpdateState.Failed(R.string.error_update_failed)
        } catch (e: Throwable) {
            // Log the real cause (class + message + wrapped cause) to the
            // in-app terminal log instead of swallowing it silently.
            val cause = e.cause
            hiddenEngineRunner.appendExternalLog(
                "Updater error: ${e::class.simpleName}: ${e.message.orEmpty()}" +
                    if (cause != null) {
                        " (cause: ${cause::class.simpleName}: ${cause.message.orEmpty()})"
                    } else {
                        ""
                    }
            )
            EngineUpdateState.Failed(R.string.error_update_failed)
        }
    }

    companion object {
        private val SUPPORTED_ABIS = setOf("arm64-v8a", "armeabi-v7a", "x86_64")
    }
}
