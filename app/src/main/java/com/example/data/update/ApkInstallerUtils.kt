
package com.example.data.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.BuildConfig
import java.io.File

object ApkInstallerUtils {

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
            throw Exception("APK ફાઇલ અધૂરી અથવા કરપ્ટ થયેલ છે.")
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

        pkgInfo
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
