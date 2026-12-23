package app.fitdash.metrics

import app.fitdash.health.SleepSession
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZonedDateTime

data class WakingWindow(val start: ZonedDateTime, val end: ZonedDateTime) {
    operator fun contains(t: ZonedDateTime) = !t.isBefore(start) && t.isBefore(end)
}

// From half an hour after this morning's wake-up to an hour before the bedtime the sleep goal implies.
// No night recorded today: assume an 8 AM wake-up.
fun wakingWindow(sleep: List<SleepSession>, now: ZonedDateTime, sleepHours: Double): WakingWindow {
    val wake = sleep.map { it.end.atZone(now.zone) }.filter { it.toLocalDate() == now.toLocalDate() && !it.isAfter(now) }.maxOrNull()
        ?: now.toLocalDate().atTime(8, 0).atZone(now.zone)
    val awakeMinutes = ((24 - sleepHours) * 60).toLong()
    return WakingWindow(wake.plusMinutes(30), wake.plusMinutes(awakeMinutes - 60))
}

// Behind the even pace through the waking day by at least a glass, under the goal, and not reminded in the last two hours.
fun waterDue(drunkLiters: Double, goalLiters: Double, now: ZonedDateTime, window: WakingWindow, lastReminder: Instant?): Boolean {
    if (now !in window || drunkLiters >= goalLiters) return false
    if (lastReminder != null && Duration.between(lastReminder, now.toInstant()) < Duration.ofHours(2)) return false
    val share = Duration.between(window.start, now).seconds.toDouble() / Duration.between(window.start, window.end).seconds
    return drunkLiters < goalLiters * share - 0.25
}

// Fewer than 250 steps in the last hour, an hour into the waking day, with step data fresh enough to trust.
// A wearable that has not synced for a while reads as zero steps, so stale data never nudges.
fun moveDue(stepsLastHour: Long, latestStepData: Instant?, now: ZonedDateTime, window: WakingWindow, lastNudge: Instant?): Boolean {
    if (now !in window || now.isBefore(window.start.plusHours(1))) return false
    if (latestStepData == null || Duration.between(latestStepData, now.toInstant()) > Duration.ofMinutes(30)) return false
    if (lastNudge != null && Duration.between(lastNudge, now.toInstant()) < Duration.ofMinutes(55)) return false
    return stepsLastHour < 250
}

// When to be asleep tonight and the wake-up that gives, with the reminder half an hour before.
data class WindDown(val asleepBy: ZonedDateTime, val wake: ZonedDateTime) {
    val remindAt: ZonedDateTime get() = asleepBy.minusMinutes(30)
}

// The next one still ahead, from the bedtime target, else from the median wake-up of the last 14 nights less the sleep goal.
fun windDown(sleep: List<SleepSession>, target: LocalTime?, sleepHours: Double, now: ZonedDateTime): WindDown? {
    val goalMinutes = (sleepHours * 60).toLong()
    val asleepBy = target ?: medianClockTime(
        sleep.filter { Duration.between(it.start, it.end).seconds >= Tuning.MIN_NIGHT_HOURS * 3600 && it.end > now.minusDays(REGULARITY_NIGHTS).toInstant() }.map { it.end },
        now.zone,
    )?.minusMinutes(goalMinutes) ?: return null
    val today = now.toLocalDate().atTime(asleepBy).atZone(now.zone)
    val next = if (today.isAfter(now)) today else now.toLocalDate().plusDays(1).atTime(asleepBy).atZone(now.zone)
    return WindDown(next, next.plusMinutes(goalMinutes))
}

// In the half hour before, once a night.
fun windDownDue(plan: WindDown, now: ZonedDateTime, lastReminder: Instant?): Boolean =
    !now.isBefore(plan.remindAt) && now.isBefore(plan.asleepBy) &&
        (lastReminder == null || Duration.between(lastReminder, now.toInstant()) > Duration.ofHours(12))

fun weekRecapDue(now: ZonedDateTime, lastSent: Instant?): Boolean {
    if (now.dayOfWeek != DayOfWeek.SUNDAY || now.hour !in 18..21) return false
    return lastSent == null || lastSent.atZone(now.zone).toLocalDate() != now.toLocalDate()
}
