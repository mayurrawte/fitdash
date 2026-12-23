package app.fitdash.ui.pages

import app.fitdash.metrics.suggestedOption
import app.fitdash.metrics.routineProgress
import app.fitdash.metrics.routineFor
import app.fitdash.metrics.routineDone
import app.fitdash.metrics.ROUTINE_SKIPPED
import app.fitdash.settings.RoutineSlot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.produceState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import java.time.LocalTime
import java.time.Duration
import app.fitdash.ui.formatHoursShort
import app.fitdash.ui.formatDuration
import app.fitdash.metrics.loggedNight
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.material3.TimePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.fitdash.BuildConfig
import app.fitdash.health.SleepSession
import app.fitdash.metrics.TodayData
import app.fitdash.metrics.wakingWindow
import app.fitdash.metrics.waterDue
import app.fitdash.settings.JournalStore
import app.fitdash.settings.NutrientKind
import app.fitdash.settings.FoodEntry
import app.fitdash.settings.Meal
import app.fitdash.metrics.mealAt
import app.fitdash.metrics.measurements
import app.fitdash.metrics.Dish
import app.fitdash.metrics.commonFoods
import app.fitdash.metrics.parseDishes
import app.fitdash.metrics.searchDishes
import app.fitdash.metrics.recentFoods
import app.fitdash.metrics.waistToHeight
import androidx.compose.material3.OutlinedTextField
import app.fitdash.settings.Tag
import app.fitdash.ui.LocalPrefs
import app.fitdash.ui.clock
import app.fitdash.ui.components.Bottle
import app.fitdash.ui.components.HeroCard
import app.fitdash.ui.components.ListRow
import app.fitdash.ui.components.MiniRing
import app.fitdash.ui.components.NumberWithUnits
import app.fitdash.ui.components.NavIcons
import app.fitdash.ui.components.Pill
import app.fitdash.ui.components.RowGroup
import app.fitdash.ui.components.SegmentedControl
import app.fitdash.ui.components.StripCard
import app.fitdash.ui.components.tappable
import app.fitdash.ui.formatDate
import app.fitdash.ui.formatLiters
import app.fitdash.ui.formatTime
import app.fitdash.ui.theme.LocalTheme
import app.fitdash.ui.theme.Palette
import app.fitdash.ui.theme.Space
import app.fitdash.ui.theme.Tint
import app.fitdash.ui.theme.Type
import kotlinx.coroutines.delay
import kotlin.math.roundToLong
import app.fitdash.ui.formatSteps
import kotlin.math.roundToInt
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

private const val UNDO_MILLIS = 3000L

private val routineIcon = mapOf(
    "steps" to NavIcons.walk, "active" to NavIcons.flame, "sleep" to NavIcons.moonSmall,
    "water" to NavIcons.drop, "protein" to NavIcons.bolt, "workout" to NavIcons.strength,
)

