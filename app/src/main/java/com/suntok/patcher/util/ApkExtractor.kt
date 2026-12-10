package com.suntok.patcher.util

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import java.io.File

data class ExtractedApk(
    val packageName: String,
    val label: String,
    val baseApk: File,
    val splitApks: List<File>
) {
    val isSplit: Boolean get() = splitApks.isNotEmpty()
    val allApks: List<File> get() = listOf(baseApk) + splitApks
}

object ApkExtractor {

    fun listInstalledApps(context: Context): List<ApplicationInfo> {
        val pm = context.packageManager
        return pm.getInstalledApplications(PackageManager.GET_META_DATA)
            .sortedBy { pm.getApplicationLabel(it).toString().lowercase() }
    }

    fun findTikTok(context: Context): ApplicationInfo? {
        val pm = context.packageManager
        return try {
            pm.getApplicationInfo("com.zhiliaoapp.musically", 0)
        } catch (_: PackageManager.NameNotFoundException) {
            // Fallback: try common variants
            listOf(
                "com.ss.android.ugc.trill",
                "com.zhiliaoapp.musically.go"
            ).firstNotNullOfOrNull { pkg ->
                try {
                    pm.getApplicationInfo(pkg, 0)
                } catch (_: PackageManager.NameNotFoundException) {
                    null
                }
            }
        }
    }

    fun extract(context: Context, appInfo: ApplicationInfo): ExtractedApk {
        val pm = context.packageManager
        val label = pm.getApplicationLabel(appInfo).toString()
        val pkg = appInfo.packageName

        val outDir = File(context.cacheDir, "extracted/$pkg").apply {
            deleteRecursively()
            mkdirs()
        }

        val base = copyTo(File(appInfo.sourceDir), File(outDir, "base.apk"))
        val splits = (appInfo.splitSourceDirs ?: emptyArray()).mapIndexed { index, path ->
            val name = appInfo.splitNames?.getOrNull(index) ?: "split_$index"
            copyTo(File(path), File(outDir, "${sanitize(name)}.apk"))
        }

        return ExtractedApk(
            packageName = pkg,
            label = label,
            baseApk = base,
            splitApks = splits
        )
    }

    private fun copyTo(src: File, dst: File): File {
        src.inputStream().use { input ->
            dst.outputStream().use { output ->
                input.copyTo(output)
            }
        }
        return dst
    }

    private fun sanitize(name: String): String = name.replace(Regex("[^A-Za-z0-9._-]"), "_")
}
