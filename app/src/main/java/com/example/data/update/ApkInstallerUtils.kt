
package com.example.data.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicReference

object ApkInstallerUtils {

    private const val STREAM_BUFFER_BYTES = 256 * 1024

    private data class CachedVerification(
        val path: String,
        val length: Long,
        val lastModified: Long,
        val pkgInfo: PackageInfo
    )

    private val verificationCache = AtomicReference<CachedVerification?>(null)
    private const val PARTIAL_MAX_AGE_MS = 7L * 24 * 60 * 60 * 1000

    fun clearVerificationCache() {
        verificationCache.set(null)
    }

    /**
     * Deletes stale/already-installed APKs and leftover temp files inside cacheDir/updates
     * so PackageManager and storage stay clean.
     */
    fun cleanupStaleCachedApks(context: Context): Int {
        val updateDir = File(context.cacheDir, "updates")
        if (!updateDir.exists()) return 0
        val installedCode = getCurrentVersionCode(context)
        var removed = 0
        val files = updateDir.listFiles().orEmpty()
        for (file in files) {
            if (!file.isFile) continue
            // Partial downloads (.part + meta) are kept so an interrupted update resumes; they are
            // only removed once they are a week old. Leftover .tmp files are always removed.
            val isTemp = file.name.endsWith(".tmp") ||
                ((file.name.endsWith(".part") || file.name.endsWith(".part.meta")) &&
                    file.lastModified() < System.currentTimeMillis() - PARTIAL_MAX_AGE_MS)
            val isUnusableApk = file.name.endsWith(".apk") &&
                (!GitHubUpdateChecker.isValidApkMagicHeader(file) || runCatching {
                    val info = context.packageManager.getPackageArchiveInfo(file.absolutePath, 0)
                    info == null || getArchiveVersionCode(info) <= installedCode
                }.getOrDefault(true))
            if (isTemp || isUnusableApk) {
                if (file.delete()) removed++
            }
        }
        if (removed > 0) clearVerificationCache()
        return removed
    }

