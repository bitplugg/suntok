package com.suntok.mod.ui

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import com.suntok.mod.SunTokConfig
import org.json.JSONObject
import java.io.File

class SunTokSettingsActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(24))
            setBackgroundColor(Color.parseColor("#121212"))
        }

        val scroll = ScrollView(this)
        scroll.addView(root, ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        setContentView(scroll)

        val cfg = SunTokConfig.load(this)

        root.addView(title("Настройки SunTok"))
        root.addView(subtitle("Мод активен. Настройки сохраняются локально."))

        root.addView(section("Обход ограничений"))
        val regionSwitch = switchRow(root, "Подмена региона (обход запретов)", cfg.optBoolean(SunTokConfig.KEY_REGION_BYPASS, false))
        val regionInput = inputRow(root, "Код региона (например US, KZ, RU)", cfg.optString(SunTokConfig.KEY_REGION, "US"))

        root.addView(section("Лента"))
        val hideAds = switchRow(root, "Скрывать рекламу", cfg.optBoolean(SunTokConfig.KEY_HIDE_ADS, true))
        val hideLive = switchRow(root, "Скрывать эфиры (Live)", cfg.optBoolean(SunTokConfig.KEY_HIDE_LIVE, false))
        val hidePhotos = switchRow(root, "Скрывать фото-посты", cfg.optBoolean(SunTokConfig.KEY_HIDE_PHOTOS, false))

        root.addView(section("Профиль (локально)"))
        val nameColor = inputRow(root, "Цвет ника (#RRGGBB)", cfg.optString(SunTokConfig.KEY_PROFILE_NAME_COLOR, "#FFB300"))
        val avatarShape = inputRow(root, "Форма аватарки (circle/square/rounded)", cfg.optString(SunTokConfig.KEY_PROFILE_AVATAR_SHAPE, "circle"))

        root.addView(section("Профиль .sp (экспорт/импорт)"))
        val spPath = inputRow(root, "Путь к .sp файлу", File(filesDir, "profile.sp").absolutePath)

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val saveBtn = button("Сохранить")
        val exportBtn = button("Экспорт .sp")
        val importBtn = button("Импорт .sp")
        actions.addView(saveBtn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        actions.addView(exportBtn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        actions.addView(importBtn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(actions)

        saveBtn.setOnClickListener {
            val newCfg = JSONObject()
            newCfg.put(SunTokConfig.KEY_REGION_BYPASS, regionSwitch.isChecked)
            newCfg.put(SunTokConfig.KEY_REGION, regionInput.text.toString().trim().ifEmpty { "US" })
            newCfg.put(SunTokConfig.KEY_HIDE_ADS, hideAds.isChecked)
            newCfg.put(SunTokConfig.KEY_HIDE_LIVE, hideLive.isChecked)
            newCfg.put(SunTokConfig.KEY_HIDE_PHOTOS, hidePhotos.isChecked)
            newCfg.put(SunTokConfig.KEY_PROFILE_NAME_COLOR, nameColor.text.toString().trim().ifEmpty { "#FFB300" })
            newCfg.put(SunTokConfig.KEY_PROFILE_AVATAR_SHAPE, avatarShape.text.toString().trim().ifEmpty { "circle" })
            SunTokConfig.save(this, newCfg)
            Toast.makeText(this, "Сохранено", Toast.LENGTH_SHORT).show()
        }

        exportBtn.setOnClickListener {
            try {
                val out = File(spPath.text.toString().trim())
                out.parentFile?.mkdirs()
                SunTokConfig.exportToSp(this, out)
                Toast.makeText(this, "Экспорт: ${out.absolutePath}", Toast.LENGTH_LONG).show()
            } catch (t: Throwable) {
                Toast.makeText(this, "Ошибка экспорта: ${t.message}", Toast.LENGTH_LONG).show()
            }
        }

        importBtn.setOnClickListener {
            try {
                val input = File(spPath.text.toString().trim())
                SunTokConfig.importFromSp(this, input)
                Toast.makeText(this, "Импортировано. Перезапусти приложение.", Toast.LENGTH_LONG).show()
                recreate()
            } catch (t: Throwable) {
                Toast.makeText(this, "Ошибка импорта: ${t.message}", Toast.LENGTH_LONG).show()
            }
        }

        root.addView(note("Важно: часть фич (обход региона, фильтр ленты, кастом профиля) требует target-хуков под конкретную версию TikTok. Этот экран сохраняет настройки и готов как точка управления модом."))
    }

    private fun title(text: String) = TextView(this).apply {
        this.text = text
        textSize = 26f
        setTextColor(Color.parseColor("#FFD54F"))
    }

    private fun subtitle(text: String) = TextView(this).apply {
        this.text = text
        textSize = 14f
        setTextColor(Color.parseColor("#CCCCCC"))
        setPadding(0, dp(6), 0, dp(16))
    }

    private fun section(text: String) = TextView(this).apply {
        this.text = text
        textSize = 18f
        setTextColor(Color.parseColor("#FFB300"))
        setPadding(0, dp(14), 0, dp(8))
    }

    private fun note(text: String) = TextView(this).apply {
        this.text = text
        textSize = 12f
        setTextColor(Color.parseColor("#AAAAAA"))
        setPadding(0, dp(18), 0, 0)
    }

    private fun switchRow(parent: LinearLayout, label: String, checked: Boolean): Switch {
        val sw = Switch(this).apply {
            text = label
            isChecked = checked
            setTextColor(Color.WHITE)
            textSize = 15f
            setPadding(0, dp(6), 0, dp(6))
        }
        parent.addView(sw)
        return sw
    }

    private fun inputRow(parent: LinearLayout, label: String, value: String): EditText {
        val tv = TextView(this).apply {
            text = label
            setTextColor(Color.parseColor("#DDDDDD"))
            textSize = 13f
            setPadding(0, dp(8), 0, dp(2))
        }
        val et = EditText(this).apply {
            setText(value)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#888888"))
            setBackgroundColor(Color.parseColor("#1E1E1E"))
            setPadding(dp(10), dp(10), dp(10), dp(10))
        }
        parent.addView(tv)
        parent.addView(et)
        return et
    }

    private fun button(text: String) = Button(this).apply {
        this.text = text
        textSize = 12f
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
