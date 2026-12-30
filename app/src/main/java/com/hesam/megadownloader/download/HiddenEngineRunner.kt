package com.hesam.megadownloader.download

import android.content.Context
import android.net.Uri
import android.os.Build
import android.webkit.MimeTypeMap
import com.hesam.megadownloader.R
import com.hesam.megadownloader.data.model.AnalyzedMedia
import com.hesam.megadownloader.data.model.ContentType
import com.hesam.megadownloader.data.model.DownloadError
import com.hesam.megadownloader.data.model.EngineComponentVersions
import com.hesam.megadownloader.data.model.FormatUtils
import com.hesam.megadownloader.data.model.MediaStreamOption
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLException
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

data class EngineProgressEvent(
    val percent: Int,
    val downloadedBytes: Long,
    val totalBytes: Long,
    val speedBytesPerSec: Long,
    val etaSeconds: Long? = null,
    val isProcessing: Boolean
)

sealed interface YtDlpDownloadResult {
    data class Success(val outputFile: File, val mimeType: String) : YtDlpDownloadResult
    data class Failed(val error: DownloadError) : YtDlpDownloadResult
}

/**
 * Hidden internal command runner backed by bundled Python + yt-dlp + FFmpeg + ffprobe + QuickJS.
 * - Never executes arbitrary shell strings; passes strictly parameterized arguments with `--` before URLs.
 * - Captures bounded, redacted execution output into an in-memory ring buffer exposed
 *   only when the user enables the optional Debug Runner Log toggle in Settings.
 */
class HiddenEngineRunner(private val context: Context) {

    private val initMutex = Mutex()
    private var isInitialized = false

    private val _logLines = MutableStateFlow<List<String>>(emptyList())
    val logLines: StateFlow<List<String>> = _logLines.asStateFlow()

    private val _installedVersion = MutableStateFlow("")
    val installedVersion: StateFlow<String> = _installedVersion.asStateFlow()

    private val _componentVersions = MutableStateFlow(
        EngineComponentVersions(activeAbi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty())
    )
    val componentVersions: StateFlow<EngineComponentVersions> = _componentVersions.asStateFlow()

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun ensureInitialized(): Boolean = initMutex.withLock {
        if (isInitialized) return@withLock true
        withContext(Dispatchers.IO) {
            try {
                appendLog("Initializing embedded yt-dlp runtime...")
                YoutubeDL.getInstance().init(context)
                appendLog("Initializing embedded FFmpeg runtime...")
                FFmpeg.getInstance().init(context)
                isInitialized = true
                val versions = queryComponentVersionsInternal()
                _installedVersion.value = versions.ytDlpVersion
                _componentVersions.value = versions
                appendLog(
                    "Engine ready. abi=${versions.activeAbi}, yt-dlp=${versions.ytDlpVersion.ifBlank { "bundled" }}, " +
                        "ffmpeg=${versions.ffmpegVersion.ifBlank { "bundled" }}, ffprobe=${versions.ffprobeVersion.ifBlank { "bundled" }}"
                )
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: YoutubeDLException) {
                // Do not latch the failure: a later attempt may succeed
                // (e.g. after storage is freed or the binary is updated).
                appendLog("Engine init error: ${e::class.simpleName}: ${sanitizeLine(e.message.orEmpty())}")
                false
            } catch (e: Throwable) {
                appendLog("Unexpected init failure: ${e::class.simpleName}: ${sanitizeLine(e.message.orEmpty())}")
                false
            }
        }
    }

    fun clearLogs() {
        _logLines.value = emptyList()
    }

    fun appendExternalLog(message: String) {
        appendLog(sanitizeLine(message))
    }

    suspend fun readCurrentVersion(): String = withContext(Dispatchers.IO) {
        if (!ensureInitialized()) return@withContext _installedVersion.value
        val ver = runCatching { YoutubeDL.getInstance().version(context) }.getOrNull().orEmpty().trim()
        if (ver.isNotBlank()) _installedVersion.value = ver
        ver
    }

