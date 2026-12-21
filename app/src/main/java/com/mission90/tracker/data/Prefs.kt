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

    /** "app", "en" or "ar" */
    fun widgetLang(ctx: Context): String = sp(ctx).getString("widget_lang", "app") ?: "app"
    fun setWidgetLang(ctx: Context, v: String) { sp(ctx).edit().putString("widget_lang", v).commit() }

    /** Voice input language: "both" (Arabic + English), "ar", "en" or "phone" */
    fun voiceLang(ctx: Context): String = sp(ctx).getString("voice_lang", "both") ?: "both"
    fun setVoiceLang(ctx: Context, v: String) { sp(ctx).edit().putString("voice_lang", v).commit() }

    /** Motivation messages on the widget: "widget" (same as widget), "en" or "ar" */
    fun motivLang(ctx: Context): String = sp(ctx).getString("motiv_lang", "widget") ?: "widget"
    fun setMotivLang(ctx: Context, v: String) { sp(ctx).edit().putString("motiv_lang", v).commit() }

    fun languageInitialized(ctx: Context): Boolean = sp(ctx).getBoolean("lang_init", false)
    fun setLanguageInitialized(ctx: Context) { sp(ctx).edit().putBoolean("lang_init", true).commit() }

    /** What the home screen widget shows. */
    data class WidgetOptions(
        val header: Boolean,
        val current: Boolean,
        val lost: Boolean,
        val remaining: Boolean,
        val bar: Boolean,
        val lastDate: Boolean,
        val startTarget: Boolean,
        val motivation: Boolean,
        val history: Boolean
    )

    val WIDGET_DEFAULTS = linkedMapOf(
        "header" to true, "current" to true, "lost" to true, "remaining" to true, "bar" to true,
        "lastDate" to false, "startTarget" to false, "motivation" to true, "history" to false
    )

    fun widgetFlag(ctx: Context, key: String): Boolean = sp(ctx).getBoolean("w_$key", WIDGET_DEFAULTS[key] ?: true)
    fun setWidgetFlag(ctx: Context, key: String, v: Boolean) { sp(ctx).edit().putBoolean("w_$key", v).commit() }

    fun widgetOptions(ctx: Context) = WidgetOptions(
        header = widgetFlag(ctx, "header"),
        current = widgetFlag(ctx, "current"),
        lost = widgetFlag(ctx, "lost"),
        remaining = widgetFlag(ctx, "remaining"),
        bar = widgetFlag(ctx, "bar"),
        lastDate = widgetFlag(ctx, "lastDate"),
        startTarget = widgetFlag(ctx, "startTarget"),
        motivation = widgetFlag(ctx, "motivation"),
        history = widgetFlag(ctx, "history")
    )
}
