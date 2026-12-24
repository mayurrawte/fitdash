package app.fitdash.ui.pages

import app.fitdash.background.RestService
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.Lifecycle
import androidx.compose.ui.platform.LocalContext
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import android.os.Build
import android.Manifest
import app.fitdash.ui.findExercises
import app.fitdash.ui.components.StripCard
import app.fitdash.metrics.EXERCISES
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.PaddingValues
import android.media.AudioManager
import android.media.ToneGenerator
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.fitdash.metrics.Exercise
import app.fitdash.metrics.Gender
import app.fitdash.metrics.Load
import app.fitdash.metrics.Muscle
import app.fitdash.metrics.PLANS
import app.fitdash.metrics.Place
import app.fitdash.metrics.exercise
import app.fitdash.metrics.lastSets
import app.fitdash.metrics.loggedSet
import app.fitdash.metrics.nextPlan
import app.fitdash.metrics.nextTarget
import app.fitdash.metrics.restSeconds
import app.fitdash.metrics.swapsFor
import app.fitdash.settings.ActiveWorkout
import app.fitdash.settings.LoggedSet
import app.fitdash.settings.LoggedWorkout
import app.fitdash.settings.WorkoutStore
import app.fitdash.ui.LocalPrefs
import app.fitdash.ui.NOT_MEDICAL
import app.fitdash.ui.amountText
import app.fitdash.ui.components.BodyMap
import app.fitdash.ui.components.ExerciseFigure
import app.fitdash.ui.components.NavIcons
import app.fitdash.ui.components.Pill
import app.fitdash.ui.components.SectionCard
import app.fitdash.ui.components.SegmentedControl
import app.fitdash.ui.components.tappable
import app.fitdash.ui.formatDuration
import app.fitdash.ui.formatLift
import app.fitdash.ui.loadText
import app.fitdash.ui.muscleName
import app.fitdash.ui.setsText
import app.fitdash.ui.theme.LocalTheme
import app.fitdash.ui.theme.Palette
import app.fitdash.ui.theme.Space
import app.fitdash.ui.theme.ThemedBackground
import app.fitdash.ui.theme.Type
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit

private const val KG_PER_LB = 0.45359237

@Composable
fun WorkoutScreen(store: WorkoutStore, onFinished: (LoggedWorkout, Place) -> Unit, onClose: () -> Unit) {
    val active by store.active.collectAsState()
    var summary by remember { mutableStateOf<LoggedWorkout?>(null) }
    var guide by rememberSaveable { mutableStateOf(false) }
    BackHandler(onBack = onClose)
    Box(Modifier.fillMaxSize().background(Palette.Background)) {
        ThemedBackground()
        Box(Modifier.fillMaxSize().safeDrawingPadding().then(if (guide) Modifier.clearAndSetSemantics {} else Modifier)) {
            val a = active
            val done = summary
            when {
                done != null -> Summary(done, onClose)
                a != null -> Live(a, store, { guide = true }, onClose) { store.finish(Instant.now())?.let { summary = it; onFinished(it, a.place) } ?: onClose() }
                else -> Choose(store, { guide = true }, onClose)
            }
        }
        // Drawn over a workout under way, so its timers keep running.
        if (guide) ExerciseGuide(active?.place) { guide = false }
    }
}

@Composable
private fun TopRow(title: String, onClose: () -> Unit, trailing: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.s), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).tappable(onClose, "Close"), contentAlignment = Alignment.Center) { Icon(NavIcons.back, "Close", Modifier.size(20.dp), tint = Palette.Text) }
        Text(title, Modifier.weight(1f).padding(horizontal = Space.xs), style = Type.value.copy(fontSize = 20.sp), color = Palette.Text)
        trailing?.invoke()
    }
}

@Composable
private fun MainButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(18.dp)).background(Palette.Accent).tappable(onClick, null).padding(horizontal = Space.l, vertical = Space.m),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = Type.body.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold), color = Palette.OnAccent, textAlign = TextAlign.Center) }
}

