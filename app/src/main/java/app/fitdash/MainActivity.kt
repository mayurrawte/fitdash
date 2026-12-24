package app.fitdash

import app.fitdash.metrics.routineFor
import app.fitdash.settings.RoutineStore
import app.fitdash.settings.WorkoutStore
import android.Manifest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.rememberCoroutineScope
import app.fitdash.background.Reminders
import app.fitdash.health.PhoneSteps
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import androidx.glance.appwidget.updateAll
import app.fitdash.health.BACKGROUND_PERMISSION
import app.fitdash.background.BackgroundRefresh
import app.fitdash.widget.EXTRA_PAGE
import app.fitdash.widget.FitdashWidget
import android.content.Intent
import app.fitdash.ui.share.clearShareCache
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.os.SystemClock
import android.view.animation.DecelerateInterpolator
import androidx.activity.viewModels
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import android.graphics.Color.TRANSPARENT
import app.fitdash.health.HealthReader
import androidx.health.connect.client.HealthConnectClient
import app.fitdash.health.SnapshotCache
import app.fitdash.settings.JournalStore
import app.fitdash.settings.SettingsStore
import app.fitdash.settings.ThemeChoice
import app.fitdash.ui.LoadingScreen
import app.fitdash.ui.MessageScreen
import app.fitdash.ui.DemoSource
import app.fitdash.ui.IntroScreen
import app.fitdash.ui.PaywallSheet
import app.fitdash.billing.Premium
import app.fitdash.ui.today.BackgroundAccess
import app.fitdash.ui.NameScreen
import app.fitdash.ui.NoDataScreen
import app.fitdash.ui.sourceAppName
import app.fitdash.health.SYNC_APPS
import app.fitdash.ui.pages.PagerScreen
import app.fitdash.ui.theme.FitdashTheme
import app.fitdash.ui.theme.LocalTheme
import app.fitdash.ui.theme.Palette
import app.fitdash.ui.theme.resolveDark
import app.fitdash.ui.theme.themeTokens
import androidx.compose.runtime.CompositionLocalProvider
import app.fitdash.ui.theme.LocalReduceMotion
import app.fitdash.ui.LocalPrefs
import app.fitdash.ui.today.TodayUiState
import app.fitdash.ui.today.TodayViewModel
import app.fitdash.ui.BriefStore
import app.fitdash.ui.fetchBrief
import java.time.LocalDate

private const val SPLASH_MAX_MILLIS = 1200L
private const val SPLASH_EXIT_MILLIS = 500L

class MainActivity : ComponentActivity() {
    private val splashStart = SystemClock.uptimeMillis()
    private var lightBars = true

    // Removing the splash puts back the system theme's bar icons (white in dark mode), even on the light looks.
    private fun restoreBars() = WindowCompat.getInsetsController(window, window.decorView).run {
        isAppearanceLightStatusBars = lightBars
        isAppearanceLightNavigationBars = lightBars
    }
    // The page a widget tap opened us on, for a cold start and for onNewIntent alike.
    private val openPage = MutableStateFlow<Int?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openPage.value = intent.pageExtra()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        openPage.value = intent.pageExtra()
        super.onCreate(savedInstanceState)
        clearShareCache(applicationContext)
        demo = BuildConfig.DEBUG && intent.getBooleanExtra("demo", false)
        val vm: TodayViewModel by viewModels { viewModelFactory { initializer { TodayViewModel(if (demo) DemoSource else HealthReader(applicationContext), settings = SettingsStore.get(applicationContext).flow, onReadFailed = { Log.w("fitdash", "Health Connect read failed", it) }, writeBrief = ::fetchBrief, savedBrief = BriefStore.load(applicationContext), onBriefWritten = { BriefStore.save(applicationContext, it) }, store = if (demo) null else SnapshotCache(applicationContext), onCacheSaved = { FitdashWidget().updateAll(applicationContext) }, journal = JournalStore.get(applicationContext), training = WorkoutStore.get(applicationContext)) } } }
        splash.setKeepOnScreenCondition { vm.state.value == TodayUiState.Loading && SystemClock.uptimeMillis() - splashStart < SPLASH_MAX_MILLIS }
        splash.setOnExitAnimationListener { provider ->
            val view = provider.view
            // The system splash can arrive without an icon view (seen on Pixel when relaunched from recents); the library then throws.
            val icon = runCatching { provider.iconView }.getOrNull()
            view.animate().alpha(0f).setDuration(SPLASH_EXIT_MILLIS).setInterpolator(DecelerateInterpolator())
                .withEndAction { if (icon == null) { provider.remove(); restoreBars() } }.start()
            icon?.animate()?.scaleX(1.35f)?.scaleY(1.35f)?.alpha(0f)?.setDuration(SPLASH_EXIT_MILLIS)?.setInterpolator(DecelerateInterpolator())
                ?.withEndAction { provider.remove(); restoreBars() }?.start()
        }
        setContent {
            val store = SettingsStore.get(this@MainActivity)
            val settings by store.flow.collectAsStateWithLifecycle()
            val dark = resolveDark(settings.theme, isSystemInDarkTheme())
            val animationsOff = remember { android.provider.Settings.Global.getFloat(contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
            LaunchedEffect(settings.theme) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    splashScreen.setSplashScreenTheme(when (settings.theme) {
                        ThemeChoice.LIGHT, ThemeChoice.BOLD -> R.style.Theme_Fitdash_Starting_Day
                        ThemeChoice.DARK -> R.style.Theme_Fitdash_Starting_Night
                        ThemeChoice.SYSTEM -> R.style.Theme_Fitdash_Starting
                    })
                }
            }
            LaunchedEffect(dark) {
                lightBars = !dark
                val bars = if (dark) SystemBarStyle.dark(TRANSPARENT) else SystemBarStyle.light(TRANSPARENT, TRANSPARENT)
                (this@MainActivity as ComponentActivity).enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
            }
            FitdashTheme(dark, themeTokens(settings.theme, isSystemInDarkTheme())) {
                CompositionLocalProvider(LocalPrefs provides settings, LocalReduceMotion provides (settings.reduceMotion || animationsOff)) { App(store, openPage) }
            }
        }
    }
}

