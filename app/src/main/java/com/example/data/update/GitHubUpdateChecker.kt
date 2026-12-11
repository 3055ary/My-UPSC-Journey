package com.example.data.update

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

@Serializable
data class VersionInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val releaseNotes: String,
    val minimumSupportedVersion: Int = 1
)

object GitHubUpdateChecker {
    private val json = Json { ignoreUnknownKeys = true }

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
        }
        try {
            val file = File(context.getExternalFilesDir(null), "update-release.apk")
            if (file.exists()) file.delete()

            val fileLen = connection.contentLength
            val inputStream = connection.inputStream
            val outputStream = file.outputStream()

            val data = ByteArray(4096)
            var count: Long = 0
            var totalBytesRead = 0
            var lastProgress = -1

            var n = inputStream.read(data)
            while (n != -1) {
                totalBytesRead += n
                outputStream.write(data, 0, n)
                if (fileLen > 0) {
                    val progress = ((totalBytesRead * 100L) / fileLen).toInt()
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
}
