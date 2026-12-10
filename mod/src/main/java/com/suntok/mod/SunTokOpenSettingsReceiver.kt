package com.suntok.mod

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.suntok.mod.ui.SunTokSettingsActivity

class SunTokOpenSettingsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val i = Intent(context, SunTokSettingsActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(i)
    }
}
