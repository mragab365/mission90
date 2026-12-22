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
    const val ACTION_HEARTBEAT = "com.mission90.tracker.WATER_HEARTBEAT"
    val PRESETS = intArrayOf(5, 10, 15, 20, 30, 40, 60)
    private const val BACKUP_DELAY_MS = 60_000L
    private const val EARLY_MS = 5_000L
    private const val SAFETY_GRACE_MS = 45_000L
    /** Wake the app at least this often, so phone deep sleep can never stop a long reminder. */
    private const val HEARTBEAT_MS = 9 * 60_000L
    /** Battery saver wakes the app every 5 minutes (vivo did not freeze the app with 5-minute activity). */
    private const val HEARTBEAT_SAVER_MS = 5 * 60_000L
    private const val MAX_LATE_MIN = 120L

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
    fun repeatSec(ctx: Context) = sp(ctx).getInt("repeat_sec", 5)
    fun setRepeatSec(ctx: Context, v: Int) { sp(ctx).edit().putInt("repeat_sec", v.coerceIn(3, 120)).commit() }
    /** Silent background sound so vivo never freezes the app (on by default). */
    /** "saver" (short silent pulse every 5 min, default), "max" (silent sound non-stop) or "off". */
    fun keepMode(ctx: Context): String = sp(ctx).getString("keep_mode", "saver") ?: "saver"
    fun setKeepMode(ctx: Context, v: String) { sp(ctx).edit().putString("keep_mode", v).commit() }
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

    /** Main alarm: starts the reminder service directly (works even when vivo has stopped the app). */
    private fun firePI(ctx: Context): PendingIntent =
        PendingIntent.getForegroundService(
            ctx, 200,
            Intent(ctx, WaterService::class.java).setAction(ACTION_FIRE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    /** Backup alarm one minute later, through the broadcast receiver. */
    private fun backupPI(ctx: Context): PendingIntent =
        PendingIntent.getBroadcast(
            ctx, 205,
            Intent(ctx, WaterAlarmReceiver::class.java).setAction(ACTION_FIRE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    /** Older versions used a broadcast with request code 200; cancel it so it never doubles up. */
    private fun legacyPI(ctx: Context): PendingIntent =
        PendingIntent.getBroadcast(
            ctx, 200,
            Intent(ctx, WaterAlarmReceiver::class.java).setAction(ACTION_FIRE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    /** Set (or set again) both alarms for the planned time. Safe to call many times. */
    fun arm(ctx: Context, millis: Long) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val show = PendingIntent.getActivity(
            ctx, 201, Intent(ctx, SettingsActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        try {
            if (exact) {
                // Alarm-clock alarms fire on time even when the phone is idle.
                am.setAlarmClock(AlarmManager.AlarmClockInfo(millis, show), firePI(ctx))
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis + BACKUP_DELAY_MS, backupPI(ctx))
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, firePI(ctx))
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis + BACKUP_DELAY_MS, backupPI(ctx))
            }
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, firePI(ctx))
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis + BACKUP_DELAY_MS, backupPI(ctx))
        }
    }

    private fun heartbeatPI(ctx: Context): PendingIntent =
        PendingIntent.getForegroundService(
            ctx, 206,
            Intent(ctx, WaterService::class.java).setAction(ACTION_HEARTBEAT),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    /** Next wake-up in 9 minutes (replaces the previous one). */
    fun armHeartbeat(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        if (!enabled(ctx)) {
            am.cancel(heartbeatPI(ctx))
            return
        }
        val saver = keepMode(ctx) == "saver"
        val at = System.currentTimeMillis() + (if (saver) HEARTBEAT_SAVER_MS else HEARTBEAT_MS)
        try {
            val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
            if (exact && saver) {
                // Battery saver: wake like a real alarm app (alarm-clock alarm, never delayed by deep sleep).
                val show = PendingIntent.getActivity(
                    ctx, 207, Intent(ctx, SettingsActivity::class.java), PendingIntent.FLAG_IMMUTABLE
                )
                am.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), heartbeatPI(ctx))
            } else if (exact) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, heartbeatPI(ctx))
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, heartbeatPI(ctx))
            }
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, heartbeatPI(ctx))
        }
    }

    private fun cancelAlarms(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        am.cancel(firePI(ctx))
        am.cancel(heartbeatPI(ctx))
        am.cancel(backupPI(ctx))
        am.cancel(legacyPI(ctx))
    }

    /** Cancel any planned reminder and, if enabled, plan the next one from now. */
    fun schedule(ctx: Context) {
        cancelAlarms(ctx)
        if (!enabled(ctx)) {
            sp(ctx).edit().putLong("next", 0L).commit()
            syncService(ctx)
            return
        }
        val next = WaterTime.next(LocalDateTime.now(), interval(ctx), startMin(ctx), endMin(ctx))
        val millis = next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        sp(ctx).edit().putLong("next", millis).commit()
        arm(ctx, millis)
        armHeartbeat(ctx)
        log(ctx, "Planned " + clock(millis) + " (every " + interval(ctx) + " min)")
        syncService(ctx)
    }

    /**
     * Called by the main alarm, the backup alarm, a service restart, the watchdog and app start.
     * Rings if the planned time has come (once), then plans the next reminder.
     */
    fun handleDue(ctx: Context, source: String) {
        if (!enabled(ctx)) return
        val due = nextAt(ctx)
        val now = System.currentTimeMillis()
        if (due == 0L) {
            schedule(ctx)
            return
        }
        // Alarms may ring a few seconds early. Safety checks (watchdog / restart) wait until the alarm is
        // clearly late, so the real alarm always gets the first chance.
        val earliest = when (source) {
            "alarm", "backup alarm" -> due - EARLY_MS
            "app open", "timer", "heartbeat" -> due
            else -> due + SAFETY_GRACE_MS
        }
        if (now < earliest) return   // not time yet (or already handled)
        val lateMin = (now - due) / 60_000L
        val nowMin = LocalDateTime.now().let { it.hour * 60 + it.minute }
        if (WaterTime.inWindow(nowMin, startMin(ctx), endMin(ctx)) && lateMin < MAX_LATE_MIN) {
            log(ctx, "Rang " + clock(now) + (if (lateMin >= 1) " (late $lateMin min)" else "") + " via " + source)
            show(ctx)
        } else {
            log(ctx, "Missed " + clock(due) + " (found at " + clock(now) + " via " + source + ")")
        }
        schedule(ctx)
    }

    private fun startService(ctx: Context, action: String): Boolean = try {
        ContextCompat.startForegroundService(ctx, Intent(ctx, WaterService::class.java).setAction(action))
        true
    } catch (e: Exception) {
        log(ctx, "Phone blocked service start (" + action.substringAfterLast('_') + ")")
        false
    }

    /** Keep the background service running while reminders are on (vivo then keeps the app alive). */
    fun syncService(ctx: Context) {
        if (enabled(ctx) || pending(ctx)) startService(ctx, ACTION_SYNC)
        else ctx.stopService(Intent(ctx, WaterService::class.java))
    }

    /** App opened: catch up a missed reminder, or make sure the alarms are still set. */
    fun ensureScheduled(ctx: Context) {
        if (!enabled(ctx)) return
        val due = nextAt(ctx)
        if (due == 0L || System.currentTimeMillis() >= due) handleDue(ctx, "app open")
        else {
            arm(ctx, due)
            syncService(ctx)
        }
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

    // ---------- reminder log (last 60 lines, newest first) ----------

    private fun clock(millis: Long): String {
        val t = java.time.Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalTime()
        return hhmm(t.hour * 60 + t.minute)
    }

    fun log(ctx: Context, line: String) {
        val stamp = java.time.LocalDateTime.now()
        val day = String.format(java.util.Locale.US, "%02d/%02d", stamp.dayOfMonth, stamp.monthValue)
        val old = sp(ctx).getString("log", "") ?: ""
        val lines = (listOf("$day  $line") + old.split('\n').filter { it.isNotBlank() }).take(60)
        sp(ctx).edit().putString("log", lines.joinToString("\n")).commit()
    }

    fun logText(ctx: Context): String = sp(ctx).getString("log", "") ?: ""
    fun clearLog(ctx: Context) { sp(ctx).edit().remove("log").commit() }

    fun confirm(ctx: Context) {
        if (pending(ctx)) {
            addGlass(ctx)
            log(ctx, "OK " + clock(System.currentTimeMillis()))
        }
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
