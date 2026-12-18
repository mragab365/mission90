package com.mission90.tracker.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import java.time.LocalDate

object Repo {
    private fun db(ctx: Context) = WeightDb.get(ctx)

    private fun officialFrom(c: Cursor) = OfficialEntry(
        id = c.getLong(0),
        weightCenti = c.getLong(1),
        date = LocalDate.parse(c.getString(2)),
        note = c.getString(3) ?: ""
    )

    private fun extraFrom(c: Cursor) = ExtraEntry(
        id = c.getLong(0),
        weightCenti = c.getLong(1),
        date = LocalDate.parse(c.getString(2)),
        time = c.getString(3) ?: "",
        context = ExtraContext.parse(c.getString(4)),
        note = c.getString(5) ?: ""
    )

    // ---------- official ----------

    fun official(ctx: Context): List<OfficialEntry> {
        val out = ArrayList<OfficialEntry>()
        db(ctx).readableDatabase.rawQuery(
            "SELECT id, weight_centi, date, note FROM official ORDER BY date ASC", null
        ).use { c -> while (c.moveToNext()) out.add(officialFrom(c)) }
        return out
    }

    fun history(ctx: Context): List<HistoryRow> = Calc.history(official(ctx))

    fun stats(ctx: Context): Stats = Calc.stats(official(ctx), Prefs.targetCenti(ctx))

    fun officialByDate(ctx: Context, date: LocalDate): OfficialEntry? =
        db(ctx).readableDatabase.rawQuery(
            "SELECT id, weight_centi, date, note FROM official WHERE date = ?", arrayOf(date.toString())
        ).use { c -> if (c.moveToFirst()) officialFrom(c) else null }

    fun officialById(ctx: Context, id: Long): OfficialEntry? =
        db(ctx).readableDatabase.rawQuery(
            "SELECT id, weight_centi, date, note FROM official WHERE id = ?", arrayOf(id.toString())
        ).use { c -> if (c.moveToFirst()) officialFrom(c) else null }

    /**
     * Insert (id == null) or update an official entry.
     * replaceId: an existing entry on the same date that the user explicitly chose to replace.
     */
    fun saveOfficial(ctx: Context, id: Long?, weightCenti: Long, date: LocalDate, note: String, replaceId: Long?) {
        val w = db(ctx).writableDatabase
        w.beginTransaction()
        try {
            if (replaceId != null && replaceId != id) {
                w.delete("official", "id = ?", arrayOf(replaceId.toString()))
            }
            val cv = ContentValues()
            cv.put("weight_centi", weightCenti)
            cv.put("date", date.toString())
            cv.put("note", note)
            if (id == null) {
                cv.put("created_at", System.currentTimeMillis())
                w.insertOrThrow("official", null, cv)
            } else {
                w.update("official", cv, "id = ?", arrayOf(id.toString()))
            }
            w.setTransactionSuccessful()
        } finally {
            w.endTransaction()
        }
    }

    fun deleteOfficial(ctx: Context, id: Long) {
        db(ctx).writableDatabase.delete("official", "id = ?", arrayOf(id.toString()))
    }

    // ---------- extra ----------

    fun extras(ctx: Context): List<ExtraEntry> {
        val out = ArrayList<ExtraEntry>()
        db(ctx).readableDatabase.rawQuery(
            "SELECT id, weight_centi, date, time, context, note FROM extra ORDER BY date DESC, time DESC, id DESC", null
        ).use { c -> while (c.moveToNext()) out.add(extraFrom(c)) }
        return out
    }

    fun extraById(ctx: Context, id: Long): ExtraEntry? =
        db(ctx).readableDatabase.rawQuery(
            "SELECT id, weight_centi, date, time, context, note FROM extra WHERE id = ?", arrayOf(id.toString())
        ).use { c -> if (c.moveToFirst()) extraFrom(c) else null }

    fun saveExtra(ctx: Context, id: Long?, weightCenti: Long, date: LocalDate, time: String, context: ExtraContext, note: String) {
        val cv = ContentValues()
        cv.put("weight_centi", weightCenti)
        cv.put("date", date.toString())
        cv.put("time", time)
        cv.put("context", context.name)
        cv.put("note", note)
        val w = db(ctx).writableDatabase
        if (id == null) {
            cv.put("created_at", System.currentTimeMillis())
            w.insertOrThrow("extra", null, cv)
        } else {
            w.update("extra", cv, "id = ?", arrayOf(id.toString()))
        }
    }

    fun deleteExtra(ctx: Context, id: Long) {
        db(ctx).writableDatabase.delete("extra", "id = ?", arrayOf(id.toString()))
    }

    // ---------- bulk ----------

    fun resetToInitial(ctx: Context) {
        val w = db(ctx).writableDatabase
        w.beginTransaction()
        try {
            w.delete("official", null, null)
            w.delete("extra", null, null)
            WeightDb.seed(w)
            w.setTransactionSuccessful()
        } finally {
            w.endTransaction()
        }
        Prefs.setTargetCenti(ctx, Prefs.DEFAULT_TARGET_CENTI)
    }

    fun replaceAll(ctx: Context, targetCenti: Long, official: List<OfficialEntry>, extra: List<ExtraEntry>) {
        val w = db(ctx).writableDatabase
        val now = System.currentTimeMillis()
        w.beginTransaction()
        try {
            w.delete("official", null, null)
            w.delete("extra", null, null)
            for (e in official.associateBy { it.date }.values) {
                val cv = ContentValues()
                cv.put("weight_centi", e.weightCenti)
                cv.put("date", e.date.toString())
                cv.put("note", e.note)
                cv.put("created_at", now)
                w.insertOrThrow("official", null, cv)
            }
            for (e in extra) {
                val cv = ContentValues()
                cv.put("weight_centi", e.weightCenti)
                cv.put("date", e.date.toString())
                cv.put("time", e.time)
                cv.put("context", e.context.name)
                cv.put("note", e.note)
                cv.put("created_at", now)
                w.insertOrThrow("extra", null, cv)
            }
            w.setTransactionSuccessful()
        } finally {
            w.endTransaction()
        }
        Prefs.setTargetCenti(ctx, targetCenti)
    }
}
