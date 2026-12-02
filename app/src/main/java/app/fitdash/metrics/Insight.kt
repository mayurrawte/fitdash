package app.fitdash.metrics

import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

// One finding from the user's own last 30 days, a different one each day. Null until there is something real to say.
fun insightOfDay(series: Map<MetricKind, List<DayValue>>, tagEffects: List<TagEffect>, date: LocalDate, stepGoal: Int): String? {
    val days = window(date.minusDays(1), 30)
    val sleep = series[MetricKind.SLEEP_HOURS].orEmpty().mapNotNull { v -> v.value?.let { v.date to it } }.toMap()
    val steps = series[MetricKind.STEPS].orEmpty().mapNotNull { v -> v.value?.let { v.date to it } }.toMap()
    val found = mutableListOf<String>()

    // Sleep is keyed by the morning it ended, so a day's steps go with the next date's sleep.
    val active = days.filter { (steps[it] ?: 0.0) >= stepGoal }.mapNotNull { sleep[it.plusDays(1)] }
    val quiet = days.filter { it in steps && steps.getValue(it) < stepGoal }.mapNotNull { sleep[it.plusDays(1)] }
    if (active.size >= 5 && quiet.size >= 5) {
        val minutes = ((active.average() - quiet.average()) * 60).roundToInt()
        if (abs(minutes) >= 10) found += "On days you walk ${"%,d".format(stepGoal)} steps or more, you sleep ${abs(minutes)} minutes ${if (minutes > 0) "longer" else "less"} that night."
    }

    val weekend = days.filter { it.dayOfWeek == DayOfWeek.SATURDAY || it.dayOfWeek == DayOfWeek.SUNDAY }.mapNotNull { sleep[it] }
    val weekday = days.filter { it.dayOfWeek != DayOfWeek.SATURDAY && it.dayOfWeek != DayOfWeek.SUNDAY }.mapNotNull { sleep[it] }
    if (weekend.size >= 4 && weekday.size >= 10) {
        val minutes = ((weekend.average() - weekday.average()) * 60).roundToInt()
        if (abs(minutes) >= 20) found += "You sleep ${abs(minutes)} minutes ${if (minutes > 0) "more" else "less"} on weekend nights than in the week."
    }

    tagEffects.forEach { e ->
        val hrv = e.hrvMs?.roundToInt() ?: 0
        val score = e.sleepScore?.roundToInt() ?: 0
        when {
            abs(hrv) >= 3 -> found += "After days you tag ${e.tag.label.lowercase()}, your HRV is ${abs(hrv)} ms ${if (hrv > 0) "higher" else "lower"} the next night."
            abs(score) >= 3 -> found += "After days you tag ${e.tag.label.lowercase()}, your sleep score is ${abs(score)} points ${if (score > 0) "higher" else "lower"}."
        }
    }
    return found.takeIf { it.isNotEmpty() }?.let { it[(date.toEpochDay() % it.size).toInt()] }
}
