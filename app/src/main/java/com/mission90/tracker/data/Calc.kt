package com.mission90.tracker.data

import java.math.BigDecimal
import java.math.RoundingMode

object Calc {
    private val ZERO = BigDecimal("0.00")
    private val HUNDRED = BigDecimal("100.00")

    /** entries must be sorted by date ascending. Only official entries are ever passed here. */
    fun stats(entries: List<OfficialEntry>, targetCenti: Long): Stats {
        if (entries.isEmpty()) {
            return Stats(false, 0, 0, targetCenti, null, 0, 0, 0, ZERO, false)
        }
        val start = entries.first().weightCenti
        val current = entries.last().weightCenti
        // Total Weight Lost = Starting Weight - Current Weight
        val lost = start - current
        // Remaining Weight = Current Weight - Target Weight (never negative)
        val remaining = maxOf(0L, current - targetCenti)
        val required = start - targetCenti
        // Progress = Lost / (Start - Target) x 100, capped 0..100
        val progress = if (required <= 0L) {
            if (current <= targetCenti) HUNDRED else ZERO
        } else {
            BigDecimal.valueOf(lost)
                .multiply(BigDecimal(100))
                .divide(BigDecimal.valueOf(required), 2, RoundingMode.HALF_UP)
                .coerceIn(ZERO, HUNDRED)
        }
        return Stats(
            hasData = true,
            startCenti = start,
            currentCenti = current,
            targetCenti = targetCenti,
            lastDate = entries.last().date,
            lostCenti = lost,
            remainingCenti = remaining,
            requiredCenti = required,
            progress = progress,
            goalReached = current <= targetCenti
        )
    }

    fun history(entries: List<OfficialEntry>): List<HistoryRow> =
        entries.mapIndexed { i, e ->
            HistoryRow(
                entry = e,
                diffCenti = if (i == 0) null else e.weightCenti - entries[i - 1].weightCenti,
                isLatest = i == entries.lastIndex
            )
        }
}
