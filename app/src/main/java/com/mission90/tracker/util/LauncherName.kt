package com.mission90.tracker.util

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * The app name under the home-screen icon can't be changed at run time, so the app ships one
 * launcher entry per target ("Mission 40" ... "Mission 150") and turns on only the matching one.
 */
object LauncherName {
    const val MIN = 40
    const val MAX = 150
    const val DEFAULT = 90

    fun numberFor(targetCenti: Long): Int =
        BigDecimal.valueOf(targetCenti, 2).setScale(0, RoundingMode.HALF_UP).toInt().coerceIn(MIN, MAX)

    private fun comp(ctx: Context, n: Int) = ComponentName(ctx.packageName, "com.mission90.tracker.Launcher$n")

    private fun isOn(ctx: Context, n: Int): Boolean {
        val st = ctx.packageManager.getComponentEnabledSetting(comp(ctx, n))
        return st == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
            (st == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && n == DEFAULT)
    }

    fun current(ctx: Context): Int = (MIN..MAX).firstOrNull { isOn(ctx, it) } ?: DEFAULT

    /** Switch the home-screen name. Turns the new one on first, so there is never zero icons. */
    fun apply(ctx: Context, targetCenti: Long) {
        val want = numberFor(targetCenti)
        val pm = ctx.packageManager
        pm.setComponentEnabledSetting(
            comp(ctx, want), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP
        )
        for (n in MIN..MAX) {
            if (n != want && isOn(ctx, n)) {
                pm.setComponentEnabledSetting(
                    comp(ctx, n), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP
                )
            }
        }
    }
}
