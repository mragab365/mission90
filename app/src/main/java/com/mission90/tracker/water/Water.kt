package com.mission90.tracker.water

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.mission90.tracker.R
import com.mission90.tracker.ui.SettingsActivity
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

object Water {
    const val CHANNEL = "water_reminder_v1"
    const val STATUS_CHANNEL = "water_status_v1"
    const val NOTIF_ID = 9001
    const val STATUS_ID = 9000
    const val ACTION_FIRE = "com.mission90.tracker.WATER_FIRE"
    const val ACTION_CONFIRM = "com.mission90.tracker.WATER_CONFIRM"
    const val ACTION_REMIND = "com.mission90.tracker.WATER_REMIND"
    const val ACTION_SYNC = "com.mission90.tracker.WATER_SYNC"
    val PRESETS = intArrayOf(5, 10, 15, 20, 30, 40, 60)

    private fun sp(ctx: Context): SharedPreferences =
        ctx.applicationContext.getSharedPreferences("mission90_water", Context.MODE_PRIVATE)

    fun enabled(ctx: Context) = sp(ctx).getBoolean("enabled", false)
    fun setEnabled(ctx: Context, v: Boolean) { sp(ctx).edit().putBoolean("enabled", v).commit() }
    fun interval(ctx: Context) = sp(ctx).getInt("interval", 40)
    fun setInterval(ctx: Context, v: Int) { sp(ctx).edit().putInt("interval", v.coerceIn(1, 240)).commit() }
    fun startMin(ctx: Context) = sp(ctx).getInt("start", 8 * 60)
    fun setStartMin(ctx: Context, v: Int) { sp(ctx).edit().putInt("start", v).commit() }
    fun endMin(ctx: Context) = sp(ctx).getInt("end", 23 * 60)
    fun setEndMin(ctx: Context, v: Int) { sp(ctx).edit().putInt("end", v).commit() }
    fun voice(ctx: Context) = sp(ctx).getBoolean("voice", true)
    fun setVoice(ctx: Context, v: Boolean) { sp(ctx).edit().putBoolean("voice", v).commit() }
    fun pending(ctx: Context) = sp(ctx).getBoolean("pending", false)
    fun setPending(ctx: Context, v: Boolean) { sp(ctx).edit().putBoolean("pending", v).commit() }
    fun nextAt(ctx: Context) = sp(ctx).getLong("next", 0L)

    fun glassesToday(ctx: Context): Int {
        val p = sp(ctx)
        return if (p.getString("count_date", "") == LocalDate.now().toString()) p.getInt("count", 0) else 0
    }

    private fun addGlass(ctx: Context) {
        sp(ctx).edit()
            .putString("count_date", LocalDate.now().toString())
            .putInt("count", glassesToday(ctx) + 1)
            .commit()
    }

    fun hhmm(minutes: Int): String = String.format(java.util.Locale.US, "%02d:%02d", minutes / 60, minutes % 60)

