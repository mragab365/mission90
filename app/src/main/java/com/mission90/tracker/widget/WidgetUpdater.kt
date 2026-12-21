package com.mission90.tracker.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Typeface
import android.os.Build
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import java.util.Locale
import androidx.core.content.ContextCompat
import com.mission90.tracker.R
import com.mission90.tracker.data.HistoryRow
import com.mission90.tracker.data.Prefs
import com.mission90.tracker.data.Repo
import com.mission90.tracker.data.Stats
import com.mission90.tracker.ui.AddWeightActivity
import com.mission90.tracker.ui.MainActivity
import com.mission90.tracker.util.Fmt

object WidgetUpdater {

    private enum class Size { SMALL, MEDIUM, LARGE }

    private val HIST_IDS = intArrayOf(R.id.w_h1, R.id.w_h2, R.id.w_h3, R.id.w_h4, R.id.w_h5, R.id.w_h6)
    private val MSG_IDS = intArrayOf(
        R.id.w_m1, R.id.w_m2, R.id.w_m3, R.id.w_m4, R.id.w_m5, R.id.w_m6, R.id.w_m7, R.id.w_m8
    )

    /** Refresh every Mission 90 widget on the home screen. */
    fun updateAll(context: Context) {
        val ctx = context.applicationContext
        val mgr = AppWidgetManager.getInstance(ctx) ?: return
        val ids = mgr.getAppWidgetIds(ComponentName(ctx, Mission90Widget::class.java))
        for (id in ids) update(ctx, mgr, id)
    }

    /** Context whose texts use the language chosen for the widget (app / English / Arabic). */
    private fun widgetContext(context: Context): Context {
        val lang = Prefs.widgetLang(context)
        if (lang != "en" && lang != "ar") return context
        val cfg = Configuration(context.resources.configuration)
        cfg.setLocale(Locale(lang))
        cfg.setLayoutDirection(Locale(lang))
        return context.createConfigurationContext(cfg)
    }

