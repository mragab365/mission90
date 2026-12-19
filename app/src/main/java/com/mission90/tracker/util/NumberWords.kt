package com.mission90.tracker.util

/**
 * Turns spoken number words into a value, e.g.
 * "one hundred twenty eight point five", "مية وتمانية وعشرين ونص", "مائة وثمانية وعشرون فاصلة خمسة".
 * Returns the value in centi-units (128.5 -> 12850) or null.
 */
object NumberWords {

    private val UNITS: Map<String, Int> = buildMap {
        // English
        listOf("zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten",
            "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen")
            .forEachIndexed { i, w -> put(w, i) }
        put("oh", 0)
        // Arabic (MSA + Egyptian)
        listOf("صفر").forEach { put(it, 0) }
        listOf("واحد", "واحدة", "وحدة").forEach { put(it, 1) }
        listOf("اثنين", "اثنان", "اتنين", "إثنين", "إثنان", "اثنتين").forEach { put(it, 2) }
        listOf("ثلاثة", "ثلاث", "تلاتة", "تلات", "ثلاثه", "تلاته").forEach { put(it, 3) }
        listOf("أربعة", "اربعة", "أربع", "اربع", "اربعه", "أربعه").forEach { put(it, 4) }
        listOf("خمسة", "خمس", "خمسه").forEach { put(it, 5) }
        listOf("ستة", "ست", "سته").forEach { put(it, 6) }
        listOf("سبعة", "سبع", "سبعه").forEach { put(it, 7) }
        listOf("ثمانية", "ثماني", "ثمان", "تمانية", "تمنية", "تمن", "تمانيه", "ثمانيه", "تمنيه").forEach { put(it, 8) }
        listOf("تسعة", "تسع", "تسعه").forEach { put(it, 9) }
        listOf("عشرة", "عشر", "عشره").forEach { put(it, 10) }
        listOf("احدعش", "حداشر", "احداشر", "إحدى").forEach { put(it, 11) }
        listOf("اتناشر", "اثناشر", "اثنا").forEach { put(it, 12) }
        listOf("تلتاشر", "ثلاثتاشر").forEach { put(it, 13) }
        listOf("اربعتاشر", "أربعتاشر", "اربعطاشر").forEach { put(it, 14) }
        listOf("خمستاشر", "خمسطاشر").forEach { put(it, 15) }
        listOf("ستاشر", "سطاشر").forEach { put(it, 16) }
        listOf("سبعتاشر", "سبعطاشر").forEach { put(it, 17) }
        listOf("تمنتاشر", "ثمانتاشر", "تمنطاشر").forEach { put(it, 18) }
        listOf("تسعتاشر", "تسعطاشر").forEach { put(it, 19) }
    }

    private val TENS: Map<String, Int> = buildMap {
        listOf("twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety")
            .forEachIndexed { i, w -> put(w, (i + 2) * 10) }
        listOf("عشرين", "عشرون").forEach { put(it, 20) }
        listOf("ثلاثين", "ثلاثون", "تلاتين").forEach { put(it, 30) }
        listOf("أربعين", "اربعين", "أربعون", "اربعون").forEach { put(it, 40) }
        listOf("خمسين", "خمسون").forEach { put(it, 50) }
        listOf("ستين", "ستون").forEach { put(it, 60) }
        listOf("سبعين", "سبعون").forEach { put(it, 70) }
        listOf("ثمانين", "ثمانون", "تمانين").forEach { put(it, 80) }
        listOf("تسعين", "تسعون").forEach { put(it, 90) }
    }

    private val HUNDREDS: Map<String, Int> = buildMap {
        listOf("hundred").forEach { put(it, 100) }
        listOf("مية", "مئة", "مائة", "ميه", "ميت", "مائه", "مئه").forEach { put(it, 100) }
        listOf("ميتين", "مئتين", "مائتين", "مئتان", "مائتان").forEach { put(it, 200) }
    }

