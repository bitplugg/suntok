package com.suntok.mod

import android.content.Context
import android.os.Build
import android.telephony.TelephonyManager
import android.util.Log
import java.util.Locale

/**
 * Entry points called by injected hooks/loader.
 * Real hook wiring is added by the patcher (hybrid injection).
 */
object SunTokFeature {
    private const val TAG = "SunTok"

    fun init(context: Context) {
        try {
            val cfg = SunTokConfig.load(context)
            var changed = false
            fun ensure(key: String, value: Any) {
                if (!cfg.has(key)) {
                    cfg.put(key, value)
                    changed = true
                }
            }
            ensure(SunTokConfig.KEY_REGION_BYPASS, false)
            ensure(SunTokConfig.KEY_REGION, "US")
            ensure(SunTokConfig.KEY_HIDE_ADS, true)
            ensure(SunTokConfig.KEY_HIDE_LIVE, false)
            ensure(SunTokConfig.KEY_HIDE_PHOTOS, false)
            ensure(SunTokConfig.KEY_PROFILE_NAME_COLOR, "#FFB300")
            ensure(SunTokConfig.KEY_PROFILE_AVATAR_SHAPE, "circle")
            if (changed) SunTokConfig.save(context, cfg)

            Log.i(TAG, "SunTok mod initialized (package=${context.packageName})")

            if (SunTokConfig.isEnabled(context, SunTokConfig.KEY_REGION_BYPASS, false)) {
                val region = SunTokConfig.load(context).optString(SunTokConfig.KEY_REGION, "US")
                applyRegionBypass(context, region)
            }
        } catch (t: Throwable) {
            Log.e(TAG, "init error", t)
        }
    }

    private fun applyRegionBypass(context: Context, regionCode: String) {
        val code = regionCode.trim().uppercase(Locale.US).ifEmpty { "US" }
        try {
            val locale = Locale("", code)
            Locale.setDefault(locale)
            val res = context.resources
            val conf = res.configuration
            conf.setLocale(locale)
            @Suppress("DEPRECATION")
            res.updateConfiguration(conf, res.displayMetrics)
            Log.i(TAG, "Locale override applied: $code")
        } catch (t: Throwable) {
            Log.e(TAG, "Locale override failed", t)
        }

        try {
            spoofTelephony(context, code)
        } catch (t: Throwable) {
            Log.e(TAG, "Telephony spoof failed", t)
        }

        try {
            spoofPrefs(context, code)
        } catch (t: Throwable) {
            Log.e(TAG, "Prefs spoof failed", t)
        }
    }

    private fun spoofTelephony(context: Context, countryIso: String) {
        val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager ?: return
        val lower = countryIso.lowercase(Locale.US)
        val upper = countryIso.uppercase(Locale.US)

        // Best-effort reflection: some ROMs/versions keep cached fields.
        val cls = tm.javaClass
        val fieldNames = listOf(
            "mSimCountryIso", "mNetworkCountryIso",
            "mSimCountryIsoForPhone", "mNetworkCountryIsoForPhone"
        )
        for (name in fieldNames) {
            try {
                val f = cls.getDeclaredField(name)
                f.isAccessible = true
                val cur = f.get(tm)
                when (cur) {
                    is String -> f.set(tm, lower)
                    is Array<*> -> {
                        @Suppress("UNCHECKED_CAST")
                        val arr = cur as Array<String?>
                        for (i in arr.indices) arr[i] = lower
                    }
                }
                Log.i(TAG, "Spoofed field $name")
            } catch (_: Throwable) {
            }
        }

        // Also try cached system properties via reflection (best effort).
        try {
            val sp = Class.forName("android.os.SystemProperties")
            val get = sp.getMethod("get", String::class.java)
            // no set method exposed normally; skip
            Log.i(TAG, "SystemProperties accessible=${get != null}, country=$upper")
        } catch (_: Throwable) {
        }
    }

    fun shouldHideAds(context: Context): Boolean =
        SunTokConfig.isEnabled(context, SunTokConfig.KEY_HIDE_ADS, true)

    fun shouldHideLive(context: Context): Boolean =
        SunTokConfig.isEnabled(context, SunTokConfig.KEY_HIDE_LIVE, false)

    fun shouldHidePhotos(context: Context): Boolean =
        SunTokConfig.isEnabled(context, SunTokConfig.KEY_HIDE_PHOTOS, false)

    private fun spoofPrefs(context: Context, regionCode: String) {
        val code = regionCode.lowercase(Locale.US)
        val upper = regionCode.uppercase(Locale.US)
        val prefNames = listOf(
            "ttnet_store_region",
            "store_region",
            "aweme_user",
            "app_setting",
            "common_settings",
            "compliance_setting",
            "tt_sdk_settings"
        )
        val keys = listOf(
            "store_region", "store_idc", "sys_region", "carrier_region",
            "op_region", "region", "pref_carrier_region", "last_region"
        )
        for (name in prefNames) {
            try {
                val prefs = context.getSharedPreferences(name, Context.MODE_PRIVATE)
                val editor = prefs.edit()
                var touched = false
                for (k in keys) {
                    if (prefs.contains(k)) {
                        editor.putString(k, code)
                        touched = true
                    }
                }
                // Also set common explicit keys
                if (name == "ttnet_store_region" || name == "store_region") {
                    editor.putString("store_region", code)
                    editor.putString("store_idc", code)
                    touched = true
                }
                if (touched) editor.apply()
            } catch (_: Throwable) {
            }
        }
        Log.i(TAG, "Prefs spoof attempted for region=$upper")
    }

    fun regionOverride(context: Context): String? {
        if (!SunTokConfig.isEnabled(context, SunTokConfig.KEY_REGION_BYPASS, false)) return null
        return SunTokConfig.load(context).optString(SunTokConfig.KEY_REGION, "US")
    }
}
