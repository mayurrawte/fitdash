package app.fitdash.metrics

import app.fitdash.BuildConfig
import app.fitdash.health.HealthSnapshot
import app.fitdash.health.Workout
import app.fitdash.health.WorkoutSet
import app.fitdash.settings.ActiveWorkout
import app.fitdash.settings.LoggedSet
import app.fitdash.settings.LoggedWorkout
import app.fitdash.settings.RoutineSlot
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

data class Plan(val id: String, val name: String, val place: Place, val exercises: List<String>)

// Each plan covers legs, push, pull, hips and core, so two or three days a week work the whole body.
val PLANS = listOf(
    Plan("gym_a", "Full body 1", Place.GYM, listOf("leg_press", "chest_press", "lat_pulldown", "dumbbell_rdl", "plank")),
    Plan("gym_b", "Full body 2", Place.GYM, listOf("goblet_squat", "shoulder_press", "cable_row", "hip_thrust", "farmers_carry")),
    Plan("home_a", "Full body 1", Place.HOME, listOf("bodyweight_squat", "incline_push_up", "band_row", "glute_bridge", "plank")),
    Plan("home_b", "Full body 2", Place.HOME, listOf("reverse_lunge", "knee_push_up", "dumbbell_row", "single_leg_bridge", "dead_bug")),
)

// The plan at this place that was not done last.
fun nextPlan(place: Place, log: List<LoggedWorkout>): Plan {
    val plans = PLANS.filter { it.place == place }
    val last = log.sortedBy { it.start }.lastOrNull { w -> plans.any { it.id == w.plan } } ?: return plans.first()
    return plans[(plans.indexOfFirst { it.id == last.plan } + 1) % plans.size]
}

fun lastSets(id: String, log: List<LoggedWorkout>): List<LoggedSet> =
    log.sortedByDescending { it.start }.firstNotNullOfOrNull { w -> w.sets.filter { it.exercise == id }.takeIf { it.isNotEmpty() } }.orEmpty()

// amount is reps, or seconds for a hold. better is true when it asks for more than last time.
data class Target(val amount: Int, val kg: Double?, val better: Boolean = false)

private const val MAX_REPS = 30
private const val MAX_SECONDS = 90

fun nextTarget(e: Exercise, log: List<LoggedWorkout>): Target {
    val last = lastSets(e.id, log)
    if (last.isEmpty()) return Target(e.low, null)
    val kg = last.mapNotNull { it.kg }.maxOrNull()
    // Lighter warm-up sets do not hold the weight back.
    val worst = last.filter { it.kg == kg }.minOf { it.amount }
    val done = last.count { it.kg == kg } >= e.sets
    if (kg != null && done && worst >= e.high) return Target(e.low, kg + if (e.move == Move.SQUAT || e.move == Move.HINGE) 5.0 else 2.5, better = true)
    val step = if (e.timed) 5 else 1
    val top = if (kg != null) e.high else if (e.timed) MAX_SECONDS else MAX_REPS
    val amount = if (done) (worst + step).coerceAtMost(maxOf(top, worst)) else worst
    return Target(amount, kg, better = amount > worst)
}

// Health Connect refuses sets that overlap or leave the session, so each one starts after the last ended.
fun loggedSet(active: ActiveWorkout, id: String, amount: Int, kg: Double?, now: Instant): LoggedSet {
    val e = exercise(id)!!
    val seconds = (if (e.timed) amount.toLong() else amount * 3L) * (if (e.eachSide) 2 else 1)
    val floor = active.sets.lastOrNull()?.end ?: active.start
    val start = maxOf(now.minusSeconds(seconds), floor)
    return LoggedSet(id, amount, kg, start, maxOf(now, start.plusSeconds(1)))
}

fun restSeconds(e: Exercise): Long = if (e.move == Move.CORE) 45 else if (e.load == Load.BARBELL || e.move == Move.SQUAT || e.move == Move.HINGE) 90 else 60

// fitdash's own record of a workout has the exact lifts; the Health Connect copy, if there, keeps its distance, calories and heart rate.
fun withLogged(snapshot: HealthSnapshot, log: List<LoggedWorkout>): HealthSnapshot {
    if (log.isEmpty()) return snapshot
    val own = log.associateBy { it.start.toEpochMilli() }
    val seen = mutableSetOf<Long>()
    val sets = { w: LoggedWorkout -> w.sets.map { WorkoutSet(it.start, it.end, ownType(it.exercise), it.amount) } }
    val merged = snapshot.workouts.map { w ->
        val key = w.start.toEpochMilli()
        val mine = own[key]?.takeIf { w.app == BuildConfig.APPLICATION_ID } ?: return@map w
        seen += key
        w.copy(sets = sets(mine))
    }
    val missing = own.filterKeys { it !in seen }.values.map { w ->
        val hr = snapshot.heartRate.filter { it.time >= w.start && it.time <= w.end }.map { it.value }.takeIf { it.size >= Tuning.MIN_WORKOUT_HR_SAMPLES }
        Workout(w.start, w.end, ExerciseType.STRENGTH_TRAINING, w.name, avgHr = hr?.average(), maxHr = hr?.max(), app = BuildConfig.APPLICATION_ID, sets = sets(w))
    }
    return snapshot.copy(workouts = (merged + missing).sortedBy { it.start })
}

private val HOME_WORDS = listOf("home", "bodyweight", "circuit")
private val STRENGTH_WORDS = listOf("strength", "gym", "weights", "workout", "bodyweight", "circuit")

// Only an item about training counts: "Protein shake" has an option called "After the workout instead".
private fun trainingSlot(slots: List<RoutineSlot>, date: LocalDate): RoutineSlot? = routineFor(slots, date).firstOrNull { s ->
    val words = STRENGTH_WORDS + listOf("movement", "exercise", "training")
    s.auto == null && words.any { it in s.title.lowercase() } && (s.options.isEmpty() || s.options.any { o -> STRENGTH_WORDS.any { it in o.name.lowercase() } })
}

// What finishing a workout ticks off: the item's id and the option that fits best.
fun routinePick(slots: List<RoutineSlot>, date: LocalDate, place: Place): Pair<String, String>? {
    val slot = trainingSlot(slots, date) ?: return null
    if (slot.options.isEmpty()) return slot.id to ""
    val fits = { words: List<String> -> slot.options.firstOrNull { o -> words.any { it in o.name.lowercase() } } }
    val pick = (if (place == Place.HOME) fits(HOME_WORDS) else null) ?: fits(STRENGTH_WORDS)!!
    return slot.id to pick.name
}

private const val REST_DAYS = 2L

// Today offers a workout on the routine's strength days; without such an item, once two days have passed since the last.
fun offerWorkout(slots: List<RoutineSlot>, date: LocalDate, trainedOn: LocalDate?): Boolean {
    if (trainedOn == date) return false
    val slot = trainingSlot(slots, date) ?: return trainedOn == null || Duration.between(trainedOn.atStartOfDay(), date.atStartOfDay()).toDays() >= REST_DAYS
    val today = suggestedOption(slot, date) ?: return true
    return STRENGTH_WORDS.any { it in today.name.lowercase() }
}
