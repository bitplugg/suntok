package com.suntok.patcher.patch

import android.content.Context
import com.reandroid.apk.ApkModule
import com.reandroid.arsc.chunk.xml.AndroidManifestBlock
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

data class PatchConfig(
    val newPackageName: String = "com.suntok",
    val newAppName: String = "SunTok",
    val sourcePackage: String = "com.zhiliaoapp.musically"
)

data class PatchResult(
    val outputApks: List<File>,
    val outputDir: File,
    val log: String
)

class PatchEngine(private val context: Context) {

    fun patchSingleApk(
        inputApk: File,
        config: PatchConfig = PatchConfig(),
        onLog: (String) -> Unit = {}
    ): PatchResult {
        val workDir = File(context.cacheDir, "work").apply { deleteRecursively(); mkdirs() }
        val outDir = File(context.cacheDir, "patched").apply { deleteRecursively(); mkdirs() }

        val unsigned = File(workDir, "unsigned-base.apk")
        val signed = File(outDir, "SunTok-${inputApk.nameWithoutExtension}.apk")

        onLog("Загрузка APK: ${inputApk.name}")
        val module = ApkModule.loadApkFile(inputApk)
        val manifest = module.androidManifest

        val originalPackage = manifest?.packageName ?: "(не найден)"
        val versionName = manifest?.versionName ?: ""
        onLog("Оригинальный пакет: $originalPackage")
        onLog("Версия: ${versionName.ifBlank { "(не определена)" }}")

        val effectiveConfig = resolveConfig(versionName, config, onLog)
        applyManifestPatch(manifest, effectiveConfig, onLog, "base")
        injectInitProvider(manifest, effectiveConfig, onLog, "base")

        onLog("Сборка пропатченного APK...")
        module.writeApk(unsigned)
        module.close()

        onLog("Внедрение SunTok DEX...")
        injectModDex(unsigned, onLog, "base")

        onLog("Подпись APK...")
        ApkSignerTool.sign(context, unsigned, signed)

        onLog("Готово: ${signed.name}")
        return PatchResult(outputApks = listOf(signed), outputDir = outDir, log = "OK")
    }

    fun patchSplitApks(
        baseApk: File,
        splitApks: List<File>,
        config: PatchConfig = PatchConfig(),
        onLog: (String) -> Unit = {}
    ): PatchResult {
        val workDir = File(context.cacheDir, "work").apply { deleteRecursively(); mkdirs() }
        val outDir = File(context.cacheDir, "patched").apply { deleteRecursively(); mkdirs() }

        val all = listOf(baseApk) + splitApks
        val outputs = mutableListOf<File>()
        var effectiveConfig = config

        for ((index, apk) in all.withIndex()) {
            val isBase = index == 0
            val label = if (isBase) "base" else "split-$index"
            onLog("[$label] Загрузка: ${apk.name}")

            val unsigned = File(workDir, "unsigned-${apk.name}")
            val signedName = if (isBase) "SunTok-base.apk" else "SunTok-${apk.name}"
            val signed = File(outDir, signedName)

            val module = ApkModule.loadApkFile(apk)
            val manifest = module.androidManifest

            if (manifest != null) {
                if (isBase) {
                    val versionName = manifest.versionName ?: ""
                    onLog("[$label] Версия: ${versionName.ifBlank { "(не определена)" }}")
                    effectiveConfig = resolveConfig(versionName, config, onLog)
                    applyManifestPatch(manifest, effectiveConfig, onLog, label)
                    injectInitProvider(manifest, effectiveConfig, onLog, label)
                } else {
                    val pkg = manifest.packageName
                    if (pkg != null && pkg != effectiveConfig.newPackageName) {
                        onLog("[$label] Пакет: $pkg -> ${effectiveConfig.newPackageName}")
                        manifest.packageName = effectiveConfig.newPackageName
                    } else {
                        onLog("[$label] Манифест: пакет ${pkg ?: "(нет)"}")
                    }
                }
            } else {
                onLog("[$label] Манифест не найден — только переподпись")
            }

            onLog("[$label] Сборка...")
            module.writeApk(unsigned)
            module.close()

            if (isBase) {
                onLog("[$label] Внедрение SunTok DEX...")
                injectModDex(unsigned, onLog, label)
            }

            onLog("[$label] Подпись...")
            ApkSignerTool.sign(context, unsigned, signed)
            outputs += signed
        }

        onLog("Готово. Файлов: ${outputs.size}")
        return PatchResult(outputApks = outputs, outputDir = outDir, log = "OK")
    }

    private fun applyManifestPatch(
        manifest: AndroidManifestBlock?,
        config: PatchConfig,
        onLog: (String) -> Unit,
        label: String
    ) {
        if (manifest == null) {
            onLog("[$label] Манифест не найден, патч пропущен")
            return
        }

        val originalPackage = manifest.packageName
        if (originalPackage != null) {
            onLog("[$label] Пакет: $originalPackage -> ${config.newPackageName}")
            manifest.packageName = config.newPackageName
        } else {
            onLog("[$label] Пакет в манифесте не найден")
        }

        try {
            manifest.setApplicationLabel(config.newAppName)
            onLog("[$label] Имя приложения -> ${config.newAppName}")
        } catch (t: Throwable) {
            onLog("[$label] Не удалось сменить label: ${t.message}")
        }
    }

