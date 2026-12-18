package com.mission90.tracker.util

import android.content.Context
import com.mission90.tracker.R
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

object Fmt {
    const val MIN_WEIGHT_CENTI = 3000L
    const val MAX_WEIGHT_CENTI = 40000L

    /** 12900 -> "129.00" (always 2 decimals, Western digits). */
    fun kg(centi: Long): String = BigDecimal.valueOf(centi, 2).toPlainString()

    /** 9000 -> "90", 9050 -> "90.5" */
    fun kgShort(centi: Long): String = BigDecimal.valueOf(centi, 2).stripTrailingZeros().toPlainString()

    fun kgUnit(ctx: Context, centi: Long): String = ctx.getString(R.string.kg_format, kg(centi))

    fun diff(ctx: Context, d: Long?): String = when {
        d == null -> "—"
        d > 0 -> "+" + kgUnit(ctx, d)
        else -> kgUnit(ctx, d)
    }

    fun diffArrow(ctx: Context, d: Long?): String = when {
        d == null -> "—"
        d < 0 -> "▼ " + kgUnit(ctx, d)
        d > 0 -> "▲ +" + kgUnit(ctx, d)
        else -> "= " + kgUnit(ctx, 0)
    }

    fun diffColor(d: Long?): Int = when {
        d == null -> R.color.text_secondary
        d < 0 -> R.color.green_bright
        d > 0 -> R.color.gain_red
        else -> R.color.text_secondary
    }

    fun pct(p: BigDecimal): String = p.setScale(2, RoundingMode.HALF_UP).toPlainString() + "%"

    /** progress as 0..10000 for ProgressBar(max = 10000) */
    fun progressInt(p: BigDecimal): Int =
        p.multiply(BigDecimal(100)).setScale(0, RoundingMode.HALF_UP).toInt().coerceIn(0, 10000)

    fun date(d: LocalDate): String =
        d.format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.getDefault()))

    fun normalizeDigits(s: String): String = buildString {
        for (ch in s) {
            append(
                when (ch) {
                    in '\u0660'..'\u0669' -> '0' + (ch - '\u0660')
                    in '\u06F0'..'\u06F9' -> '0' + (ch - '\u06F0')
                    '\u066B' -> '.'
                    ',' -> '.'
                    else -> ch
                }
            )
        }
    }

    /** "129.5" -> 12950. Returns null for invalid input or more than 2 decimals. Range is checked by callers. */
    fun parseWeight(raw: String): Long? {
        val s = normalizeDigits(raw).trim()
        if (s.isEmpty()) return null
        val bd = s.toBigDecimalOrNull() ?: return null
        if (bd.signum() <= 0) return null
        if (bd.stripTrailingZeros().scale() > 2) return null
        return try {
            bd.movePointRight(2).setScale(0, RoundingMode.UNNECESSARY).longValueExact()
        } catch (e: ArithmeticException) {
            null
        }
    }

    fun validWeight(centi: Long?): Boolean =
        centi != null && centi in MIN_WEIGHT_CENTI..MAX_WEIGHT_CENTI
}