private val tagIcon = mapOf(
    Tag.LATE_CAFFEINE to NavIcons.cup, Tag.ALCOHOL to NavIcons.wine, Tag.LATE_MEAL to NavIcons.meal,
    Tag.ILLNESS to NavIcons.thermometer, Tag.TRAVEL to NavIcons.plane, Tag.SCREEN_IN_BED to NavIcons.phone,
    Tag.STRESS to NavIcons.stress, Tag.LATE_WORKOUT to NavIcons.walk, Tag.NAP to NavIcons.moonSmall,
    Tag.EARLY_BED to NavIcons.moonSmall,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LogPage(
    data: TodayData,
    chrome: PageChrome,
    journal: JournalStore,
    onAddWater: (Int) -> Unit,
    onUndoWater: () -> Unit,
    onAddNutrient: (NutrientKind, Double) -> Unit,
    onRemoveNutrient: (NutrientKind, Instant) -> Unit,
    onAddSleep: (Instant, Instant) -> Unit = { _, _ -> },
    onRemoveSleep: () -> Unit = {},
    savedNight: Pair<Instant, Instant>? = null,
    segment: Int = 0,
    onSegment: (Int) -> Unit = {},
    routine: List<RoutineSlot> = emptyList(),
) {
    val prefs = LocalPrefs.current
    val haptic = LocalHapticFeedback.current
    // Last, so the others keep their place when there is no routine.
    val segments = listOf("Water", "Sleep", "Food", "Body", "Tags") + listOfNotNull("Routine".takeIf { routine.isNotEmpty() })
    val segment = segment.coerceAtMost(segments.lastIndex)
    val slots = routineFor(routine, data.date)
    var choosing by remember { mutableStateOf<RoutineSlot?>(null) }
    // Protein and caffeine are written to Health Connect, which the Play build does not ask to do.
    val kinds = if (BuildConfig.FLAVOR == "play") emptyList() else NutrientKind.entries
    val pillBorder = Palette.Accent.copy(alpha = 0.45f)
    // This session's adds only: Health Connect does not hand back which water records are ours.
    var entries by rememberSaveable { mutableStateOf(listOf<String>()) }
    var lastMl by remember { mutableIntStateOf(0) }
    var adds by remember { mutableIntStateOf(0) }
    var canUndo by remember { mutableStateOf(false) }
    // "water", "protein", "food" or "body": which entry dialog is open.
    var custom by remember { mutableStateOf<String?>(null) }
    var bed by rememberSaveable { mutableStateOf(data.bedtime ?: LocalTime.of(23, 0)) }
    var wake by rememberSaveable { mutableStateOf(LocalTime.of(7, 0)) }
    var picking by remember { mutableStateOf<Boolean?>(null) }
    val days by journal.flow.collectAsState()
    val day = days[data.date]
    val zone = ZoneId.systemDefault()
    LaunchedEffect(adds) {
        if (adds > 0) {
            canUndo = true
            delay(UNDO_MILLIS)
            canUndo = false
        }
    }
    val add = { ml: Int ->
        onAddWater(ml)
        entries = listOf("Added $ml ml · ${formatTime(Instant.now(), ZoneId.systemDefault(), prefs.clock24)}") + entries
        lastMl = ml
        adds++
    }
    Box(Modifier.fillMaxSize()) {
        PageColumn(chrome, accent = Palette.Rem) {
            item(key = "segments") { SegmentedControl(segments, segment, onSegment) }
            if (segments[segment] == "Routine") {
                val done = slots.count { routineDone(it, data, day) }
                if (slots.isEmpty()) item(key = "routine-none") { Text("Nothing in your routine for this day", Modifier.padding(horizontal = Space.xl), style = Type.body, color = Palette.Muted) }
                else revealItem("routine", 0) {
                    HeroCard(null, "Routine", tint = Tint.SAND) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            MiniRing("routine", done.toFloat() / slots.size, Palette.Text, diameter = 72.dp, stroke = 7.dp)
                            Column(Modifier.padding(start = Space.l)) {
                                NumberWithUnits(listOf(done.toString() to "of ${slots.size}"), style = Type.hero)
                                Text(if (data.isToday) "Done today" else "Done on ${formatDate(data.date)}", style = Type.body, color = Palette.Muted)
                            }
                        }
                    }
                }
                if (data.isToday) item(key = "routine-prompt") { RoutinePrompt(routine, data.date, journal) }
                if (slots.isNotEmpty()) item(key = "routine-slots") {
                    RowGroup {
                        slots.forEachIndexed { i, slot ->
                            val progress = routineProgress(slot, data, day)
                            val detail = when {
                                progress != null && slot.auto == "sleep" -> "${formatHoursShort(progress)} of ${formatHoursShort(slot.target ?: 1.0)}"
                                progress != null -> "${formatSteps(progress.roundToLong())} of ${formatSteps((slot.target ?: 1.0).roundToLong())}"
                                day?.routine?.get(slot.id) == ROUTINE_SKIPPED -> "Not today"
                                else -> day?.routine?.get(slot.id)?.takeIf { it.isNotEmpty() } ?: suggestedOption(slot, data.date)?.name ?: slot.note
                            }
                            ListRow(
                                routineIcon[slot.auto] ?: if (slot.options.isEmpty()) NavIcons.clock else NavIcons.meal,
                                slot.title, listOfNotNull(slot.time?.let { formatTime(LocalTime.parse(it), prefs.clock24) }, detail).joinToString(" · ").takeIf { it.isNotEmpty() },
                                onClick = when {
                                    progress != null -> null
                                    slot.options.isNotEmpty() -> ({ choosing = slot })
                                    else -> ({ journal.setRoutine(data.date, slot.id, if (slot.id in day?.routine.orEmpty()) null else "") })
                                },
                                trailing = if (routineDone(slot, data, day)) ({ Icon(NavIcons.check, "Done", Modifier.size(20.dp), tint = Palette.Accent) }) else null,
                                divider = i > 0,
                            )
                        }
                    }
                }
            } else if (segments[segment] == "Water") {
                revealItem("water", 0) {
                    HeroCard(null, "Water", tint = Tint.WATER) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Bottle((data.waterLiters / data.waterGoal).toFloat())
                            Column(Modifier.padding(start = Space.l)) {
                                NumberWithUnits(listOf(formatLiters(data.waterLiters) to "L"), style = Type.hero)
                                Text("of ${formatLiters(data.waterGoal)} L", style = Type.body, color = Palette.Muted)
                                if (data.isToday) {
                                    val now = ZonedDateTime.now()
                                    val window = wakingWindow(listOfNotNull(data.sleep?.let { SleepSession(it.start, it.end, it.stages) }), now, data.goals.sleepHours)
                                    val behind = waterDue(data.waterLiters, data.waterGoal, now, window, null)
                                    Text(
                                        if (behind) "Behind" else "On pace",
                                        Modifier.padding(top = Space.s).clip(RoundedCornerShape(8.dp)).background(Palette.Chip).padding(horizontal = 10.dp, vertical = 6.dp),
                                        style = Type.tiny.copy(fontWeight = FontWeight.Medium),
                                        color = if (behind) Palette.Warn else Palette.Text,
                                    )
                                }
                            }
                        }
                    }
                }
                if (data.isToday) {
                    item(key = "water-add") {
                        Row(Modifier.padding(horizontal = Space.l).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Pill("+250 ml", Palette.Accent, pillBorder, { add(250) }, Modifier.weight(1f))
                            Pill("+500 ml", Palette.Accent, pillBorder, { add(500) }, Modifier.weight(1f))
                            Pill("Custom", Palette.Text, Palette.Divider, { custom = "water" }, Modifier.weight(1f))
                        }
                    }
                    if (entries.isNotEmpty()) item(key = "water-entries") {
                        Column(Modifier.padding(horizontal = Space.xl), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                            entries.forEach { Text(it, style = Type.secondary, color = Palette.Muted) }
                        }
                    }
                }
            } else if (segments[segment] == "Sleep") {
                val (start, end) = loggedNight(bed, wake, data.date, zone)
                val hours = Duration.between(start, end).toMinutes() / 60.0
                val problem = when {
                    data.sleep != null || (savedNight != null && start < savedNight.second && end > savedNight.first) -> "This night is already in Health Connect"
                    end > Instant.now() -> "Wake-up time is still to come"
                    hours < 1 || hours > 16 -> "A night is between 1 and 16 hours"
                    else -> null
                }
                revealItem("sleep", 0) {
                    HeroCard(null, "Sleep", tint = Tint.SKY) {
                        Column {
                            NumberWithUnits(listOf((data.sleep?.asleep?.let { formatDuration(it) } ?: "Not logged") to ""), style = Type.hero)
                            Text(if (data.isToday) "Last night" else "Night before ${formatDate(data.date)}", style = Type.body, color = Palette.Muted)
                        }
                    }
                }
                item(key = "sleep-times") {
                    RowGroup {
                        ListRow(NavIcons.moonSmall, "Went to bed", formatTime(bed, prefs.clock24), onClick = { picking = true })
                        ListRow(NavIcons.sun, "Woke up", formatTime(wake, prefs.clock24), onClick = { picking = false }, divider = true)
                    }
                }
                item(key = "sleep-add") {
                    Column(Modifier.padding(horizontal = Space.l), verticalArrangement = Arrangement.spacedBy(Space.s)) {
                        Pill(
                            "Save ${formatHoursShort(hours)}", if (problem == null) Palette.Accent else Palette.Faint, pillBorder,
                            {
                                if (problem == null) onAddSleep(start, end)
                            },
                            Modifier.fillMaxWidth(),
                        )
                        Text(problem ?: "Saves to Health Connect, like a watch would", style = Type.small, color = if (problem != null) Palette.Warn else Palette.Muted)
                    }
                }
                savedNight?.takeIf { it.second.atZone(zone).toLocalDate() == data.date }?.let { (from, to) ->
                    val saved = "Saved ${formatTime(from, zone, prefs.clock24)} to ${formatTime(to, zone, prefs.clock24)}"
                    item(key = "sleep-saved") {
                        RowGroup {
                            ListRow(
                                NavIcons.moonSmall, saved, null,
                                trailing = {
                                    Text(
                                        "Remove",
                                        Modifier.clip(RoundedCornerShape(8.dp)).tappable(onRemoveSleep, "Remove $saved").padding(Space.s),
                                        style = Type.label,
                                        color = Palette.Accent,
                                    )
                                },
                            )
                        }
                    }
                }
            } else if (segments[segment] == "Food") {
                val food = day?.food.orEmpty()
                val eaten = food.sumOf { it.kcal }
                val burned = data.activityWeek.firstOrNull { it.date == data.date }?.kcal?.roundToInt()
                revealItem("food", 0) {
                    HeroCard(null, "Food", tint = Tint.PEACH) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            MiniRing("food", (eaten.toFloat() / prefs.kcalGoal), Palette.Text, diameter = 72.dp, stroke = 7.dp)
                            Column(Modifier.padding(start = Space.l)) {
                                Text("Eaten", style = Type.body, color = Palette.Muted)
                                NumberWithUnits(listOf(eaten.toString() to "kcal"), style = Type.hero)
                                val left = prefs.kcalGoal - eaten
                                Text(if (left >= 0) "$left left of ${prefs.kcalGoal}" else "${-left} over ${prefs.kcalGoal}", style = Type.body, color = if (left >= 0) Palette.Muted else Palette.Warn)
                                if (eaten > 0 && burned != null && burned > 0) Text("Burned $burned · ${if (burned >= eaten) "${burned - eaten} under" else "${eaten - burned} over"}", style = Type.small, color = Palette.Muted)
                            }
                        }
                    }
                }
                val recent = recentFoods(days).let { r -> (r + commonFoods.filter { c -> r.none { it.first.equals(c.first, true) } }).take(8) }
                item(key = "food-add") {
                    Column(Modifier.padding(horizontal = Space.l), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (recent.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            recent.forEach { (name, kcal) ->
                                Text(
                                    "$name · $kcal",
                                    Modifier.clip(RoundedCornerShape(14.dp)).background(Palette.Chip)
                                        .tappable({ journal.addFood(data.date, foodEntry(data, name, kcal, null)) }, "Add $name, $kcal kcal")
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    style = Type.label,
                                    color = Palette.Text,
                                )
                            }
                        }
                        Pill("Add food", Palette.Accent, pillBorder, { custom = "food" }, Modifier.fillMaxWidth())
                    }
                }
                if (food.isNotEmpty()) item(key = "food-entries") {
                    RowGroup {
                        food.sortedBy { it.at }.forEachIndexed { i, entry ->
                            ListRow(
                                NavIcons.meal, entry.name, "${entry.kcal} kcal · ${entry.meal.label} · ${clock(entry.at, zone)}",
                                trailing = {
                                    Text(
                                        "Remove",
                                        Modifier.clip(RoundedCornerShape(8.dp)).tappable({ journal.removeFood(data.date, entry) }, "Remove ${entry.name}").padding(Space.s),
                                        style = Type.label,
                                        color = Palette.Accent,
                                    )
                                },
                                divider = i > 0,
                            )
                        }
                    }
                }
                for (kind in kinds) {
                    val list = day?.entries(kind).orEmpty()
                    if (kind == NutrientKind.PROTEIN) revealItem("protein", 0) {
                        val grams = list.sumOf { it.amount }
                        HeroCard(null, "Protein", tint = Tint.PEACH) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                MiniRing("protein", (grams / prefs.proteinGoalG).toFloat(), Palette.Text, diameter = 72.dp, stroke = 7.dp)
                                Column(Modifier.padding(start = Space.l)) {
                                    Text("Protein", style = Type.body, color = Palette.Muted)
                                    NumberWithUnits(listOf(grams.roundToInt().toString() to "g"), style = Type.hero)
                                    Text("of ${prefs.proteinGoalG} g", style = Type.body, color = Palette.Muted)
                                }
                            }
                        }
                    } else revealItem("caffeine", 0) {
                        HeroCard(null, "Caffeine", tint = Tint.SAND) {
                            Column {
                                Text("Caffeine", style = Type.body, color = Palette.Muted)
                                NumberWithUnits(listOf(list.size.toString() to if (list.size == 1) "cup" else "cups"), style = Type.hero)
                                Text(list.maxOfOrNull { it.at }?.let { "Last at ${clock(it, zone)}" } ?: "None today", style = Type.body, color = Palette.Muted)
                            }
                        }
                    }
                    if (data.isToday) item(key = "${kind.name}-add") {
                        Row(Modifier.padding(horizontal = Space.l).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (kind == NutrientKind.PROTEIN) {
                                Pill("+10 g", Palette.Accent, pillBorder, { onAddNutrient(kind, 10.0) }, Modifier.weight(1f))
                                Pill("+25 g", Palette.Accent, pillBorder, { onAddNutrient(kind, 25.0) }, Modifier.weight(1f))
                                Pill("Custom", Palette.Text, Palette.Divider, { custom = "protein" }, Modifier.weight(1f))
                            } else {
                                Pill("+1 coffee", Palette.Accent, pillBorder, { onAddNutrient(kind, 95.0) }, Modifier.weight(1f))
                                Pill("+1 tea", Palette.Accent, pillBorder, { onAddNutrient(kind, 47.0) }, Modifier.weight(1f))
                            }
                        }
                    }
                    if (list.isNotEmpty()) item(key = "${kind.name}-entries") {
                        RowGroup {
                            list.sortedByDescending { it.at }.forEachIndexed { i, entry ->
                                val amount = if (kind == NutrientKind.PROTEIN) "${entry.amount.roundToInt()} g" else "${entry.amount.roundToInt()} mg"
                                ListRow(
                                    if (kind == NutrientKind.PROTEIN) NavIcons.bolt else NavIcons.cup, amount, clock(entry.at, zone),
                                    trailing = {
                                        Text(
                                            "Remove",
                                            Modifier.clip(RoundedCornerShape(8.dp)).tappable({ onRemoveNutrient(kind, entry.at) }, "Remove $amount").padding(Space.s),
                                            style = Type.label,
                                            color = Palette.Accent,
                                        )
                                    },
                                    divider = i > 0,
                                )
                            }
                        }
                    }
                }
            } else if (segments[segment] == "Body") {
                val history = measurements(days)
                val waists = history.filter { it.waistCm != null }
                val height = data.heightMeters ?: prefs.heightCm?.div(100.0)
                revealItem("body", 0) {
                    HeroCard(null, "Waist", tint = Tint.SAND) {
                        Column {
                            NumberWithUnits(listOf((waists.lastOrNull()?.waistCm?.toString() ?: "Not logged") to if (waists.isEmpty()) "" else "cm"), style = Type.hero)
                            val latest = waists.lastOrNull()?.waistCm
                            if (latest != null && height != null) {
                                val ratio = waistToHeight(latest, height)
                                Text("Waist to height ${"%.2f".format(ratio)} · ${if (ratio < 0.5) "healthy" else "above 0.5"}", style = Type.body, color = if (ratio < 0.5) Palette.Muted else Palette.Warn)
                            } else Text(if (latest == null) "Measure at the navel, before breakfast" else "Add your height in Settings for the ratio", style = Type.body, color = Palette.Muted)
                            if (waists.size > 1) {
                                val change = waists.last().waistCm!! - waists.first().waistCm!!
                                Text("${if (change > 0) "+" else ""}$change cm since ${formatDate(waists.first().date)}", style = Type.small, color = Palette.Muted)
                            }
                        }
                    }
                }
                item(key = "body-day") {
                    RowGroup {
                        ListRow(NavIcons.walk, "Waist", day?.waistCm?.let { "$it cm" } ?: "Add", onClick = { custom = "body" })
                        ListRow(NavIcons.walk, "Chest", day?.chestCm?.let { "$it cm" } ?: "Add", onClick = { custom = "body" }, divider = true)
                    }
                }
                if (history.isNotEmpty()) item(key = "body-history") {
                    RowGroup {
                        history.reversed().take(12).forEachIndexed { i, m ->
                            ListRow(NavIcons.calendar, formatDate(m.date), listOfNotNull(m.waistCm?.let { "Waist $it" }, m.chestCm?.let { "Chest $it" }).joinToString(" · ") + " cm", divider = i > 0)
                        }
                    }
                }
                item(key = "body-note") {
                    Text(
                        if (data.isToday) "Once a week is enough; the trend matters more than any one day" else "For ${formatDate(data.date)}",
                        Modifier.padding(horizontal = Space.xl),
                        style = Type.small,
                        color = Palette.Muted,
                    )
                }
            } else {
                item(key = "tags") {
                    Column(Modifier.padding(horizontal = Space.l), verticalArrangement = Arrangement.spacedBy(Space.m)) {
                        Text(if (data.isToday) "Tags for today" else "Tags for ${formatDate(data.date)}", style = Type.body, color = Palette.Text)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Tag.entries.forEach { tag ->
                                val on = day != null && tag in day.tags
                                Row(
                                    Modifier.clip(RoundedCornerShape(14.dp)).background(if (on) Palette.Accent else Palette.Chip)
                                        .tappable({ journal.toggle(data.date, tag) }, null)
                                        .semantics { selected = on }
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(tagIcon.getValue(tag), null, Modifier.size(16.dp), tint = if (on) Palette.OnAccent else Palette.Text)
                                    Text(tag.label, Modifier.padding(start = 6.dp), style = Type.label, color = if (on) Palette.OnAccent else Palette.Text)
                                }
                            }
                        }
                        Text("Tag a day to find patterns on Trends after 10 days", style = Type.small, color = Palette.Muted)
                    }
                }
            }
        }
        AnimatedVisibility(
            canUndo,
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 96.dp),
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
        ) {
            StripCard(null, null) {
                Text("Added $lastMl ml", Modifier.weight(1f), style = Type.body, color = Palette.Text)
                Text(
                    "Undo",
                    Modifier.clip(RoundedCornerShape(8.dp)).tappable({ canUndo = false; entries = entries.drop(1); onUndoWater() }, "Undo water").padding(Space.s),
                    style = Type.label,
                    color = Palette.Accent,
                )
            }
        }
    }
    choosing?.let { RoutineChoices(it, data.date, journal) { choosing = null } }
    picking?.let { isBed ->
        TimeDialog(if (isBed) "WENT TO BED" else "WOKE UP", if (isBed) bed else wake, prefs.clock24, onDismiss = { picking = null }) { t ->
            if (isBed) bed = t else wake = t
            picking = null
        }
    }
    if (custom == "food") FoodDialog(data, onDismiss = { custom = null }) { journal.addFood(data.date, it); custom = null }
    if (custom == "body") BodyDialog(day?.waistCm, day?.chestCm, onDismiss = { custom = null }) { w, c -> journal.setBody(data.date, w, c); custom = null }
    if (custom == "water" || custom == "protein") {
        val protein = custom == "protein"
        var ml by remember { mutableStateOf("") }
        val amount = ml.toIntOrNull()?.takeIf { it > 0 }
        AlertDialog(
            onDismissRequest = { custom = null },
            containerColor = LocalTheme.current.bgMid,
            title = { Text(if (protein) "PROTEIN" else "WATER", style = Type.label, color = Palette.Muted) },
            text = { NumberField(ml, if (protein) "g" else "ml", Modifier.fillMaxWidth(), digits = if (protein) 3 else 4) { ml = it } },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (prefs.haptics) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (protein) onAddNutrient(NutrientKind.PROTEIN, amount!!.toDouble()) else add(amount!!)
                        custom = null
                    },
                    enabled = amount != null,
                ) { Text("ADD", style = Type.label, color = if (amount != null) Palette.Accent else Palette.Faint) }
            },
            dismissButton = { TextButton(onClick = { custom = null }) { Text("CANCEL", style = Type.label, color = Palette.Muted) } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimeDialog(title: String, current: LocalTime, clock24: Boolean, onDismiss: () -> Unit, onSave: (LocalTime) -> Unit) {
    val state = rememberTimePickerState(current.hour, current.minute, clock24)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LocalTheme.current.bgMid,
        title = { Text(title, style = Type.label, color = Palette.Muted) },
        text = { TimePicker(state) },
        confirmButton = { TextButton(onClick = { onSave(LocalTime.of(state.hour, state.minute)) }) { Text("OK", style = Type.label, color = Palette.Accent) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("CANCEL", style = Type.label, color = Palette.Muted) } },
    )
}

