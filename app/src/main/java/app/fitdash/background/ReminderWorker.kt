package app.fitdash.background

import app.fitdash.metrics.suggestedOption
import app.fitdash.metrics.nextRoutineTime
import app.fitdash.metrics.routineToRemind
import app.fitdash.metrics.routineFor
import app.fitdash.settings.parseRoutine
import app.fitdash.settings.RoutineStore
import app.fitdash.settings.RoutineSlot
import app.fitdash.settings.DayJournal
import app.fitdash.settings.JournalStore
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.fitdash.MainActivity
import app.fitdash.R
import app.fitdash.health.Availability
import app.fitdash.health.HealthReader
import app.fitdash.health.HealthSnapshot
import app.fitdash.health.SnapshotCache
import app.fitdash.metrics.MetricKind
import app.fitdash.metrics.buildToday
import app.fitdash.metrics.morningAlert
import app.fitdash.metrics.morningAlertDue
import app.fitdash.metrics.moveDue
import app.fitdash.metrics.waterDue
import app.fitdash.metrics.wakingWindow
import app.fitdash.metrics.weekRecapDue
import app.fitdash.metrics.weekReview
import app.fitdash.metrics.windDown
import app.fitdash.metrics.windDownDue
import app.fitdash.settings.SettingsStore
import app.fitdash.metrics.ReadinessResult
import app.fitdash.ui.components.weekRecap
import app.fitdash.ui.formatDuration
import app.fitdash.ui.formatNumber
import app.fitdash.ui.suggestionText
import app.fitdash.ui.formatTempDelta
import app.fitdash.ui.formatTime
import app.fitdash.ui.today.goals
import app.fitdash.widget.EXTRA_PAGE
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.ZonedDateTime
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.cancellation.CancellationException

private const val WORK_NAME = "reminders"
private const val BEDTIME_WORK = "bedtime"
private const val ROUTINE_WORK = "routine"
private const val CHANNEL = "reminders"
private const val WATER_ID = 1
private const val MOVE_ID = 2
private const val MORNING_ID = 3
private const val BEDTIME_ID = 4
private const val RECAP_ID = 5
private const val ROUTINE_ID = 6
private const val TODAY_PAGE = 0
private const val SLEEP_PAGE = 1
private const val TRENDS_PAGE = 4
private const val ACTION_ADD_WATER = "app.fitdash.ADD_WATER"

