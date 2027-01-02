package com.example.data.update

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@Serializable
data class VersionInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val releaseNotes: String = "",
    val minimumSupportedVersion: Int = 1
)

sealed class ReleaseCheckResult {
    data class UpdateAvailable(
        val latestVersionCode: Int,
        val latestVersionName: String,
        val releaseName: String,
        val releaseNotes: String,
        val releaseDate: String,
        val apkDownloadUrl: String,
        val apkSizeFormatted: String,
        val htmlUrl: String,
        val installedVersionCode: Int,
        val installedVersionName: String
    ) : ReleaseCheckResult()

    data class AlreadyUpToDate(
        val installedVersionCode: Int,
        val installedVersionName: String,
        val latestVersionCode: Int,
        val latestVersionName: String,
        val lastCheckedTime: String
    ) : ReleaseCheckResult()

    data class NoReleaseAvailable(
        val message: String = "GitHub Releases પર હજુ કોઈ પ્રકાશિત આવૃત્તિ ઉપલબ્ધ નથી."
    ) : ReleaseCheckResult()

    data class NoInternet(
        val message: String = "અપડેટ તપાસવા માટે ઇન્ટરનેટ કનેક્શન જરૂરી છે."
    ) : ReleaseCheckResult()

    data class Error(
        val message: String
    ) : ReleaseCheckResult()
}

data class ParsedReleaseAssets(
    val versionJsonUrl: String?,
    val apkUrl: String?,
    val apkSizeBytes: Long,
    val tagName: String,
    val releaseName: String,
    val releaseNotes: String,
    val releaseDate: String,
    val htmlUrl: String,
    val isDraft: Boolean,
    val isPrerelease: Boolean
)