    fun update(appContext: Context, mgr: AppWidgetManager, id: Int) {
        val context = widgetContext(appContext)
        val stats = Repo.stats(context)
        val history = Repo.history(context)
        val theme = Prefs.widgetTheme(context)

        val views: RemoteViews = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // Android 12+: the launcher picks the best layout for the current size.
            RemoteViews(
                mapOf(
                    SizeF(100f, 60f) to build(context, Size.SMALL, stats, history, theme),
                    SizeF(180f, 150f) to build(context, Size.MEDIUM, stats, history, theme),
                    SizeF(180f, 320f) to build(context, Size.LARGE, stats, history, theme)
                )
            )
        } else {
            val o = mgr.getAppWidgetOptions(id)
            val w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250)
            val h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 180)
            val size = when {
                w < 180 || h < 150 -> Size.SMALL
                h >= 320 -> Size.LARGE
                else -> Size.MEDIUM
            }
            build(context, size, stats, history, theme)
        }
        mgr.updateAppWidget(id, views)
    }

    private fun vis(show: Boolean) = if (show) View.VISIBLE else View.GONE

    private fun build(ctx: Context, size: Size, s: Stats, history: List<HistoryRow>, theme: String): RemoteViews {
        val o = Prefs.widgetOptions(ctx)
        val target = Fmt.kgShort(s.targetCenti)
        // Arabic widget: title on the right, buttons on the left. English: the opposite.
        val rtl = ctx.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val layout = when (size) {
            Size.SMALL -> if (rtl) R.layout.widget_small_rtl else R.layout.widget_small
            Size.MEDIUM -> if (rtl) R.layout.widget_medium_rtl else R.layout.widget_medium
            Size.LARGE -> if (rtl) R.layout.widget_large_rtl else R.layout.widget_large
        }
        val v = RemoteViews(ctx.packageName, layout)

        v.setInt(R.id.widget_root, "setBackgroundResource", backgroundFor(theme))
        v.setProgressBar(R.id.w_bar, 10000, Fmt.progressInt(s.progress), false)
        v.setViewVisibility(R.id.w_bar, vis(o.bar))

        if (size == Size.SMALL) {
            v.setTextViewText(R.id.w_current, if (s.hasData) Fmt.kgUnit(ctx, s.currentCenti) else "—")
            v.setTextViewText(R.id.w_lost, ctx.getString(R.string.w_lost, Fmt.kgUnit(ctx, s.lostCenti)))
            v.setTextViewText(R.id.w_remaining, ctx.getString(R.string.w_remaining, Fmt.kgUnit(ctx, s.remainingCenti)))
            v.setViewVisibility(R.id.w_current, if (o.current) View.VISIBLE else View.INVISIBLE)
            v.setViewVisibility(R.id.w_lost, vis(o.lost))
            v.setViewVisibility(R.id.w_remaining, vis(o.remaining))
            v.setViewVisibility(R.id.widget_voice, vis(o.header))
            v.setViewVisibility(R.id.widget_add, vis(o.header))
        } else {
            v.setViewVisibility(R.id.w_header, vis(o.header))
            v.setTextViewText(
                R.id.w_title,
                if (s.goalReached) ctx.getString(R.string.widget_title_goal) else missionTitle(target)
            )
            v.setTextViewText(R.id.w_l1, ctx.getString(R.string.w_lbl_current))
            v.setTextViewText(R.id.w_l2, ctx.getString(R.string.w_lbl_lost))
            v.setTextViewText(R.id.w_l3, ctx.getString(R.string.w_lbl_left))

            v.setTextViewText(R.id.w_current, if (s.hasData) Fmt.kg(s.currentCenti) else "—")
            v.setTextViewText(R.id.w_lost, if (s.hasData) Fmt.kg(s.lostCenti) else "—")
            v.setTextViewText(R.id.w_remaining, if (s.hasData) Fmt.kg(s.remainingCenti) else "—")
            v.setViewVisibility(R.id.tile_current, vis(o.current))
            v.setViewVisibility(R.id.tile_lost, vis(o.lost))
            v.setViewVisibility(R.id.tile_left, vis(o.remaining))
            v.setViewVisibility(R.id.w_tiles, vis(o.current || o.lost || o.remaining))

            v.setTextViewText(
                R.id.w_start_target,
                ctx.getString(R.string.w_start_target, Fmt.kg(s.startCenti), Fmt.kg(s.targetCenti))
            )
            v.setViewVisibility(R.id.w_start_target, vis(o.startTarget))

            v.setTextViewText(R.id.w_last_date, s.lastDate?.let { ctx.getString(R.string.w_last, Fmt.date(it)) } ?: "")
            v.setTextViewText(R.id.w_pct, Fmt.pct(s.progress))
            v.setViewVisibility(R.id.w_last_date, if (o.lastDate) View.VISIBLE else View.INVISIBLE)
            v.setViewVisibility(R.id.w_pct, vis(o.bar))
            v.setViewVisibility(R.id.w_info, vis(o.lastDate || o.bar))

            // Motivation: messages in random order, the widget flips to the next one every few seconds.
            val msgs = motivations(ctx, s)
            for (i in MSG_IDS.indices) v.setTextViewText(MSG_IDS[i], msgs[i % msgs.size])
            v.setViewVisibility(R.id.w_flipper, vis(o.motivation))
        }

        if (size == Size.LARGE) {
            v.setViewVisibility(R.id.w_hist_title, vis(o.history))
            v.setTextViewText(R.id.w_hist_title, ctx.getString(R.string.w_history))
            val rows = history.takeLast(HIST_IDS.size)
            for (i in HIST_IDS.indices) {
                val rid = HIST_IDS[i]
                if (o.history && i < rows.size) {
                    v.setViewVisibility(rid, View.VISIBLE)
                    v.setTextViewText(rid, historyLine(ctx, rows[i]))
                } else {
                    v.setViewVisibility(rid, View.GONE)
                }
            }
        }

        v.setOnClickPendingIntent(R.id.widget_root, openApp(ctx))
        v.setOnClickPendingIntent(R.id.widget_add, addWeight(ctx, false))
        v.setOnClickPendingIntent(R.id.widget_voice, addWeight(ctx, true))
        return v
    }

    /** Always "🏆 MISSION 90" in English, whatever the app or widget language. */
    fun missionTitle(target: String) = "🏆 MISSION $target"

    private fun motivations(widgetCtx: Context, s: Stats): List<String> {
        val ctx = when (val l = Prefs.motivLang(widgetCtx)) {
            "en", "ar" -> {
                val cfg = Configuration(widgetCtx.resources.configuration)
                cfg.setLocale(Locale(l))
                widgetCtx.createConfigurationContext(cfg)
            }
            else -> widgetCtx
        }
        if (s.goalReached) return listOf(ctx.getString(R.string.goal_short))
        val target = Fmt.kgShort(s.targetCenti)
        return ctx.resources.getStringArray(R.array.motivation)
            .map { String.format(it, target).uppercase() }
            .shuffled()
    }

    private fun backgroundFor(theme: String): Int = when (theme) {
        "charcoal" -> R.drawable.widget_bg_charcoal
        "black" -> R.drawable.widget_bg_black
        else -> R.drawable.widget_bg_green
    }

    private fun historyLine(ctx: Context, row: HistoryRow): CharSequence {
        val sb = SpannableStringBuilder()
        val green = ContextCompat.getColor(ctx, R.color.green_bright)
        val secondary = ContextCompat.getColor(ctx, R.color.text_secondary)
        val start = sb.length
        sb.append(Fmt.kgUnit(ctx, row.entry.weightCenti))
        sb.setSpan(StyleSpan(Typeface.BOLD), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        if (row.isLatest) {
            sb.setSpan(ForegroundColorSpan(green), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        val dStart = sb.length
        sb.append("  |  ").append(Fmt.date(row.entry.date))
        sb.setSpan(ForegroundColorSpan(secondary), dStart, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        if (row.diffCenti != null) {
            val fStart = sb.length
            sb.append("  ").append(Fmt.diff(ctx, row.diffCenti))
            sb.setSpan(
                ForegroundColorSpan(ContextCompat.getColor(ctx, Fmt.diffColor(row.diffCenti))),
                fStart, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        return sb
    }

    /** Tap on the widget: open the app (dashboard). */
    private fun openApp(ctx: Context): PendingIntent {
        val main = Intent(ctx, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(ctx, 100, main, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun addWeight(ctx: Context, voice: Boolean): PendingIntent {
        val i = AddWeightActivity.officialIntent(ctx, null, voice)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        return PendingIntent.getActivity(
            ctx, if (voice) 102 else 101, i,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }
}
