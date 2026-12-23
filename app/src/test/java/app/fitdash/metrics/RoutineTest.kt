package app.fitdash.metrics

import app.fitdash.TODAY
import app.fitdash.settings.parseRoutine
import app.fitdash.settings.routineJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import app.fitdash.settings.DayJournal
import java.time.LocalTime

// TODAY is a Sunday.
class RoutineTest {
    private val slots = parseRoutine(
        """{"slots":[
            {"id":"walk","title":"Walk","time":"20:15"},
            {"id":"steps","title":"Steps","auto":"steps","target":7000},
            {"id":"weigh","title":"Weigh in","time":"07:00","days":["SUN"]},
            {"id":"gym","title":"Gym","time":"08:00","days":["MON","THU"]},
            {"id":"drink","title":"Drink","time":"07:30","options":[{"name":"Methi water","days":["SAT"],"note":"1 tsp"},"Chia water","Jeera water"]}
        ]}""",
    )

    @Test fun `parses slots, weekdays and both option forms`() {
        assertEquals(5, slots.size)
        assertEquals(7000.0, slots[1].target!!, 0.0)
        assertEquals(listOf("Methi water", "Chia water", "Jeera water"), slots[4].options.map { it.name })
        assertEquals("1 tsp", slots[4].options[0].note)
        assertNull(slots[0].auto)
    }

    @Test fun `an edited routine survives being written back`() {
        assertEquals(slots, parseRoutine(routineJson(slots)))
    }

    @Test fun `a file that is not a routine gives no slots`() {
        assertTrue(parseRoutine("hello").isEmpty())
        assertTrue(parseRoutine("{}").isEmpty())
    }

    @Test fun `the day shows its own slots in time order`() {
        assertEquals(listOf("steps", "weigh", "drink", "walk"), routineFor(slots, TODAY).map { it.id })
        assertEquals(listOf("steps", "drink", "gym", "walk"), routineFor(slots, TODAY.plusDays(1)).map { it.id })
    }

    @Test fun `asks about the earliest timed slot that is due and unanswered, and a skip is an answer but not done`() {
        val today = routineFor(slots, TODAY)
        assertNull(routineDue(today, null, LocalTime.of(6, 0)))
        assertEquals("weigh", routineDue(today, null, LocalTime.of(9, 0))!!.id)
        val day = DayJournal(routine = mapOf("weigh" to ROUTINE_SKIPPED, "drink" to "Chia water"))
        assertNull(routineDue(today, day, LocalTime.of(9, 0)))
        assertEquals("walk", routineDue(today, day, LocalTime.of(21, 0))!!.id)
    }

    @Test fun `the weekday option wins, otherwise undated options take turns`() {
        val drink = slots[4]
        assertEquals("Methi water", suggestedOption(drink, TODAY.minusDays(1))!!.name)
        assertEquals(setOf("Chia water", "Jeera water"), setOf(suggestedOption(drink, TODAY)!!.name, suggestedOption(drink, TODAY.plusDays(1))!!.name))
        assertNull(suggestedOption(slots[0], TODAY))
    }

    @Test fun `loose AI output is tidied - short times, nulls, unknown auto and repeated ids`() {
        val s = parseRoutine("""{"slots":[{"id":"a","title":"A","time":"7:30","note":null,"auto":"medicine"},{"id":"a","title":"Again"},{"id":"b","title":"B","time":"evening"}]}""")
        assertEquals(listOf("a", "b"), s.map { it.id })
        assertEquals("07:30", s[0].time); assertNull(s[0].note); assertNull(s[0].auto); assertNull(s[1].time)
    }

    @Test fun `an unanswered item does not hold back the next reminder and is not repeated`() {
        val today = routineFor(slots, TODAY)
        assertEquals(listOf("weigh"), routineToRemind(today, null, LocalTime.of(7, 10), emptySet()).map { it.id })
        assertEquals(listOf("drink"), routineToRemind(today, null, LocalTime.of(7, 30), setOf("weigh")).map { it.id })
        assertEquals(listOf("weigh"), routineToRemind(today, null, LocalTime.of(7, 29, 30), emptySet()).map { it.id })
        assertTrue(routineToRemind(today, null, LocalTime.of(14, 0), emptySet()).isEmpty())
        assertTrue(routineToRemind(today, DayJournal(routine = mapOf("weigh" to "")), LocalTime.of(7, 10), emptySet()).isEmpty())
    }

    @Test fun `up next leaves out what is already past`() {
        assertEquals(listOf("walk"), routineAhead(routineFor(slots, TODAY), null, LocalTime.of(12, 0)).map { it.id })
    }

    @Test fun `the next reminder is the next unanswered item left today`() {
        val today = routineFor(slots, TODAY)
        assertEquals(LocalTime.of(7, 30), nextRoutineTime(today, null, LocalTime.of(7, 0)))
        assertEquals(LocalTime.of(20, 15), nextRoutineTime(today, DayJournal(routine = mapOf("drink" to "")), LocalTime.of(7, 0)))
        assertNull(nextRoutineTime(today, null, LocalTime.of(21, 0)))
    }
}
