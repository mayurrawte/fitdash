package app.fitdash.settings

import app.fitdash.TODAY
import app.fitdash.at
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class JournalStoreTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun `toggle on a past date lands on that date`() = runTest {
        val store = JournalStore(tmp.newFile(), CoroutineScope(StandardTestDispatcher(testScheduler)))
        store.toggle(TODAY.minusDays(1), Tag.ALCOHOL)
        advanceUntilIdle()
        assertEquals(setOf(Tag.ALCOHOL), store.flow.value[TODAY.minusDays(1)]?.tags)
        assertNull(store.flow.value[TODAY])
    }

    @Test fun `round trips through the file`() = runTest {
        val f = tmp.newFile(); val a = JournalStore(f, CoroutineScope(StandardTestDispatcher(testScheduler)))
        a.toggle(TODAY, Tag.STRESS); a.add(TODAY, NutrientKind.PROTEIN, Entry(at(TODAY, 9), 25.0, "r1"))
        advanceUntilIdle()
        val b = JournalStore(f, CoroutineScope(StandardTestDispatcher(testScheduler)))
        advanceUntilIdle()
        assertEquals(a.flow.value, b.flow.value)
    }

    @Test fun `food and measurements round trip and clear away`() = runTest {
        val f = tmp.newFile(); val a = JournalStore(f, CoroutineScope(StandardTestDispatcher(testScheduler)))
        a.addFood(TODAY, FoodEntry(at(TODAY, 13), "Dal rice", 520, Meal.LUNCH)); a.setBody(TODAY, 88, 101)
        advanceUntilIdle()
        val b = JournalStore(f, CoroutineScope(StandardTestDispatcher(testScheduler)))
        advanceUntilIdle()
        assertEquals(a.flow.value, b.flow.value)
        b.removeFood(TODAY, FoodEntry(at(TODAY, 13), "Dal rice", 520, Meal.LUNCH)); b.setBody(TODAY, null, null)
        advanceUntilIdle()
        assertNull(b.flow.value[TODAY])
    }

    @Test fun `removing one food keeps the others logged at the same time`() = runTest {
        val s = JournalStore(tmp.newFile(), CoroutineScope(StandardTestDispatcher(testScheduler)))
        val roti = FoodEntry(at(TODAY, 13), "Roti", 120, Meal.LUNCH); val dal = FoodEntry(at(TODAY, 13), "Dal", 150, Meal.LUNCH)
        s.addFood(TODAY, roti); s.addFood(TODAY, roti); s.addFood(TODAY, dal)
        s.removeFood(TODAY, roti)
        assertEquals(listOf(roti, dal), s.flow.value[TODAY]!!.food)
    }

    @Test fun `a routine pasted from an AI reply is read out of its code fence and kept`() = runTest {
        val f = File(tmp.root, "routine.json"); val a = RoutineStore(f, CoroutineScope(StandardTestDispatcher(testScheduler)))
        assertTrue(a.import("Here you go:\n```json\n{\"slots\":[{\"id\":\"walk\",\"title\":\"Walk\",\"time\":\"20:15\"}]}\n```"))
        assertTrue(!a.import("Sorry, I can't help with that."))
        advanceUntilIdle()
        val b = RoutineStore(f, CoroutineScope(StandardTestDispatcher(testScheduler)))
        advanceUntilIdle()
        assertEquals(listOf("walk"), b.flow.value.map { it.id })
    }

    @Test fun `routine picks round trip and clearing the last one drops the day`() = runTest {
        val f = tmp.newFile(); val a = JournalStore(f, CoroutineScope(StandardTestDispatcher(testScheduler)))
        a.setRoutine(TODAY, "drink", "Chia water"); a.setRoutine(TODAY, "vitd", "")
        advanceUntilIdle()
        val b = JournalStore(f, CoroutineScope(StandardTestDispatcher(testScheduler)))
        advanceUntilIdle()
        assertEquals(mapOf("drink" to "Chia water", "vitd" to ""), b.flow.value[TODAY]?.routine)
        b.setRoutine(TODAY, "drink", null); b.setRoutine(TODAY, "vitd", null)
        advanceUntilIdle()
        assertNull(b.flow.value[TODAY])
    }

    @Test fun `remove drops the entry and empty days vanish`() = runTest {
        val s = JournalStore(tmp.newFile(), CoroutineScope(StandardTestDispatcher(testScheduler))); val t = at(TODAY, 9)
        s.add(TODAY, NutrientKind.CAFFEINE, Entry(t, 95.0, null)); s.remove(TODAY, NutrientKind.CAFFEINE, t)
        advanceUntilIdle()
        assertTrue(s.flow.value.isEmpty())
    }

    @Test fun `a toggle before the load finishes lands on the loaded journal`() = runTest {
        val f = tmp.newFile()
        JournalStore(f, CoroutineScope(StandardTestDispatcher(testScheduler))).toggle(TODAY.minusDays(1), Tag.STRESS)
        advanceUntilIdle()
        val store = JournalStore(f, CoroutineScope(StandardTestDispatcher(testScheduler)))
        store.toggle(TODAY, Tag.ALCOHOL)
        advanceUntilIdle()
        assertEquals(setOf(Tag.STRESS), store.flow.value[TODAY.minusDays(1)]?.tags)
        assertEquals(setOf(Tag.ALCOHOL), store.flow.value[TODAY]?.tags)
        val again = JournalStore(f, CoroutineScope(StandardTestDispatcher(testScheduler)))
        advanceUntilIdle()
        assertEquals(store.flow.value, again.flow.value)
    }

    @Test fun `a corrupt file starts empty and is kept aside`() = runTest {
        val f = File(tmp.root, "journal.json").apply { writeText("{not json") }
        val store = JournalStore(f, CoroutineScope(StandardTestDispatcher(testScheduler)))
        advanceUntilIdle()
        assertTrue(store.flow.value.isEmpty())
        assertEquals("{not json", File(tmp.root, "journal.json.bad").readText())
    }

    @Test fun `an add is visible at once, before the write runs`() = runTest {
        val s = JournalStore(tmp.newFile(), CoroutineScope(StandardTestDispatcher(testScheduler))); val e = Entry(at(TODAY, 9), 25.0, null)
        s.add(TODAY, NutrientKind.PROTEIN, e)
        assertEquals(listOf(e), s.flow.value[TODAY]?.protein)
        advanceUntilIdle()
        assertEquals(listOf(e), s.flow.value[TODAY]?.protein)
    }

    @Test fun `a file with a bad date starts empty and is kept aside`() = runTest {
        val f = File(tmp.root, "journal.json").apply { writeText("""{"not-a-date":{"tags":["ALCOHOL"]}}""") }
        val store = JournalStore(f, CoroutineScope(StandardTestDispatcher(testScheduler)))
        advanceUntilIdle()
        assertTrue(store.flow.value.isEmpty())
        assertEquals("""{"not-a-date":{"tags":["ALCOHOL"]}}""", File(tmp.root, "journal.json.bad").readText())
    }
}
