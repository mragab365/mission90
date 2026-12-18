package com.mission90.tracker.data

import android.content.Context
import android.content.SharedPreferences

object Prefs {
    const val DEFAULT_TARGET_CENTI = 9000L

    private fun sp(ctx: Context): SharedPreferences =
        ctx.applicationContext.getSharedPreferences("mission90_prefs", Context.MODE_PRIVATE)

    fun targetCenti(ctx: Context): Long = sp(ctx).getLong("target_centi", DEFAULT_TARGET_CENTI)
    fun setTargetCenti(ctx: Context, v: Long) { sp(ctx).edit().putLong("target_centi", v).commit() }

    fun widgetTheme(ctx: Context): String = sp(ctx).getString("widget_theme", "green") ?: "green"
    fun setWidgetTheme(ctx: Context, v: String) { sp(ctx).edit().putString("widget_theme", v).commit() }

    fun languageInitialized(ctx: Context): Boolean = sp(ctx).getBoolean("lang_init", false)
    fun setLanguageInitialized(ctx: Context) { sp(ctx).edit().putBoolean("lang_init", true).commit() }
}
