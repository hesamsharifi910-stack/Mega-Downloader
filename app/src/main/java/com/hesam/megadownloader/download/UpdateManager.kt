package com.hesam.megadownloader.download

import android.content.Context
import android.os.Build
import com.hesam.megadownloader.R
import com.hesam.megadownloader.data.model.EngineUpdateState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Cryptographically verified updater for yt-dlp releases from official GitHub Releases
 * (https://github.com/yt-dlp/yt-dlp), paired with honest runtime checks for bundled FFmpeg.
 *
 * Security invariants:
 * - Allow-listed HTTPS hosts only; redirects verified hop-by-hop.
 * - Downloads artifact + SHA2-256SUMS into app-private staging.
 * - Strict SHA-256 digest match before touching the active runtime binary.
 * - Keeps backup copy, verifies post-swap `--version` execution, and rolls back automatically on failure.
 * - Never downloads desktop Linux/Windows FFmpeg binaries from github.com/ffmpeg/ffmpeg (source mirror only).
 */
class UpdateManager(
    private val context: Context,
    private val hiddenEngineRunner: HiddenEngineRunner,
    baseOkHttpClient: OkHttpClient
) {
    private val json = Json { ignoreUnknownKeys = true }

    private val updateClient: OkHttpClient = baseOkHttpClient.newBuilder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    private data class ReleaseAsset(
        val name: String,
        val downloadUrl: String,
        val sizeBytes: Long
    )

    private data class ReleaseInfo(
        val tagName: String,
        val ytDlpAsset: ReleaseAsset,
        val checksumsAsset: ReleaseAsset
    )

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
        val targetBinary = hiddenEngineRunner.resolveYtDlpBinaryFile()
        if (targetBinary == null) {
            hiddenEngineRunner.appendExternalLog("Updater: could not locate embedded yt-dlp binary.")
            return@withContext EngineUpdateState.Failed(R.string.error_update_rollback)
        }

        val stagingDir = File(context.noBackupFilesDir, "updater_staging").apply {
            if (exists()) deleteRecursively()
            mkdirs()
        }
        val backupFile = File(stagingDir, "yt-dlp.backup")
        var didSwap = false

        try {
            // 1. Fetch official release metadata
            onState(EngineUpdateState.CheckingMetadata)
            hiddenEngineRunner.appendExternalLog("Updater: checking api.github.com/repos/yt-dlp/yt-dlp/releases/latest")
            val releaseJson = fetchTextAllowListed(LATEST_RELEASE_API, MAX_METADATA_BYTES)
                ?: return@withContext EngineUpdateState.Failed(R.string.error_update_failed)

            val release = parseReleaseInfo(releaseJson)
                ?: return@withContext EngineUpdateState.VerificationFailed

            val normalizedRemote = normalizeVersion(release.tagName)
            val normalizedLocal = normalizeVersion(currentVersion)

            if (normalizedLocal.isNotBlank() && normalizedLocal == normalizedRemote) {
                hiddenEngineRunner.appendExternalLog("Updater: yt-dlp $currentVersion is already up to date.")
                hiddenEngineRunner.refreshComponentVersions()
                return@withContext EngineUpdateState.UpToDate
            }

            if (release.ytDlpAsset.sizeBytes <= 0L || release.ytDlpAsset.sizeBytes > MAX_ARTIFACT_BYTES) {
                hiddenEngineRunner.appendExternalLog("Updater: rejected yt-dlp asset size ${release.ytDlpAsset.sizeBytes}")
                return@withContext EngineUpdateState.VerificationFailed
            }

            // 2. Download yt-dlp zipapp + SHA2-256SUMS to app-private staging
            onState(EngineUpdateState.DownloadingArtifact(0))
            val stagedBinary = File(stagingDir, "yt-dlp.staged")
            val stagedSums = File(stagingDir, "SHA2-256SUMS")

            hiddenEngineRunner.appendExternalLog("Updater: downloading yt-dlp ${release.tagName}")
            val binaryOk = downloadFileAllowListed(
                url = release.ytDlpAsset.downloadUrl,
                destFile = stagedBinary,
                expectedMaxBytes = MAX_ARTIFACT_BYTES,
                onProgress = { pct -> onState(EngineUpdateState.DownloadingArtifact(pct)) }
            )
            if (!binaryOk || !stagedBinary.exists() || stagedBinary.length() < MIN_ARTIFACT_BYTES) {
                hiddenEngineRunner.appendExternalLog("Updater: staged yt-dlp download incomplete or too small.")
                return@withContext EngineUpdateState.Failed(R.string.error_update_failed)
            }

            val sumsOk = downloadFileAllowListed(
                url = release.checksumsAsset.downloadUrl,
                destFile = stagedSums,
                expectedMaxBytes = MAX_CHECKSUMS_BYTES,
                onProgress = { }
            )
            if (!sumsOk || !stagedSums.exists()) {
                hiddenEngineRunner.appendExternalLog("Updater: failed to fetch SHA2-256SUMS.")
                return@withContext EngineUpdateState.VerificationFailed
            }

            // 3. Strictly verify SHA-256 checksum
            onState(EngineUpdateState.VerifyingChecksum)
            val expectedHash = parseSha256ForAsset(stagedSums, YTDLP_ASSET_NAME)
            val actualHash = computeSha256Hex(stagedBinary)

            if (expectedHash.isNullOrBlank() || !expectedHash.equals(actualHash, ignoreCase = true)) {
                hiddenEngineRunner.appendExternalLog("Updater: SHA-256 verification failed!")
                return@withContext EngineUpdateState.VerificationFailed
            }
            hiddenEngineRunner.appendExternalLog("Updater: SHA-256 verified OK (${actualHash.take(12)}...).")

            // 4. Backup current binary & perform atomic swap + live --version validation
            onState(EngineUpdateState.ValidatingEngine)
            if (targetBinary.exists()) {
                targetBinary.copyTo(backupFile, overwrite = true)
            }

            val tempAdjacent = File(targetBinary.parentFile ?: return@withContext EngineUpdateState.Failed(R.string.error_update_rollback), "yt-dlp.new")
            stagedBinary.copyTo(tempAdjacent, overwrite = true)
            tempAdjacent.setReadable(true, false)
            tempAdjacent.setExecutable(true, false)

            if (!tempAdjacent.renameTo(targetBinary)) {
                tempAdjacent.copyTo(targetBinary, overwrite = true)
                tempAdjacent.delete()
            }
            targetBinary.setReadable(true, false)
            targetBinary.setExecutable(true, false)
            didSwap = true

            val validatedVersion = hiddenEngineRunner.validateYtDlpVersionAfterSwap()
            if (validatedVersion.isNullOrBlank()) {
                hiddenEngineRunner.appendExternalLog("Updater: post-swap validation failed! Rolling back.")
                rollback(backupFile, targetBinary)
                return@withContext EngineUpdateState.Failed(R.string.error_update_rollback)
            }

            hiddenEngineRunner.refreshComponentVersions()
            hiddenEngineRunner.appendExternalLog(
                "Updater: updated yt-dlp from ${currentVersion.ifBlank { "bundled" }} to $validatedVersion"
            )
            EngineUpdateState.Updated(
                component = "yt-dlp",
                fromVersion = currentVersion.ifBlank { "bundled" },
                toVersion = validatedVersion
            )
        } catch (_: UnknownHostException) {
            if (didSwap) rollback(backupFile, targetBinary)
            hiddenEngineRunner.appendExternalLog("Updater: no internet / host resolution failed.")
            EngineUpdateState.Failed(R.string.error_no_internet)
        } catch (_: SocketTimeoutException) {
            if (didSwap) rollback(backupFile, targetBinary)
            hiddenEngineRunner.appendExternalLog("Updater: network timeout.")
            EngineUpdateState.Failed(R.string.error_update_failed)
        } catch (e: Throwable) {
            if (didSwap) rollback(backupFile, targetBinary)
            hiddenEngineRunner.appendExternalLog("Updater error: ${e::class.simpleName}")
            EngineUpdateState.Failed(R.string.error_update_rollback)
        } finally {
            runCatching { stagingDir.deleteRecursively() }
        }
    }

    private fun rollback(backupFile: File, targetBinary: File) {
        runCatching {
            if (backupFile.exists()) {
                backupFile.copyTo(targetBinary, overwrite = true)
                targetBinary.setReadable(true, false)
                targetBinary.setExecutable(true, false)
                hiddenEngineRunner.appendExternalLog("Updater: restored previous yt-dlp binary.")
            }
        }
    }

    private fun parseReleaseInfo(rawJson: String): ReleaseInfo? {
        return runCatching {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val tagName = root["tag_name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (tagName.isBlank()) return@runCatching null

            val assets = root["assets"] as? JsonArray ?: return@runCatching null
            var ytDlpAsset: ReleaseAsset? = null
            var sumsAsset: ReleaseAsset? = null

            for (elem in assets) {
                val obj = elem.jsonObject
                val name = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val url = obj["browser_download_url"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val size = obj["size"]?.jsonPrimitive?.longOrNull ?: 0L
                if (!isAllowListedHttpsUrl(url)) continue
                when (name) {
                    YTDLP_ASSET_NAME -> ytDlpAsset = ReleaseAsset(name, url, size)
                    CHECKSUMS_ASSET_NAME -> sumsAsset = ReleaseAsset(name, url, size)
                }
            }

            if (ytDlpAsset == null || sumsAsset == null) null
            else ReleaseInfo(tagName, ytDlpAsset, sumsAsset)
        }.getOrNull()
    }

    private fun fetchTextAllowListed(startUrl: String, maxBytes: Long): String? {
        var currentUrl = startUrl
        repeat(MAX_REDIRECTS) {
            if (!isAllowListedHttpsUrl(currentUrl)) return null
            val request = Request.Builder()
                .url(currentUrl)
                .get()
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", USER_AGENT)
                .build()

            updateClient.newCall(request).execute().use { response ->
                if (response.isRedirect) {
                    val loc = response.header("Location") ?: return null
                    val next = response.request.url.resolve(loc)?.toString() ?: return null
                    currentUrl = next
                    return@use
                }
                if (!response.isSuccessful) return null
                val body = response.body ?: return null
                val contentLength = body.contentLength()
                if (contentLength > maxBytes) return null
                val bytes = body.bytes()
                if (bytes.size.toLong() > maxBytes) return null
                return String(bytes, Charsets.UTF_8)
            }
        }
        return null
    }

    private fun downloadFileAllowListed(
        url: String,
        destFile: File,
        expectedMaxBytes: Long,
        onProgress: (Int) -> Unit
    ): Boolean {
        var currentUrl = url
        repeat(MAX_REDIRECTS) {
            if (!isAllowListedHttpsUrl(currentUrl)) return false
            val request = Request.Builder()
                .url(currentUrl)
                .get()
                .header("User-Agent", USER_AGENT)
                .build()

            updateClient.newCall(request).execute().use { response ->
                if (response.isRedirect) {
                    val loc = response.header("Location") ?: return false
                    val next = response.request.url.resolve(loc)?.toString() ?: return false
                    currentUrl = next
                    return@use
                }
                if (!response.isSuccessful) return false
                val body = response.body ?: return false
                val totalLength = body.contentLength()
                if (totalLength > expectedMaxBytes) return false

                var copied = 0L
                val buffer = ByteArray(16 * 1024)
                var lastPct = -1

                FileOutputStream(destFile).use { out ->
                    body.byteStream().use { input ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            copied += read
                            if (copied > expectedMaxBytes) return false
                            out.write(buffer, 0, read)
                            if (totalLength > 0L) {
                                val pct = ((copied * 100L) / totalLength).toInt().coerceIn(0, 100)
                                if (pct != lastPct) {
                                    lastPct = pct
                                    onProgress(pct)
                                }
                            }
                        }
                    }
                    out.flush()
                }
                return copied > 0L
            }
        }
        return false
    }

    private fun parseSha256ForAsset(sumsFile: File, assetName: String): String? {
        return runCatching {
            sumsFile.useLines(Charsets.UTF_8) { lines ->
                for (raw in lines) {
                    val parts = raw.trim().split(Regex("\\s+"))
                    if (parts.size >= 2) {
                        val hash = parts[0].trim()
                        val file = parts[1].trim().removePrefix("*")
                        if (file == assetName && SHA256_HEX_REGEX.matches(hash)) {
                            return@useLines hash
                        }
                    }
                }
                null
            }
        }.getOrNull()
    }

    private fun computeSha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { b -> "%02x".format(b) }
    }

    private fun isAllowListedHttpsUrl(rawUrl: String): Boolean {
        val uri = runCatching { java.net.URI(rawUrl) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        val host = uri.host?.lowercase(Locale.US) ?: return false
        return host in ALLOW_LISTED_HOSTS
    }

    private fun normalizeVersion(raw: String): String {
        return raw.trim().removePrefix("v").removePrefix("V")
    }

    companion object {
        private const val LATEST_RELEASE_API = "https://api.github.com/repos/yt-dlp/yt-dlp/releases/latest"
        private const val YTDLP_ASSET_NAME = "yt-dlp"
        private const val CHECKSUMS_ASSET_NAME = "SHA2-256SUMS"
        private const val USER_AGENT = "MegaDownloader/1.0 (Android)"
        private const val MAX_REDIRECTS = 6
        private const val MAX_METADATA_BYTES = 1L * 1024L * 1024L
        private const val MAX_CHECKSUMS_BYTES = 2L * 1024L * 1024L
        private const val MIN_ARTIFACT_BYTES = 100L * 1024L
        private const val MAX_ARTIFACT_BYTES = 25L * 1024L * 1024L

        private val SHA256_HEX_REGEX = Regex("^[0-9a-fA-F]{64}$")
        private val SUPPORTED_ABIS = setOf("arm64-v8a", "armeabi-v7a", "x86_64")
        private val ALLOW_LISTED_HOSTS = setOf(
            "api.github.com",
            "github.com",
            "objects.githubusercontent.com",
            "release-assets.githubusercontent.com"
        )
    }
}