// Today's entries are stamped now; on a past day they sit at the meal's usual hour.
private fun foodEntry(data: TodayData, name: String, kcal: Int, meal: Meal?): FoodEntry {
    val zone = ZoneId.systemDefault()
    val now = ZonedDateTime.now(zone)
    val m = meal ?: mealAt(if (data.isToday) now.toLocalTime() else LocalTime.NOON)
    val at = if (data.isToday) now.toInstant() else data.date.atTime(when (m) { Meal.BREAKFAST -> 8; Meal.LUNCH -> 13; Meal.SNACK -> 17; Meal.DINNER -> 20 }, 0).atZone(zone).toInstant()
    return FoodEntry(at, name.trim(), kcal, m)
}

@Composable
private fun FoodDialog(data: TodayData, onDismiss: () -> Unit, onAdd: (FoodEntry) -> Unit) {
    var name by remember { mutableStateOf("") }
    var kcal by remember { mutableStateOf("") }
    var meal by remember { mutableIntStateOf(mealAt(if (data.isToday) LocalTime.now() else LocalTime.NOON).ordinal) }
    val amount = kcal.toIntOrNull()?.takeIf { it > 0 }
    val ok = name.isNotBlank() && amount != null
    val context = LocalContext.current
    val dishes by produceState(emptyList<Dish>()) { value = withContext(Dispatchers.IO) { context.assets.open("foods.tsv").bufferedReader().use { parseDishes(it.readText()) } } }
    var picked by remember { mutableStateOf<String?>(null) }
    val matches = remember(dishes, name) { if (name.length < 2 || name == picked) emptyList() else searchDishes(dishes, name) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LocalTheme.current.bgMid,
        title = { Text("FOOD", style = Type.label, color = Palette.Muted) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.m)) {
                OutlinedTextField(name, { name = it.take(40) }, Modifier.fillMaxWidth(), placeholder = { Text("Dal rice", style = Type.body, color = Palette.Faint) }, textStyle = Type.body, singleLine = true, colors = fieldColours())
                matches.forEach { d ->
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).tappable({
                        val short = if (d.name.length > 40) d.name.substringBefore(" (").take(40) else d.name
                        name = short; picked = short; kcal = d.kcal.toString()
                    }, "${d.name}, ${d.portion}, ${d.kcal} kcal").padding(vertical = 6.dp)) {
                        Text(d.name, style = Type.small, color = Palette.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${d.portion} · ${if (d.approx) "about " else ""}${d.kcal} kcal", style = Type.secondary, color = Palette.Muted)
                    }
                }
                NumberField(kcal, "kcal", Modifier.fillMaxWidth(), digits = 4) { kcal = it }
                SegmentedControl(Meal.entries.map { it.label }, meal, { meal = it })
            }
        },
        confirmButton = {
            TextButton(onClick = { onAdd(foodEntry(data, name, amount!!, Meal.entries[meal])) }, enabled = ok) {
                Text("ADD", style = Type.label, color = if (ok) Palette.Accent else Palette.Faint)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("CANCEL", style = Type.label, color = Palette.Muted) } },
    )
}

@Composable
private fun BodyDialog(waist: Int?, chest: Int?, onDismiss: () -> Unit, onSave: (Int?, Int?) -> Unit) {
    var w by remember { mutableStateOf(waist?.toString().orEmpty()) }
    var c by remember { mutableStateOf(chest?.toString().orEmpty()) }
    val wv = w.toIntOrNull()?.takeIf { it in 40..200 }
    val cv = c.toIntOrNull()?.takeIf { it in 50..200 }
    val ok = (w.isEmpty() || wv != null) && (c.isEmpty() || cv != null)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LocalTheme.current.bgMid,
        title = { Text("WAIST AND CHEST", style = Type.label, color = Palette.Muted) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.m)) {
                Text("Waist", style = Type.small, color = Palette.Muted)
                NumberField(w, "cm", Modifier.fillMaxWidth()) { w = it }
                Text("Chest", style = Type.small, color = Palette.Muted)
                NumberField(c, "cm", Modifier.fillMaxWidth()) { c = it }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(wv, cv) }, enabled = ok) { Text("SAVE", style = Type.label, color = if (ok) Palette.Accent else Palette.Faint) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("CANCEL", style = Type.label, color = Palette.Muted) } },
    )
}
