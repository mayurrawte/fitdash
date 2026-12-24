package app.fitdash.ui.pages

import java.time.ZoneId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.Text
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Column
import app.fitdash.ui.theme.Type
import app.fitdash.ui.theme.Tint
import app.fitdash.ui.components.StripCard
import app.fitdash.settings.WorkoutStore
import app.fitdash.settings.LoggedWorkout
import app.fitdash.metrics.routinePick
import app.fitdash.metrics.offerWorkout
import app.fitdash.metrics.nextPlan
import app.fitdash.metrics.exercise
import app.fitdash.metrics.Place
import app.fitdash.metrics.PLANS
import app.fitdash.BuildConfig
import app.fitdash.settings.RoutineStore
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import app.fitdash.health.HealthSnapshot
import app.fitdash.health.ReadProgress
import android.content.Intent
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import app.fitdash.settings.JournalStore
import app.fitdash.settings.NutrientKind
import app.fitdash.settings.Settings
import app.fitdash.settings.SettingsStore
import app.fitdash.ui.PreviewData
import app.fitdash.ui.components.BottomBar
import app.fitdash.ui.components.LocalRevealed
import app.fitdash.ui.components.NavIcons
import app.fitdash.ui.components.NavItem
import app.fitdash.ui.components.ScoreChips
import app.fitdash.ui.sleepChips
import androidx.compose.foundation.layout.width
import app.fitdash.ui.theme.FitdashTheme
import app.fitdash.ui.theme.LocalTheme
import app.fitdash.ui.theme.Motion
import app.fitdash.ui.theme.Palette
import app.fitdash.ui.share.ShareRender
import app.fitdash.ui.theme.ThemedBackground
import app.fitdash.health.Workout
import app.fitdash.metrics.ReadinessResult
import app.fitdash.metrics.TagEffect
import app.fitdash.settings.Tag
import app.fitdash.metrics.TodayData
import app.fitdash.ui.LocalPrefs
import app.fitdash.ui.today.Brief
import app.fitdash.ui.today.TodayUiState
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import java.io.File
import java.time.Instant
import java.time.LocalDate