    suspend fun refreshComponentVersions(): EngineComponentVersions = withContext(Dispatchers.IO) {
        val versions = queryComponentVersionsInternal()
        if (versions.ytDlpVersion.isNotBlank()) {
            _installedVersion.value = versions.ytDlpVersion
        }
        _componentVersions.value = versions
        versions
    }

    /**
     * Locates the exact yt-dlp executable script managed by youtubedl-android inside noBackupFilesDir.
     */
    fun resolveYtDlpBinaryFile(): File? {
        val baseDir = File(context.noBackupFilesDir, "youtubedl-android")
        val primary = File(baseDir, "yt-dlp/yt-dlp")
        if (primary.exists() && primary.isFile) return primary
        return baseDir.walkTopDown()
            .maxDepth(4)
            .firstOrNull { it.isFile && it.name == "yt-dlp" }
    }

    /**
     * Executes a real `--version` check via the embedded runtime after UpdateManager swaps yt-dlp.
     */
    suspend fun validateYtDlpVersionAfterSwap(): String? = withContext(Dispatchers.IO) {
        runCatching {
            val ver = YoutubeDL.getInstance().version(context)?.trim()
            if (!ver.isNullOrBlank()) {
                _installedVersion.value = ver
                ver
            } else {
                null
            }
        }.onFailure { err ->
            appendLog("Post-swap validation error: ${sanitizeLine(err.message.orEmpty())}")
        }.getOrNull()
    }

    private fun queryComponentVersionsInternal(): EngineComponentVersions {
        val ytDlpVer = runCatching {
            YoutubeDL.getInstance().version(context)?.trim().orEmpty()
        }.getOrDefault("")
        val ffmpegVer = readNativeToolVersion("libffmpeg.so", "ffmpeg version ")
        val ffprobeVer = readNativeToolVersion("libffprobe.so", "ffprobe version ")
        return EngineComponentVersions(
            ytDlpVersion = ytDlpVer,
            ffmpegVersion = ffmpegVer,
            ffprobeVersion = ffprobeVer,
            activeAbi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty(),
            ffmpegSourceOnlyNotice = true
        )
    }

    private fun readNativeToolVersion(libName: String, prefix: String): String {
        return runCatching {
            val nativeDir = File(context.applicationInfo.nativeLibraryDir)
            val binary = File(nativeDir, libName)
            if (!binary.exists()) return@runCatching ""
            val ffmpegPkgLib = File(context.noBackupFilesDir, "youtubedl-android/packages/ffmpeg/usr/lib")
            val ldPath = buildList {
                add(nativeDir.absolutePath)
                if (ffmpegPkgLib.exists()) add(ffmpegPkgLib.absolutePath)
            }.joinToString(":")

            val pb = ProcessBuilder(binary.absolutePath, "-version").apply {
                redirectErrorStream(true)
                environment()["LD_LIBRARY_PATH"] = ldPath
            }
            val process = pb.start()
            val finished = process.waitFor(4, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                return@runCatching ""
            }
            val firstLine = process.inputStream.bufferedReader().use { it.readLine() }.orEmpty().trim()
            if (firstLine.isBlank()) return@runCatching ""
            val cleaned = if (firstLine.startsWith(prefix, ignoreCase = true)) {
                firstLine.substring(prefix.length).substringBefore(' ')
            } else {
                firstLine.substringAfter("version ", "").substringBefore(' ')
            }
            cleaned.take(32)
        }.getOrDefault("")
    }

