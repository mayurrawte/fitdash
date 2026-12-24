package app.fitdash.ui.pages

import app.fitdash.settings.LoggedWorkout
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import app.fitdash.metrics.ZONE_FLOORS
import app.fitdash.metrics.zoneSeconds
import app.fitdash.metrics.maxHrForAge
import app.fitdash.ui.LocalPrefs
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.fitdash.health.Workout
import app.fitdash.metrics.WorkoutIcon
import app.fitdash.metrics.exercises
import app.fitdash.metrics.paceSecondsPerKm
import app.fitdash.metrics.workoutIcon
import app.fitdash.ui.components.GapLine
import app.fitdash.ui.components.NumberTile
import app.fitdash.ui.components.NavIcons
import app.fitdash.ui.components.SectionCard
import app.fitdash.ui.components.TileGrid
import app.fitdash.ui.components.workoutIconVector
import app.fitdash.ui.formatDuration
import app.fitdash.ui.segmentName
import app.fitdash.ui.formatNumber
import app.fitdash.ui.formatPace
import app.fitdash.ui.formatSteps
import app.fitdash.ui.clock
import app.fitdash.ui.sourceAppName
import app.fitdash.ui.theme.LocalTheme
import app.fitdash.ui.theme.Palette
import app.fitdash.ui.theme.Space
import app.fitdash.ui.theme.Type
import app.fitdash.ui.workoutTitle
import java.time.ZoneId
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private const val MIN_SESSION_HR_SAMPLES = 10

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutSheet(workout: Workout, line: List<Double>, miles: Boolean, logged: LoggedWorkout? = null, onDelete: () -> Unit = {}, onDismiss: () -> Unit) {
    val zone = ZoneId.systemDefault()
    val title = workoutTitle(workout)
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = LocalTheme.current.bgMid) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = Space.xxl)) {
            Row(Modifier.padding(horizontal = Space.xl), verticalAlignment = Alignment.CenterVertically) {
                Icon(workoutIconVector(workoutIcon(workout.type)), null, Modifier.padding(end = Space.s).size(18.dp), tint = Palette.Accent)
                Text(title.uppercase(), style = Type.label, color = Palette.Muted)
            }
            Text(
                formatDuration(workout.duration),
                Modifier.padding(start = Space.xl, end = Space.xl, top = Space.xs),
                style = Type.hero.copy(fontSize = 56.sp),
                color = Palette.Text,
            )
            Text(
                "${clock(workout.start, zone)} – ${clock(workout.end, zone)}".uppercase() +
                    (workout.app.takeIf { it.isNotEmpty() && logged == null }?.let { " · VIA ${sourceAppName(it).uppercase()}" } ?: ""),
                Modifier.padding(horizontal = Space.xl, vertical = Space.xs),
                style = Type.tiny,
                color = Palette.Muted,
            )
            if (logged != null) SectionCard("SETS", Modifier.padding(top = Space.l), trailing = "${logged.sets.size} ${if (logged.sets.size == 1) "set" else "sets"}") {
                LoggedRows(logged.sets, LocalPrefs.current.weightLb)
            } else SetsCard(workout)
            if (line.size >= MIN_SESSION_HR_SAMPLES) {
                SectionCard("HEART RATE", Modifier.padding(top = Space.l), trailing = workout.avgHr?.let { "avg ${it.roundToInt()} · max ${workout.maxHr?.roundToInt() ?: "—"} bpm" }) {
                    GapLine("workout-hr-${workout.start}", line, Modifier.fillMaxWidth().height(90.dp))
                }
            }
            if (line.size >= MIN_SESSION_HR_SAMPLES) ZonesCard(workout, line)
            val tiles = buildList<@Composable (Modifier) -> Unit> {
                workout.distanceMeters?.let { d ->
                    val km = d / 1000
                    add { m -> NumberTile("Distance", NavIcons.walk, listOf((if (miles) formatNumber(km * 0.621371) else formatNumber(km)) to if (miles) "mi" else "km"), m) }
                }
                paceSecondsPerKm(workout)?.let { p -> add { m -> NumberTile("Pace", NavIcons.activity, listOf(formatPace(p, miles) to ""), m) } }
                workout.kcal?.let { k -> add { m -> NumberTile("Calories", NavIcons.flame, listOf(formatSteps(k.roundToLong()) to "kcal"), m) } }
                workout.steps?.let { st -> add { m -> NumberTile("Steps", NavIcons.walk, listOf(formatSteps(st) to ""), m) } }
                workout.avgHr?.let { hr -> add { m -> NumberTile("Avg HR", NavIcons.heart, listOf(hr.roundToInt().toString() to "bpm"), m) } }
                workout.maxHr?.let { hr -> add { m -> NumberTile("Max HR", NavIcons.heart, listOf(hr.roundToInt().toString() to "bpm"), m) } }
            }
            if (tiles.isNotEmpty()) {
                Column(Modifier.padding(top = Space.m)) { TileGrid(tiles) }
            } else {
                Text(
                    "This session has no distance, calories or heart rate attached.",
                    Modifier.padding(horizontal = Space.xl, vertical = Space.l),
                    style = Type.body,
                    color = Palette.Muted,
                )
            }
            if (logged != null) {
                var sure by remember { mutableStateOf(false) }
                TextButton(onClick = { if (sure) onDelete() else sure = true }, modifier = Modifier.padding(horizontal = Space.m)) {
                    Text(if (sure) "Tap again to delete this workout" else "Delete workout", style = Type.label, color = Palette.Bad)
                }
            }
        }
    }
}

