package com.hesam.megadownloader.download

import android.net.Uri
import android.webkit.MimeTypeMap
import com.hesam.megadownloader.R
import com.hesam.megadownloader.data.model.AnalyzedMedia
import com.hesam.megadownloader.data.model.ContentType
import com.hesam.megadownloader.data.model.DownloadError
import com.hesam.megadownloader.data.model.FormatUtils
import com.hesam.megadownloader.data.model.MediaStreamOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Locale
import java.util.regex.Pattern

sealed interface AnalysisResult {
    data class Success(val media: AnalyzedMedia) : AnalysisResult
    data class Error(val error: DownloadError) : AnalysisResult
}

/**
 * Modular extraction boundary for real yt-dlp / FFmpeg native engine integration.
 * Keep concrete implementations strictly non-simulated: report errors when extraction
 * is unsupported rather than inventing fake formats or progress.
 */
interface MediaExtractorEngine {
    suspend fun analyze(url: String): AnalysisResult
}

/**
 * Real HTTP/HTTPS analyzer powered by OkHttp.
 * - Rejects invalid/non-HTTP(S) URLs and detects cleartext HTTP blocked by Android network policy.
 * - Detects 401/403 private/authenticated links.
 * - Classifies direct Video, Audio, Image, and File URLs accurately from MIME type & headers.
 * - Parses HTML OpenGraph / <video> / <audio> tags to surface real direct media streams only.
 * - Never fabricates unavailable formats or qualities.
 */
