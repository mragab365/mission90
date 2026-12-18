package com.mission90.tracker.ui

import android.content.Context
import android.view.View
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.mission90.tracker.R
import com.mission90.tracker.data.ExtraContext
import com.mission90.tracker.data.ExtraEntry
import com.mission90.tracker.data.HistoryRow
import com.mission90.tracker.util.Fmt

object Rows {
    fun bindHistory(v: View, row: HistoryRow) {
        val ctx = v.context
        v.findViewById<TextView>(R.id.row_weight).text = Fmt.kgUnit(ctx, row.entry.weightCenti)
        v.findViewById<TextView>(R.id.row_date).text = Fmt.date(row.entry.date)
        val diff = v.findViewById<TextView>(R.id.row_diff)
        diff.text = Fmt.diffArrow(ctx, row.diffCenti)
        diff.setTextColor(ContextCompat.getColor(ctx, Fmt.diffColor(row.diffCenti)))
        v.findViewById<TextView>(R.id.row_badge).visibility = if (row.isLatest) View.VISIBLE else View.GONE
        v.setBackgroundResource(if (row.isLatest) R.drawable.bg_row_latest else R.drawable.bg_row)
        val note = v.findViewById<TextView>(R.id.row_note)
        note.text = row.entry.note
        note.visibility = if (row.entry.note.isBlank()) View.GONE else View.VISIBLE
    }

    fun bindExtra(v: View, e: ExtraEntry) {
        val ctx = v.context
        v.findViewById<TextView>(R.id.extra_weight).text = Fmt.kgUnit(ctx, e.weightCenti)
        val whenText = if (e.time.isBlank()) Fmt.date(e.date) else Fmt.date(e.date) + " · " + e.time
        v.findViewById<TextView>(R.id.extra_when).text = whenText
        v.findViewById<TextView>(R.id.extra_context).text = contextLabel(ctx, e.context)
        val note = v.findViewById<TextView>(R.id.extra_note)
        note.text = e.note
        note.visibility = if (e.note.isBlank()) View.GONE else View.VISIBLE
    }

    fun contextLabel(ctx: Context, c: ExtraContext): String = ctx.getString(
        when (c) {
            ExtraContext.AFTER_EXERCISE -> R.string.ctx_after_exercise
            ExtraContext.AFTER_WALKING -> R.string.ctx_after_walking
            ExtraContext.AFTER_EATING -> R.string.ctx_after_eating
            ExtraContext.OTHER -> R.string.ctx_other
        }
    )
}
