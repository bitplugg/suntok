package com.suntok.mod

import android.content.Context
import android.util.Log

/**
 * Entry points called by injected hooks/loader.
 * Real hook wiring is added by the patcher (hybrid injection).
 */
object SunTokFeature {
    private const val TAG = "SunTok"

    fun init(context: Context) {
        // Ensure config exists with defaults.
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
    }

    fun shouldHideAds(context: Context): Boolean =
        SunTokConfig.isEnabled(context, SunTokConfig.KEY_HIDE_ADS, true)

    fun shouldHideLive(context: Context): Boolean =
        SunTokConfig.isEnabled(context, SunTokConfig.KEY_HIDE_LIVE, false)

    fun shouldHidePhotos(context: Context): Boolean =
        SunTokConfig.isEnabled(context, SunTokConfig.KEY_HIDE_PHOTOS, false)

    fun regionOverride(context: Context): String? {
        if (!SunTokConfig.isEnabled(context, SunTokConfig.KEY_REGION_BYPASS, false)) return null
        return SunTokConfig.load(context).optString(SunTokConfig.KEY_REGION, "US")
    }
}
