package app.fitdash.metrics

import app.fitdash.ui.components.weekRecap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class WeekReviewTest {
    private val end = LocalDate.of(2026, 10, 11)

    // 14 days ending on `end`: the first seven at `before`, the last seven at `after`.
    private fun twoWeeks(before: Double?, after: Double?) =
        (13 downTo 0).map { DayValue(end.minusDays(it.toLong()), if (it >= 7) before else after) }

    @Test fun `compares this week with the one before`() {
        val r = weekReview(mapOf(MetricKind.STEPS to twoWeeks(8000.0, 9000.0)), end)!!
        assertEquals(WeekRow(MetricKind.STEPS, 9000.0, 8000.0), r.rows.single())
        assertEquals("You walked 13% more than the week before.", r.headline)
    }

    @Test fun `headline picks the biggest change`() {
        val r = weekReview(
            mapOf(MetricKind.STEPS to twoWeeks(8000.0, 8200.0), MetricKind.SLEEP_HOURS to twoWeeks(7.5, 6.5)),
            end,
        )!!
        assertEquals("You slept 60 minutes less a night than the week before.", r.headline)
    }

    @Test fun `small changes read as a steady week`() {
        val r = weekReview(mapOf(MetricKind.RECOVERY to twoWeeks(70.0, 71.0)), end)!!
        assertEquals("A steady week: everything within 5% of the week before.", r.headline)
    }

    @Test fun `no previous week means no comparison`() {
        val r = weekReview(mapOf(MetricKind.STEPS to twoWeeks(null, 9000.0)), end)!!
        assertNull(r.rows.single().lastWeek)
        assertNull(r.headline)
    }

    @Test fun `too few days gives no review`() {
        val sparse = (13 downTo 0).map { DayValue(end.minusDays(it.toLong()), if (it < 2) 9000.0 else null) }
        assertNull(weekReview(mapOf(MetricKind.STEPS to sparse), end))
    }

    private val monday = LocalDate.of(2026, 10, 12)

    @Test fun `review shows Monday to Wednesday when unseen`() {
        (0L..2L).forEach { assertTrue(showWeekReview(monday.plusDays(it), null)) }
    }

    @Test fun `review is hidden from Thursday`() {
        assertFalse(showWeekReview(monday.plusDays(3), null))
    }

    @Test fun `review is hidden once seen this week`() {
        assertFalse(showWeekReview(monday.plusDays(1), monday))
    }

    @Test fun `review returns when last seen the week before`() {
        assertTrue(showWeekReview(monday, monday.minusDays(7)))
    }

    @Test fun `recap leads with what improved even when something else fell further`() {
        val r = weekReview(mapOf(MetricKind.STEPS to twoWeeks(10000.0, 6000.0), MetricKind.SLEEP_HOURS to twoWeeks(6.5, 7.0)), end)!!
        assertEquals("Sleep up 30 min a night on the week before" to "Sleep a night 7h 0m · Steps a day 6,000", weekRecap(r))
        assertEquals("Steps up 13% on the week before", weekRecap(weekReview(mapOf(MetricKind.STEPS to twoWeeks(8000.0, 9000.0)), end)!!)?.first)
    }

    @Test fun `a week of zeros has no recap`() {
        assertNull(weekRecap(weekReview(mapOf(MetricKind.STEPS to twoWeeks(0.0, 0.0)), end)!!))
    }

    @Test fun `recap names no drop when nothing improved`() {
        assertEquals("Your last 7 days", weekRecap(weekReview(mapOf(MetricKind.STEPS to twoWeeks(9000.0, 6000.0)), end)!!)?.first)
        assertEquals("Your last 7 days", weekRecap(weekReview(mapOf(MetricKind.STEPS to twoWeeks(null, 6000.0)), end)!!)?.first)
    }
}
