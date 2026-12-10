package com.suntok.patcher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import com.suntok.patcher.databinding.ActivityMainBinding
import com.suntok.patcher.install.SplitInstaller
import com.suntok.patcher.patch.PatchConfig
import com.suntok.patcher.patch.PatchEngine
import com.suntok.patcher.util.ApkExtractor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val engine by lazy { PatchEngine(this) }
    private val config = PatchConfig(
        newPackageName = "com.suntok",
        newAppName = "SunTok",
        sourcePackage = "com.zhiliaoapp.musically"
    )

    private val pickApkLauncher =
        registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            if (uris.isNotEmpty()) {
                handlePickedApks(uris)
            }
        }

    private val installResultReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != SplitInstaller.ACTION_INSTALL_RESULT) return
            val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
            val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()
            when (status) {
                PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                    @Suppress("DEPRECATION")
                    val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                    if (confirm != null) {
                        confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        startActivity(confirm)
                        appendLog("Требуется подтверждение установки...")
                    } else {
                        appendLog("Установщик запросил подтверждение, но intent пустой")
                    }
                }
                PackageInstaller.STATUS_SUCCESS -> appendLog("Установка завершена успешно.")
                PackageInstaller.STATUS_FAILURE_ABORTED -> appendLog("Установка отменена пользователем.")
                else -> appendLog("Ошибка установки ($status): $message")
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val filter = IntentFilter(SplitInstaller.ACTION_INSTALL_RESULT)
        ContextCompat.registerReceiver(
            this,
            installResultReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        binding.pickApkButton.setOnClickListener {
            pickApkLauncher.launch(
                arrayOf(
                    "application/vnd.android.package-archive",
                    "application/octet-stream",
                    "*/*"
                )
            )
        }

        binding.pickInstalledButton.setOnClickListener {
            patchInstalledTikTok()
        }

        binding.openSettingsButton.setOnClickListener {
            openPatchedSettings()
        }

        appendLog("Готово к работе.")
        appendLog("Цель: ${config.sourcePackage} -> ${config.newPackageName} (${config.newAppName})")
        appendLog("Пакет будет переименован: можно ставить рядом с оригиналом.")
    }

    private fun handlePickedApks(uris: List<Uri>) {
        lifecycleScope.launch {
            setBusy(true)
            try {
                val inputs = withContext(Dispatchers.IO) { uris.map { copyUriToCache(it) } }
                appendLog("Выбрано файлов: ${inputs.size}")
                inputs.forEach { appendLog(" - ${it.name}") }

                val result = withContext(Dispatchers.IO) {
                    if (inputs.size == 1) {
                        engine.patchSingleApk(inputs.first(), config) { msg -> postLog(msg) }
                    } else {
                        val base = inputs.find { it.name.contains("base", ignoreCase = true) } ?: inputs.first()
                        val splits = inputs.filter { it != base }
                        engine.patchSplitApks(base, splits, config) { msg -> postLog(msg) }
                    }
                }

                appendLog("Патч завершён. Файлов: ${result.outputApks.size}")
                when {
                    result.outputApks.size == 1 -> installApk(result.outputApks.first())
                    else -> {
                        appendLog("Установка split-набора через PackageInstaller...")
                        withContext(Dispatchers.IO) {
                            SplitInstaller.install(this@MainActivity, result.outputApks)
                        }
                    }
                }
            } catch (t: Throwable) {
                appendLog("Ошибка: ${t.message ?: t.toString()}")
            } finally {
                setBusy(false)
            }
        }
    }

    private fun patchInstalledTikTok() {
        lifecycleScope.launch {
            setBusy(true)
            try {
                appendLog("Поиск установленного TikTok...")
                val extracted = withContext(Dispatchers.IO) {
                    val app = ApkExtractor.findTikTok(this@MainActivity)
                        ?: throw IllegalStateException(
                            "TikTok (${config.sourcePackage}) не найден. Установи TikTok или выбери APK файлом."
                        )
                    postLog("Найдено: ${app.packageName}")
                    ApkExtractor.extract(this@MainActivity, app)
                }
                appendLog("Извлечён: ${extracted.packageName}, split-ов: ${extracted.splitApks.size}")

                val result = withContext(Dispatchers.IO) {
                    if (extracted.isSplit) {
                        engine.patchSplitApks(
                            extracted.baseApk,
                            extracted.splitApks,
                            config
                        ) { msg -> postLog(msg) }
                    } else {
                        engine.patchSingleApk(extracted.baseApk, config) { msg -> postLog(msg) }
                    }
                }

                appendLog("Патч завершён. Файлов: ${result.outputApks.size}")
                when {
                    result.outputApks.size == 1 -> installApk(result.outputApks.first())
                    else -> {
                        appendLog("Установка split-набора через PackageInstaller...")
                        withContext(Dispatchers.IO) {
                            SplitInstaller.install(this@MainActivity, result.outputApks)
                        }
                    }
                }
            } catch (t: Throwable) {
                appendLog("Ошибка: ${t.message ?: t.toString()}")
            } finally {
                setBusy(false)
            }
        }
    }

    private fun copyUriToCache(uri: Uri): File {
        val name = queryDisplayName(uri) ?: "input.apk"
        val safeName = name.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val out = File(cacheDir, "input/$safeName").apply {
            parentFile?.mkdirs()
            delete()
        }
        contentResolver.openInputStream(uri)?.use { input ->
            out.outputStream().use { output -> input.copyTo(output) }
        } ?: throw IllegalStateException("Не удалось открыть APK")
        return out
    }

    private fun queryDisplayName(uri: Uri): String? {
        val cursor = contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null
        )
        cursor?.use {
            if (it.moveToFirst()) {
                val idx = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return it.getString(idx)
            }
        }
        return uri.lastPathSegment
    }

    private fun installApk(apk: File) {
        val uri = FileProvider.getUriForFile(
            this,
            "${applicationContext.packageName}.fileprovider",
            apk
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        appendLog("Запуск установщика...")
        startActivity(intent)
    }

    private fun setBusy(busy: Boolean) {
        binding.pickApkButton.isEnabled = !busy
        binding.pickInstalledButton.isEnabled = !busy
    }

    private fun appendLog(msg: String) {
        val current = binding.statusText.text?.toString().orEmpty()
        binding.statusText.text = if (current.isBlank()) msg else "$current\n$msg"
    }

    private fun postLog(msg: String) {
        runOnUiThread { appendLog(msg) }
    }

    private fun openPatchedSettings() {
        try {
            val intent = Intent().apply {
                setClassName(config.newPackageName, "com.suntok.mod.ui.SunTokSettingsActivity")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
        } catch (t: Throwable) {
            appendLog("Не удалось открыть настройки SunTok: ${t.message}")
            appendLog("Проверь, что пропатченный SunTok установлен (пакет ${config.newPackageName}).")
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            unregisterReceiver(installResultReceiver)
        } catch (_: Throwable) {
        }
    }
}
