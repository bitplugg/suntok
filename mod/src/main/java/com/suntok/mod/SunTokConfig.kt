package com.suntok.mod

import android.content.Context
import org.json.JSONObject
import java.io.File

/**
 * Local SunTok mod settings.
 * Stored as JSON in app-private storage; can be exported/imported as .sp (Sun Profile) file.
 */
object SunTokConfig {
    private const val FILE_NAME = "suntok_config.json"

    @Volatile
    private var cached: JSONObject? = null

    fun load(context: Context): JSONObject {
        cached?.let { return it }
        val file = file(context)
        val obj = if (file.exists()) {
            runCatching { JSONObject(file.readText()) }.getOrElse { JSONObject() }
        } else {
            JSONObject()
        }
        cached = obj
        return obj
    }

    fun save(context: Context, obj: JSONObject) {
        file(context).writeText(obj.toString(2))
        cached = obj
    }

    fun isEnabled(context: Context, key: String, default: Boolean = false): Boolean {
        val obj = load(context)
        return if (obj.has(key)) obj.optBoolean(key, default) else default
    }

    fun set(context: Context, key: String, value: Any) {
        val obj = load(context)
        obj.put(key, value)
        save(context, obj)
    }

    fun exportToSp(context: Context, out: File) {
        out.writeText(load(context).toString(2))
    }

    fun importFromSp(context: Context, input: File) {
        val obj = runCatching { JSONObject(input.readText()) }.getOrElse { JSONObject() }
        save(context, obj)
    }

    private fun file(context: Context): File = File(context.filesDir, FILE_NAME)

    // Feature keys (MVP)
    const val KEY_REGION_BYPASS = "region_bypass_enabled"
    const val KEY_REGION = "region_code"
    const val KEY_HIDE_ADS = "hide_ads"
    const val KEY_HIDE_LIVE = "hide_live"
    const val KEY_HIDE_PHOTOS = "hide_photos"
    const val KEY_PROFILE_NAME_COLOR = "profile_name_color"
    const val KEY_PROFILE_AVATAR_SHAPE = "profile_avatar_shape"
}