@Composable
private fun Choose(store: WorkoutStore, onGuide: () -> Unit, onClose: () -> Unit) {
    val log by store.log.collectAsState()
    val swaps by store.swaps.collectAsState()
    // Opens on the place used last time.
    var place by rememberSaveable { mutableStateOf(PLANS.firstOrNull { it.id == log.maxByOrNull { w -> w.start }?.plan }?.place ?: Place.GYM) }
    var other by rememberSaveable { mutableStateOf(false) }
    val next = nextPlan(place, log)
    val plan = if (other) PLANS.first { it.place == place && it.id != next.id } else next
    val list = plan.exercises.mapIndexed { i, id -> swaps["${plan.id}/$i"] ?: id }
    var showing by remember { mutableStateOf<Exercise?>(null) }
    var swapping by remember { mutableStateOf<Int?>(null) }
    val lb = LocalPrefs.current.weightLb
    Column(Modifier.fillMaxSize()) {
        TopRow("Workout", onClose)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = Space.l), verticalArrangement = Arrangement.spacedBy(Space.m)) {
            SegmentedControl(Place.entries.map { it.label }, place.ordinal, { place = Place.entries[it]; other = false })
            SectionCard(plan.name, trailing = "5 exercises · about ${if (place == Place.GYM) 40 else 30} min") {
                list.forEachIndexed { i, id ->
                    val e = exercise(id)!!
                    val target = nextTarget(e, log)
                    Row(Modifier.fillMaxWidth().padding(vertical = Space.xs), verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.weight(1f).tappable({ showing = e }, "How to do it"), verticalAlignment = Alignment.CenterVertically) {
                            ExerciseFigure(e, Modifier.size(64.dp))
                            Column(Modifier.padding(start = Space.m)) {
                                Text(e.name, style = Type.body.copy(fontWeight = FontWeight.Medium), color = Palette.Text)
                                Text(
                                    listOfNotNull("${e.sets} × ${amountText(e, target.amount)}", target.kg?.let { formatLift(it, lb) }, loadText(e.load)).joinToString(" · "),
                                    style = Type.secondary, color = Palette.Muted,
                                )
                            }
                        }
                        TextButton(onClick = { swapping = i }) { Text("Swap", style = Type.label, color = Palette.Accent) }
                    }
                }
            }
            Row(Modifier.padding(horizontal = Space.l)) {
                Pill(if (other) "Back to ${next.name}" else "Do ${PLANS.first { it.place == place && it.id != next.id }.name} instead", Palette.Text, Palette.Divider, { other = !other }, Modifier.weight(1f))
            }
            GuideCard(onGuide)
            Text(
                "Tap an exercise to see how to do it. Two or three days a week is plenty, with a day off in between. Walk or march on the spot for five minutes first.",
                Modifier.padding(horizontal = Space.xl), style = Type.small, color = Palette.Muted,
            )
            Text(NOT_MEDICAL, Modifier.padding(horizontal = Space.xl), style = Type.tiny, color = Palette.Faint)
        }
        val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
        MainButton("Start workout", {
            // For the alert when a rest ends with the screen off.
            if (Build.VERSION.SDK_INT >= 33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            // Health Connect keeps milliseconds, and the start is what ties its copy to ours.
            store.setActive(ActiveWorkout(Instant.now().truncatedTo(ChronoUnit.MILLIS), plan.id, plan.name, place, list))
        }, Modifier.padding(horizontal = Space.l, vertical = Space.s))
    }
    showing?.let { HowTo(it) { showing = null } }
    swapping?.let { i ->
        SwapDialog(exercise(list[i])!!, place, taken = list, onDismiss = { swapping = null }) { store.swap(plan.id, i, it); swapping = null }
    }
}

@Composable
private fun SwapDialog(current: Exercise, place: Place, taken: List<String>, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LocalTheme.current.bgMid,
        title = { Text("Instead of ${current.name.lowercase()}", style = Type.body.copy(fontWeight = FontWeight.SemiBold), color = Palette.Text) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                swapsFor(current, place).filter { it.id !in taken }.forEach { e ->
                    Row(Modifier.fillMaxWidth().tappable({ onPick(e.id) }, "Choose ${e.name}").padding(vertical = Space.xs), verticalAlignment = Alignment.CenterVertically) {
                        ExerciseFigure(e, Modifier.size(52.dp))
                        Column(Modifier.padding(start = Space.m)) {
                            Text(e.name, style = Type.body, color = Palette.Text)
                            Text(loadText(e.load), style = Type.secondary, color = Palette.Muted)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("CLOSE", style = Type.label, color = Palette.Muted) } },
    )
}

@Composable
private fun Steps(e: Exercise) {
    e.steps.forEachIndexed { i, step ->
        Row(Modifier.padding(top = Space.s)) {
            Text("${i + 1}", Modifier.padding(end = Space.m), style = Type.body.copy(fontWeight = FontWeight.SemiBold), color = Palette.Accent)
            Text(step, style = Type.body, color = Palette.Text)
        }
    }
    Text(e.tip, Modifier.padding(top = Space.m), style = Type.body, color = Palette.Muted)
}

@Composable
fun GuideCard(onGuide: () -> Unit) {
    StripCard(onGuide, "Exercise guide") {
        Icon(NavIcons.strength, null, Modifier.size(22.dp), tint = Palette.Accent)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text("Exercise guide", style = Type.body.copy(fontWeight = FontWeight.SemiBold), color = Palette.Text)
            Text("How to do ${EXERCISES.size} exercises, from bench press to plank", style = Type.secondary, color = Palette.Muted)
        }
        Icon(NavIcons.chevronRight, null, Modifier.size(16.dp), tint = Palette.Faint)
    }
}