// Every hour in the waking day: a water reminder when behind pace, and a move nudge after a still hour.
// The morning summary runs first, once a day from 6 to 11 AM after last night syncs, on a fresh read since the cache may predate the night.
// The bedtime reminder has a set minute, so the hourly run before it queues one more run for that time.
// Water falls back to the cached snapshot without background access; the move nudge needs live steps, so it waits for access.
class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val settings = SettingsStore.get(applicationContext).flow.value
        if (!NotificationManagerCompat.from(applicationContext).areNotificationsEnabled()) return Result.success()
        try {
            if (settings.routineReminders) remindRoutine()
            val reader = HealthReader(applicationContext)
            if (reader.availability() != Availability.AVAILABLE) return Result.success()
            val now = ZonedDateTime.now()
            val background = reader.backgroundPermission()
            val granted = background != null && background in reader.grantedPermissions()
            val sent = applicationContext.getSharedPreferences("reminders", Context.MODE_PRIVATE)
            val stored = SnapshotCache(applicationContext).load()
            var cached = stored?.snapshot
            val lastMorning = sent.getLong("morning", 0L).takeIf { it > 0 }?.let(Instant::ofEpochMilli)
            if (settings.morningAlert && granted && morningAlertDue(now, lastMorning)) {
                val fresh = readFresh(reader, now)
                if (fresh != null) {
                    cached = fresh
                    val data = buildToday(fresh, now)
                    val readings = morningAlert(data.vitals, data.heart, data.series, data.date)
                    val sleep = data.sleep
                    // Waits for the watch to sync last night; 10 AM is the last try.
                    if (sleep != null || now.hour >= 10) {
                        val score = (data.readiness as? ReadinessResult.Ready)?.score
                        val title = listOfNotNull(score?.let { "Recovery $it" }, sleep?.let { "slept ${formatDuration(it.asleep)}" }).joinToString(" · ")
                        val vitals = readings.joinToString(" · ") {
                            val f = settings.fahrenheit && it.kind == MetricKind.SKIN_TEMP
                            "${it.label} ${if (f) formatTempDelta(it.value, true) else formatNumber(it.value)} ${if (f) "°F" else it.unit}"
                        }
                        val text = listOfNotNull(data.suggestions.firstOrNull()?.let(::suggestionText), vitals.ifEmpty { null }?.let { "Outside your usual range: $it." }).joinToString(" ")
                        if (title.isNotEmpty() || vitals.isNotEmpty()) {
                            Reminders.notify(applicationContext, MORNING_ID, title.ifEmpty { "Overnight vitals outside your range" }.replaceFirstChar { it.uppercase() }, text.ifEmpty { "Open fitdash for today's numbers." })
                        }
                        sent.edit().putLong("morning", now.toInstant().toEpochMilli()).apply()
                    }
                }
            }
            val lastRecap = sent.getLong("recap", 0L).takeIf { it > 0 }?.let(Instant::ofEpochMilli)
            if (settings.weekRecap && granted && weekRecapDue(now, lastRecap)) {
                val recent = if (stored?.readAt?.atZone(now.zone)?.toLocalDate() == now.toLocalDate()) cached else readFresh(reader, now)
                // Ends yesterday, like the card on Trends that the tap opens.
                val review = recent?.let { weekReview(buildToday(it, now, goals = settings.goals()).series, now.toLocalDate().minusDays(1)) }
                review?.let(::weekRecap)?.let { (title, text) ->
                    Reminders.notify(applicationContext, RECAP_ID, title, text, page = TRENDS_PAGE)
                    sent.edit().putLong("recap", now.toInstant().toEpochMilli()).apply()
                }
            }
            val plan = if (settings.bedtimeReminder) windDown(cached?.sleep.orEmpty(), settings.bedtimeTarget, settings.sleepHours, now) else null
            if (plan != null) {
                val lastBedtime = sent.getLong("bedtime", 0L).takeIf { it > 0 }?.let(Instant::ofEpochMilli)
                if (windDownDue(plan, now, lastBedtime)) {
                    val goal = formatDuration(Duration.between(plan.asleepBy, plan.wake))
                    Reminders.notify(
                        applicationContext, BEDTIME_ID, "Time to wind down",
                        "Asleep by ${formatTime(plan.asleepBy.toLocalTime(), settings.clock24)} gives you $goal by ${formatTime(plan.wake.toLocalTime(), settings.clock24)}.", page = SLEEP_PAGE,
                    )
                    sent.edit().putLong("bedtime", now.toInstant().toEpochMilli()).apply()
                } else if (now.isBefore(plan.remindAt) && Duration.between(now, plan.remindAt) < Duration.ofMinutes(90)) {
                    Reminders.runAt(applicationContext, BEDTIME_WORK, plan.remindAt)
                }
            }
            val window = wakingWindow(cached?.sleep.orEmpty(), now, settings.sleepHours)
            if (now !in window) return Result.success()
            val live = if (granted) reader.nudgeInputs(now) else null
            val goal = settings.waterGoalMl / 1000.0
            val water = live?.waterLiters ?: cached?.waterDaily?.get(now.toLocalDate()) ?: 0.0
            val lastWater = sent.getLong("water", 0L).takeIf { it > 0 }?.let(Instant::ofEpochMilli)
            if (settings.waterReminders && waterDue(water, goal, now, window, lastWater)) {
                Reminders.notifyWater(applicationContext, water, goal)
                sent.edit().putLong("water", now.toInstant().toEpochMilli()).apply()
            }
            val lastMove = sent.getLong("move", 0L).takeIf { it > 0 }?.let(Instant::ofEpochMilli)
            if (settings.moveNudge && live != null && moveDue(live.stepsLastHour, live.latestSteps, now, window, lastMove)) {
                Reminders.notify(applicationContext, MOVE_ID, "Time to stretch your legs", "Under 250 steps in the last hour. A few minutes of walking helps.")
                sent.edit().putLong("move", now.toInstant().toEpochMilli()).apply()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("fitdash", "Reminder check failed", e)
        }
        return Result.success()
    }

    // Needs no health data, so it runs before the Health Connect checks.
    private suspend fun remindRoutine() {
        val file = RoutineStore.file(applicationContext)
        if (!file.exists()) return
        val now = ZonedDateTime.now()
        val today = now.toLocalDate()
        val slots = routineFor(parseRoutine(file.readText()), today)
        val day = JournalStore.get(applicationContext).loaded()[today]
        val prefs = applicationContext.getSharedPreferences("reminders", Context.MODE_PRIVATE)
        val sent = prefs.getStringSet("routineSent", emptySet()).orEmpty().filter { it.startsWith("$today ") }.toSet()
        val due = routineToRemind(slots, day, now.toLocalTime(), sent.map { it.removePrefix("$today ") }.toSet())
        if (due.isNotEmpty()) {
            val one = due.singleOrNull()
            Reminders.notify(
                applicationContext, ROUTINE_ID, one?.let { it.prompt ?: it.title } ?: "${due.size} things in your routine",
                one?.let { suggestedOption(it, today)?.name ?: it.note ?: "Open fitdash to answer" } ?: due.joinToString(", ") { it.title }, page = TODAY_PAGE,
            ) { setOnlyAlertOnce(false) } // A new item must sound even while the last one is still showing.
            prefs.edit().putStringSet("routineSent", sent + due.map { "$today ${it.id}" }).apply()
        }
        Reminders.scheduleRoutine(applicationContext, slots, day)
    }

    // Null when the read fails, so the other reminders in the same run still go out.
    private suspend fun readFresh(reader: HealthReader, now: ZonedDateTime): HealthSnapshot? = try {
        BackgroundRefresh.read(applicationContext, reader, now)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("fitdash", "Background read failed", e)
        null
    }
}

