package com.example.data.update

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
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
    val releaseNotes: String,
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
        val latestVersionName: String,
        val lastCheckedTime: String
    ) : ReleaseCheckResult()

    data class NoReleaseAvailable(
        val message: String = "No official release is currently available."
    ) : ReleaseCheckResult()

    data class NoInternet(
        val message: String = "Internet connection is required to check for updates."
    ) : ReleaseCheckResult()

    data class Error(
        val message: String
    ) : ReleaseCheckResult()
}

object GitHubUpdateChecker {
    private const val GITHUB_API_URL = "https://api.github.com/repos/3055ary/My-UPSC-Journey/releases/latest"
    private const val VERSION_JSON_URL = "https://raw.githubusercontent.com/3055ary/My-UPSC-Journey/main/version.json"
    private val json = Json { ignoreUnknownKeys = true }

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
            val url = URL(GITHUB_API_URL)
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                requestMethod = "GET"
                setRequestProperty("User-Agent", "MyUPSCJourney-Android")
                setRequestProperty("Accept", "application/vnd.github.v3+json")
            }

            val code = conn.responseCode
            if (code == 404) {
                // Check if version.json fallback exists
                return@withContext checkVersionJsonFallback(installedCode, installedName, currentTimeStr)
            }
            if (code != 200) {
                return@withContext checkVersionJsonFallback(installedCode, installedName, currentTimeStr)
            }

            val text = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()

            val jsonObject = JSONObject(text)
            val tagName = jsonObject.optString("tag_name", "").removePrefix("v").trim()
            val releaseName = jsonObject.optString("name", "My UPSC Journey $tagName")
            val releaseNotes = jsonObject.optString("body", "નવીનતમ બગ ફિક્સ અને સુધારાઓ.")
            val publishedAt = jsonObject.optString("published_at", "")
            val htmlUrl = jsonObject.optString("html_url", "https://github.com/3055ary/My-UPSC-Journey/releases")

            val formattedDate = formatIsoDate(publishedAt)

            // Look for APK and version.json in assets
            val assetsArray = jsonObject.optJSONArray("assets")
            var apkUrl: String? = null
            var apkSizeBytes: Long = 0
            var versionJsonAssetUrl: String? = null

            if (assetsArray != null) {
                for (i in 0 until assetsArray.length()) {
                    val asset = assetsArray.getJSONObject(i)
                    val name = asset.optString("name", "")
                    val downloadUrl = asset.optString("browser_download_url", "")
                    if (name.equals("version.json", ignoreCase = true) && downloadUrl.isNotBlank()) {
                        versionJsonAssetUrl = downloadUrl
                    } else if (name.endsWith(".apk", ignoreCase = true) && !name.contains("debug", ignoreCase = true)) {
                        if (apkUrl.isNullOrBlank() || name.contains("release", ignoreCase = true)) {
                            apkUrl = downloadUrl
                            apkSizeBytes = asset.optLong("size", 0L)
                        }
                    }
                }
            }

            if (apkUrl.isNullOrBlank()) {
                apkUrl = "https://github.com/3055ary/My-UPSC-Journey/releases/latest/download/app-release.apk"
            }

            val assetVersionInfo = versionJsonAssetUrl?.let { fetchLatestVersionInfo(it).getOrNull() }
            val resolvedVersionName = assetVersionInfo?.versionName?.ifBlank { tagName }
                ?: tagName.ifBlank { installedName }
            val resolvedVersionCode = assetVersionInfo?.versionCode
                ?: parseVersionCodeOrFallback(tagName, installedCode)

            val apkSizeFormatted = if (apkSizeBytes > 0) formatFileSize(apkSizeBytes) else "Approx 50 MB"
            val isNewer = if (assetVersionInfo != null) {
                assetVersionInfo.versionCode > installedCode || isVersionNameGreater(resolvedVersionName, installedName)
            } else {
                isVersionNameGreater(resolvedVersionName, installedName)
            }

            if (isNewer) {
                ReleaseCheckResult.UpdateAvailable(
                    latestVersionCode = resolvedVersionCode,
                    latestVersionName = resolvedVersionName,
                    releaseName = releaseName,
                    releaseNotes = releaseNotes,
                    releaseDate = formattedDate,
                    apkDownloadUrl = apkUrl,
                    apkSizeFormatted = apkSizeFormatted,
                    htmlUrl = htmlUrl,
                    installedVersionCode = installedCode,
                    installedVersionName = installedName
                )
            } else {
                ReleaseCheckResult.AlreadyUpToDate(
                    installedVersionCode = installedCode,
                    installedVersionName = installedName,
                    latestVersionName = resolvedVersionName,
                    lastCheckedTime = currentTimeStr
                )
            }
        } catch (e: UnknownHostException) {
            ReleaseCheckResult.NoInternet()
        } catch (e: Exception) {
            checkVersionJsonFallback(installedCode, installedName, currentTimeStr)
        }
    }

    private fun checkVersionJsonFallback(
        installedCode: Int,
        installedName: String,
        currentTimeStr: String
    ): ReleaseCheckResult {
        return try {
            val url = URL(VERSION_JSON_URL)
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 6000
                requestMethod = "GET"
                setRequestProperty("User-Agent", "MyUPSCJourney-Android")
            }
            if (conn.responseCode == 404) {
                return ReleaseCheckResult.NoReleaseAvailable()
            }
            if (conn.responseCode != 200) {
                return ReleaseCheckResult.NoReleaseAvailable()
            }
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()

            val info = json.decodeFromString<VersionInfo>(text)
            val isNewer = info.versionCode > installedCode || isVersionNameGreater(info.versionName, installedName)
            if (isNewer) {
                ReleaseCheckResult.UpdateAvailable(
                    latestVersionCode = info.versionCode,
                    latestVersionName = info.versionName,
                    releaseName = "My UPSC Journey ${info.versionName}",
                    releaseNotes = info.releaseNotes,
                    releaseDate = currentTimeStr,
                    apkDownloadUrl = info.apkUrl,
                    apkSizeFormatted = "Approx 50 MB",
                    htmlUrl = "https://github.com/3055ary/My-UPSC-Journey/releases",
                    installedVersionCode = installedCode,
                    installedVersionName = installedName
                )
            } else {
                ReleaseCheckResult.AlreadyUpToDate(
                    installedVersionCode = installedCode,
                    installedVersionName = installedName,
                    latestVersionName = info.versionName,
                    lastCheckedTime = currentTimeStr
                )
            }
        } catch (e: UnknownHostException) {
            ReleaseCheckResult.NoInternet()
        } catch (e: Exception) {
            ReleaseCheckResult.NoReleaseAvailable()
        }
    }

    fun fetchLatestVersionInfo(versionJsonUrl: String): Result<VersionInfo> = runCatching {
        val url = URL(versionJsonUrl)
        val connection = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000
            readTimeout = 8000
            requestMethod = "GET"
            setRequestProperty("User-Agent", "MyUPSCJourney-Android")
        }
        try {
            val code = connection.responseCode
            if (code != 200) {
                throw Exception("HTTP error code $code")
            }
            val text = connection.inputStream.bufferedReader().use { it.readText() }
            val info = json.decodeFromString<VersionInfo>(text)
            info
        } finally {
            connection.disconnect()
        }
    }

    fun downloadApk(
        context: Context,
        apkUrl: String,
        onProgress: (Int) -> Unit
    ): Result<File> = runCatching {
        val url = URL(apkUrl)
        val connection = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000
            readTimeout = 15000
            requestMethod = "GET"
            setRequestProperty("User-Agent", "MyUPSCJourney-Android")
        }
        try {
            val updateDir = File(context.getExternalFilesDir(null), "updates")
            if (!updateDir.exists()) updateDir.mkdirs()
            val file = File(updateDir, "app-release.apk")
            if (file.exists()) file.delete()

            val fileLen = connection.contentLength
            val inputStream = connection.inputStream
            val outputStream = file.outputStream()

            val data = ByteArray(8192)
            var totalBytesRead = 0
            var lastProgress = -1

            var n = inputStream.read(data)
            while (n != -1) {
                totalBytesRead += n
                outputStream.write(data, 0, n)
                if (fileLen > 0) {
                    val progress = ((totalBytesRead * 100L) / fileLen).toInt().coerceIn(0, 100)
                    if (progress != lastProgress) {
                        lastProgress = progress
                        onProgress(progress)
                    }
                }
                n = inputStream.read(data)
            }
            outputStream.flush()
            outputStream.close()
            inputStream.close()

            if (!file.exists() || file.length() < 1024L) {
                throw Exception("Downloaded APK is invalid or empty")
            }
            file
        } finally {
            connection.disconnect()
        }
    }

    private fun parseVersionCodeOrFallback(versionStr: String, installedCode: Int): Int {
        val trimmed = versionStr.removePrefix("v").trim()
        val pureDigits = trimmed.toIntOrNull()
        if (pureDigits != null) return pureDigits
        val parts = trimmed.split(".").mapNotNull { it.toIntOrNull() }
        if (parts.size >= 3) {
            return maxOf(parts.last(), installedCode)
        }
        return installedCode
    }

    private fun isVersionNameGreater(remote: String, local: String): Boolean {
        return try {
            val rParts = remote.removePrefix("v").split(".").mapNotNull { it.toIntOrNull() }
            val lParts = local.removePrefix("v").split(".").mapNotNull { it.toIntOrNull() }
            val maxLen = maxOf(rParts.size, lParts.size)
            for (i in 0 until maxLen) {
                val r = rParts.getOrElse(i) { 0 }
                val l = lParts.getOrElse(i) { 0 }
                if (r > l) return true
                if (r < l) return false
            }
            false
        } catch (e: Exception) {
            false
        }
    }

    private fun formatFileSize(bytes: Long): String {
        return when {
            bytes >= 1024 * 1024 -> "%.1f MB".format(bytes.toFloat() / (1024 * 1024))
            bytes >= 1024 -> "%.1f KB".format(bytes.toFloat() / 1024)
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
        } catch (e: Exception) {
            isoStr.take(10)
        }
    }
}