// Every exercise, for looking up a lift or a machine you have come across.
@Composable
fun ExerciseGuide(at: Place?, onClose: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableIntStateOf(if (at == null) 0 else at.ordinal + 1) }
    var showing by remember { mutableStateOf<Exercise?>(null) }
    val found = findExercises(query, Place.entries.getOrNull(filter - 1))
    BackHandler(onBack = onClose)
    Box(Modifier.fillMaxSize().background(Palette.Background).pointerInput(Unit) {}) {
        ThemedBackground()
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            TopRow("Exercise guide", onClose)
            OutlinedTextField(
                query, { query = it.take(40) }, Modifier.fillMaxWidth().padding(horizontal = Space.l).padding(bottom = Space.m),
                placeholder = { Text("Bench press, chest, machine", style = Type.body, color = Palette.Faint) },
                textStyle = Type.body, singleLine = true, colors = fieldColours(),
            )
            SegmentedControl(listOf("All") + Place.entries.map { it.label }, filter, { filter = it })
            LazyColumn(Modifier.weight(1f).padding(top = Space.m), contentPadding = PaddingValues(bottom = Space.xl)) {
                if (found.isEmpty()) item { Text("Nothing found. Try the muscle, such as chest or legs.", Modifier.padding(horizontal = Space.xl, vertical = Space.l), style = Type.body, color = Palette.Muted) }
                found.groupBy { it.move }.forEach { (move, list) ->
                    item(key = move.name) { Text(move.label, Modifier.padding(horizontal = Space.xl).padding(top = Space.l, bottom = Space.s), style = Type.label, color = Palette.Muted) }
                    items(list, key = { it.id }) { e ->
                        Row(Modifier.fillMaxWidth().tappable({ showing = e }, "How to do it").padding(horizontal = Space.xl, vertical = Space.xs), verticalAlignment = Alignment.CenterVertically) {
                            ExerciseFigure(e, Modifier.size(64.dp))
                            Column(Modifier.weight(1f).padding(start = Space.m)) {
                                Text(e.name, style = Type.body.copy(fontWeight = FontWeight.Medium), color = Palette.Text)
                                Text("${muscleList(e.work.primary).replaceFirstChar { it.uppercase() }} · ${loadText(e.load).lowercase()}", style = Type.secondary, color = Palette.Muted)
                            }
                        }
                    }
                }
            }
        }
    }
    showing?.let { HowTo(it) { showing = null } }
}

private fun muscleList(muscles: Set<Muscle>) = muscles.joinToString { muscleName(it).lowercase() }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HowTo(e: Exercise, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = LocalTheme.current.bgMid) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = Space.xl).padding(bottom = Space.xxl)) {
            Text(e.name, style = Type.value, color = Palette.Text)
            Text("Works: ${muscleList(e.work.primary)}", Modifier.padding(top = Space.xs), style = Type.secondary, color = Palette.Muted)
            Text(
                "${loadText(e.load)} · ${e.places.joinToString(" or ") { it.label.lowercase() }} · ${e.sets} sets of ${e.low}–${amountText(e, e.high)}",
                Modifier.padding(top = Space.xs), style = Type.secondary, color = Palette.Muted,
            )
            ExerciseFigure(e, Modifier.fillMaxWidth().height(270.dp).padding(vertical = Space.m), large = true)
            Steps(e)
            BodyMap(
                e.work.secondary.associateWith { 0.35f } + e.work.primary.associateWith { 1f },
                LocalPrefs.current.gender == Gender.FEMALE,
                Modifier.fillMaxWidth().height(200.dp).padding(top = Space.l),
            )
        }
    }
}

