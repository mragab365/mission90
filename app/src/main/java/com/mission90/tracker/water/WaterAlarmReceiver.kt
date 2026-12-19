package com.mission90.tracker.water

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class WaterAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Water.ACTION_FIRE -> Water.handleDue(context, "backup alarm")
            Water.ACTION_CONFIRM -> Water.confirm(context)
            else -> {
                // Phone restarted, time changed or app updated.
                Water.log(context, "System event: " + (intent.action ?: "").substringAfterLast('.'))
                Water.ensureScheduled(context)
            }
        }
    }
}
