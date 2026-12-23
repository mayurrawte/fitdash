package app.fitdash.metrics

import app.fitdash.health.SleepSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class RemindersTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val day = LocalDate.of(2026, 10, 26)
    private fun at(h: Int, m: Int = 0) = day.atTime(h, m).atZone(zone)
    private val night = SleepSession(at(0, 0).minusHours(1).toInstant(), at(7, 0).toInstant(), emptyList())
    private val window = wakingWindow(listOf(night), at(12), 8.0)

    @Test fun `window runs from half an hour after waking to an hour before bedtime`() {
        assertEquals(at(7, 30), window.start)
        assertEquals(at(22, 0), window.end)
    }

    @Test fun `no night today assumes an 8 AM wake-up`() {
        assertEquals(at(8, 30), wakingWindow(emptyList(), at(12), 8.0).start)
    }

    @Test fun `water reminds only when behind pace`() {
        // At 2:45 PM half the window has passed, so the pace is 1.25 of 2.5 L.
        assertTrue(waterDue(0.5, 2.5, at(14, 45), window, null))
        assertFalse(waterDue(1.1, 2.5, at(14, 45), window, null))
        assertFalse(waterDue(2.5, 2.5, at(21), window, null))
    }

    @Test fun `water waits two hours between reminders and stays quiet outside the window`() {
        assertFalse(waterDue(0.0, 2.5, at(14), window, at(13).toInstant()))
        assertTrue(waterDue(0.0, 2.5, at(14), window, at(12).toInstant()))
        assertFalse(waterDue(0.0, 2.5, at(23), window, null))
    }

    @Test fun `move nudges after a still hour with fresh data`() {
        assertTrue(moveDue(120, at(13, 50).toInstant(), at(14), window, null))
        assertFalse(moveDue(900, at(13, 50).toInstant(), at(14), window, null))
    }

    @Test fun `move stays quiet on stale data, early morning or a recent nudge`() {
        assertFalse(moveDue(0, at(12).toInstant(), at(14), window, null))
        assertFalse(moveDue(0, at(7, 50).toInstant(), at(8), window, null))
        assertFalse(moveDue(0, at(13, 50).toInstant(), at(14), window, at(13, 30).toInstant()))
    }

    // Up at 6:45 on each of the last few mornings.
    private val nights = (0L..4L).map { SleepSession(at(0).minusDays(it).toInstant(), at(6, 45).minusDays(it).toInstant(), emptyList()) }

    @Test fun `wind down works back from the usual wake-up`() {
        val plan = windDown(nights, null, 7.5, at(20))!!
        assertEquals(at(23, 15), plan.asleepBy)
        assertEquals(at(22, 45), plan.remindAt)
        assertEquals(at(6, 45).plusDays(1), plan.wake)
    }

    @Test fun `a bedtime target wins and needs no nights`() {
        val plan = windDown(emptyList(), LocalTime.of(22, 0), 8.0, at(20))!!
        assertEquals(at(22), plan.asleepBy)
        assertEquals(at(6).plusDays(1), plan.wake)
        assertNull(windDown(nights.take(2), null, 8.0, at(20)))
    }

    @Test fun `a target after midnight is reminded the evening before`() {
        val target = LocalTime.of(0, 15)
        val plan = windDown(emptyList(), target, 7.0, at(23, 50))!!
        assertEquals(at(0, 15).plusDays(1), plan.asleepBy)
        assertTrue(windDownDue(plan, at(23, 50), null))
        assertTrue(windDownDue(windDown(emptyList(), target, 7.0, at(0, 5))!!, at(0, 5), null))
    }

    @Test fun `wind down reminds once, in the half hour before`() {
        val plan = windDown(nights, null, 7.5, at(20))!!
        assertFalse(windDownDue(plan, at(22, 44), null))
        assertTrue(windDownDue(plan, at(22, 45), at(22, 45).minusDays(1).toInstant()))
        assertFalse(windDownDue(plan, at(23, 0), at(22, 45).toInstant()))
        assertFalse(windDownDue(plan, at(23, 15), null))
    }

    @Test fun `recap is due once on Sunday evening`() {
        val sunday = at(18).minusDays(1)
        assertTrue(weekRecapDue(sunday, null))
        assertTrue(weekRecapDue(sunday, sunday.minusDays(7).toInstant()))
        assertFalse(weekRecapDue(sunday.plusHours(1), sunday.toInstant()))
        assertFalse(weekRecapDue(sunday.minusHours(1), null))
        assertFalse(weekRecapDue(at(18), null))
    }
}
