package com.mission90.tracker.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

class CalcTest {
    private fun seed() = listOf(
        OfficialEntry(1, 13680, LocalDate.parse("2026-11-28"), ""),
        OfficialEntry(2, 13210, LocalDate.parse("2026-12-07"), ""),
        OfficialEntry(3, 13150, LocalDate.parse("2026-12-09"), ""),
        OfficialEntry(4, 13095, LocalDate.parse("2026-12-12"), ""),
        OfficialEntry(5, 12900, LocalDate.parse("2026-12-18"), "")
    )

    @Test fun initialDashboardMatchesMission90() {
        val s = Calc.stats(seed(), 9000)
        assertEquals(13680, s.startCenti)
        assertEquals(12900, s.currentCenti)
        assertEquals(780, s.lostCenti)        // 7.80 KG
        assertEquals(3900, s.remainingCenti)  // 39.00 KG
        assertEquals(4680, s.requiredCenti)   // 46.80 KG
        assertEquals(BigDecimal("16.67"), s.progress)
        assertFalse(s.goalReached)
        assertEquals(LocalDate.parse("2026-12-18"), s.lastDate)
    }

    @Test fun differencesAreFromPreviousOfficial() {
        val h = Calc.history(seed())
        assertEquals(null, h[0].diffCenti)
        assertEquals(-470L, h[1].diffCenti)
        assertEquals(-60L, h[2].diffCenti)
        assertEquals(-55L, h[3].diffCenti)
        assertEquals(-195L, h[4].diffCenti)
        assertTrue(h[4].isLatest)
    }

    @Test fun newOfficialRecalculates() {
        val list = seed() + OfficialEntry(6, 12800, LocalDate.parse("2026-12-20"), "")
        val s = Calc.stats(list, 9000)
        assertEquals(880, s.lostCenti)
        assertEquals(3800, s.remainingCenti)
        assertEquals(BigDecimal("18.80"), s.progress)
    }

    @Test fun goalReachedCapsAt100AndRemainingNeverNegative() {
        val list = seed() + OfficialEntry(6, 8900, LocalDate.parse("2027-08-01"), "")
        val s = Calc.stats(list, 9000)
        assertEquals(0, s.remainingCenti)
        assertEquals(BigDecimal("100.00"), s.progress)
        assertTrue(s.goalReached)
    }

    @Test fun gainNeverGivesNegativeProgress() {
        val list = listOf(
            OfficialEntry(1, 13680, LocalDate.parse("2026-11-28"), ""),
            OfficialEntry(2, 13800, LocalDate.parse("2026-11-29"), "")
        )
        assertEquals(BigDecimal("0.00"), Calc.stats(list, 9000).progress)
    }
}