    suspend fun analyzeUrl(url: String): AnalysisResult = withContext(Dispatchers.IO) {
        val trimmed = url.trim()
        if (!isValidHttpsUrl(trimmed)) {
            return@withContext AnalysisResult.Error(DownloadError(R.string.error_invalid_url))
        }
        if (!ensureInitialized()) {
            return@withContext AnalysisResult.Error(DownloadError(R.string.error_engine_init))
        }

        try {
            appendLog("Analyzing metadata via yt-dlp: ${redactHostOnly(trimmed)}")
            val request = YoutubeDLRequest(trimmed).apply {
                addOption("--dump-single-json")
                addOption("--no-download")
                addOption("--no-playlist")
                addOption("--no-warnings")
                addOption("--skip-download")
                addOption("--")
            }
            val response = YoutubeDL.getInstance().execute(request)
            val stdout = response.out.trim()
            if (stdout.isBlank()) {
                appendLog("Empty metadata output. stderr=${sanitizeLine(response.err)}")
                return@withContext AnalysisResult.Error(mapEngineError(response.err))
            }
            val parsed = parseMetadataJson(stdout, trimmed)
            if (parsed != null) {
                appendLog(
                    "Detected ${parsed.contentType.name} with ${parsed.options.size} real option(s)."
                )
                AnalysisResult.Success(parsed)
            } else {
                appendLog("No usable formats found in metadata.")
                AnalysisResult.Error(DownloadError(R.string.error_unsupported_content))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: YoutubeDLException) {
            val msg = e.message.orEmpty()
            appendLog("Analysis failed: ${e::class.simpleName}: ${sanitizeLine(msg)}")
            AnalysisResult.Error(mapEngineError(msg))
        } catch (e: Throwable) {
            appendLog("Analysis error: ${e::class.simpleName}: ${sanitizeLine(e.message.orEmpty())}")
            AnalysisResult.Error(mapEngineError(e.message.orEmpty()))
        }
    }

    suspend fun executeDownload(
        url: String,
        option: MediaStreamOption,
        contentType: ContentType,
        stagingDir: File,
        processId: String,
        onProgress: (EngineProgressEvent) -> Unit
    ): YtDlpDownloadResult = withContext(Dispatchers.IO) {
        if (!isValidHttpsUrl(url)) {
            return@withContext YtDlpDownloadResult.Failed(DownloadError(R.string.error_invalid_url))
        }
        if (!ensureInitialized()) {
            return@withContext YtDlpDownloadResult.Failed(DownloadError(R.string.error_engine_init))
        }
        if (!stagingDir.exists()) stagingDir.mkdirs()

        try {
            val outputTemplate = File(stagingDir, "%(title).80s.%(ext)s").absolutePath
            val request = YoutubeDLRequest(url).apply {
                addOption("--no-playlist")
                addOption("--no-mtime")
                addOption("--newline")
                addOption("--no-warnings")
                addOption("-o", outputTemplate)

                if (contentType == ContentType.AUDIO && option.extractAudioFormat != null) {
                    addOption("-x")
                    addOption("--audio-format", option.extractAudioFormat)
                    if (!option.extractAudioFormat.equals("wav", ignoreCase = true)) {
                        option.audioBitrateKbps?.let { kbps ->
                            addOption("--audio-quality", "${kbps}K")
                        }
                    }
                    option.ytDlpFormatSelector?.let { selector ->
                        addOption("-f", selector)
                    }
                } else {
                    option.ytDlpFormatSelector?.let { selector ->
                        addOption("-f", selector)
                    }
                    val extLower = option.format.lowercase(Locale.US)
                    if (contentType == ContentType.VIDEO && extLower in setOf("mp4", "webm", "mkv")) {
                        addOption("--merge-output-format", extLower)
                    }
                }
                addOption("--")
            }

            appendLog(
                "Starting job $processId (${contentType.name} / ${option.format} / ${option.quality})"
            )

            var lastKnownTotal = option.sizeBytes ?: -1L
            var lastKnownDownloaded = 0L
            var lastKnownSpeed = 0L
            var lastKnownEta: Long? = null
            var sawPostProcessing = false

            val response = YoutubeDL.getInstance().execute(
                request = request,
                processId = processId
            ) { progress, _, line ->
                if (!line.isNullOrBlank()) {
                    val lower = line.lowercase(Locale.US)
                    if (
                        lower.contains("[merger]") ||
                        lower.contains("[extractaudio]") ||
                        lower.contains("[ffmpeg]") ||
                        lower.contains("[videoconvertor]")
                    ) {
                        sawPostProcessing = true
                        appendLog(sanitizeLine(line))
                        onProgress(
                            EngineProgressEvent(
                                percent = 100,
                                downloadedBytes = lastKnownDownloaded,
                                totalBytes = lastKnownTotal,
                                speedBytesPerSec = 0L,
                                etaSeconds = null,
                                isProcessing = true
                            )
                        )
                        return@execute
                    }

                    parseProgressLine(line)?.let { parsed ->
                        if (parsed.totalBytes > 0L) lastKnownTotal = parsed.totalBytes
                        if (parsed.downloadedBytes > 0L) lastKnownDownloaded = parsed.downloadedBytes
                        if (parsed.speedBytesPerSec > 0L) lastKnownSpeed = parsed.speedBytesPerSec
                        if (parsed.etaSeconds != null) lastKnownEta = parsed.etaSeconds
                    }
                }

                val pct = if (progress >= 0f) progress.toInt().coerceIn(0, 99) else -1
                if (lastKnownTotal > 0L && pct >= 0) {
                    val est = (lastKnownTotal * pct) / 100L
                    if (est > lastKnownDownloaded) lastKnownDownloaded = est
                }

                val computedEta = lastKnownEta ?: if (
                    lastKnownTotal > lastKnownDownloaded && lastKnownSpeed > 0L
                ) {
                    ((lastKnownTotal - lastKnownDownloaded) / lastKnownSpeed).takeIf { it > 0L }
                } else {
                    null
                }

                onProgress(
                    EngineProgressEvent(
                        percent = pct,
                        downloadedBytes = lastKnownDownloaded,
                        totalBytes = lastKnownTotal,
                        speedBytesPerSec = lastKnownSpeed,
                        etaSeconds = if (sawPostProcessing) null else computedEta,
                        isProcessing = sawPostProcessing
                    )
                )
            }

            if (response.exitCode != 0) {
                appendLog("Job $processId exited with code ${response.exitCode}: ${sanitizeLine(response.err)}")
                return@withContext YtDlpDownloadResult.Failed(mapEngineError(response.err))
            }

            val outputFile = stagingDir.listFiles()
                ?.filter { it.isFile && !it.name.endsWith(".part") && !it.name.endsWith(".ytdl") && it.length() > 0L }
                ?.maxByOrNull { it.lastModified() }

            if (outputFile == null) {
                appendLog("Job $processId finished without a verified output file.")
                return@withContext YtDlpDownloadResult.Failed(
                    DownloadError(R.string.error_download_failed_restart)
                )
            }

            val ext = outputFile.extension.lowercase(Locale.US)
            val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
                ?: option.mimeType.ifBlank { "application/octet-stream" }
            appendLog("Job $processId verified output (${FormatUtils.formatBytes(outputFile.length())})")
            YtDlpDownloadResult.Success(outputFile, mime)
        } catch (e: CancellationException) {
            throw e
        } catch (e: YoutubeDLException) {
            appendLog("Job $processId failed: ${e::class.simpleName}: ${sanitizeLine(e.message.orEmpty())}")
            YtDlpDownloadResult.Failed(mapEngineError(e.message.orEmpty()))
        } catch (e: Throwable) {
            appendLog("Job $processId error: ${e::class.simpleName}: ${sanitizeLine(e.message.orEmpty())}")
            YtDlpDownloadResult.Failed(mapEngineError(e.message.orEmpty()))
        }
    }

    fun cancelProcess(processId: String) {
        runCatching {
            YoutubeDL.getInstance().destroyProcessById(processId)
            appendLog("Cancelled job $processId")
        }
    }

    private fun parseMetadataJson(rawJson: String, originalUrl: String): AnalyzedMedia? {
        val root = runCatching {
            json.parseToJsonElement(rawJson).jsonObject
        }.getOrNull() ?: return null

        val title = root["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            .ifBlank { Uri.parse(originalUrl).host ?: "media" }
        val thumbnail = root["thumbnail"]?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.startsWith("https://") }
        val host = Uri.parse(originalUrl).host
            ?: root["extractor_key"]?.jsonPrimitive?.contentOrNull
            ?: "source"
        val durationSeconds = root["duration"]?.jsonPrimitive?.doubleOrNull
            ?.takeIf { it > 0.0 }?.toLong()

        val formats = root["formats"] as? JsonArray ?: JsonArray(emptyList())
        val videoOptions = mutableListOf<MediaStreamOption>()
        val audioSourceExists = formats.any { elem ->
            val obj = elem.jsonObject
            val acodec = obj["acodec"]?.jsonPrimitive?.contentOrNull
            !acodec.isNullOrBlank() && acodec != "none"
        }

        // Collect REAL distinct heights + container options offered by source
        val heightsByExt = linkedMapOf<Int, MutableSet<String>>()
        val bestSizeByKey = mutableMapOf<String, Long>()
        var bestAudioSize: Long? = null

        for (element in formats) {
            val obj = element as? JsonObject ?: continue
            val vcodec = obj["vcodec"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val acodec = obj["acodec"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val ext = obj["ext"]?.jsonPrimitive?.contentOrNull?.lowercase(Locale.US).orEmpty()
            val size = obj["filesize"]?.jsonPrimitive?.longOrNull
                ?: obj["filesize_approx"]?.jsonPrimitive?.longOrNull

            if (vcodec.isNotBlank() && vcodec != "none") {
                val height = obj["height"]?.jsonPrimitive?.intOrNull ?: continue
                if (height < 144) continue
                val normalizedExt = when (ext) {
                    "mp4", "m4v" -> "mp4"
                    "webm" -> "webm"
                    "mkv" -> "mkv"
                    else -> "mp4"
                }
                val set = heightsByExt.getOrPut(height) { linkedSetOf() }
                set.add(normalizedExt)
                if (size != null && size > 0L) {
                    val key = "${height}_$normalizedExt"
                    val prev = bestSizeByKey[key] ?: 0L
                    if (size > prev) bestSizeByKey[key] = size
                }
            } else if (acodec.isNotBlank() && acodec != "none" && size != null && size > 0L) {
                if (bestAudioSize == null || size > bestAudioSize) {
                    bestAudioSize = size
                }
            }
        }

        val sortedHeights = heightsByExt.keys.sorted()
        for (height in sortedHeights) {
            val exts = heightsByExt[height].orEmpty()
            for (ext in exts) {
                // height<= (not exact height=) so a missing exact rendition
                // falls back to the closest lower one instead of failing with
                // "Requested format is not available"; final /best is a last resort.
                val selector = if (ext == "webm") {
                    "bestvideo[height<=$height][ext=webm]+bestaudio[ext=webm]/bestvideo[height<=$height]+bestaudio/best[height<=$height]/best"
                } else {
                    "bestvideo[height<=$height][ext=mp4]+bestaudio[ext=m4a]/bestvideo[height<=$height]+bestaudio/best[height<=$height]/best"
                }
                val approxVideoSize = bestSizeByKey["${height}_$ext"]
                val totalEstimate = if (approxVideoSize != null) {
                    approxVideoSize + (bestAudioSize ?: 0L)
                } else {
                    null
                }
                videoOptions.add(
                    MediaStreamOption(
                        id = "yt_${height}_$ext",
                        format = ext.uppercase(Locale.US),
                        quality = "${height}p",
                        downloadUrl = originalUrl,
                        mimeType = if (ext == "webm") "video/webm" else if (ext == "mkv") "video/x-matroska" else "video/mp4",
                        sizeBytes = totalEstimate?.takeIf { it > 0L },
                        useYtDlp = true,
                        ytDlpFormatSelector = selector
                    )
                )
            }
        }

        // If the source genuinely has video formats, surface both Video options + FFmpeg audio extraction options
        if (videoOptions.isNotEmpty()) {
            val audioExtras = if (audioSourceExists) {
                buildAudioOptions(originalUrl, bestAudioSize)
            } else {
                emptyList()
            }
            val safeBase = FormatUtils.sanitizeFileName(title.take(72), "video")
            val primaryExt = videoOptions.first().format.lowercase(Locale.US)
            return AnalyzedMedia(
                originalUrl = originalUrl,
                title = title,
                suggestedFileName = "$safeBase.$primaryExt",
                contentType = ContentType.VIDEO,
                thumbnailUrl = thumbnail,
                hostDomain = host,
                options = videoOptions + audioExtras,
                primarySizeBytes = videoOptions.firstOrNull { it.quality == "720p" }?.sizeBytes
                    ?: videoOptions.firstOrNull()?.sizeBytes,
                durationSeconds = durationSeconds
            )
        }

        // Audio-only source (e.g., SoundCloud / direct audio stream page)
        if (audioSourceExists) {
            val audioOptions = buildAudioOptions(originalUrl, bestAudioSize)
            val safeBase = FormatUtils.sanitizeFileName(title.take(72), "audio")
            return AnalyzedMedia(
                originalUrl = originalUrl,
                title = title,
                suggestedFileName = "$safeBase.mp3",
                contentType = ContentType.AUDIO,
                thumbnailUrl = thumbnail,
                hostDomain = host,
                options = audioOptions,
                primarySizeBytes = bestAudioSize,
                durationSeconds = durationSeconds
            )
        }

        return null
    }

    private fun buildAudioOptions(
        originalUrl: String,
        approxSourceBytes: Long?
    ): List<MediaStreamOption> {
        val lossyQualities = listOf(64, 128, 360)
        val lossyFormats = listOf("mp3" to "audio/mpeg", "ogg" to "audio/ogg")
        val list = mutableListOf<MediaStreamOption>()
        for ((ext, mime) in lossyFormats) {
            for (kbps in lossyQualities) {
                list.add(
                    MediaStreamOption(
                        id = "yt_aud_${ext}_$kbps",
                        format = ext.uppercase(Locale.US),
                        quality = "$kbps kbps",
                        downloadUrl = originalUrl,
                        mimeType = mime,
                        sizeBytes = if (ext == "mp3" && kbps == 128) approxSourceBytes else null,
                        useYtDlp = true,
                        ytDlpFormatSelector = "bestaudio/best",
                        extractAudioFormat = ext,
                        audioBitrateKbps = kbps
                    )
                )
            }
        }
        // WAV is uncompressed PCM — never attach misleading MP3-style bitrate selectors.
        list.add(
            MediaStreamOption(
                id = "yt_aud_wav_pcm",
                format = "WAV",
                quality = FormatUtils.WavPcmQualityLabel,
                downloadUrl = originalUrl,
                mimeType = "audio/wav",
                sizeBytes = null,
                useYtDlp = true,
                ytDlpFormatSelector = "bestaudio/best",
                extractAudioFormat = "wav",
                audioBitrateKbps = null
            )
        )
        return list
    }

    private fun mapEngineError(rawError: String): DownloadError {
        val lower = rawError.lowercase(Locale.US)
        return when {
            lower.contains("private") || lower.contains("login") ||
                lower.contains("sign in") || lower.contains("cookies") ||
                lower.contains("403") || lower.contains("401") ->
                DownloadError(R.string.error_private_link)
            lower.contains("unsupported url") || lower.contains("no suitable") ->
                DownloadError(R.string.error_unsupported_content)
            lower.contains("network") || lower.contains("unable to resolve") ||
                lower.contains("timed out") || lower.contains("connection") ->
                DownloadError(R.string.error_no_internet)
            lower.contains("requested format is not available") ||
                lower.contains("format is not available") ||
                lower.contains("no video formats") ->
                DownloadError(R.string.error_format_unavailable)
            lower.contains("ffmpeg") || lower.contains("ffprobe") ||
                lower.contains("postprocessing") || lower.contains("merging") ||
                lower.contains("conversion failed") ->
                DownloadError(R.string.error_ffmpeg_processing)
            lower.contains("video unavailable") || lower.contains("removed") ||
                lower.contains("not available in your country") ||
                lower.contains("geo") ->
                DownloadError(R.string.error_unsupported_content)
            lower.contains("no space") || lower.contains("storage") ->
                DownloadError(R.string.error_storage_full)
            else ->
                DownloadError(R.string.error_download_failed_restart)
        }
    }

    private data class ParsedProgress(
        val downloadedBytes: Long,
        val totalBytes: Long,
        val speedBytesPerSec: Long,
        val etaSeconds: Long?
    )

    private fun parseProgressLine(line: String): ParsedProgress? {
        if (!line.contains("%") || !line.contains("[download]")) return null
        val sizeMatch = TOTAL_SIZE_REGEX.find(line)
        val totalBytes = sizeMatch?.let {
            unitToBytes(it.groupValues[1], it.groupValues[2])
        } ?: -1L
        val speedMatch = SPEED_REGEX.find(line)
        val speedBytes = speedMatch?.let {
            unitToBytes(it.groupValues[1], it.groupValues[2])
        } ?: 0L
        val etaSeconds = ETA_REGEX.find(line)?.let { match ->
            val h = match.groupValues[1].takeIf { it.isNotEmpty() }?.toLongOrNull() ?: 0L
            val m = match.groupValues[2].toLongOrNull() ?: 0L
            val s = match.groupValues[3].toLongOrNull() ?: 0L
            val total = h * 3600L + m * 60L + s
            total.takeIf { it > 0L }
        }
        return ParsedProgress(
            downloadedBytes = -1L,
            totalBytes = totalBytes,
            speedBytesPerSec = speedBytes,
            etaSeconds = etaSeconds
        )
    }

    private fun unitToBytes(valueStr: String, unit: String): Long {
        val value = valueStr.toDoubleOrNull() ?: return -1L
        val mult = when (unit.lowercase(Locale.US)) {
            "b" -> 1.0
            "kb", "kib" -> 1024.0
            "mb", "mib" -> 1024.0 * 1024.0
            "gb", "gib" -> 1024.0 * 1024.0 * 1024.0
            else -> 1.0
        }
        return (value * mult).toLong()
    }

    private fun isValidHttpsUrl(url: String): Boolean {
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        return uri.scheme?.equals("https", ignoreCase = true) == true && !uri.host.isNullOrBlank()
    }

    private fun redactHostOnly(url: String): String {
        return runCatching {
            val uri = Uri.parse(url)
            "https://${uri.host.orEmpty()}/..."
        }.getOrDefault("https://...")
    }

    private fun sanitizeLine(raw: String): String {
        return raw
            .replace(context.noBackupFilesDir.absolutePath, "<private>")
            .replace(context.filesDir.absolutePath, "<app>")
            .replace(context.cacheDir.absolutePath, "<cache>")
            .replace(SENSITIVE_QUERY_REGEX, "$1<redacted>")
            .replace(Regex("[\r\n]+"), " ")
            .trim()
            .take(240)
    }

    private fun appendLog(message: String) {
        val time = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        val entry = "[$time] $message"
        _logLines.update { current ->
            val updated = current + entry
            if (updated.size > MAX_LOG_LINES) updated.takeLast(MAX_LOG_LINES) else updated
        }
    }

    companion object {
        private const val MAX_LOG_LINES = 150
        private val TOTAL_SIZE_REGEX = Regex("""of\s+~?([\d.]+)\s*(B|KiB|MiB|GiB|KB|MB|GB)""", RegexOption.IGNORE_CASE)
        private val SPEED_REGEX = Regex("""at\s+([\d.]+)\s*(B|KiB|MiB|GiB|KB|MB|GB)/s""", RegexOption.IGNORE_CASE)
        private val ETA_REGEX = Regex("""ETA\s+(?:(\d{1,2}):)?(\d{1,2}):(\d{2})""", RegexOption.IGNORE_CASE)
        private val SENSITIVE_QUERY_REGEX = Regex(
            """([?&](?:token|key|api_key|sig|signature|auth|authorization|cookie|expires|policy)=)[^&\s]+""",
            RegexOption.IGNORE_CASE
        )
    }
}
