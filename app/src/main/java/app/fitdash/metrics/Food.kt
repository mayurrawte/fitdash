package app.fitdash.metrics

import app.fitdash.settings.DayJournal
import app.fitdash.settings.FoodEntry
import app.fitdash.settings.Meal
import java.time.LocalDate
import java.time.LocalTime

data class Measurement(val date: LocalDate, val waistCm: Int?, val chestCm: Int?)

// The foods logged most often, each with the kcal it had last time, for one-tap logging.
fun recentFoods(days: Map<LocalDate, DayJournal>, limit: Int = 6): List<Pair<String, Int>> =
    days.toSortedMap().values.flatMap { it.food }.sortedBy { it.at }
        .groupBy { it.name.trim().lowercase() }.values
        .sortedWith(compareByDescending<List<FoodEntry>> { it.size }.thenByDescending { it.last().at })
        .take(limit)
        .map { it.last().name.trim() to it.last().kcal }

fun mealAt(time: LocalTime): Meal = when {
    time.hour < 11 -> Meal.BREAKFAST
    time.hour < 16 -> Meal.LUNCH
    time.hour < 19 -> Meal.SNACK
    else -> Meal.DINNER
}

fun measurements(days: Map<LocalDate, DayJournal>): List<Measurement> =
    days.filterValues { it.waistCm != null || it.chestCm != null }.toSortedMap().map { (d, j) -> Measurement(d, j.waistCm, j.chestCm) }

// Under 0.5 is the usual healthy line; it tracks belly fat better than weight or BMI.
fun waistToHeight(waistCm: Int, heightMeters: Double): Double = waistCm / (heightMeters * 100)