class HttpMediaAnalyzer(
    private val okHttpClient: OkHttpClient
) : MediaExtractorEngine {

    override suspend fun analyze(url: String): AnalysisResult = withContext(Dispatchers.IO) {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) {
            return@withContext AnalysisResult.Error(DownloadError(R.string.error_empty_url))
        }

        val parsed = runCatching { Uri.parse(trimmed) }.getOrNull()
            ?: return@withContext AnalysisResult.Error(DownloadError(R.string.error_invalid_url))

        val scheme = parsed.scheme?.lowercase(Locale.US)
        if (scheme in UNSAFE_SCHEMES) {
            return@withContext AnalysisResult.Error(DownloadError(R.string.error_invalid_url))
        }
        if (scheme == "http") {
            return@withContext AnalysisResult.Error(DownloadError(R.string.error_https_only))
        }
        if (scheme != "https" || parsed.host.isNullOrBlank()) {
            return@withContext AnalysisResult.Error(DownloadError(R.string.error_invalid_url))
        }

        val host = parsed.host.orEmpty()

        try {
            val headRequest = Request.Builder()
                .url(trimmed)
                .head()
                .header("User-Agent", SAFE_USER_AGENT)
                .build()

            val headOutcome = runCatching {
                okHttpClient.newCall(headRequest).execute().use { response ->
                    inspectResponseHeaders(response, trimmed, host)
                }
            }.getOrNull()

            if (headOutcome != null) {
                return@withContext headOutcome
            }

            // Fallback to ranged/streaming GET (some servers reject HEAD with 405/403)
            val getRequest = Request.Builder()
                .url(trimmed)
                .get()
                .header("User-Agent", SAFE_USER_AGENT)
                .header("Range", "bytes=0-65535")
                .build()

            okHttpClient.newCall(getRequest).execute().use { response ->
                when (response.code) {
                    401, 403 -> return@withContext AnalysisResult.Error(
                        DownloadError(R.string.error_private_link)
                    )
                    404, 410 -> return@withContext AnalysisResult.Error(
                        DownloadError(R.string.error_invalid_url)
                    )
                }
                if (!response.isSuccessful && response.code != 206) {
                    return@withContext AnalysisResult.Error(
                        DownloadError(R.string.error_invalid_url)
                    )
                }

                val contentTypeHeader = response.header("Content-Type")
                    ?.substringBefore(';')
                    ?.trim()
                    ?.lowercase(Locale.US)
                    .orEmpty()

                val finalUrl = response.request.url.toString()
                val totalLength = parseTotalLength(response)

                if (contentTypeHeader.contains("text/html")) {
                    val htmlSnippet = response.body?.byteStream()?.bufferedReader(Charsets.UTF_8)
                        ?.use { reader ->
                            val buffer = CharArray(65536)
                            val read = reader.read(buffer)
                            if (read > 0) String(buffer, 0, read) else ""
                        }.orEmpty()
                    return@withContext parseHtmlMedia(htmlSnippet, finalUrl, host)
                }

                buildDirectMediaResult(
                    url = finalUrl,
                    originalUrl = trimmed,
                    host = host,
                    contentTypeHeader = contentTypeHeader,
                    contentDisposition = response.header("Content-Disposition"),
                    sizeBytes = totalLength
                )
            }
        } catch (_: UnknownHostException) {
            AnalysisResult.Error(DownloadError(R.string.error_no_internet))
        } catch (_: SocketTimeoutException) {
            AnalysisResult.Error(DownloadError(R.string.error_no_internet))
        } catch (_: IOException) {
            AnalysisResult.Error(DownloadError(R.string.error_invalid_url))
        } catch (_: IllegalArgumentException) {
            AnalysisResult.Error(DownloadError(R.string.error_invalid_url))
        }
    }

    private fun inspectResponseHeaders(
        response: Response,
        originalUrl: String,
        host: String
    ): AnalysisResult? {
        if (response.code == 401 || response.code == 403) {
            return AnalysisResult.Error(DownloadError(R.string.error_private_link))
        }
        if (response.code == 405 || response.code == 400 || response.code == 501) {
            return null // Retry with GET
        }
        if (response.code == 404 || response.code == 410) {
            return AnalysisResult.Error(DownloadError(R.string.error_invalid_url))
        }
        if (!response.isSuccessful) {
            return null
        }

        val contentTypeHeader = response.header("Content-Type")
            ?.substringBefore(';')
            ?.trim()
            ?.lowercase(Locale.US)
            .orEmpty()

        if (contentTypeHeader.contains("text/html") || contentTypeHeader.isBlank()) {
            return null // Fetch snippet via GET
        }

        val sizeBytes = response.header("Content-Length")?.toLongOrNull()?.takeIf { it > 0L }
        return buildDirectMediaResult(
            url = response.request.url.toString(),
            originalUrl = originalUrl,
            host = host,
            contentTypeHeader = contentTypeHeader,
            contentDisposition = response.header("Content-Disposition"),
            sizeBytes = sizeBytes
        )
    }

    private fun buildDirectMediaResult(
        url: String,
        originalUrl: String,
        host: String,
        contentTypeHeader: String,
        contentDisposition: String?,
        sizeBytes: Long?
    ): AnalysisResult {
        val rawFileName = extractFileName(url, contentDisposition, contentTypeHeader)
        val sanitizedName = FormatUtils.sanitizeFileName(rawFileName, "mega_download")
        val ext = sanitizedName.substringAfterLast('.', "").lowercase(Locale.US)
        val resolvedMime = when {
            contentTypeHeader.isNotBlank() && contentTypeHeader != "application/octet-stream" -> contentTypeHeader
            ext.isNotBlank() -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: contentTypeHeader
            else -> "application/octet-stream"
        }.ifBlank { "application/octet-stream" }

        val contentType = classifyContentType(resolvedMime, ext)
        val formatLabel = ext.uppercase(Locale.US).ifBlank {
            when (contentType) {
                ContentType.VIDEO -> "MP4"
                ContentType.AUDIO -> "MP3"
                ContentType.IMAGE -> "IMG"
                ContentType.FILE -> "FILE"
            }
        }

        val qualityLabel = when (contentType) {
            ContentType.VIDEO -> detectQualityToken(sanitizedName) ?: "اصلی منبع"
            ContentType.AUDIO -> detectAudioBitrateToken(sanitizedName) ?: "اصلی منبع"
            ContentType.IMAGE, ContentType.FILE -> "اصلی"
        }

        val option = MediaStreamOption(
            id = "direct_${formatLabel}_${qualityLabel}",
            format = formatLabel,
            quality = qualityLabel,
            downloadUrl = url,
            mimeType = resolvedMime,
            sizeBytes = sizeBytes
        )

        val media = AnalyzedMedia(
            originalUrl = originalUrl,
            title = sanitizedName.substringBeforeLast('.').ifBlank { sanitizedName },
            suggestedFileName = sanitizedName,
            contentType = contentType,
            thumbnailUrl = if (contentType == ContentType.IMAGE) url else null,
            hostDomain = host,
            options = listOf(option),
            primarySizeBytes = sizeBytes
        )
        return AnalysisResult.Success(media)
    }

    private fun parseHtmlMedia(html: String, pageUrl: String, host: String): AnalysisResult {
        if (html.isBlank()) {
            return AnalysisResult.Error(DownloadError(R.string.error_unsupported_content))
        }

        val title = extractRegexGroup(TITLE_PATTERN, html)
            ?: extractMetaContent(html, "og:title")
            ?: host

        val ogImage = extractMetaContent(html, "og:image")?.let { resolveAbsoluteUrl(pageUrl, it) }

        val videoCandidates = buildList {
            extractMetaContent(html, "og:video:secure_url")?.let(::add)
            extractMetaContent(html, "og:video:url")?.let(::add)
            extractMetaContent(html, "og:video")?.let(::add)
            extractMetaContent(html, "twitter:player:stream")?.let(::add)
            addAll(extractAllGroups(VIDEO_SRC_PATTERN, html))
        }.mapNotNull { resolveAbsoluteUrl(pageUrl, it) }
            .filter { looksLikeDirectMedia(it, VIDEO_EXTS) }
            .distinct()

        if (videoCandidates.isNotEmpty()) {
            val options = videoCandidates.mapIndexed { idx, streamUrl ->
                val ext = extensionFromUrl(streamUrl).ifBlank { "mp4" }
                val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "video/$ext"
                val quality = detectQualityToken(streamUrl) ?: "اصلی منبع"
                MediaStreamOption(
                    id = "vid_$idx",
                    format = ext.uppercase(Locale.US),
                    quality = quality,
                    downloadUrl = streamUrl,
                    mimeType = mime
                )
            }
            val firstExt = options.first().format.lowercase(Locale.US)
            val fileName = FormatUtils.sanitizeFileName("${title.take(64)}.$firstExt", "video.$firstExt")
            return AnalysisResult.Success(
                AnalyzedMedia(
                    originalUrl = pageUrl,
                    title = title,
                    suggestedFileName = fileName,
                    contentType = ContentType.VIDEO,
                    thumbnailUrl = ogImage,
                    hostDomain = host,
                    options = options
                )
            )
        }

        val audioCandidates = buildList {
            extractMetaContent(html, "og:audio:secure_url")?.let(::add)
            extractMetaContent(html, "og:audio")?.let(::add)
            addAll(extractAllGroups(AUDIO_SRC_PATTERN, html))
        }.mapNotNull { resolveAbsoluteUrl(pageUrl, it) }
            .filter { looksLikeDirectMedia(it, AUDIO_EXTS) }
            .distinct()

        if (audioCandidates.isNotEmpty()) {
            val options = audioCandidates.mapIndexed { idx, streamUrl ->
                val ext = extensionFromUrl(streamUrl).ifBlank { "mp3" }
                val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "audio/$ext"
                val quality = detectAudioBitrateToken(streamUrl) ?: "اصلی منبع"
                MediaStreamOption(
                    id = "aud_$idx",
                    format = ext.uppercase(Locale.US),
                    quality = quality,
                    downloadUrl = streamUrl,
                    mimeType = mime
                )
            }
            val firstExt = options.first().format.lowercase(Locale.US)
            val fileName = FormatUtils.sanitizeFileName("${title.take(64)}.$firstExt", "audio.$firstExt")
            return AnalysisResult.Success(
                AnalyzedMedia(
                    originalUrl = pageUrl,
                    title = title,
                    suggestedFileName = fileName,
                    contentType = ContentType.AUDIO,
                    thumbnailUrl = ogImage,
                    hostDomain = host,
                    options = options
                )
            )
        }

        // Pages requiring JS/DRM/external yt-dlp extraction are honestly reported as unsupported.
        return AnalysisResult.Error(DownloadError(R.string.error_unsupported_content))
    }

    private fun parseTotalLength(response: Response): Long? {
        val contentRange = response.header("Content-Range")
        if (!contentRange.isNullOrBlank() && contentRange.contains('/')) {
            val total = contentRange.substringAfter('/').trim().toLongOrNull()
            if (total != null && total > 0L) return total
        }
        return response.header("Content-Length")?.toLongOrNull()?.takeIf { it > 0L }
    }

    private fun extractFileName(
        url: String,
        contentDisposition: String?,
        mimeType: String
    ): String {
        if (!contentDisposition.isNullOrBlank()) {
            val matcher = CONTENT_DISP_FILENAME.matcher(contentDisposition)
            if (matcher.find()) {
                val found = matcher.group(1)?.trim('"', ' ')?.let(Uri::decode)
                if (!found.isNullOrBlank()) return found
            }
        }
        val uri = runCatching { Uri.parse(url) }.getOrNull()
        val lastSegment = uri?.lastPathSegment?.substringAfterLast('/').orEmpty()
        if (lastSegment.isNotBlank() && lastSegment.contains('.')) {
            return lastSegment
        }
        val guessedExt = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)
        val base = lastSegment.ifBlank { "download_${System.currentTimeMillis() / 1000}" }
        return if (!guessedExt.isNullOrBlank()) "$base.$guessedExt" else base
    }

    private fun classifyContentType(mime: String, ext: String): ContentType {
        return when {
            mime.startsWith("video/") || ext in VIDEO_EXTS -> ContentType.VIDEO
            mime.startsWith("audio/") || ext in AUDIO_EXTS -> ContentType.AUDIO
            mime.startsWith("image/") || ext in IMAGE_EXTS -> ContentType.IMAGE
            else -> ContentType.FILE
        }
    }

    private fun detectQualityToken(text: String): String? {
        val lower = text.lowercase(Locale.US)
        return when {
            lower.contains("2160p") || lower.contains("4k") -> "2160p"
            lower.contains("1440p") -> "1440p"
            lower.contains("1080p") -> "1080p"
            lower.contains("720p") -> "720p"
            lower.contains("480p") -> "480p"
            lower.contains("470p") -> "470p"
            lower.contains("360p") -> "360p"
            else -> null
        }
    }

    private fun detectAudioBitrateToken(text: String): String? {
        val lower = text.lowercase(Locale.US)
        return when {
            lower.contains("360k") -> "360 kbps"
            lower.contains("320k") -> "320 kbps"
            lower.contains("256k") -> "256 kbps"
            lower.contains("192k") -> "192 kbps"
            lower.contains("128k") -> "128 kbps"
            lower.contains("64k") -> "64 kbps"
            else -> null
        }
    }

    private fun extractMetaContent(html: String, propertyName: String): String? {
        val pattern = Pattern.compile(
            """<meta[^>]+(?:property|name)=["']${Pattern.quote(propertyName)}["'][^>]+content=["']([^"']+)["']""",
            Pattern.CASE_INSENSITIVE
        )
        return extractRegexGroup(pattern, html)?.trim()
    }

    private fun extractRegexGroup(pattern: Pattern, text: String): String? {
        val matcher = pattern.matcher(text)
        return if (matcher.find()) matcher.group(1)?.trim() else null
    }

    private fun extractAllGroups(pattern: Pattern, text: String): List<String> {
        val results = mutableListOf<String>()
        val matcher = pattern.matcher(text)
        while (matcher.find()) {
            matcher.group(1)?.trim()?.let(results::add)
        }
        return results
    }

    private fun resolveAbsoluteUrl(baseUrl: String, candidate: String): String? {
        val cleaned = candidate.replace("&amp;", "&").trim()
        if (cleaned.startsWith("https://")) return cleaned
        if (cleaned.startsWith("http://")) return null
        return runCatching {
            val resolved = java.net.URI(baseUrl).resolve(cleaned).toString()
            if (resolved.startsWith("https://")) resolved else null
        }.getOrNull()
    }

    private fun extensionFromUrl(url: String): String {
        val path = runCatching { Uri.parse(url).path }.getOrNull().orEmpty()
        return path.substringAfterLast('.', "").lowercase(Locale.US)
    }

    private fun looksLikeDirectMedia(url: String, validExts: Set<String>): Boolean {
        return extensionFromUrl(url) in validExts
    }

    companion object {
        private const val SAFE_USER_AGENT = "MegaDownloader/1.0 (Android)"
        private val UNSAFE_SCHEMES = setOf("file", "javascript", "intent", "content", "data", "blob")
        private val VIDEO_EXTS = setOf("mp4", "webm", "mkv", "mov", "avi", "m4v", "3gp")
        private val AUDIO_EXTS = setOf("mp3", "ogg", "wav", "m4a", "flac", "aac", "opus")
        private val IMAGE_EXTS = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "svg", "avif")

        private val TITLE_PATTERN = Pattern.compile(
            "<title[^>]*>([^<]+)</title>",
            Pattern.CASE_INSENSITIVE
        )
        private val CONTENT_DISP_FILENAME = Pattern.compile(
            """filename\*?=(?:UTF-8'')?["']?([^"';]+)""",
            Pattern.CASE_INSENSITIVE
        )
        private val VIDEO_SRC_PATTERN = Pattern.compile(
            """<(?:video|source)[^>]+src=["']([^"']+)["']""",
            Pattern.CASE_INSENSITIVE
        )
        private val AUDIO_SRC_PATTERN = Pattern.compile(
            """<(?:audio|source)[^>]+src=["']([^"']+)["']""",
            Pattern.CASE_INSENSITIVE
        )
    }
}
