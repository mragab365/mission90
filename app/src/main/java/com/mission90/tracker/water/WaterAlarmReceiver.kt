package com.mission90.tracker.water

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class WaterAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Water.ACTION_FIRE -> {
                if (!Water.enabled(context)) return
                Water.schedule(context)   // plan the next one first
                Water.show(context)
            }
            Water.ACTION_CONFIRM -> Water.confirm(context)
            else -> Water.schedule(context) // phone restarted, time changed, app updated
        }
    }
}