    private fun injectInitProvider(
        manifest: AndroidManifestBlock?,
        config: PatchConfig,
        onLog: (String) -> Unit,
        label: String
    ) {
        if (manifest == null) return
        try {
            val app = manifest.applicationElement ?: run {
                onLog("[$label] application element не найден, provider/activity не добавлены")
                return
            }

            val provider = app.newElement(AndroidManifestBlock.TAG_provider)
            provider.getOrCreateAndroidAttribute(AndroidManifestBlock.NAME_name, AndroidManifestBlock.ID_name)
                .setValueAsString("com.suntok.mod.SunTokInitProvider")
            provider.getOrCreateAndroidAttribute(AndroidManifestBlock.NAME_authorities, AndroidManifestBlock.ID_authorities)
                .setValueAsString("${config.newPackageName}.suntok.init")
            provider.getOrCreateAndroidAttribute(AndroidManifestBlock.NAME_exported, AndroidManifestBlock.ID_exported)
                .setValueAsBoolean(false)
            onLog("[$label] Добавлен SunTokInitProvider (hook инициализации)")

            val activity = app.newElement(AndroidManifestBlock.TAG_activity)
            activity.getOrCreateAndroidAttribute(AndroidManifestBlock.NAME_name, AndroidManifestBlock.ID_name)
                .setValueAsString("com.suntok.mod.ui.SunTokSettingsActivity")
            activity.getOrCreateAndroidAttribute(AndroidManifestBlock.NAME_exported, AndroidManifestBlock.ID_exported)
                .setValueAsBoolean(true)
            activity.getOrCreateAndroidAttribute(AndroidManifestBlock.NAME_label, AndroidManifestBlock.ID_label)
                .setValueAsString("Настройки SunTok")
            onLog("[$label] Добавлена Activity: Настройки SunTok")

            val receiver = app.newElement(AndroidManifestBlock.TAG_receiver)
            receiver.getOrCreateAndroidAttribute(AndroidManifestBlock.NAME_name, AndroidManifestBlock.ID_name)
                .setValueAsString("com.suntok.mod.SunTokOpenSettingsReceiver")
            receiver.getOrCreateAndroidAttribute(AndroidManifestBlock.NAME_exported, AndroidManifestBlock.ID_exported)
                .setValueAsBoolean(true)
            val intentFilter = receiver.newElement(AndroidManifestBlock.TAG_intent_filter)
            val action = intentFilter.newElement(AndroidManifestBlock.TAG_action)
            action.getOrCreateAndroidAttribute(AndroidManifestBlock.NAME_name, AndroidManifestBlock.ID_name)
                .setValueAsString("com.suntok.mod.OPEN_SETTINGS")
            onLog("[$label] Добавлен receiver для открытия настроек")
        } catch (t: Throwable) {
            onLog("[$label] Не удалось добавить provider/activity: ${t.message}")
        }
    }

    private fun injectModDex(unsignedApk: File, onLog: (String) -> Unit, label: String) {
        val modDex = copyModDexToCache() ?: run {
            onLog("[$label] suntok-mod.dex не найден в assets, пропуск внедрения DEX")
            return
        }
        val tmp = File(unsignedApk.parentFile, unsignedApk.nameWithoutExtension + "-dex.apk")
        ZipFile(unsignedApk).use { zip ->
            val existingDex = zip.entries().asSequence()
                .map { it.name }
                .filter { it.matches(Regex("classes(\\d+)?\\.dex")) }
                .toSet()
            val nextName = nextDexName(existingDex)
            ZipOutputStream(FileOutputStream(tmp)).use { zos ->
                // copy existing entries
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val e = entries.nextElement()
                    val copy = ZipEntry(e.name)
                    copy.method = e.method
                    copy.time = e.time
                    copy.comment = e.comment
                    if (e.method == ZipEntry.STORED) {
                        copy.size = e.size
                        copy.compressedSize = e.compressedSize
                        copy.crc = e.crc
                    }
                    zos.putNextEntry(copy)
                    zip.getInputStream(e).use { it.copyTo(zos) }
                    zos.closeEntry()
                }
                // add mod dex
                zos.putNextEntry(ZipEntry(nextName))
                FileInputStream(modDex).use { it.copyTo(zos) }
                zos.closeEntry()
            }
            onLog("[$label] DEX внедрён как $nextName")
        }
        if (!unsignedApk.delete()) {
            onLog("[$label] Предупреждение: не удалось удалить временный APK")
        }
        if (!tmp.renameTo(unsignedApk)) {
            // fallback copy
            tmp.copyTo(unsignedApk, overwrite = true)
            tmp.delete()
        }
    }

    private fun nextDexName(existing: Set<String>): String {
        if (!existing.contains("classes.dex")) return "classes.dex"
        var i = 2
        while (existing.contains("classes$i.dex")) i++
        return "classes$i.dex"
    }

    private fun copyModDexToCache(): File? {
        return try {
            val out = File(context.cacheDir, "mod/suntok-mod.dex").apply { parentFile?.mkdirs() }
            context.assets.open("suntok-mod.dex").use { input ->
                FileOutputStream(out).use { output -> input.copyTo(output) }
            }
            out
        } catch (_: Throwable) {
            null
        }
    }

    private fun resolveConfig(versionName: String, fallback: PatchConfig, onLog: (String) -> Unit): PatchConfig {
        if (versionName.isBlank()) {
            onLog("Удалённый патч: версия не определена, использую локальные настройки")
            return fallback
        }
        return try {
            val url = "${PatchRepository.DEFAULT_BASE_URL.trimEnd('/')}/patch-$versionName.patch"
            onLog("Загрузка патча: $url")
            val remote = PatchRepository.fetch(versionName)
            if (remote == null) {
                onLog("Патч для версии $versionName не найден, использую локальные настройки")
                fallback
            } else {
                onLog("Патч загружен: ${remote.appName} (${remote.versionName}) -> ${remote.packageName}")
                fallback.copy(
                    newPackageName = remote.packageName,
                    newAppName = remote.appName
                )
            }
        } catch (t: Throwable) {
            onLog("Не удалось скачать патч: ${t.message}. Использую локальные настройки")
            fallback
        }
    }
}