    private val POINT = setOf("point", "dot", "فاصلة", "فاصله", "فاصل", "كسر")
    private val HALF = setOf("half", "نص", "نصف")
    private val QUARTER = setOf("quarter", "ربع")
    private val IGNORE = setOf("and", "a", "kilo", "kilos", "kg", "kilograms", "kilogram", "is", "my", "weight",
        "كيلو", "كيلوجرام", "كيلوغرام", "كجم", "كغ", "وزني", "الوزن", "وزن", "انا", "أنا")

    private fun clean(w: String): String =
        w.trim().trim('.', ',', '!', '?', '،', '؟', '-', '"', '\'')
            .replace('أ', 'ا').let { it } // keep both spellings working through the maps

    /** Looks a word up, also without a leading Arabic "و" (and). */
    private fun lookup(word: String, map: Map<String, Int>): Int? {
        map[word]?.let { return it }
        val alt = word.replace('ا', 'أ')
        map[alt]?.let { return it }
        if (word.startsWith("و") && word.length > 2) {
            val rest = word.substring(1)
            map[rest]?.let { return it }
            map[rest.replace('ا', 'أ')]?.let { return it }
        }
        return null
    }

    fun parseCenti(text: String): Long? {
        val words = Fmt.normalizeDigits(text).lowercase()
            .replace("-", " ")
            .split(Regex("\\s+"))
            .map { clean(it) }
            .filter { it.isNotEmpty() }

        var whole = 0L
        var current = 0L
        var lastUnit = -1
        var any = false
        var frac = -1L // centi
        var i = 0
        while (i < words.size) {
            val w = words[i]
            if (w in IGNORE) { i++; continue }
            val wNoWaw = if (w.startsWith("و") && w.length > 2) w.substring(1) else w
            if (w in POINT) {
                // read what follows as the decimal part
                val rest = words.drop(i + 1).filter { it !in IGNORE }
                frac = decimals(rest)
                break
            }
            if (wNoWaw in HALF || w == "half") { frac = 50; break }
            if (wNoWaw in QUARTER) { frac = 25; break }
            w.toLongOrNull()?.let {
                current += it; any = true; lastUnit = -1; i++
                return@let
            } ?: run {
                val h = lookup(w, HUNDREDS)
                val t = lookup(w, TENS)
                val u = lookup(w, UNITS)
                when {
                    h != null -> {
                        current = if (h == 100 && current in 1..9) current * 100 else current + h
                        any = true; lastUnit = -1
                    }
                    t != null -> { current += t; any = true; lastUnit = -1 }
                    u != null -> {
                        if (u == 10 && lastUnit in 1..9) current += 10 // "ثلاثة عشر" = 13
                        else current += u
                        any = true; lastUnit = u
                    }
                    else -> if (any) {
                        // first unknown word after a number ends it
                        whole += current
                        current = 0
                        i = words.size
                    }
                }
                i++
            }
        }
        whole += current
        if (!any) return null
        return whole * 100 + (if (frac >= 0) frac else 0)
    }

    /** "five" -> 50, "nine five" -> 95, "خمسة وتسعين" -> 95, "25" -> 25 */
    private fun decimals(rest: List<String>): Long {
        if (rest.isEmpty()) return 0
        rest[0].toLongOrNull()?.let { n ->
            val s = n.toString()
            return if (s.length == 1) n * 10 else s.take(2).toLong()
        }
        val digits = ArrayList<Int>()
        var tensPart = 0
        for (w in rest) {
            val t = lookup(w, TENS)
            val u = lookup(w, UNITS)
            when {
                t != null -> tensPart += t
                u != null && u < 10 -> digits.add(u)
                else -> break
            }
        }
        return when {
            tensPart > 0 -> (tensPart + (digits.firstOrNull() ?: 0)).toLong().coerceAtMost(99)
            digits.size >= 2 -> (digits[0] * 10 + digits[1]).toLong()
            digits.size == 1 -> (digits[0] * 10).toLong()
            else -> 0
        }
    }
}