private val NAV = listOf(
    NavItem("Today", NavIcons.today),
    NavItem("Sleep", NavIcons.sleep),
    NavItem("Activity", NavIcons.activity),
    NavItem("Log", NavIcons.log),
    NavItem("Trends", NavIcons.trends),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PagerScreen(
    state: TodayUiState.Ready,
    store: SettingsStore,
    progress: StateFlow<ReadProgress?> = MutableStateFlow(null),
    rawSnapshot: StateFlow<HealthSnapshot?> = MutableStateFlow(null),
    brief: StateFlow<Brief?> = MutableStateFlow(null),
    // Null when this build has no AI key, which hides the brief.
    onBrief: (() -> Unit)? = null,
    onRefresh: () -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onAddWater: (Int) -> Unit,
    onUndoWater: () -> Unit,
    onAddNutrient: (NutrientKind, Double) -> Unit,
    onRemoveNutrient: (NutrientKind, Instant) -> Unit,
    onSetHeight: (Int) -> Unit,
    onPhoneOnly: (Boolean) -> Unit = {},
    onAddSleep: (Instant, Instant) -> Unit = { _, _ -> },
    onRemoveSleep: () -> Unit = {},
    savedNight: Pair<Instant, Instant>? = null,
    onSaveWorkout: (LoggedWorkout) -> Unit = {},
    onDeleteWorkout: (LoggedWorkout) -> Unit = {},
    onAskHistory: () -> Unit = {},
    onSync: (String) -> Unit = {},
    onAskBackground: () -> Unit = {},
    // A page a widget tap asked for; cleared once the pager is there.
    openPage: Int? = null,
    onPageOpened: () -> Unit = {},
) {
    val data = state.data
    val pager = rememberPagerState { NAV.size }
    val scope = rememberCoroutineScope()
    val revealed = remember { mutableSetOf<String>() }
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    var showInfo by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }
    var showCalendar by remember { mutableStateOf(false) }
    var metric by remember { mutableStateOf<MetricRef?>(null) }
    var workout by remember { mutableStateOf<Workout?>(null) }
    var showMuscles by remember { mutableStateOf(false) }
    val settings by store.flow.collectAsState()
    val journal = remember { JournalStore.get(context) }
    val days by journal.flow.collectAsState()
    val routine by remember { RoutineStore.get(context) }.flow.collectAsState()
    val today = if (data.isToday) data.date else LocalDate.now()
    val training = remember { WorkoutStore.get(context) }
    val workoutLog by training.log.collectAsState()
    val activeWorkout by training.active.collectAsState()
    var showTraining by rememberSaveable { mutableStateOf(false) }
    var showGuide by rememberSaveable { mutableStateOf(false) }
    val startCard = @Composable {
        val a = activeWorkout
        val plan = nextPlan(PLANS.firstOrNull { it.id == workoutLog.maxByOrNull { w -> w.start }?.plan }?.place ?: Place.GYM, workoutLog)
        StripCard({ showTraining = true }, if (a != null) "Continue workout" else "Start a workout", tint = Tint.SAND) {
            Icon(NavIcons.strength, null, Modifier.size(22.dp), tint = Palette.Accent)
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(if (a != null) "Workout under way" else "Start a workout", style = Type.body.copy(fontWeight = FontWeight.SemiBold), color = Palette.Text)
                Text(if (a != null) "${a.index + 1} of ${a.exercises.size} · ${exercise(a.exercises[a.index])!!.name}" else "${plan.name} · gym or home · 5 exercises", style = Type.secondary, color = Palette.Muted)
            }
            Icon(NavIcons.chevronRight, null, Modifier.size(16.dp), tint = Palette.Faint)
        }
    }
    val trainedOn = workoutLog.maxOfOrNull { it.start }?.atZone(ZoneId.systemDefault())?.toLocalDate()

    LaunchedEffect(openPage) {
        openPage?.let { pager.scrollToPage(it.coerceIn(0, NAV.size - 1)); onPageOpened() }
    }
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.drop(1).collect { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
    }
    val goTo: (Int) -> Unit = { page -> scope.launch { pager.animateScrollToPage(page, animationSpec = tween(Motion.PAGE, easing = Motion.ease)) } }
    val topColour = LocalTheme.current.bgTop
    val askAi = {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, state.aiText)
        context.startActivity(Intent.createChooser(send, "Ask AI about my data"))
    }
    // Without a watch, typing in last night's sleep is the main thing to do on Log.
    var logSegment by rememberSaveable { mutableIntStateOf(if (settings.phoneOnly) 1 else 0) }
    val chrome = PageChrome(
        date = data.date,
        today = today,
        error = state.error,
        daysBack = data.daysBack,
        onPrev = { onSelectDate(data.date.minusDays(1)) },
        onNext = { onSelectDate(data.date.plusDays(1)) },
        onPickDate = { showCalendar = true },
        onMenu = { showSettings = true },
        onInfo = { showInfo = true },
        onRetry = onRefresh,
    )

    CompositionLocalProvider(LocalRevealed provides revealed, LocalOpenMetric provides { metric = it }, LocalMiles provides settings.miles, LocalPrefs provides settings) {
        val refreshState = rememberPullToRefreshState()
        val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        // The spinner only for a pull; a background refresh shows its progress in the sync row instead.
        var pulled by remember { mutableStateOf(false) }
        LaunchedEffect(refreshState, settings.haptics) {
            if (settings.haptics) snapshotFlow { refreshState.distanceFraction >= 1f }.drop(1).filter { it }.collect { haptic.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate) }
        }
        LaunchedEffect(state.refreshing) { if (!state.refreshing) pulled = false }
        PullToRefreshBox(
            isRefreshing = state.refreshing && pulled,
            onRefresh = { pulled = true; onRefresh() },
            // The workout covers everything, so a screen reader should not reach what is behind it.
            modifier = Modifier.fillMaxSize().background(Palette.Background).then(if (showTraining || showGuide) Modifier.clearAndSetSemantics {} else Modifier),
            state = refreshState,
            // Sits under the status bar and the top bar instead of over the date.
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = refreshState,
                    isRefreshing = state.refreshing && pulled,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = statusTop + 8.dp),
                    containerColor = LocalTheme.current.bgMid,
                    color = Palette.Accent,
                )
            },
        ) {
            Box(Modifier.fillMaxSize()) {
                ThemedBackground()
                HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1) { page ->
                    when (page) {
                        0 -> TodayPage(data, chrome, goTo, onSelectDate, { sharing = true }, askAi, settings.miles, { workout = it }, onSync, state.refreshing, progress, brief.collectAsState().value, onBrief,
                            onDismissWeekReview = { store.update { it.copy(weekReviewSeen = today) } },
                            onLook = { look -> store.update { it.copy(theme = look) } },
                            onLooksSeen = { store.update { it.copy(looksSeen = true) } },
                            days = days,
                            onLogWater = { logSegment = 0; goTo(3) },
                            workoutCard = startCard.takeIf { activeWorkout != null || offerWorkout(routine, data.date, trainedOn) } ?: { GuideCard { showGuide = true } },
                            routinePrompt = if (routine.isEmpty()) null else ({ RoutinePrompt(routine, data.date, journal) }),
                        )
                        1 -> SleepPage(data, chrome)
                        2 -> ActivityPage(data, chrome, settings.miles, { workout = it }, { showMuscles = true }, startCard.takeIf { data.isToday })
                        3 -> LogPage(data, chrome, journal, onAddWater, onUndoWater, onAddNutrient, onRemoveNutrient, onAddSleep, onRemoveSleep, savedNight, logSegment, { logSegment = it }, routine)
                        else -> TrendsPage(data, chrome, days)
                    }
                }
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 24.dp)
                    .align(Alignment.TopCenter)
                    .background(Brush.verticalGradient(listOf(topColour, topColour.copy(alpha = 0.85f), Color.Transparent))),
            )
            BottomBar(
                NAV,
                pager,
                onSelect = { i ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    goTo(i)
                },
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 12.dp),
            )
        }
        if (sharing) ShareRender(data, onDone = { sharing = false })
        if (showSettings) SettingsSheet(store, data, rawSnapshot.collectAsState().value, data.sources, data.heightMeters, onSetHeight, onPhoneOnly, state.canAskHistory, onAskHistory, state.background, onAskBackground, onWorkouts = { showSettings = false; showTraining = true }, onGuide = { showSettings = false; showGuide = true }, onDismiss = { showSettings = false })
        if (showInfo) InfoSheet(data.sources, onDismiss = { showInfo = false })
        metric?.let { ref ->
            if (ref is MetricRef.Fitness) FitnessSheet(ref.card, data, onDismiss = { metric = null })
            else MetricDetailSheet(ref, data, settings.miles, onDismiss = { metric = null })
        }
        if (showMuscles) MusclesSheet(data, onDismiss = { showMuscles = false })
        workout?.let { WorkoutSheet(it, data.workoutHr[it.start].orEmpty(), settings.miles,
            logged = workoutLog.firstOrNull { w -> w.start == it.start }?.takeIf { _ -> it.app == BuildConfig.APPLICATION_ID },
            onDelete = { workoutLog.firstOrNull { w -> w.start == it.start }?.let(onDeleteWorkout); workout = null },
            onDismiss = { workout = null },
        ) }
        if (showCalendar) DatePickerSheet(data.date, today, data.daysBack, onSelectDate, onDismiss = { showCalendar = false })
        // Last, so it covers the pages and the bottom bar.
        if (showTraining) WorkoutScreen(
            training,
            onFinished = { done, place ->
                onSaveWorkout(done)
                val date = done.start.atZone(ZoneId.systemDefault()).toLocalDate()
                routinePick(routine, date, place)?.let { (id, pick) -> journal.setRoutine(date, id, pick) }
            },
            onClose = { showTraining = false },
        )
        if (showGuide) ExerciseGuide(activeWorkout?.place) { showGuide = false }
    }
}

