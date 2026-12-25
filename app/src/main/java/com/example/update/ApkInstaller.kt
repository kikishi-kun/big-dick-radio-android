package com.example.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File

object ApkInstaller {
    private const val UPDATES_SUBDIR = "apk_updates"
    private const val APK_MIME_TYPE = "application/vnd.android.package-archive"

    fun updatesDir(context: Context): File =
        File(context.applicationContext.cacheDir, UPDATES_SUBDIR).apply { mkdirs() }

    fun canRequestPackageInstalls(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.applicationContext.packageManager.canRequestPackageInstalls()
        } else {
            true
        }

    fun buildUnknownSourcesSettingsIntent(context: Context): Intent =
        Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}"),
        )

    fun launchInstall(context: Context, apkFile: File): Result<Unit> = runCatching {
        require(apkFile.exists() && apkFile.length() > 0L) { "Downloaded APK file is missing." }
        val appCtx = context.applicationContext
        val uri = FileProvider.getUriForFile(
            appCtx,
            "${appCtx.packageName}.fileprovider",
            apkFile,
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, APK_MIME_TYPE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        appCtx.startActivity(installIntent)
    }

    fun cleanupCachedApks(context: Context, keepFile: File? = null) {
        val dir = File(context.applicationContext.cacheDir, UPDATES_SUBDIR)
        if (!dir.exists()) return
        val keepPath = runCatching { keepFile?.canonicalPath }.getOrNull()
        dir.listFiles()?.forEach { file ->
            val currentPath = runCatching { file.canonicalPath }.getOrNull()
            if (keepPath == null || currentPath != keepPath) {
                runCatching { file.delete() }
            }
        }
    }

    fun cleanupTempFiles(context: Context) {
        val dir = File(context.applicationContext.cacheDir, UPDATES_SUBDIR)
        if (!dir.exists()) return
        dir.listFiles()?.forEach { file ->
            if (file.name.endsWith(".tmp", ignoreCase = true)) {
                runCatching { file.delete() }
            }
        }
    }

    @Suppress("DEPRECATION")
    fun currentPackageLastUpdateTime(context: Context): Long = runCatching {
        val pm = context.applicationContext.packageManager
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
            pm.getPackageInfo(context.packageName, 0)
        }
        info.lastUpdateTime
    }.getOrDefault(0L)
}
