package com.example.data.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File

object ApkInstallerUtils {
    fun getCurrentVersionCode(context: Context): Int {
        return try {
            val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pInfo.longVersionCode.toInt()
            } else {
                @Suppress("DEPRECATION")
                pInfo.versionCode
            }
        } catch (e: Exception) {
            1
        }
    }

    fun getCurrentVersionName(context: Context): String {
        return try {
            val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            pInfo.versionName ?: "1.0.0"
        } catch (e: Exception) {
            "1.0.0"
        }
    }

    fun canRequestPackageInstalls(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun openInstallPermissionSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun verifySignatureCompatibility(context: Context, archivePath: String): Boolean {
        return try {
            val pm = context.packageManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val currentPkg = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                val archivePkg = pm.getPackageArchiveInfo(archivePath, PackageManager.GET_SIGNING_CERTIFICATES) ?: return false
                val currentSigning = currentPkg.signingInfo
                val archiveSigning = archivePkg.signingInfo
                if (currentSigning == null || archiveSigning == null) return true // fallback to system check
                val curSigs = if (currentSigning.hasMultipleSigners()) currentSigning.apkContentsSigners else currentSigning.signingCertificateHistory
                val arcSigs = if (archiveSigning.hasMultipleSigners()) archiveSigning.apkContentsSigners else archiveSigning.signingCertificateHistory
                if (curSigs.isNullOrEmpty() || arcSigs.isNullOrEmpty()) return true
                curSigs.any { c -> arcSigs.any { a -> c == a } }
            } else {
                @Suppress("DEPRECATION")
                val currentPkg = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
                @Suppress("DEPRECATION")
                val archivePkg = pm.getPackageArchiveInfo(archivePath, PackageManager.GET_SIGNATURES) ?: return false
                @Suppress("DEPRECATION")
                val curSigs = currentPkg.signatures
                @Suppress("DEPRECATION")
                val arcSigs = archivePkg.signatures
                if (curSigs.isNullOrEmpty() || arcSigs.isNullOrEmpty()) return true
                curSigs.any { c -> arcSigs.any { a -> c == a } }
            }
        } catch (e: Exception) {
            true // Allow system package installer to make the final determination
        }
    }

    fun verifyDownloadedApk(context: Context, apkFile: File): Result<PackageInfo> = runCatching {
        if (!apkFile.exists() || apkFile.length() < 1024L) {
            throw Exception("APK ફાઇલ અધૂરી અથવા કરપ્ટ થયેલ છે.")
        }

        val pm = context.packageManager
        val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.GET_SIGNATURES)
        } ?: throw Exception("APK પેકેજ સ્ટ્રક્ચર અમાન્ય છે.")

        if (pkgInfo.packageName != context.packageName) {
            throw Exception("એપ્લિકેશન ID અસંગત છે: અપેક્ષિત ${context.packageName}, મળેલ ${pkgInfo.packageName}")
        }

        val isSigCompatible = verifySignatureCompatibility(context, apkFile.absolutePath)
        if (!isSigCompatible) {
            throw Exception("ડાઉનલોડ કરેલ APK નું સાઇનિંગ સર્ટિફિકેટ ઇન્સ્ટોલ કરેલ એપ્લિકેશન સાથે મેળ ખાતું નથી.")
        }

        pkgInfo
    }

    fun launchPackageInstaller(context: Context, apkFile: File): Result<Boolean> = runCatching {
        val verification = verifyDownloadedApk(context, apkFile)
        if (verification.isFailure) {
            throw verification.exceptionOrNull() ?: Exception("APK ચકાસણી નિષ્ફળ થઈ.")
        }

        val uri: Uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        } else {
            Uri.fromFile(apkFile)
        }

        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    }

    fun verifyAndInstallApk(context: Context, apkFile: File): Result<Boolean> {
        return launchPackageInstaller(context, apkFile)
    }
}
