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

// Everyday portions so a new user can log without typing numbers; their own foods replace these as they log.
val commonFoods = listOf(
    "Roti" to 120, "Rice, 1 katori" to 200, "Dal, 1 katori" to 150, "Sabzi, 1 katori" to 130,
    "Poha, 1 plate" to 250, "Idli, 2" to 140, "Dosa" to 170, "Chai with sugar" to 90,
)

// One row of assets/foods.tsv. approx marks dishes estimated by us rather than taken from the Indian Nutrient Databank.
data class Dish(val name: String, val portion: String, val kcal: Int, val proteinG: Double, val approx: Boolean)

fun parseDishes(text: String): List<Dish> = text.lineSequence().mapNotNull { line ->
    val f = line.split('\t')
    if (f.size < 5) null else Dish(f[0], f[1], f[2].toIntOrNull() ?: return@mapNotNull null, f[3].toDoubleOrNull() ?: 0.0, f[4] == "1")
}.toList()

// Every typed word must start a word of the dish; names that start with the query come first.
fun searchDishes(dishes: List<Dish>, query: String, limit: Int = 5): List<Dish> {
    val q = query.lowercase().split(Regex("[^a-z]+")).filter { it.isNotEmpty() }
    if (q.isEmpty()) return emptyList()
    return dishes.filter { d ->
        val words = d.name.lowercase().split(Regex("[^a-z]+"))
        q.all { t -> words.any { it.startsWith(t) } }
    }.sortedWith(compareBy<Dish> { !it.name.lowercase().startsWith(q.first()) }.thenBy { it.approx }.thenBy { it.name.length }).take(limit)
}

data class WeekFood(val avgKcal: Int, val daysOver: Int, val daysLogged: Int)

// Only days with food logged count, so a day you forgot doesn't read as a fast.
fun weekFood(days: Map<LocalDate, DayJournal>, end: LocalDate, goal: Int): WeekFood? {
    val totals = (0L..6L).mapNotNull { days[end.minusDays(it)]?.food?.takeIf { f -> f.isNotEmpty() }?.sumOf { f -> f.kcal } }
    if (totals.size < 3) return null
    return WeekFood(totals.average().toInt(), totals.count { it > goal }, totals.size)
}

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