    fun getCurrentVersionCode(context: Context): Int {
        return try {
            val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            val pkgCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pInfo.longVersionCode.toInt()
            } else {
                @Suppress("DEPRECATION")
                pInfo.versionCode
            }
            if (pkgCode > 0) pkgCode else BuildConfig.VERSION_CODE
        } catch (_: Exception) {
            BuildConfig.VERSION_CODE
        }
    }

    fun getCurrentVersionName(context: Context): String {
        return try {
            val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            pInfo.versionName?.takeIf { it.isNotBlank() } ?: BuildConfig.VERSION_NAME
        } catch (_: Exception) {
            BuildConfig.VERSION_NAME
        }
    }

    fun getArchiveVersionCode(pkgInfo: PackageInfo): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pkgInfo.longVersionCode.toInt()
        } else {
            @Suppress("DEPRECATION")
            pkgInfo.versionCode
        }
    }

    fun canRequestPackageInstalls(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun buildInstallPermissionSettingsIntent(context: Context): Intent? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null

        return Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
            data = Uri.parse("package:${context.packageName}")
        }
    }

    fun openInstallPermissionSettings(context: Context) {
        val intent = buildInstallPermissionSettingsIntent(context)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } ?: return

        context.startActivity(intent)
    }

    fun verifySignatureCompatibility(
        context: Context,
        archivePath: String
    ): Boolean {
        return try {
            val pm = context.packageManager
            val archivePkg = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(
                    archivePath,
                    PackageManager.PackageInfoFlags.of(
                        PackageManager.GET_SIGNING_CERTIFICATES.toLong()
                    )
                )
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(
                    archivePath,
                    PackageManager.GET_SIGNING_CERTIFICATES
                )
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(
                    archivePath,
                    PackageManager.GET_SIGNATURES
                )
            } ?: return false

            verifySignatureCompatibility(context, archivePkg)
        } catch (_: Exception) {
            false
        }
    }

    fun verifySignatureCompatibility(
        context: Context,
        archivePkg: PackageInfo?
    ): Boolean {
        if (archivePkg == null) return false
        return try {
            val pm = context.packageManager

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val currentPkg = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(
                        context.packageName,
                        PackageManager.PackageInfoFlags.of(
                            PackageManager.GET_SIGNING_CERTIFICATES.toLong()
                        )
                    )
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(
                        context.packageName,
                        PackageManager.GET_SIGNING_CERTIFICATES
                    )
                }

                val currentSigning = currentPkg.signingInfo ?: return false
                val archiveSigning = archivePkg.signingInfo ?: return false

                val currentSigners = if (currentSigning.hasMultipleSigners()) {
                    currentSigning.apkContentsSigners
                } else {
                    currentSigning.signingCertificateHistory ?: currentSigning.apkContentsSigners
                }

                val archiveSigners = if (archiveSigning.hasMultipleSigners()) {
                    archiveSigning.apkContentsSigners
                } else {
                    archiveSigning.signingCertificateHistory ?: archiveSigning.apkContentsSigners
                }

                if (currentSigners.isNullOrEmpty() ||
                    archiveSigners.isNullOrEmpty()
                ) {
                    return false
                }

                if (currentSigning.hasMultipleSigners() ||
                    archiveSigning.hasMultipleSigners()
                ) {
                    currentSigning.hasMultipleSigners() &&
                        archiveSigning.hasMultipleSigners() &&
                        currentSigners.toSet() == archiveSigners.toSet()
                } else {
                    currentSigners.any { current ->
                        archiveSigners.any { archive ->
                            current == archive
                        }
                    }
                }
            } else {
                @Suppress("DEPRECATION")
                val currentPkg = pm.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_SIGNATURES
                )

                @Suppress("DEPRECATION")
                val currentSignatures = currentPkg.signatures

                @Suppress("DEPRECATION")
                val archiveSignatures = archivePkg.signatures

                if (currentSignatures.isNullOrEmpty() ||
                    archiveSignatures.isNullOrEmpty()
                ) {
                    return false
                }

                currentSignatures.toSet() == archiveSignatures.toSet()
            }
        } catch (_: Exception) {
            false
        }
    }

    fun verifyDownloadedApk(
        context: Context,
        apkFile: File,
        expectedMinVersionCode: Int? = null
    ): Result<PackageInfo> = runCatching {

        if (!apkFile.exists() || apkFile.length() < 1024L) {
            clearVerificationCache()
            throw Exception("APK ફાઇલ અધૂરી અથવા કરપ્ટ થયેલ છે.")
        }

        val length = apkFile.length()
        val lastMod = apkFile.lastModified()
        val cached = verificationCache.get()
        if (cached != null &&
            cached.path == apkFile.absolutePath &&
            cached.length == length &&
            cached.lastModified == lastMod
        ) {
            val archiveCode = getArchiveVersionCode(cached.pkgInfo)
            val installedCode = getCurrentVersionCode(context)
            if (archiveCode > installedCode &&
                (expectedMinVersionCode == null || archiveCode >= expectedMinVersionCode)
            ) {
                return@runCatching cached.pkgInfo
            }
        }

        if (!GitHubUpdateChecker.isValidApkMagicHeader(apkFile)) {
            throw Exception("ડાઉનલોડ કરેલ ફાઇલ માન્ય APK નથી (HTML અથવા અમાન્ય ફાઇલ છે).")
        }

        val pm = context.packageManager

        val rawPkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(
                apkFile.absolutePath,
                PackageManager.PackageInfoFlags.of(
                    PackageManager.GET_SIGNING_CERTIFICATES.toLong()
                )
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(
                apkFile.absolutePath,
                PackageManager.GET_SIGNING_CERTIFICATES
            )
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(
                apkFile.absolutePath,
                PackageManager.GET_SIGNATURES
            )
        } ?: throw Exception("APK પેકેજ સ્ટ્રક્ચર અમાન્ય છે.")

        val pkgInfo: PackageInfo = requireNotNull(rawPkgInfo) {
            "APK પેકેજ સ્ટ્રક્ચર અમાન્ય છે."
        }

        if (pkgInfo.packageName != context.packageName) {
            throw Exception(
                "એપ્લિકેશન ID અસંગત છે: અપેક્ષિત ${context.packageName}, મળેલ ${pkgInfo.packageName}"
            )
        }

        val installedCode = getCurrentVersionCode(context)
        val archiveCode = getArchiveVersionCode(pkgInfo)

        if (archiveCode <= installedCode) {
            throw Exception(
                "જૂનું અથવા સમાન વર્ઝન (Code $archiveCode <= Installed $installedCode) ઇન્સ્ટોલ કરી શકાતું નથી."
            )
        }

        if (expectedMinVersionCode != null &&
            archiveCode < expectedMinVersionCode
        ) {
            throw Exception(
                "APK વર્ઝન કોડ ($archiveCode) અપેક્ષિત રિલીઝ ($expectedMinVersionCode) થી ઓછો છે."
            )
        }

        val isSigCompatible = verifySignatureCompatibility(
            context,
            pkgInfo
        )

        if (!isSigCompatible) {
            throw Exception(
                "ડાઉનલોડ કરેલ APK નું સાઇનિંગ સર્ટિફિકેટ ઇન્સ્ટોલ કરેલ એપ્લિકેશન સાથે મેળ ખાતું નથી."
            )
        }

        verificationCache.set(
            CachedVerification(
                path = apkFile.absolutePath,
                length = length,
                lastModified = lastMod,
                pkgInfo = pkgInfo
            )
        )

        pkgInfo
    }

    /**
     * Streams the APK directly into Android's [PackageInstaller.Session] API with exact pre-allocated
     * size, 256 KB buffered writes, and INSTALL_SCENARIO_FAST (API 31+) — eliminating the extra
     * FileProvider IPC + staging copy performed by legacy ACTION_VIEW installs.
     *
     * [onProgress] reports the real staging percentage (0..100) so the update screen can show a
     * determinate progress bar instead of appearing frozen while ~30 MB is copied.
     */
    suspend fun installWithPackageInstallerSession(
        context: Context,
        apkFile: File,
        expectedMinVersionCode: Int? = null,
        onProgress: (Int) -> Unit = {},
        onSessionCreated: (Int) -> Unit = {}
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            verifyDownloadedApk(context, apkFile, expectedMinVersionCode).getOrThrow()

            val installer = context.packageManager.packageInstaller
            // Abandon any orphaned staging sessions from prior interrupted installs.
            runCatching {
                for (sessionInfo in installer.mySessions) {
                    if (sessionInfo.appPackageName == context.packageName) {
                        runCatching { installer.abandonSession(sessionInfo.sessionId) }
                    }
                }
            }

            val apkSize = apkFile.length()
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(context.packageName)
                setSize(apkSize)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    setInstallReason(PackageManager.INSTALL_REASON_USER)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    setInstallScenario(PackageManager.INSTALL_SCENARIO_FAST)
                    setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    setRequestUpdateOwnership(false)
                }
            }

            val sessionId = installer.createSession(params)
            onSessionCreated(sessionId)
            val session = installer.openSession(sessionId)
            try {
                var writtenBytes = 0L
                var lastReportedPercent = -1
                session.openWrite("base.apk", 0L, apkSize).use { outStream ->
                    apkFile.inputStream().buffered(STREAM_BUFFER_BYTES).use { inStream ->
                        val buffer = ByteArray(STREAM_BUFFER_BYTES)
                        while (true) {
                            val read = inStream.read(buffer)
                            if (read == -1) break
                            outStream.write(buffer, 0, read)
                            writtenBytes += read
                            if (apkSize > 0L) {
                                val percent = ((writtenBytes * 100L) / apkSize).toInt().coerceIn(0, 100)
                                if (percent != lastReportedPercent) {
                                    lastReportedPercent = percent
                                    onProgress(percent)
                                }
                            }
                        }
                    }
                    session.fsync(outStream)
                }

                val callbackIntent = Intent(context, InstallResultReceiver::class.java)
                val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                } else {
                    PendingIntent.FLAG_UPDATE_CURRENT
                }
                val pendingIntent = PendingIntent.getBroadcast(context, sessionId, callbackIntent, flags)
                session.commit(pendingIntent.intentSender)
            } catch (t: Throwable) {
                runCatching { session.abandon() }
                throw t
            } finally {
                session.close()
            }
        }
    }

    fun buildInstallIntent(
        context: Context,
        apkFile: File,
        forActivityResult: Boolean = false
    ): Intent {
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )

        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true)
            putExtra(Intent.EXTRA_RETURN_RESULT, true)

            if (!forActivityResult) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    }

    fun launchPackageInstaller(
        context: Context,
        apkFile: File,
        expectedMinVersionCode: Int? = null
    ): Result<Boolean> = runCatching {

        val verification = verifyDownloadedApk(
            context,
            apkFile,
            expectedMinVersionCode
        )

        if (verification.isFailure) {
            throw verification.exceptionOrNull()
                ?: Exception("APK ચકાસણી નિષ્ફળ થઈ.")
        }

        val intent = buildInstallIntent(
            context,
            apkFile,
            forActivityResult = false
        )

        context.startActivity(intent)
        true
    }

    fun verifyAndInstallApk(
        context: Context,
        apkFile: File
    ): Result<Boolean> {
        return launchPackageInstaller(context, apkFile)
    }

    fun relaunchApp(context: Context): Boolean {
        val launchIntent =
            context.packageManager.getLaunchIntentForPackage(context.packageName)
                ?: return false

        launchIntent.addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
        )

        context.startActivity(launchIntent)
        return true
    }
}
