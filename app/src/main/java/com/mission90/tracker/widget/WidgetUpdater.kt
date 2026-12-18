package com.mission90.tracker.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.os.Build
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import com.mission90.tracker.R
import com.mission90.tracker.data.HistoryRow
import com.mission90.tracker.data.Prefs
import com.mission90.tracker.data.Repo
import com.mission90.tracker.data.Stats
import com.mission90.tracker.ui.AddWeightActivity
import com.mission90.tracker.ui.HistoryActivity
import com.mission90.tracker.ui.MainActivity
import com.mission90.tracker.util.Fmt
import java.time.LocalDate
import java.time.LocalTime

object WidgetUpdater {

    private enum class Size { SMALL, MEDIUM, LARGE }

    private val HIST_IDS = intArrayOf(R.id.w_h1, R.id.w_h2, R.id.w_h3, R.id.w_h4, R.id.w_h5, R.id.w_h6)

    /** Refresh every Mission 90 widget on the home screen. */
    fun updateAll(context: Context) {
        val ctx = context.applicationContext
        val mgr = AppWidgetManager.getInstance(ctx) ?: return
        val ids = mgr.getAppWidgetIds(ComponentName(ctx, Mission90Widget::class.java))
        for (id in ids) update(ctx, mgr, id)
    }

    fun update(context: Context, mgr: AppWidgetManager, id: Int) {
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

    private fun build(ctx: Context, size: Size, s: Stats, history: List<HistoryRow>, theme: String): RemoteViews {
        val layout = when (size) {
            Size.SMALL -> R.layout.widget_small
            Size.MEDIUM -> R.layout.widget_medium
            Size.LARGE -> R.layout.widget_large
        }
        val v = RemoteViews(ctx.packageName, layout)

        v.setInt(R.id.widget_root, "setBackgroundResource", backgroundFor(theme))
        v.setProgressBar(R.id.w_bar, 10000, Fmt.progressInt(s.progress), false)

        if (size == Size.SMALL) {
            v.setTextViewText(R.id.w_current, if (s.hasData) Fmt.kgUnit(ctx, s.currentCenti) else "—")
            v.setTextViewText(R.id.w_lost, ctx.getString(R.string.w_lost, Fmt.kgUnit(ctx, s.lostCenti)))
            v.setTextViewText(R.id.w_remaining, ctx.getString(R.string.w_remaining, Fmt.kgUnit(ctx, s.remainingCenti)))
        } else {
            v.setTextViewText(
                R.id.w_title,
                ctx.getString(if (s.goalReached) R.string.widget_title_goal else R.string.widget_title)
            )
            v.setTextViewText(R.id.w_current, if (s.hasData) Fmt.kg(s.currentCenti) else "—")
            v.setTextViewText(R.id.w_lost, if (s.hasData) Fmt.kg(s.lostCenti) else "—")
            v.setTextViewText(R.id.w_remaining, if (s.hasData) Fmt.kg(s.remainingCenti) else "—")
            v.setTextViewText(
                R.id.w_start_target,
                ctx.getString(R.string.w_start_target, Fmt.kg(s.startCenti), Fmt.kg(s.targetCenti))
            )
            v.setTextViewText(R.id.w_last_date, s.lastDate?.let { ctx.getString(R.string.w_last, Fmt.date(it)) } ?: "")
            v.setTextViewText(R.id.w_pct, Fmt.pct(s.progress))
            v.setTextViewText(R.id.w_motivation, motivation(ctx, s))
        }

        if (size == Size.LARGE) {
            val rows = history.takeLast(HIST_IDS.size)
            for (i in HIST_IDS.indices) {
                val rid = HIST_IDS[i]
                if (i < rows.size) {
                    v.setViewVisibility(rid, View.VISIBLE)
                    v.setTextViewText(rid, historyLine(ctx, rows[i]))
                } else {
                    v.setViewVisibility(rid, View.GONE)
                }
            }
        }

        v.setOnClickPendingIntent(R.id.widget_root, openHistory(ctx))
        v.setOnClickPendingIntent(R.id.widget_add, addWeight(ctx, false))
        v.setOnClickPendingIntent(R.id.widget_voice, addWeight(ctx, true))
        return v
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

    private fun motivation(ctx: Context, s: Stats): String {
        if (s.goalReached) return ctx.getString(R.string.goal_short)
        val msgs = ctx.resources.getStringArray(R.array.motivation)
        val slot = LocalDate.now().toEpochDay() * 4 + LocalTime.now().hour / 6
        val raw = msgs[(slot % msgs.size).toInt()]
        return String.format(raw, Fmt.kgShort(s.targetCenti)).uppercase()
    }

    /** Tap on the widget: open the app on the full history screen (Back goes to the dashboard). */
    private fun openHistory(ctx: Context): PendingIntent {
        val main = Intent(ctx, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        val history = Intent(ctx, HistoryActivity::class.java)
        return PendingIntent.getActivities(
            ctx, 100, arrayOf(main, history),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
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
