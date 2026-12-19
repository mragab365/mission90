package com.mission90.tracker.util

/** Turns what the speech recognizer heard ("128.5", "128 point 5", "١٢٨٫٥", "128 ونص") into centi-kg. */
object VoiceParse {
    private val HALF = Regex("\\s*(and a half|and half|ونص|و نص|ونصف|و نصف)")
    private val SEP = Regex("(\\d)\\s*(?:point|dot|comma|فاصلة|فاصله|و)\\s*(\\d)")
    private val NUM = Regex("(\\d{2,3})(?:\\s*\\.\\s*(\\d{1,2}))?")

    fun weight(raw: String): Long? {
        var s = Fmt.normalizeDigits(raw).lowercase()
        s = HALF.replace(s, ".5")
        s = SEP.replace(s, "$1.$2")
        val m = NUM.find(s)
        if (m != null) {
            val whole = m.groupValues[1]
            val frac = m.groupValues[2]
            val v = Fmt.parseWeight(if (frac.isEmpty()) whole else "$whole.$frac")
            if (Fmt.validWeight(v)) return v
        }
        // Spoken words: "one hundred twenty eight point five", "مية وتمانية وعشرين ونص"
        val w = NumberWords.parseCenti(raw)
        return if (Fmt.validWeight(w)) w else null
    }
}
