package app.fitdash.metrics

import app.fitdash.TODAY
import app.fitdash.at
import app.fitdash.settings.DayJournal
import app.fitdash.settings.FoodEntry
import app.fitdash.settings.Meal
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalTime

class FoodTest {
    @Test fun `recent foods put the most eaten first with their latest kcal`() {
        val days = mapOf(
            TODAY.minusDays(1) to DayJournal(food = listOf(FoodEntry(at(TODAY.minusDays(1), 9), "Poha", 250, Meal.BREAKFAST), FoodEntry(at(TODAY.minusDays(1), 13), "Dal rice", 500, Meal.LUNCH))),
            TODAY to DayJournal(food = listOf(FoodEntry(at(TODAY, 9), "poha ", 300, Meal.BREAKFAST))),
        )
        assertEquals(listOf("poha" to 300, "Dal rice" to 500), recentFoods(days))
    }

    @Test fun `meal follows the time of day`() {
        assertEquals(Meal.BREAKFAST, mealAt(LocalTime.of(8, 0)))
        assertEquals(Meal.LUNCH, mealAt(LocalTime.of(13, 30)))
        assertEquals(Meal.SNACK, mealAt(LocalTime.of(17, 0)))
        assertEquals(Meal.DINNER, mealAt(LocalTime.of(21, 0)))
    }

    @Test fun `measurements list only days with one, oldest first`() {
        val days = mapOf(TODAY to DayJournal(waistCm = 86), TODAY.minusDays(7) to DayJournal(waistCm = 88, chestCm = 100), TODAY.minusDays(3) to DayJournal(food = emptyList()))
        assertEquals(listOf(Measurement(TODAY.minusDays(7), 88, 100), Measurement(TODAY, 86, null)), measurements(days))
    }

    @Test fun `waist to height`() {
        assertEquals(0.5, waistToHeight(88, 1.76), 1e-9)
    }

    @Test fun `week food averages only logged days and counts days over`() {
        fun day(kcal: Int) = DayJournal(food = listOf(FoodEntry(at(TODAY, 13), "Thali", kcal, Meal.LUNCH)))
        val days = mapOf(TODAY to day(2400), TODAY.minusDays(1) to day(1800), TODAY.minusDays(3) to day(1500), TODAY.minusDays(9) to day(3000))
        assertEquals(WeekFood(1900, 1, 3), weekFood(days, TODAY, 2000))
        assertEquals(null, weekFood(days - TODAY, TODAY, 2000))
    }

    @Test fun `dish search matches word starts and puts databank dishes first`() {
        val dishes = parseDishes("Dal makhani\t1 katori\t110\t5.0\t0\nPanchmel dal\t1 katori\t166\t7.1\t0\nDal Tadka\t1 serving\t220\t12\t1\nbroken line\n")
        assertEquals(3, dishes.size)
        assertEquals(listOf("Dal makhani", "Dal Tadka", "Panchmel dal"), searchDishes(dishes, "dal").map { it.name })
        assertEquals(listOf("Dal makhani"), searchDishes(dishes, "dal mak").map { it.name })
        assertEquals(emptyList<Dish>(), searchDishes(dishes, "  "))
    }
}