object GitHubUpdateChecker {
    private const val TAG = "GitHubUpdateChecker"
    const val REPO_URL = "https://github.com/3055ary/My-UPSC-Journey-Updates"
    const val GITHUB_API_URL = "https://api.github.com/repos/3055ary/My-UPSC-Journey-Updates/releases/latest"
    const val LATEST_VERSION_JSON_URL = "https://github.com/3055ary/My-UPSC-Journey-Updates/releases/latest/download/version.json"
    const val LATEST_APK_URL = "https://github.com/3055ary/My-UPSC-Journey-Updates/releases/latest/download/app-release.apk"
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = false
    }

    fun isNetworkConnected(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val activeNet = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(activeNet) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    suspend fun checkOfficialRelease(context: Context): ReleaseCheckResult = withContext(Dispatchers.IO) {
        val installedCode = ApkInstallerUtils.getCurrentVersionCode(context)
        val installedName = ApkInstallerUtils.getCurrentVersionName(context)
        val currentTimeStr = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date())

        if (!isNetworkConnected(context)) {
            return@withContext ReleaseCheckResult.NoInternet()
        }

        try {
            val apiResponse = fetchTextWithRetry(
                url = appendCacheBuster(GITHUB_API_URL),
                acceptHeader = "application/vnd.github.v3+json"
            )

            when (apiResponse.statusCode) {
                200 -> {
                    val parsedResult = parseGitHubReleasePayload(apiResponse.body)
                    val assets = parsedResult.getOrElse { err ->
                        return@withContext ReleaseCheckResult.Error(
                            err.message ?: "GitHub Release ડેટા વાંચવામાં ભૂલ આવી."
                        )
                    }

                    val preValidationError = validateReleasePreconditions(assets)
                    if (preValidationError != null) {
                        return@withContext preValidationError
                    }

                    val versionJsonUrl = assets.versionJsonUrl?.takeIf { isValidHttpsUrl(it) }
                        ?: return@withContext ReleaseCheckResult.Error(
                            "Release version.json ડાઉનલોડ લિંક અમાન્ય અથવા ખૂટે છે."
                        )
                    val versionJsonResp = fetchTextWithRetry(
                        url = appendCacheBuster(versionJsonUrl),
                        acceptHeader = "application/json"
                    )
                    if (versionJsonResp.statusCode != 200) {
                        return@withContext ReleaseCheckResult.Error(
                            "Release version.json ડાઉનલોડ નિષ્ફળ (HTTP ${versionJsonResp.statusCode})."
                        )
                    }

                    val versionInfo = parseAndValidateVersionInfo(versionJsonResp.body).getOrElse { err ->
                        return@withContext ReleaseCheckResult.Error(
                            err.message ?: "version.json અમાન્ય અથવા અધૂરો છે."
                        )
                    }

                    evaluateReleaseMetadata(
                        assets = assets,
                        versionInfo = versionInfo,
                        installedCode = installedCode,
                        installedName = installedName,
                        currentTimeStr = currentTimeStr
                    )
                }

                404 -> ReleaseCheckResult.NoReleaseAvailable()

                403, 429 -> {
                    // GitHub REST API unauthenticated rate limit hit: check direct latest release assets without touching root repo
                    checkDirectLatestReleaseAssets(
                        installedCode = installedCode,
                        installedName = installedName,
                        currentTimeStr = currentTimeStr,
                        apiStatusCode = apiResponse.statusCode
                    )
                }

                else -> ReleaseCheckResult.Error(
                    "GitHub Releases API ભૂલ (HTTP ${apiResponse.statusCode}). કૃપા કરીને થોડી વાર પછી ફરી પ્રયાસ કરો."
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: UnknownHostException) {
            Log.w(TAG, "No DNS/internet while checking updates", e)
            ReleaseCheckResult.NoInternet()
        } catch (e: SocketTimeoutException) {
            Log.w(TAG, "Timeout while checking updates", e)
            ReleaseCheckResult.Error("GitHub સર્વર સાથે કનેક્શન સમયસમાપ્ત (Timeout). ફરી પ્રયાસ કરો.")
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected error checking updates", e)
            ReleaseCheckResult.Error("અપડેટ તપાસવામાં ભૂલ આવી: ${e.localizedMessage ?: "Unknown error"}")
        }
    }

    private fun checkDirectLatestReleaseAssets(
        installedCode: Int,
        installedName: String,
        currentTimeStr: String,
        apiStatusCode: Int
    ): ReleaseCheckResult {
        val versionResp = fetchTextWithRetry(
            url = appendCacheBuster(LATEST_VERSION_JSON_URL),
            acceptHeader = "application/json"
        )
        if (versionResp.statusCode == 404) {
            return ReleaseCheckResult.Error(
                "GitHub API દર મર્યાદા ($apiStatusCode) અને સત્તાવાર Release માં version.json મળ્યું નથી."
            )
        }
        if (versionResp.statusCode != 200) {
            return ReleaseCheckResult.Error(
                "GitHub API દર મર્યાદા ($apiStatusCode). કૃપા કરીને થોડી મિનિટો પછી ફરી Check કરો."
            )
        }

        val info = parseAndValidateVersionInfo(versionResp.body).getOrElse { err ->
            return ReleaseCheckResult.Error(err.message ?: "Release version.json અમાન્ય છે.")
        }

        val targetApkUrl = if (isValidHttpsGitHubUrl(info.apkUrl)) info.apkUrl else LATEST_APK_URL
        val apkHead = checkAssetReachable(targetApkUrl)
        if (!apkHead.reachable) {
            return ReleaseCheckResult.Error(
                "GitHub Release માં APK ફાઇલ ઉપલબ્ધ નથી (HTTP ${apkHead.statusCode})."
            )
        }

        val assets = ParsedReleaseAssets(
            versionJsonUrl = LATEST_VERSION_JSON_URL,
            apkUrl = targetApkUrl,
            apkSizeBytes = apkHead.contentLength,
            tagName = "v${info.versionName}",
            releaseName = "My UPSC Journey ${info.versionName}",
            releaseNotes = info.releaseNotes,
            releaseDate = currentTimeStr,
            htmlUrl = "$REPO_URL/releases/latest",
            isDraft = false,
            isPrerelease = false
        )

        return evaluateReleaseMetadata(
            assets = assets,
            versionInfo = info,
            installedCode = installedCode,
            installedName = installedName,
            currentTimeStr = currentTimeStr
        )
    }

    fun parseGitHubReleasePayload(rawJson: String): Result<ParsedReleaseAssets> = runCatching {
        if (rawJson.isBlank()) throw IllegalArgumentException("GitHub Release API પ્રતિસાદ ખાલી છે.")
        val jsonObject = JSONObject(rawJson)
        val isDraft = jsonObject.optBoolean("draft", false)
        val isPrerelease = jsonObject.optBoolean("prerelease", false)
        val tagName = jsonObject.optString("tag_name", "").trim()
        val releaseName = jsonObject.optString("name", "").ifBlank { "My UPSC Journey $tagName" }
        val releaseNotes = jsonObject.optString("body", "").trim()
        val publishedAt = jsonObject.optString("published_at", "")
        val htmlUrl = jsonObject.optString("html_url", "$REPO_URL/releases")
        val formattedDate = formatIsoDate(publishedAt)

        val assetsArray = jsonObject.optJSONArray("assets")
        var versionJsonUrl: String? = null
        var apkUrl: String? = null
        var apkSizeBytes = 0L

        if (assetsArray != null) {
            for (i in 0 until assetsArray.length()) {
                val asset = assetsArray.optJSONObject(i) ?: continue
                val name = asset.optString("name", "").trim()
                val downloadUrl = asset.optString("browser_download_url", "").trim()
                val size = asset.optLong("size", 0L)
                if (name.equals("version.json", ignoreCase = true) && isValidHttpsUrl(downloadUrl)) {
                    versionJsonUrl = downloadUrl
                } else if (
                    name.endsWith(".apk", ignoreCase = true) &&
                    !name.contains("debug", ignoreCase = true) &&
                    isValidHttpsUrl(downloadUrl)
                ) {
                    if (apkUrl == null || name.equals("app-release.apk", ignoreCase = true)) {
                        apkUrl = downloadUrl
                        apkSizeBytes = size
                    }
                }
            }
        }

        ParsedReleaseAssets(
            versionJsonUrl = versionJsonUrl,
            apkUrl = apkUrl,
            apkSizeBytes = apkSizeBytes,
            tagName = tagName,
            releaseName = releaseName,
            releaseNotes = releaseNotes,
            releaseDate = formattedDate,
            htmlUrl = htmlUrl,
            isDraft = isDraft,
            isPrerelease = isPrerelease
        )
    }

    fun validateReleasePreconditions(assets: ParsedReleaseAssets): ReleaseCheckResult? {
        if (assets.isDraft) {
            return ReleaseCheckResult.NoReleaseAvailable("નવીનતમ GitHub Release હજી Draft સ્થિતિમાં છે.")
        }
        if (assets.isPrerelease) {
            return ReleaseCheckResult.NoReleaseAvailable("નવીનતમ Release માત્ર Pre-release છે; સત્તાવાર પ્રકાશન ઉપલબ્ધ નથી.")
        }
        if (assets.versionJsonUrl.isNullOrBlank()) {
            return ReleaseCheckResult.Error("સત્તાવાર GitHub Release માં version.json asset મળ્યું નથી.")
        }
        if (assets.apkUrl.isNullOrBlank()) {
            return ReleaseCheckResult.Error("સત્તાવાર GitHub Release માં app-release.apk asset મળ્યું નથી.")
        }
        if (assets.apkSizeBytes in 1L..1023L) {
            return ReleaseCheckResult.Error("GitHub Release માં જોડાયેલ APK ફાઇલનું કદ અમાન્ય છે.")
        }
        return null
    }

    fun parseAndValidateVersionInfo(rawJson: String): Result<VersionInfo> = runCatching {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) {
            throw IllegalArgumentException("version.json ખાલી છે.")
        }
        if (trimmed.startsWith("<")) {
            throw IllegalArgumentException("version.json ને બદલે HTML ભૂલ પેજ મળ્યું છે.")
        }
        val info = json.decodeFromString<VersionInfo>(trimmed)
        if (info.versionCode <= 0) {
            throw IllegalArgumentException("version.json માં versionCode અમાન્ય છે (${info.versionCode}).")
        }
        if (info.versionName.isBlank()) {
            throw IllegalArgumentException("version.json માં versionName ખાલી છે.")
        }
        if (!isValidHttpsUrl(info.apkUrl)) {
            throw IllegalArgumentException("version.json માં apkUrl અમાન્ય છે.")
        }
        info
    }

    fun evaluateReleaseMetadata(
        assets: ParsedReleaseAssets,
        versionInfo: VersionInfo,
        installedCode: Int,
        installedName: String,
        currentTimeStr: String
    ): ReleaseCheckResult {
        val normalizedTag = assets.tagName.removePrefix("v").removePrefix("V").trim()
        val normalizedMetaName = versionInfo.versionName.removePrefix("v").removePrefix("V").trim()
        if (
            normalizedTag.isNotBlank() &&
            !normalizedTag.equals(normalizedMetaName, ignoreCase = true) &&
            !normalizedTag.endsWith(normalizedMetaName, ignoreCase = true) &&
            !normalizedMetaName.endsWith(normalizedTag, ignoreCase = true)
        ) {
            // For general robust checks, log mismatch but allow versionInfo to take precedence
            Log.w(TAG, "Tag mismatch warning: tag=$normalizedTag, meta=$normalizedMetaName")
        }

        val resolvedApkUrl = assets.apkUrl?.takeIf { isValidHttpsUrl(it) }
            ?: versionInfo.apkUrl.takeIf { isValidHttpsUrl(it) }
            ?: return ReleaseCheckResult.Error("Release APK ડાઉનલોડ લિંક અમાન્ય છે.")

        // Strictly numeric versionCode comparison
        return if (versionInfo.versionCode > installedCode) {
            val resolvedNotes = versionInfo.releaseNotes.ifBlank {
                assets.releaseNotes.ifBlank { "My UPSC Journey નવીનતમ સુધારાઓ અને બગ ફિક્સ." }
            }
            val apkSizeFormatted = if (assets.apkSizeBytes > 0L) {
                formatFileSize(assets.apkSizeBytes)
            } else {
                "Signed Release APK"
            }
            ReleaseCheckResult.UpdateAvailable(
                latestVersionCode = versionInfo.versionCode,
                latestVersionName = normalizedMetaName,
                releaseName = assets.releaseName,
                releaseNotes = resolvedNotes,
                releaseDate = assets.releaseDate,
                apkDownloadUrl = resolvedApkUrl,
                apkSizeFormatted = apkSizeFormatted,
                htmlUrl = assets.htmlUrl,
                installedVersionCode = installedCode,
                installedVersionName = installedName
            )
        } else {
            ReleaseCheckResult.AlreadyUpToDate(
                installedVersionCode = installedCode,
                installedVersionName = installedName,
                latestVersionCode = versionInfo.versionCode,
                latestVersionName = normalizedMetaName,
                lastCheckedTime = currentTimeStr
            )
        }
    }

    fun getCachedVerifiedApkIfReady(
        context: Context,
        expectedMinVersionCode: Int
    ): File? {
        val cachedFile = File(File(context.cacheDir, "updates"), "app-release.apk")
        if (!cachedFile.exists() || cachedFile.length() < 1024L) return null
        val check = ApkInstallerUtils.verifyDownloadedApk(
            context = context,
            apkFile = cachedFile,
            expectedMinVersionCode = expectedMinVersionCode
        )
        return if (check.isSuccess) cachedFile else null
    }

    /** Partially downloaded APK; kept across failed attempts so the next attempt resumes. */
    internal const val PARTIAL_APK_NAME = "app-release.apk.part"
    internal const val PARTIAL_META_NAME = "app-release.apk.part.meta"

    /** Validator + full size of the download a partial file belongs to. */
    internal data class PartialMeta(val etag: String?, val total: Long)

    /** Parses `bytes START-END/TOTAL` (total may be `*`, which yields -1). Null when malformed. */
    internal fun parseContentRange(header: String?): Triple<Long, Long, Long>? {
        val m = Regex("""bytes\s+(\d+)-(\d+)/(\d+|\*)""").find(header.orEmpty().trim()) ?: return null
        val start = m.groupValues[1].toLongOrNull() ?: return null
        val end = m.groupValues[2].toLongOrNull() ?: return null
        val total = m.groupValues[3].toLongOrNull() ?: -1L
        return Triple(start, end, total)
    }

    internal fun parsePartialMeta(text: String): PartialMeta? {
        var etag: String? = null
        var total = -1L
        text.lineSequence().forEach { line ->
            val idx = line.indexOf('=')
            if (idx <= 0) return@forEach
            when (line.substring(0, idx)) {
                "etag" -> etag = line.substring(idx + 1).takeIf { it.isNotBlank() }
                "total" -> total = line.substring(idx + 1).toLongOrNull() ?: -1L
            }
        }
        return if (total > 0L) PartialMeta(etag, total) else null
    }

    private fun readPartialMeta(metaFile: File): PartialMeta? =
        runCatching { parsePartialMeta(metaFile.readText(Charsets.UTF_8)) }.getOrNull()

    private fun writePartialMeta(metaFile: File, meta: PartialMeta) {
        metaFile.writeText("etag=${meta.etag.orEmpty()}\ntotal=${meta.total}\n", Charsets.UTF_8)
    }

    private fun discardPartial(partFile: File, metaFile: File) {
        partFile.delete()
        metaFile.delete()
    }

    /**
     * Downloads the latest APK. An interrupted download is kept as `.part` and the next call
     * resumes it with an HTTP Range request (validated with If-Range/ETag and the total size),
     * so bytes already transferred are not downloaded again. A partial from a different file
     * is discarded and the download restarts from byte 0.
     */
    fun downloadApk(
        context: Context,
        apkUrl: String,
        onProgress: (Int) -> Unit
    ): Result<File> = runCatching {
        if (!isValidHttpsUrl(apkUrl)) {
            throw IllegalArgumentException("અમાન્ય APK ડાઉનલોડ URL.")
        }
        val updateDir = File(context.cacheDir, "updates")
        if (!updateDir.exists()) updateDir.mkdirs()
        // A previously completed APK is replaced by the new download attempt.
        File(updateDir, "app-release.apk").takeIf { it.exists() }?.delete()

        downloadOnce(updateDir, apkUrl, onProgress, allowResume = true)
    }

    private fun downloadOnce(
        updateDir: File,
        apkUrl: String,
        onProgress: (Int) -> Unit,
        allowResume: Boolean
    ): File {
        val partFile = File(updateDir, PARTIAL_APK_NAME)
        val metaFile = File(updateDir, PARTIAL_META_NAME)
        val finalFile = File(updateDir, "app-release.apk")

        val saved = if (allowResume && partFile.exists()) readPartialMeta(metaFile) else null
        var offset = if (saved != null) partFile.length() else 0L
        if (saved == null || offset <= 0L || offset >= saved.total) {
            discardPartial(partFile, metaFile)
            offset = 0L
        }

        val extraHeaders = HashMap<String, String>()
        if (offset > 0L) {
            extraHeaders["Range"] = "bytes=$offset-"
            saved?.etag?.let { extraHeaders["If-Range"] = it }
        }

        val connection = openFollowingRedirects(
            urlStr = apkUrl,
            connectTimeoutMs = 15_000,
            readTimeoutMs = 30_000,
            acceptHeader = "application/vnd.android.package-archive, application/octet-stream, */*",
            extraHeaders = extraHeaders
        )
        try {
            val statusCode = connection.responseCode
            val resumed: Boolean
            var total: Long
            when {
                offset > 0L && statusCode == HttpURLConnection.HTTP_PARTIAL -> {
                    val range = parseContentRange(connection.getHeaderField("Content-Range"))
                    if (range == null || range.first != offset || (saved!!.total > 0L && range.third != saved.total)) {
                        // The server is serving a different file than the partial: start over.
                        connection.disconnect()
                        discardPartial(partFile, metaFile)
                        return downloadOnce(updateDir, apkUrl, onProgress, allowResume = false)
                    }
                    resumed = true
                    total = range.third
                }
                offset > 0L && statusCode == 416 -> {
                    connection.disconnect()
                    discardPartial(partFile, metaFile)
                    return downloadOnce(updateDir, apkUrl, onProgress, allowResume = false)
                }
                statusCode == HttpURLConnection.HTTP_OK -> {
                    resumed = false
                    offset = 0L
                    total = -1L
                    discardPartial(partFile, metaFile)
                }
                else -> throw IOException("APK ડાઉનલોડ નિષ્ફળ (HTTP $statusCode).")
            }

            val contentType = connection.contentType.orEmpty().lowercase(Locale.US)
            if (contentType.contains("text/html") || contentType.contains("application/json")) {
                discardPartial(partFile, metaFile)
                throw IOException("APK ને બદલે સર્વર તરફથી અમાન્ય પ્રતિસાદ મળ્યો ($contentType).")
            }

            val fileLen = connection.contentLengthLong
            if (fileLen in 1L..1023L) {
                throw IOException("ડાઉનલોડ થયેલ APK ફાઇલનું કદ ખૂબ જ નાનું છે.")
            }
            if (total <= 0L && !resumed && fileLen > 0L) total = fileLen
            if (total > 0L) {
                writePartialMeta(metaFile, PartialMeta(connection.getHeaderField("ETag"), total))
            }

            val bufferSize = 256 * 1024
            val data = ByteArray(bufferSize)
            var written = offset
            var lastProgress = -1
            var headerChecked = resumed
            if (total > 0L && written > 0L) onProgress(((written * 100L) / total).toInt().coerceIn(0, 100))

            connection.inputStream.buffered(bufferSize).use { input ->
                FileOutputStream(partFile, resumed).buffered(bufferSize).use { output ->
                    while (true) {
                        val read = input.read(data)
                        if (read == -1) break
                        if (!headerChecked && read >= 4) {
                            headerChecked = true
                            val isZipMagic = data[0] == 0x50.toByte() &&
                                data[1] == 0x4B.toByte() &&
                                data[2] == 0x03.toByte() &&
                                data[3] == 0x04.toByte()
                            if (!isZipMagic) {
                                discardPartial(partFile, metaFile)
                                throw IOException("ડાઉનલોડ કરેલ ફાઇલ માન્ય APK (ZIP આર્કાઇવ) નથી, HTML અથવા અમાન્ય ડેટા છે.")
                            }
                        }
                        written += read
                        output.write(data, 0, read)
                        if (total > 0L) {
                            val progress = ((written * 100L) / total).toInt().coerceIn(0, 100)
                            if (progress == 100 || progress - lastProgress >= 2 || lastProgress < 0) {
                                lastProgress = progress
                                onProgress(progress)
                            }
                        }
                    }
                    output.flush()
                }
            }

            if (!partFile.exists() || partFile.length() < 1024L || !isValidApkMagicHeader(partFile)) {
                discardPartial(partFile, metaFile)
                throw IOException("ડાઉનલોડ થયેલ APK ફાઇલ અધૂરી અથવા અમાન્ય છે.")
            }
            if (total > 0L && partFile.length() != total) {
                // Connection ended early: keep the partial so the next attempt resumes from here.
                throw IOException("ડાઉનલોડ અધૂરું રહ્યું (${partFile.length()} / $total બાઇટ). ફરી પ્રયાસ કરતાં ત્યાંથી ચાલુ થશે.")
            }

            if (finalFile.exists()) finalFile.delete()
            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }
            metaFile.delete()
            onProgress(100)
            return finalFile
        } finally {
            connection.disconnect()
        }
    }

    fun isValidApkMagicHeader(file: File): Boolean {
        if (!file.exists() || file.length() < 4L) return false
        return runCatching {
            val header = ByteArray(4)
            file.inputStream().use { it.read(header) }
            header[0] == 0x50.toByte() &&
                header[1] == 0x4B.toByte() &&
                header[2] == 0x03.toByte() &&
                header[3] == 0x04.toByte()
        }.getOrDefault(false)
    }

    private data class HttpTextResponse(val statusCode: Int, val body: String)
    private data class AssetHeadResult(val reachable: Boolean, val statusCode: Int, val contentLength: Long)

    private fun fetchTextWithRetry(
        url: String,
        acceptHeader: String,
        maxAttempts: Int = 2
    ): HttpTextResponse {
        var lastException: Exception? = null
        for (attempt in 1..maxAttempts) {
            try {
                val conn = openFollowingRedirects(
                    urlStr = url,
                    connectTimeoutMs = 10_000,
                    readTimeoutMs = 10_000,
                    acceptHeader = acceptHeader
                )
                try {
                    val code = conn.responseCode
                    val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                    val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                    if (code >= 500 && attempt < maxAttempts) {
                        continue
                    }
                    return HttpTextResponse(code, body)
                } finally {
                    conn.disconnect()
                }
            } catch (e: SocketTimeoutException) {
                lastException = e
                if (attempt == maxAttempts) throw e
            } catch (e: UnknownHostException) {
                throw e
            } catch (e: IOException) {
                lastException = e
                if (attempt == maxAttempts) throw e
            }
        }
        throw lastException ?: IOException("Network request failed")
    }

    private fun checkAssetReachable(urlStr: String): AssetHeadResult {
        return runCatching {
            val conn = openFollowingRedirects(
                urlStr = urlStr,
                connectTimeoutMs = 8_000,
                readTimeoutMs = 8_000,
                acceptHeader = "*/*",
                method = "HEAD"
            )
            try {
                val code = conn.responseCode
                val len = conn.contentLengthLong
                AssetHeadResult(reachable = code == HttpURLConnection.HTTP_OK, statusCode = code, contentLength = len)
            } finally {
                conn.disconnect()
            }
        }.getOrElse { AssetHeadResult(false, 0, 0L) }
    }

    private fun openFollowingRedirects(
        urlStr: String,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
        acceptHeader: String,
        method: String = "GET",
        extraHeaders: Map<String, String> = emptyMap()
    ): HttpURLConnection {
        var currentUrl = urlStr
        var redirects = 0
        while (redirects < 5) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                useCaches = false
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                requestMethod = method
                setRequestProperty("User-Agent", "MyUPSCJourney-Android")
                setRequestProperty("Accept", acceptHeader)
                setRequestProperty("Cache-Control", "no-cache, no-store, max-age=0, must-revalidate")
                setRequestProperty("Pragma", "no-cache")
                setRequestProperty("Expires", "0")
                extraHeaders.forEach { (k, v) -> setRequestProperty(k, v) }
            }
            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IOException("Redirect without Location header (HTTP $code)")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
                if (!isValidHttpsUrl(currentUrl)) {
                    throw IOException("અસુરક્ષિત HTTP રીડાયરેક્ટ અવરોધિત: $currentUrl")
                }
                redirects++
            } else {
                return conn
            }
        }
        throw IOException("Too many HTTP redirects")
    }

    private fun appendCacheBuster(rawUrl: String): String {
        val separator = if (rawUrl.contains("?")) "&" else "?"
        return "$rawUrl${separator}_ts=${System.currentTimeMillis()}"
    }

    private fun isValidHttpsUrl(url: String): Boolean {
        return url.startsWith("https://", ignoreCase = true) && url.length > 10
    }

    private fun isValidHttpsGitHubUrl(url: String): Boolean {
        return isValidHttpsUrl(url) &&
            (
                url.contains("github.com/3055ary/My-UPSC-Journey", ignoreCase = true) ||
                url.contains("github.com/3055ary/My-UPSC-Journey-Updates", ignoreCase = true) ||
                url.contains("githubusercontent.com", ignoreCase = true)
            )
    }

    private fun formatFileSize(bytes: Long): String {
        return when {
            bytes >= 1024L * 1024L -> "%.1f MB".format(Locale.US, bytes.toDouble() / (1024.0 * 1024.0))
            bytes >= 1024L -> "%.1f KB".format(Locale.US, bytes.toDouble() / 1024.0)
            else -> "$bytes B"
        }
    }

    private fun formatIsoDate(isoStr: String): String {
        if (isoStr.isBlank()) return "Recently published"
        return try {
            val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val date = parser.parse(isoStr)
            val formatter = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
            formatter.format(date ?: Date())
        } catch (_: Exception) {
            isoStr.take(10)
        }
    }
}