// Each lift with its reps per set and the usual rest, from the sets the logging app saved to Health Connect.
@Composable
private fun SetsCard(workout: Workout) {
    val blocks = exercises(workout)
    if (blocks.isEmpty()) {
        if (workoutIcon(workout.type) == WorkoutIcon.STRENGTH) {
            Text(
                "Start your next workout from the Activity page and its sets show here.",
                Modifier.padding(horizontal = Space.xl, vertical = Space.s),
                style = Type.small,
                color = Palette.Muted,
            )
        }
        return
    }
    val sets = blocks.sumOf { it.reps.size }
    SectionCard("SETS", Modifier.padding(top = Space.l), trailing = "$sets ${if (sets == 1) "set" else "sets"} · ${blocks.sumOf { it.reps.sum() }} reps") {
        blocks.forEachIndexed { i, b ->
            Row(Modifier.fillMaxWidth().padding(top = if (i == 0) 0.dp else Space.s), verticalAlignment = Alignment.CenterVertically) {
                Text(segmentName(b.type), Modifier.weight(1f), style = Type.small, color = Palette.Text)
                Text(
                    b.reps.joinToString(", ") + (b.restSeconds?.let { " · rest ${it / 60}:${"%02d".format(it % 60)}" } ?: ""),
                    style = Type.secondary,
                    color = Palette.Muted,
                )
            }
        }
    }
}

// Time in each heart-rate zone as one stacked bar and a row per zone. Needs an age in Settings for maximum heart rate.
@Composable
private fun ZonesCard(workout: Workout, line: List<Double>) {
    val birthYear = LocalPrefs.current.birthYear
    SectionCard("HEART-RATE ZONES", Modifier.padding(top = Space.m)) {
        if (birthYear == null) {
            Text("Set your age in Settings to see time in each zone.", style = Type.body, color = Palette.Muted)
            return@SectionCard
        }
        val maxHr = maxHrForAge(java.time.Year.now().value - birthYear)
        val seconds = zoneSeconds(line, maxHr)
        val total = seconds.sum()
        if (total == 0L) {
            Text("Heart rate stayed under zone 1 (${(ZONE_FLOORS[0] * maxHr).roundToInt()} bpm).", style = Type.body, color = Palette.Muted)
            return@SectionCard
        }
        val colours = listOf(Palette.Light, Palette.Good, Palette.Warn, Palette.Awake, Palette.Bad)
        Row(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp)), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            seconds.forEachIndexed { i, s -> if (s > 0) Box(Modifier.weight(s.toFloat()).fillMaxHeight().background(colours[i])) }
        }
        seconds.forEachIndexed { i, s ->
            val lo = (ZONE_FLOORS[i] * maxHr).roundToInt()
            val hi = ZONE_FLOORS.getOrNull(i + 1)?.let { (it * maxHr).roundToInt() - 1 }
            Row(Modifier.fillMaxWidth().padding(top = Space.s), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(colours[i]))
                Text("Zone ${i + 1}", Modifier.padding(start = Space.s).weight(1f), style = Type.small, color = Palette.Text)
                Text(if (hi != null) "$lo–$hi bpm" else "$lo+ bpm", Modifier.padding(end = Space.m), style = Type.secondary, color = Palette.Muted)
                Text(formatDuration(java.time.Duration.ofSeconds(s)), style = Type.small, color = if (s > 0) Palette.Text else Palette.Faint)
            }
        }
    }
}
