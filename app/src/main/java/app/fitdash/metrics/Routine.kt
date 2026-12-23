package app.fitdash.metrics

import java.time.Duration
import app.fitdash.BuildConfig
import app.fitdash.settings.DayJournal
import app.fitdash.settings.RoutineOption
import app.fitdash.settings.RoutineSlot
import java.time.LocalDate
import java.time.LocalTime

// Stored in place of a pick when the answer was "not today".
const val ROUTINE_SKIPPED = "skipped"

fun routineFor(slots: List<RoutineSlot>, date: LocalDate) = slots.filter { it.days.isEmpty() || date.dayOfWeek in it.days }.sortedBy { it.time ?: "" }

// The option tied to this weekday, else the undated ones take turns day by day.
fun suggestedOption(slot: RoutineSlot, date: LocalDate): RoutineOption? {
    slot.options.firstOrNull { date.dayOfWeek in it.days }?.let { return it }
    val free = slot.options.filter { it.days.isEmpty() }
    return if (free.isEmpty()) null else free[(date.toEpochDay() % free.size).toInt()]
}

// Today's figure for a slot that ticks itself; null for one ticked by hand.
fun routineProgress(slot: RoutineSlot, data: TodayData, day: DayJournal?): Double? = when (slot.auto) {
    "steps" -> data.activity?.steps?.toDouble() ?: 0.0
    "active" -> data.activity?.activeMinutes?.toDouble() ?: 0.0
    "sleep" -> (data.sleep?.asleep?.toMinutes() ?: 0) / 60.0
    "water" -> data.waterLiters * 1000
    // The Play build cannot log protein, so there it is ticked by hand.
    "protein" -> if (BuildConfig.FLAVOR == "play") null else day?.protein.orEmpty().sumOf { it.amount }
    "workout" -> data.workouts.size.toDouble()
    else -> null
}

fun routineDone(slot: RoutineSlot, data: TodayData, day: DayJournal?): Boolean =
    routineProgress(slot, data, day)?.let { it >= (slot.target ?: 1.0) } ?: day?.routine?.get(slot.id).let { it != null && it != ROUTINE_SKIPPED }

// Hand-ticked, timed slots with no answer yet.
fun routineOpen(slots: List<RoutineSlot>, day: DayJournal?) = slots.filter { it.auto == null && it.time != null && it.id !in day?.routine.orEmpty() }

// The earliest open slot whose time has come. Times are HH:mm.
fun routineDue(slots: List<RoutineSlot>, day: DayJournal?, now: LocalTime): RoutineSlot? =
    routineOpen(slots, day).firstOrNull { it.time!! <= now.toString().take(5) }

// Open slots to remind about now: due in the last two hours and not reminded yet, so one left unanswered does not hold back the rest.
fun routineToRemind(slots: List<RoutineSlot>, day: DayJournal?, now: LocalTime, sent: Set<String>): List<RoutineSlot> =
    routineOpen(slots, day).filter { it.id !in sent && Duration.between(LocalTime.parse(it.time), now) in Duration.ZERO..Duration.ofHours(2) }

fun routineAhead(slots: List<RoutineSlot>, day: DayJournal?, now: LocalTime) = routineOpen(slots, day).filter { LocalTime.parse(it.time) > now }

fun nextRoutineTime(slots: List<RoutineSlot>, day: DayJournal?, now: LocalTime): LocalTime? =
    routineAhead(slots, day, now).minOfOrNull { LocalTime.parse(it.time) }