@Composable
private fun Live(a: ActiveWorkout, store: WorkoutStore, onGuide: () -> Unit, onClose: () -> Unit, onFinish: () -> Unit) {
    val log by store.log.collectAsState()
    val e = exercise(a.exercises[a.index])!!
    val done = a.sets.filter { it.exercise == e.id }
    val target = remember(e.id, log) { nextTarget(e, log) }
    val last = remember(e.id, log) { lastSets(e.id, log) }
    val lb = LocalPrefs.current.weightLb
    var now by remember { mutableStateOf(Instant.now()) }
    var ending by remember { mutableStateOf(false) }
    var swapping by remember { mutableStateOf(false) }
    // When the hold under way began.
    var holdFrom by remember(e.id) { mutableStateOf<Instant?>(null) }
    val haptic = LocalHapticFeedback.current
    val haptics = LocalPrefs.current.haptics
    val tone = remember { runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 80) }.getOrNull() }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val beep = beep@{
        // Out of sight, RestService alerts instead.
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return@beep
        tone?.startTone(ToneGenerator.TONE_PROP_BEEP2, 250)
        if (haptics) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false; tone?.release() }
    }
    LaunchedEffect(Unit) { while (true) { now = Instant.now(); delay(250) } }
    val context = LocalContext.current
    LifecycleResumeEffect(Unit) {
        RestService.stop(context)
        onPauseOrDispose {
            val live = store.active.value
            val until = live?.restUntil
            if (until != null && until.isAfter(Instant.now())) {
                val next = exercise(live.exercises[live.index])!!
                RestService.start(context, until, "Next: ${next.name.lowercase()}, set ${live.sets.count { it.exercise == next.id } + 1}")
            }
        }
    }

    key(e.id) {
        // A set already done today is a better guide than last time.
        var amount by rememberSaveable { mutableIntStateOf(done.lastOrNull()?.amount ?: target.amount) }
        var kg by rememberSaveable { mutableStateOf(done.lastOrNull()?.kg ?: target.kg) }
        val finishSet = {
            val set = loggedSet(a, e.id, amount, kg, Instant.now())
            val count = done.size + 1
            val moveOn = count >= e.sets && a.index < a.exercises.lastIndex
            val over = count >= e.sets && a.index == a.exercises.lastIndex
            holdFrom = null
            store.setActive(a.copy(sets = a.sets + set, index = if (moveOn) a.index + 1 else a.index, restUntil = if (over) null else Instant.now().plusSeconds(restSeconds(e))))
        }
        val holdSeconds = amount * (if (e.eachSide) 2 else 1)
        val held = holdFrom?.let { Duration.between(it, now).seconds.coerceAtLeast(0) }
        LaunchedEffect(holdFrom) {
            if (holdFrom != null) {
                if (e.eachSide) { delay(amount * 1000L); beep(); delay(amount * 1000L) } else delay(amount * 1000L)
                beep()
                finishSet()
            }
        }
        LaunchedEffect(a.restUntil) {
            val left = a.restUntil?.let { Duration.between(Instant.now(), it).toMillis() } ?: return@LaunchedEffect
            if (left > 0) { delay(left); beep() }
            store.setActive(store.active.value?.copy(restUntil = null))
        }
        val rest = a.restUntil?.let { Duration.between(now, it).toMillis() }?.takeIf { it > 0 }?.let { (it + 999) / 1000 }
        Column(Modifier.fillMaxSize()) {
            TopRow("${a.index + 1} of ${a.exercises.size}", onClose) {
                Text(clockText(Duration.between(a.start, now).seconds), Modifier.padding(end = Space.s), style = Type.body, color = Palette.Muted)
                TextButton(onClick = { ending = true }) { Text("Finish", style = Type.label, color = Palette.Accent) }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = Space.xl), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                a.exercises.forEachIndexed { i, _ ->
                    Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(if (i < a.index) Palette.Accent else if (i == a.index) Palette.Accent.copy(alpha = 0.5f) else Palette.Chip))
                }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = Space.l, bottom = Space.l), verticalArrangement = Arrangement.spacedBy(Space.m)) {
                if (rest != null) SectionCard("Rest") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(clockText(rest), Modifier.weight(1f), style = Type.hero, color = Palette.Text)
                        Pill("+30 s", Palette.Text, Palette.Divider, { store.setActive(a.copy(restUntil = a.restUntil.plusSeconds(30))) }, Modifier.weight(0.6f))
                    }
                    Text("Next: ${e.name.lowercase()}, set ${done.size + 1} of ${maxOf(e.sets, done.size + 1)}", style = Type.body, color = Palette.Muted)
                }
                SectionCard(e.move.label, trailing = "set ${minOf(done.size + 1, maxOf(e.sets, done.size))} of ${maxOf(e.sets, done.size)}") {
                    Text(e.name, style = Type.value, color = Palette.Text)
                    if (last.isNotEmpty()) Text("Last time: ${setsText(e, last, lb)}", Modifier.padding(top = Space.xs), style = Type.secondary, color = Palette.Muted)
                    if (target.better) Text("Today, try ${listOfNotNull(target.kg?.let { formatLift(it, lb) }, amountText(e, target.amount)).joinToString(" × ")}.", Modifier.padding(top = Space.xs), style = Type.secondary, color = Palette.Accent)
                    ExerciseFigure(e, Modifier.fillMaxWidth().height(230.dp).padding(vertical = Space.s), large = true)
                    val weighted = e.load != Load.NONE && e.load != Load.BAND
                    if (held != null) {
                        val left = (holdSeconds - held).coerceAtLeast(0)
                        Text(clockText(left), Modifier.fillMaxWidth(), style = Type.hero, color = Palette.Text, textAlign = TextAlign.Center)
                        if (e.eachSide) Text(if (held < amount) "First side" else "Other side", Modifier.fillMaxWidth(), style = Type.body, color = Palette.Muted, textAlign = TextAlign.Center)
                    } else {
                        Stepper(if (e.timed) "Seconds${if (e.eachSide) " each side" else ""}" else "Reps${if (e.eachSide) " each side" else ""}", amount.toString(), { amount = (amount - if (e.timed) 5 else 1).coerceAtLeast(1) }, { amount += if (e.timed) 5 else 1 })
                        if (weighted) {
                            // 2.5 kg, or 5 lb for people who use pounds.
                            val step = if (lb) 5 * KG_PER_LB else 2.5
                            Stepper(
                                if (e.load == Load.DUMBBELLS) "Weight, each dumbbell" else "Weight",
                                kg?.let { formatLift(it, lb) } ?: "Not set",
                                { kg = kg?.minus(step)?.takeIf { it > 0.1 } }, { kg = (kg ?: 0.0) + step },
                            )
                            if (kg == null) Text("Pick a weight you could lift two or three more times than asked.", Modifier.padding(top = Space.xs), style = Type.small, color = Palette.Muted)
                        }
                    }
                    if (done.isNotEmpty()) Text("Done: ${setsText(e, done, lb)}", Modifier.padding(top = Space.m), style = Type.secondary, color = Palette.Muted)
                }
                SectionCard("How to do it") { Steps(e) }
                Row(Modifier.padding(horizontal = Space.l), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (done.isEmpty()) Pill("Swap", Palette.Text, Palette.Divider, { swapping = true }, Modifier.weight(1f))
                    else Pill("Undo last set", Palette.Text, Palette.Divider, { store.setActive(a.copy(sets = a.sets - done.last(), restUntil = null)) }, Modifier.weight(1f))
                    if (a.index > 0) Pill("Previous", Palette.Text, Palette.Divider, { store.setActive(a.copy(index = a.index - 1, restUntil = null)) }, Modifier.weight(1f))
                    if (a.index < a.exercises.lastIndex) Pill("Skip to next", Palette.Text, Palette.Divider, { store.setActive(a.copy(index = a.index + 1, restUntil = null)) }, Modifier.weight(1f))
                }
                Row(Modifier.padding(horizontal = Space.l)) { Pill("Exercise guide", Palette.Text, Palette.Divider, onGuide, Modifier.weight(1f)) }
                a.exercises.getOrNull(a.index + 1)?.let { Text("After this: ${exercise(it)!!.name.lowercase()}", Modifier.padding(horizontal = Space.xl), style = Type.body, color = Palette.Muted) }
            }
            val complete = done.size >= e.sets
            MainButton(
                when {
                    held != null -> "Stop"
                    rest != null -> "Skip rest"
                    complete && a.index == a.exercises.lastIndex -> "Finish workout"
                    complete -> "Next exercise"
                    e.timed -> "Start ${amount}s"
                    else -> "Done: set ${done.size + 1} of ${e.sets}"
                },
                {
                    when {
                        held != null -> {
                            // A hold cut short still counts for the time it lasted.
                            val side = if (e.eachSide) held.toInt() / 2 else held.toInt()
                            if (side >= 5) { amount = side; finishSet() } else holdFrom = null
                        }
                        rest != null -> store.setActive(a.copy(restUntil = null))
                        complete && a.index == a.exercises.lastIndex -> onFinish()
                        complete -> store.setActive(a.copy(index = a.index + 1, restUntil = null))
                        e.timed -> { store.setActive(a.copy(restUntil = null)); now = Instant.now(); holdFrom = now }
                        else -> finishSet()
                    }
                },
                Modifier.padding(horizontal = Space.l, vertical = Space.s),
            )
        }
    }
    if (swapping) SwapDialog(e, a.place, a.exercises, { swapping = false }) { id ->
        store.setActive(a.copy(exercises = a.exercises.mapIndexed { i, x -> if (i == a.index) id else x }))
        swapping = false
    }
    if (ending) AlertDialog(
        onDismissRequest = { ending = false },
        containerColor = LocalTheme.current.bgMid,
        title = { Text(if (a.sets.isEmpty()) "Close this workout?" else "Finish now?", style = Type.body.copy(fontWeight = FontWeight.SemiBold), color = Palette.Text) },
        text = { Text(if (a.sets.isEmpty()) "You have not done a set yet, so nothing will be saved." else "Your ${a.sets.size} ${if (a.sets.size == 1) "set" else "sets"} so far will be saved.", style = Type.body, color = Palette.Text) },
        confirmButton = { TextButton(onClick = { ending = false; onFinish() }) { Text(if (a.sets.isEmpty()) "CLOSE" else "FINISH", style = Type.label, color = Palette.Accent) } },
        dismissButton = { TextButton(onClick = { ending = false }) { Text("KEEP GOING", style = Type.label, color = Palette.Muted) } },
    )
}