@Preview(heightDp = 1500)
@Composable
private fun TodayFull() = PagePreview(0)

@Preview(heightDp = 1500)
@Composable
private fun TodayNoSleep() = PagePreview(0, PreviewData.today(21, 30).copy(sleep = null))

@Preview(heightDp = 1500)
@Composable
private fun TodayNoData() = PagePreview(0, PreviewData.today(21, 30).copy(sleep = null, activity = null))

@Preview(heightDp = 1500)
@Composable
private fun TodayWeekReview() = PagePreview(0, PreviewData.today(21, 30).copy(date = LocalDate.of(2026, 10, 12)))

@Preview(heightDp = 1500)
@Composable
private fun TodayAlert() = CompositionLocalProvider(LocalPrefs provides Settings(morningAlert = true)) {
    PagePreview(0, PreviewData.today(8, 0).let { d -> d.copy(heart = d.heart?.copy(restingHr = 76.0)) })
}

@Preview(heightDp = 900)
@Composable
private fun TodayTimeline() = PagePreview(0, PreviewData.today(14, 0))

@Preview(heightDp = 900, fontScale = 1.3f)
@Composable
private fun TodayTimelineLargeText() = PagePreview(0, PreviewData.today(14, 0))

@Preview(heightDp = 1500)
@Composable
private fun TodayPastDate() = PagePreview(0, PreviewData.today(21, 30).copy(isToday = false))

