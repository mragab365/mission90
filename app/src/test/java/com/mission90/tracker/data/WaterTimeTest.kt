package com.mission90.tracker.data

import com.mission90.tracker.water.WaterTime
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

class WaterTimeTest {
    private fun t(s: String) = LocalDateTime.parse(s)

    @Test fun insideWindowAddsInterval() {
        assertEquals(t("2026-12-18T18:50"), WaterTime.next(t("2026-12-18T18:40:30"), 10, 8 * 60, 23 * 60))
        assertEquals(t("2026-12-18T18:45"), WaterTime.next(t("2026-12-18T18:40"), 5, 8 * 60, 23 * 60))
    }

    @Test fun afterEndJumpsToNextMorning() {
        assertEquals(t("2026-12-19T08:00"), WaterTime.next(t("2026-12-18T22:45"), 40, 8 * 60, 23 * 60))
    }

    @Test fun beforeStartJumpsToStartSameDay() {
        assertEquals(t("2026-12-18T08:00"), WaterTime.next(t("2026-12-18T03:00"), 10, 8 * 60, 23 * 60))
    }

    @Test fun allDayWhenStartEqualsEnd() {
        assertEquals(t("2026-12-19T02:10"), WaterTime.next(t("2026-12-19T02:00"), 10, 0, 0))
    }
}
