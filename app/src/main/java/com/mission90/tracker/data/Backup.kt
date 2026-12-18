package com.mission90.tracker.data

import android.content.Context
import com.mission90.tracker.util.Fmt
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime

object Backup {

    data class Parsed(val targetCenti: Long, val official: List<OfficialEntry>, val extra: List<ExtraEntry>)

    fun toJson(ctx: Context): String {
        val root = JSONObject()
        root.put("app", "Mission90")
        root.put("formatVersion", 1)
        root.put("exportedAt", LocalDateTime.now().withNano(0).toString())
        root.put("targetKg", Fmt.kg(Prefs.targetCenti(ctx)))
        val off = JSONArray()
        for (e in Repo.official(ctx)) {
            val o = JSONObject()
            o.put("weightKg", Fmt.kg(e.weightCenti))
            o.put("date", e.date.toString())
            o.put("note", e.note)
            off.put(o)
        }
        root.put("official", off)
        val ex = JSONArray()
        for (e in Repo.extras(ctx)) {
            val o = JSONObject()
            o.put("weightKg", Fmt.kg(e.weightCenti))
            o.put("date", e.date.toString())
            o.put("time", e.time)
            o.put("context", e.context.name)
            o.put("note", e.note)
            ex.put(o)
        }
        root.put("extra", ex)
        return root.toString(2)
    }

    private fun csv(s: String): String =
        if (s.contains(',') || s.contains('"') || s.contains('\n')) "\"" + s.replace("\"", "\"\"") + "\"" else s

    fun toCsv(ctx: Context): String {
        val sb = StringBuilder()
        sb.append("type,weight_kg,date,time,context,difference_kg,note\n")
        for (r in Repo.history(ctx)) {
            sb.append("official,")
                .append(Fmt.kg(r.entry.weightCenti)).append(',')
                .append(r.entry.date).append(",,,")
                .append(r.diffCenti?.let { Fmt.kg(it) } ?: "").append(',')
                .append(csv(r.entry.note)).append('\n')
        }
        for (e in Repo.extras(ctx)) {
            sb.append("extra,")
                .append(Fmt.kg(e.weightCenti)).append(',')
                .append(e.date).append(',')
                .append(e.time).append(',')
                .append(e.context.name).append(",,")
                .append(csv(e.note)).append('\n')
        }
        return sb.toString()
    }

    /** Throws IllegalArgumentException with a readable message when the file is not valid. */
    fun parse(text: String): Parsed {
        val root = try { JSONObject(text) } catch (e: Exception) { throw IllegalArgumentException("not a JSON backup file") }
        if (root.optString("app") != "Mission90") throw IllegalArgumentException("not a Mission 90 backup")
        val target = Fmt.parseWeight(root.optString("targetKg", "90.00"))
            ?: throw IllegalArgumentException("bad target weight")
        val official = ArrayList<OfficialEntry>()
        val offArr = root.optJSONArray("official") ?: JSONArray()
        for (i in 0 until offArr.length()) {
            val o = offArr.getJSONObject(i)
            val w = Fmt.parseWeight(o.get("weightKg").toString())
                ?: throw IllegalArgumentException("bad weight in official row ${i + 1}")
            val d = try { LocalDate.parse(o.getString("date")) } catch (e: Exception) {
                throw IllegalArgumentException("bad date in official row ${i + 1}")
            }
            official.add(OfficialEntry(0, w, d, o.optString("note", "")))
        }
        val extra = ArrayList<ExtraEntry>()
        val exArr = root.optJSONArray("extra") ?: JSONArray()
        for (i in 0 until exArr.length()) {
            val o = exArr.getJSONObject(i)
            val w = Fmt.parseWeight(o.get("weightKg").toString())
                ?: throw IllegalArgumentException("bad weight in extra row ${i + 1}")
            val d = try { LocalDate.parse(o.getString("date")) } catch (e: Exception) {
                throw IllegalArgumentException("bad date in extra row ${i + 1}")
            }
            extra.add(
                ExtraEntry(0, w, d, o.optString("time", ""), ExtraContext.parse(o.optString("context")), o.optString("note", ""))
            )
        }
        return Parsed(target, official.sortedBy { it.date }, extra)
    }
}