private fun Intent?.pageExtra(): Int? = this?.getIntExtra(EXTRA_PAGE, -1)?.takeIf { it >= 0 }

private const val HEALTH_CONNECT_STORE =
    "market://details?id=com.google.android.apps.healthdata&url=healthconnect%3A%2F%2Fonboarding"

// Debug builds started with `--ez demo true` show sample data, for store screenshots.
private var demo = false

@Composable
private fun App(store: SettingsStore, openPage: MutableStateFlow<Int?>) {
    val context = LocalContext.current
    val vm: TodayViewModel = viewModel {
        TodayViewModel(
            if (demo) DemoSource else HealthReader(context.applicationContext), settings = store.flow, onReadFailed = { Log.w("fitdash", "Health Connect read failed", it) }, writeBrief = ::fetchBrief, savedBrief = BriefStore.load(context.applicationContext), onBriefWritten = { BriefStore.save(context.applicationContext, it) },
            store = if (demo) null else SnapshotCache(context.applicationContext), onCacheSaved = { FitdashWidget().updateAll(context.applicationContext) },
            journal = JournalStore.get(context.applicationContext),
            training = WorkoutStore.get(context.applicationContext),
        )
    }
    val settings by store.flow.collectAsStateWithLifecycle()
    val page by openPage.collectAsStateWithLifecycle()
    LaunchedEffect(settings.backgroundRefresh, settings.phoneOnly) { BackgroundRefresh.apply(context.applicationContext, settings.backgroundRefresh || settings.phoneOnly) }
    val reminders = settings.waterReminders || settings.moveNudge || settings.morningAlert || settings.bedtimeReminder || settings.weekRecap || settings.routineReminders
    LaunchedEffect(reminders) { Reminders.apply(context.applicationContext, reminders) }
    // Editing or answering the routine moves its next reminder.
    val routine by remember { RoutineStore.get(context) }.flow.collectAsStateWithLifecycle()
    val days by remember { JournalStore.get(context) }.flow.collectAsStateWithLifecycle()
    LaunchedEffect(routine, days, settings.routineReminders) {
        val today = LocalDate.now()
        if (settings.routineReminders) Reminders.scheduleRoutine(context.applicationContext, routineFor(routine, today), days[today])
    }
    // Widgets and notifications are about today, whatever day was open last.
    LaunchedEffect(page) { if (page != null) vm.select(LocalDate.now()) }
    val state by vm.state.collectAsStateWithLifecycle()
    val savedNight by vm.savedNight.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { Premium.connect(context) }
    val premium by Premium.active.collectAsStateWithLifecycle()
    val onSale = Premium.product.collectAsStateWithLifecycle().value != null
    var showPaywall by remember { mutableStateOf(false) }
    val askPermissions = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { vm.load() }

    // Health Connect's sheet follows the activity-recognition prompt, so the write permission is asked right after.
    val askActivity = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { askPermissions.launch(vm.permissions) }
    val setPhoneOnly: (Boolean) -> Unit = { on ->
        store.update { it.copy(phoneOnly = on) }
        if (!on) PhoneSteps.reset(context.applicationContext)
        else if (Build.VERSION.SDK_INT >= 29) askActivity.launch(Manifest.permission.ACTIVITY_RECOGNITION)
        else askPermissions.launch(vm.permissions)
    }
    val scope = rememberCoroutineScope()
    val reader = remember { HealthReader(context.applicationContext) }

    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(vm) { vm.messages.collect { snackbar.showSnackbar(it) } }
    LaunchedEffect(vm) { vm.permissionNeeded.collect { askPermissions.launch(vm.permissions) } }
    // The morning summary needs to read last night in the background; saying no there turns the summary off.
    val askBackground = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { granted ->
        if (BACKGROUND_PERMISSION !in granted) store.update { it.copy(morningAlert = false) }
        vm.load()
    }
    val background = (state as? TodayUiState.Ready)?.background
    LaunchedEffect(background, settings.morningAlert) {
        if (settings.morningAlert && background == BackgroundAccess.NOT_GRANTED) askBackground.launch(setOf(BACKGROUND_PERMISSION))
    }

    LifecycleResumeEffect(settings.phoneOnly) {
        if (settings.phoneOnly) scope.launch { vm.load(force = PhoneSteps.sample(context.applicationContext, reader)) }
        else vm.load(force = false)
        onPauseOrDispose { }
    }

    Box(Modifier.fillMaxSize()) {
        if (!settings.nameAsked) {
            NameScreen { name -> store.update { it.copy(name = name, nameAsked = true) } }
        } else if (!settings.introSeen) {
            IntroScreen(settings.theme, { look -> store.update { it.copy(theme = look) } }, { on -> store.update { it.copy(morningAlert = on) } }) { focus -> store.update { it.copy(focus = focus, introSeen = true, looksSeen = true) } }
        } else {
            when (val s = state) {
                TodayUiState.Loading -> LoadingScreen(firstRun = true, progressFlow = vm.progress)
                is TodayUiState.NeedsHealthConnect -> MessageScreen(
                    title = if (s.update) "Update Health Connect" else "Install Health Connect",
                    body = "fitdash reads your watch, ring or phone data through Health Connect.",
                    action = if (s.update) "Update" else "Install",
                    onAction = {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(HEALTH_CONNECT_STORE)).setPackage("com.android.vending"))
                    },
                )
                TodayUiState.NeedsPermission -> MessageScreen(
                    title = "Welcome to fitdash",
                    body = "Allow access in Health Connect. Your records stay on your phone.",
                    action = "Grant access",
                    onAction = { askPermissions.launch(vm.permissions) },
                )
                TodayUiState.NoData -> NoDataScreen(
                    installed = SYNC_APPS.filter { context.packageManager.getLaunchIntentForPackage(it) != null }.map { it to sourceAppName(it) },
                    onOpen = { pkg -> context.packageManager.getLaunchIntentForPackage(pkg)?.let { context.startActivity(it) } },
                    onStore = { pkg -> context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")).setPackage("com.android.vending")) },
                    onCheck = vm::load,
                    onUsePhone = { setPhoneOnly(true) },
                )
                TodayUiState.Failed -> MessageScreen(
                    title = "Couldn't read Health Connect",
                    body = "Something went wrong reading your data.",
                    action = "Retry",
                    onAction = vm::load,
                )
                is TodayUiState.Ready -> PagerScreen(
                    s, store,
                    progress = vm.progress,
                    rawSnapshot = vm.rawSnapshot,
                    brief = vm.brief,
                    // A developer key or a subscription writes the brief; otherwise the link opens the paywall while Premium is on sale.
                    onBrief = when {
                        BuildConfig.ANTHROPIC_KEY.isNotEmpty() || (premium && BuildConfig.BRIEF_URL.isNotEmpty()) -> vm::requestBrief
                        onSale -> { { showPaywall = true } }
                        else -> null
                    },
                    onRefresh = { vm.load() },
                    onSelectDate = vm::select,
                    onAddWater = vm::addWater,
                    onUndoWater = vm::undoWater,
                    onAddNutrient = vm::addNutrient,
                    onRemoveNutrient = vm::removeNutrient,
                    onSetHeight = vm::setHeight,
                    onPhoneOnly = setPhoneOnly,
                    onAddSleep = vm::addSleep,
                    onRemoveSleep = vm::removeSleep,
                    savedNight = savedNight,
                    onSaveWorkout = vm::saveWorkout,
                    onDeleteWorkout = vm::deleteWorkout,
                    onAskHistory = { askPermissions.launch(vm.permissions) },
                    onAskBackground = { askPermissions.launch(setOf(BACKGROUND_PERMISSION)) },
                    openPage = page,
                    onPageOpened = { openPage.value = null },
                    onSync = { pkg ->
                        // Open the wearable's app so it pushes to Health Connect; we read again when the user comes back.
                        val intent = context.packageManager.getLaunchIntentForPackage(pkg)
                        if (intent != null) {
                            vm.syncRequested()
                            context.startActivity(intent)
                        } else {
                            context.startActivity(HealthConnectClient.getHealthConnectManageDataIntent(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    },
                )
            }
            if (showPaywall) PaywallSheet(onDismiss = { showPaywall = false })
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 90.dp)) {
                Snackbar(it, containerColor = LocalTheme.current.bgMid, contentColor = Palette.Text)
            }
        }
    }
}
