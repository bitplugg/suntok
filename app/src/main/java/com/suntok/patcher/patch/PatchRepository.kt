package com.suntok.patcher.patch

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class RemotePatch(
    val versionName: String,
    val packageName: String,
    val appName: String,
    val raw: JSONObject
)

object PatchRepository {
    // User-specified source pattern:
    // https://bitplugg.github.io/suntok/patch-<version_app>.patch
    const val DEFAULT_BASE_URL = "https://bitplugg.github.io/suntok/"

    fun fetch(versionName: String, baseUrl: String = DEFAULT_BASE_URL): RemotePatch? {
        val safeVersion = versionName.trim()
        if (safeVersion.isEmpty()) return null
        val url = URL("${baseUrl.trimEnd('/')}/patch-$safeVersion.patch")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000
            readTimeout = 20000
            requestMethod = "GET"
            setRequestProperty("Accept", "application/json, */*")
        }
        try {
            val code = conn.responseCode
            if (code != 200) return null
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val patch = json.optJSONObject("patch") ?: json
            return RemotePatch(
                versionName = json.optString("versionName", safeVersion),
                packageName = patch.optString("packageName", "com.suntok"),
                appName = patch.optString("appName", "SunTok"),
                raw = json
            )
        } finally {
            conn.disconnect()
        }
    }
}