// "+250 ml" on the water reminder: writes the glass to Health Connect without opening fitdash.
class WaterActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_ADD_WATER) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val reader = HealthReader(context)
                if (reader.addWater(0.25, Instant.now()) != null) {
                    val goal = SettingsStore.get(context).flow.value.waterGoalMl / 1000.0
                    Reminders.notify(context, WATER_ID, "Logged 250 ml", "%.2f of %.1f L today".format(Locale.ENGLISH, reader.nudgeInputs(ZonedDateTime.now()).waterLiters, goal), timeoutMillis = 4000)
                } else {
                    Reminders.notify(context, WATER_ID, "Couldn't log water", "Open fitdash to add it.")
                }
            } finally {
                pending.finish()
            }
        }
    }
}

object Reminders {
    fun apply(context: Context, enabled: Boolean) {
        val work = WorkManager.getInstance(context)
        if (!enabled) {
            work.cancelUniqueWork(WORK_NAME)
            return
        }
        val request = PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.HOURS, 15, TimeUnit.MINUTES).build()
        work.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    // Queues a run for the next unanswered item left today; the hourly run picks up tomorrow's.
    fun scheduleRoutine(context: Context, slots: List<RoutineSlot>, day: DayJournal?) {
        val now = ZonedDateTime.now()
        val next = nextRoutineTime(slots, day, now.toLocalTime()) ?: return
        runAt(context, ROUTINE_WORK, now.toLocalDate().atTime(next).atZone(now.zone))
    }

    fun runAt(context: Context, name: String, at: ZonedDateTime) {
        val request = OneTimeWorkRequestBuilder<ReminderWorker>().setInitialDelay(Duration.between(ZonedDateTime.now(), at).plusSeconds(1)).build()
        WorkManager.getInstance(context).enqueueUniqueWork(name, ExistingWorkPolicy.REPLACE, request)
    }

    fun notifyWater(context: Context, drunk: Double, goal: Double) {
        val add = PendingIntent.getBroadcast(
            context, 0, Intent(context, WaterActionReceiver::class.java).setAction(ACTION_ADD_WATER),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        notify(context, WATER_ID, "Time for a glass of water", "%.1f of %.1f L so far today".format(Locale.ENGLISH, drunk, goal)) {
            addAction(0, "+250 ml", add)
        }
    }

    fun notify(context: Context, id: Int, title: String, text: String, timeoutMillis: Long = 0, page: Int? = null, extra: NotificationCompat.Builder.() -> Unit = {}) {
        val manager = context.getSystemService(NotificationManager::class.java)
        // One channel per kind, so each can be silenced or muted on its own in system settings.
        val (channel, name) = when (id) {
            WATER_ID -> "water" to "Water reminders"
            MOVE_ID -> "move" to "Move nudges"
            MORNING_ID -> "morning" to "Morning summary"
            BEDTIME_ID -> "bedtime" to "Bedtime reminder"
            RECAP_ID -> "recap" to "Sunday recap"
            ROUTINE_ID -> "routine" to "Routine"
            else -> CHANNEL to "Reminders"
        }
        manager.createNotificationChannel(NotificationChannel(channel, name, NotificationManager.IMPORTANCE_DEFAULT))
        val open = if (page == null) PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        else PendingIntent.getActivity(
            context, id, Intent(context, MainActivity::class.java).putExtra(EXTRA_PAGE, page).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            // Replacing a shown one (the "Logged 250 ml" update) stays silent.
            .setOnlyAlertOnce(true)
            .apply { if (timeoutMillis > 0) setTimeoutAfter(timeoutMillis) }
            .apply(extra)
            .build()
        if (NotificationManagerCompat.from(context).areNotificationsEnabled()) manager.notify(id, notification)
    }
}
