package app.fitdash.metrics

import app.fitdash.TODAY
import app.fitdash.settings.Tag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek

class InsightTest {
    private val days = window(TODAY, 40)

    @Test fun `nothing to say without data`() {
        assertNull(insightOfDay(emptyMap(), emptyList(), TODAY, 8000))
    }

    @Test fun `active days lead to longer sleep the next night`() {
        val active = days.filterIndexed { i, _ -> i % 2 == 0 }.toSet()
        val series = mapOf(
            MetricKind.STEPS to days.map { DayValue(it, if (it in active) 9000.0 else 4000.0) },
            MetricKind.SLEEP_HOURS to days.map { DayValue(it, if (it.minusDays(1) in active) 7.5 else 7.0) },
        )
        assertEquals("On days you walk 8,000 steps or more, you sleep 30 minutes longer that night.", insightOfDay(series, emptyList(), TODAY, 8000))
    }

    @Test fun `weekend sleep difference`() {
        val weekend = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)
        val series = mapOf(MetricKind.SLEEP_HOURS to days.map { DayValue(it, if (it.dayOfWeek in weekend) 8.0 else 7.0) })
        assertEquals("You sleep 60 minutes more on weekend nights than in the week.", insightOfDay(series, emptyList(), TODAY, 8000))
    }

    @Test fun `small tag effects stay quiet`() {
        assertNull(insightOfDay(emptyMap(), listOf(TagEffect(Tag.ALCOHOL, 8, -2.0, null, 1.0, null)), TODAY, 8000))
        assertEquals(
            "After days you tag alcohol, your HRV is 9 ms lower the next night.",
            insightOfDay(emptyMap(), listOf(TagEffect(Tag.ALCOHOL, 8, -9.0, null, null, null)), TODAY, 8000),
        )
    }
}