private fun clockText(seconds: Long) = "%d:%02d".format(seconds / 60, seconds % 60)

@Composable
private fun Stepper(label: String, value: String, onLess: () -> Unit, onMore: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = Space.s), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = Type.body, color = Palette.Muted)
        for ((sign, action) in listOf("−" to onLess, "+" to onMore)) {
            if (sign == "+") Text(value, Modifier.padding(horizontal = Space.m), style = Type.value.copy(fontSize = 22.sp), color = Palette.Text)
            Box(
                Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(Palette.ChipStrong).tappable(action, if (sign == "+") "More, $label" else "Less, $label"),
                contentAlignment = Alignment.Center,
            ) { Text(sign, style = Type.value.copy(fontSize = 22.sp), color = Palette.Text) }
        }
    }
}

@Composable
private fun Summary(w: LoggedWorkout, onClose: () -> Unit) {
    val lb = LocalPrefs.current.weightLb
    val worked = w.sets.mapNotNull { exercise(it.exercise)?.work }
    val fill = worked.flatMap { it.secondary }.toSet().associateWith { 0.35f } + worked.flatMap { it.primary }.toSet().associateWith { 1f }
    Column(Modifier.fillMaxSize()) {
        TopRow("Workout done", onClose)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = Space.l), verticalArrangement = Arrangement.spacedBy(Space.m)) {
            SectionCard(w.name, trailing = "${w.sets.size} ${if (w.sets.size == 1) "set" else "sets"}") {
                Text(formatDuration(Duration.between(w.start, w.end)), style = Type.hero, color = Palette.Text)
                LoggedRows(w.sets, lb)
            }
            SectionCard("Muscles worked") { BodyMap(fill, LocalPrefs.current.gender == Gender.FEMALE, Modifier.fillMaxWidth().height(220.dp)) }
        }
        MainButton("Done", onClose, Modifier.padding(horizontal = Space.l, vertical = Space.s))
    }
}

@Composable
fun LoggedRows(sets: List<LoggedSet>, lb: Boolean) {
    sets.groupBy { it.exercise }.forEach { (id, list) ->
        val e = exercise(id) ?: return@forEach
        Row(Modifier.fillMaxWidth().padding(top = Space.s)) {
            Text(e.name, Modifier.weight(1f).padding(end = Space.m), style = Type.small, color = Palette.Text)
            Text(setsText(e, list, lb), Modifier.weight(1f), style = Type.secondary, color = Palette.Muted, textAlign = TextAlign.End)
        }
    }
}