    fun ensureChannel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(STATUS_CHANNEL) == null) {
            val st = NotificationChannel(
                STATUS_CHANNEL, ctx.getString(R.string.water_status_channel), NotificationManager.IMPORTANCE_LOW
            )
            st.setShowBadge(false)
            nm.createNotificationChannel(st)
        }
        if (nm.getNotificationChannel(CHANNEL) != null) return
        val ch = NotificationChannel(CHANNEL, ctx.getString(R.string.water_channel), NotificationManager.IMPORTANCE_HIGH)
        ch.setSound(
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        ch.enableVibration(true)
        ch.lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        nm.createNotificationChannel(ch)
    }

    private fun firePI(ctx: Context): PendingIntent =
        PendingIntent.getBroadcast(
            ctx, 200,
            Intent(ctx, WaterAlarmReceiver::class.java).setAction(ACTION_FIRE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    /** Cancel any planned reminder and, if enabled, plan the next one. */
    fun schedule(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        am.cancel(firePI(ctx))
        if (!enabled(ctx)) {
            sp(ctx).edit().putLong("next", 0L).commit()
            syncService(ctx)
            return
        }
        val next = WaterTime.next(LocalDateTime.now(), interval(ctx), startMin(ctx), endMin(ctx))
        val millis = next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val show = PendingIntent.getActivity(
            ctx, 201, Intent(ctx, SettingsActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        try {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()) {
                // Alarm-clock alarms fire on time even when the phone is idle.
                am.setAlarmClock(AlarmManager.AlarmClockInfo(millis, show), firePI(ctx))
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, firePI(ctx))
            }
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, firePI(ctx))
        }
        sp(ctx).edit().putLong("next", millis).commit()
        syncService(ctx)
    }

    private fun startService(ctx: Context, action: String): Boolean = try {
        ContextCompat.startForegroundService(ctx, Intent(ctx, WaterService::class.java).setAction(action))
        true
    } catch (e: Exception) {
        false
    }

    /** Keep the background service running while reminders are on (vivo then keeps the app alive). */
    fun syncService(ctx: Context) {
        if (enabled(ctx) || pending(ctx)) startService(ctx, ACTION_SYNC)
        else ctx.stopService(Intent(ctx, WaterService::class.java))
    }

    /** Make sure a reminder is planned (after app start, the planned time may already be in the past). */
    fun ensureScheduled(ctx: Context) {
        if (!enabled(ctx)) return
        if (nextAt(ctx) < System.currentTimeMillis()) schedule(ctx) else syncService(ctx)
    }

    /** Show the reminder now: speaking service + notification that stays until OK. */
    fun show(ctx: Context) {
        ensureChannel(ctx)
        setPending(ctx, true)
        if (!startService(ctx, ACTION_REMIND)) {
            // Phone refused to start the voice service: still show the reminder that stays until OK.
            try {
                NotificationManagerCompat.from(ctx).notify(NOTIF_ID, buildNotification(ctx))
            } catch (se: SecurityException) {
            }
        }
    }

    fun confirm(ctx: Context) {
        if (pending(ctx)) addGlass(ctx)
        setPending(ctx, false)
        NotificationManagerCompat.from(ctx).cancel(NOTIF_ID)
        if (enabled(ctx)) startService(ctx, ACTION_CONFIRM)
        else ctx.stopService(Intent(ctx, WaterService::class.java))
    }

    fun statusNotification(ctx: Context): Notification {
        val open = PendingIntent.getActivity(
            ctx, 204, Intent(ctx, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val next = nextAt(ctx)
        val text = if (enabled(ctx) && next > 0) {
            val t = java.time.Instant.ofEpochMilli(next).atZone(ZoneId.systemDefault()).toLocalTime()
            ctx.getString(R.string.water_status, hhmm(t.hour * 60 + t.minute), glassesToday(ctx))
        } else {
            ctx.getString(R.string.water_title)
        }
        return NotificationCompat.Builder(ctx, STATUS_CHANNEL)
            .setSmallIcon(R.drawable.ic_water)
            .setColor(ContextCompat.getColor(ctx, R.color.green))
            .setContentTitle(text)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setShowWhen(false)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .build()
    }

    fun buildNotification(ctx: Context): Notification {
        val open = PendingIntent.getActivity(
            ctx, 202,
            Intent(ctx, WaterReminderActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val ok = PendingIntent.getBroadcast(
            ctx, 203,
            Intent(ctx, WaterAlarmReceiver::class.java).setAction(ACTION_CONFIRM),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_water)
            .setColor(ContextCompat.getColor(ctx, R.color.green))
            .setContentTitle(ctx.getString(R.string.water_title))
            .setContentText(ctx.getString(R.string.water_text, glassesToday(ctx)))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(open)
            .setFullScreenIntent(open, true)
            .addAction(R.drawable.ic_water, ctx.getString(R.string.water_ok), ok)
            .build()
        n.flags = n.flags or Notification.FLAG_NO_CLEAR or Notification.FLAG_ONGOING_EVENT
        return n
    }
}
