package com.mission90.tracker.data

import java.math.BigDecimal
import java.time.LocalDate

/** All weights are stored as whole "centi-kilograms" (129.00 KG = 12900) so maths is exact. */
data class OfficialEntry(
    val id: Long,
    val weightCenti: Long,
    val date: LocalDate,
    val note: String
)

data class HistoryRow(
    val entry: OfficialEntry,
    val diffCenti: Long?,
    val isLatest: Boolean
)

enum class ExtraContext { AFTER_EXERCISE, AFTER_WALKING, AFTER_EATING, OTHER;
    companion object {
        fun parse(s: String?): ExtraContext = values().firstOrNull { it.name == s } ?: OTHER
    }
}

data class ExtraEntry(
    val id: Long,
    val weightCenti: Long,
    val date: LocalDate,
    val time: String,
    val context: ExtraContext,
    val note: String
)

data class Stats(
    val hasData: Boolean,
    val startCenti: Long,
    val currentCenti: Long,
    val targetCenti: Long,
    val lastDate: LocalDate?,
    val lostCenti: Long,
    val remainingCenti: Long,
    val requiredCenti: Long,
    val progress: BigDecimal,
    val goalReached: Boolean
)