@Preview(heightDp = 1500)
@Composable
private fun TodayCalibrating() = PagePreview(0, PreviewData.today(21, 30).copy(readiness = ReadinessResult.Calibrating(3)))

@Preview(heightDp = 1500, fontScale = 1.3f)
@Composable
private fun TodayLargeText() = PagePreview(0)

@Preview(heightDp = 900)
@Composable
private fun SleepLook() = PagePreview(1)

@Preview(heightDp = 900)
@Composable
private fun LogWater() = PagePreview(3)

@Preview(heightDp = 900, fontScale = 1.3f)
@Composable
private fun LogWaterLargeText() = PagePreview(3)

@Preview(heightDp = 900)
@Composable
private fun LogTags() = PagePreview(3, segment = 4)

@Preview(heightDp = 1500)
@Composable
private fun TrendsInsights() = PagePreview(4, PreviewData.today(21, 30).copy(tagEffects = listOf(
    TagEffect(Tag.ALCOHOL, 8, -9.0, 4.0, -6.0, -0.05),
    TagEffect(Tag.STRESS, 6, -3.0, null, null, null),
)))

@Preview(heightDp = 1500)
@Composable
private fun TrendsInsightsEmpty() = PagePreview(4, PreviewData.today(21, 30).copy(taggedDays = 3))

@Preview(widthDp = 320, fontScale = 1.3f, showBackground = true)
@Composable
private fun ChipsWrapped() {
    val data = PreviewData.today(21, 30)
    FitdashTheme { ScoreChips(sleepChips(data.sleep!!, data.goals.sleepHours).take(4), Modifier.width(320.dp).padding(16.dp)) }
}

@Composable
private fun PagePreview(page: Int, data: TodayData = PreviewData.today(21, 30), segment: Int = 0) {
    val chrome = PageChrome(data.date, data.date, false, 29, {}, {}, {}, {}, {}, {})
    FitdashTheme {
        Box(Modifier.fillMaxSize()) {
            ThemedBackground()
            when (page) {
                0 -> TodayPage(data, chrome, {}, {}, {}, {})
                3 -> LogPage(data, chrome, JournalStore(File("journal-preview.json")), {}, {}, { _, _ -> }, { _, _ -> }, segment = segment)
                4 -> TrendsPage(data, chrome)
                else -> SleepPage(data, chrome)
            }
        }
    }
}
