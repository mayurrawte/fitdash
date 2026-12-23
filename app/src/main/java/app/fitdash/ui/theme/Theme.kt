package app.fitdash.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.fitdash.R

object Palette {
    val Background: Color @Composable @ReadOnlyComposable get() = LocalTheme.current.bgBottom
    val Card: Color @Composable @ReadOnlyComposable get() = LocalTheme.current.card
    val Divider: Color @Composable @ReadOnlyComposable get() = LocalTheme.current.hairline
    val Text: Color @Composable @ReadOnlyComposable get() = LocalTheme.current.text
    val Muted: Color @Composable @ReadOnlyComposable get() = LocalTheme.current.muted
    val Faint: Color @Composable @ReadOnlyComposable get() = LocalTheme.current.faint
    val Calibrating: Color @Composable @ReadOnlyComposable get() = LocalTheme.current.faint
    val Green: Color @Composable @ReadOnlyComposable get() = LocalTheme.current.good
    val Hrv: Color @Composable @ReadOnlyComposable get() = LocalTheme.current.accent
    val Awake: Color @Composable @ReadOnlyComposable get() = LocalTheme.current.awake
    val Rem: Color @Composable @ReadOnlyComposable get() = LocalTheme.current.rem
    val Light: Color @Composable @ReadOnlyComposable get() = LocalTheme.current.light
    val Deep: Color @Composable @ReadOnlyComposable get() = LocalTheme.current.deep
    val Amber: Color @Composable @ReadOnlyComposable get() = LocalTheme.current.warn
    val Glass: Color @Composable @ReadOnlyComposable get() = LocalTheme.current.navBg
    val Accent: Color @Composable @ReadOnlyComposable get() = LocalTheme.current.accent
    val OnAccent: Color @Composable @ReadOnlyComposable get() = LocalTheme.current.onAccent
    val Good: Color @Composable @ReadOnlyComposable get() = LocalTheme.current.good
    val Warn: Color @Composable @ReadOnlyComposable get() = LocalTheme.current.warn
    val Bad: Color @Composable @ReadOnlyComposable get() = LocalTheme.current.bad
    val Chip: Color @Composable @ReadOnlyComposable get() = LocalTheme.current.chip
    val ChipStrong: Color @Composable @ReadOnlyComposable get() = LocalTheme.current.chipStrong
    val Group: Color @Composable @ReadOnlyComposable get() = LocalTheme.current.group
    val GroupDivider: Color @Composable @ReadOnlyComposable get() = LocalTheme.current.groupDivider
    val OnOrb: Color @Composable @ReadOnlyComposable get() = LocalTheme.current.onOrb
    val Sun = Color(0xFFFFD36E)
}

@OptIn(ExperimentalTextApi::class)
val Nunito = FontFamily(
    Font(R.font.nunito_sans, FontWeight.Light, variationSettings = FontVariation.Settings(FontVariation.weight(300))),
    Font(R.font.nunito_sans, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
    Font(R.font.nunito_sans, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
    Font(R.font.nunito_sans, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
)

@OptIn(ExperimentalTextApi::class)
val GeistMono = FontFamily(
    Font(R.font.geist_mono, FontWeight.Light, variationSettings = FontVariation.Settings(FontVariation.weight(300))),
    Font(R.font.geist_mono, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
)

@OptIn(ExperimentalTextApi::class)
val Fraunces = FontFamily(
    Font(R.font.fraunces, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400), FontVariation.Setting("opsz", 48f))),
    Font(R.font.fraunces, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500), FontVariation.Setting("opsz", 48f))),
)

@OptIn(ExperimentalTextApi::class)
val SpaceGrotesk = FontFamily(
    Font(R.font.space_grotesk, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
    Font(R.font.space_grotesk, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
    Font(R.font.space_grotesk, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
    Font(R.font.space_grotesk, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
)

// Each look has its own voice: a serif for Calm, mono numbers for Night, a heavy grotesk for Bold.
data class LookFonts(val display: FontFamily, val numbers: FontFamily, val text: FontFamily, val displayWeight: FontWeight, val numberTracking: Float)

val CALM_FONTS = LookFonts(Fraunces, Fraunces, Nunito, FontWeight.Normal, -0.02f)
val NIGHT_FONTS = LookFonts(Nunito, GeistMono, Nunito, FontWeight.Light, -0.06f)
val BOLD_FONTS = LookFonts(SpaceGrotesk, SpaceGrotesk, SpaceGrotesk, FontWeight.Bold, -0.03f)

val LocalFonts = staticCompositionLocalOf { CALM_FONTS }

// Small labels are written in sentence case and lowercase.
private val ACRONYMS = setOf("HRV", "HR", "BMI", "AI", "REM", "SPO2", "SPO₂", "AM", "PM", "L")

private fun restoreAcronyms(s: String): String =
    s.split(" ").joinToString(" ") { w -> if (w.trim('.', ',', '·', ':').uppercase() in ACRONYMS) w.uppercase().replace("SPO", "SpO") else w }

// A title: "Resting HR", "Sleep · 7 nights".
@Composable
@ReadOnlyComposable
fun labelCase(s: String): String =
    restoreAcronyms(s.lowercase().replaceFirstChar { it.uppercase() })

// A note or unit: "of 9,000", "4h 55m", "bpm".
@Composable
@ReadOnlyComposable
fun noteCase(s: String): String = restoreAcronyms(s.lowercase())

object Type {
    private val tracking = 0.01.em
    private val f: LookFonts @Composable @ReadOnlyComposable get() = LocalFonts.current

    val hero: TextStyle @Composable @ReadOnlyComposable get() =
        TextStyle(fontFamily = f.numbers, fontSize = 64.sp, fontWeight = f.displayWeight, letterSpacing = f.numberTracking.em)
    val title: TextStyle @Composable @ReadOnlyComposable get() =
        TextStyle(fontFamily = f.display, fontSize = 30.sp, fontWeight = f.displayWeight, letterSpacing = (-0.02).em, fontFeatureSettings = "tnum")
    val value: TextStyle @Composable @ReadOnlyComposable get() =
        TextStyle(fontFamily = f.display, fontSize = 26.sp, fontWeight = f.displayWeight, letterSpacing = (-0.02).em, fontFeatureSettings = "tnum")
    val tile: TextStyle @Composable @ReadOnlyComposable get() =
        TextStyle(fontFamily = f.numbers, fontSize = 24.sp, fontWeight = f.displayWeight, letterSpacing = f.numberTracking.em)
    val body: TextStyle @Composable @ReadOnlyComposable get() =
        TextStyle(fontFamily = f.text, fontSize = 14.sp, fontWeight = FontWeight.Normal, lineHeight = 21.sp)
    val small: TextStyle @Composable @ReadOnlyComposable get() =
        TextStyle(fontFamily = f.text, fontSize = 12.sp, fontWeight = FontWeight.Normal)
    // 11 sp is the floor for labels: anything smaller is unreadable on a phone at 1.0x.
    val label: TextStyle @Composable @ReadOnlyComposable get() =
        TextStyle(fontFamily = f.text, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = tracking)
    val tiny: TextStyle @Composable @ReadOnlyComposable get() =
        TextStyle(fontFamily = f.text, fontSize = 11.sp, fontWeight = FontWeight.Normal, letterSpacing = tracking)
    val unit: TextStyle @Composable @ReadOnlyComposable get() =
        TextStyle(fontFamily = f.text, fontSize = 14.sp, fontWeight = FontWeight.Normal, letterSpacing = tracking)
    val status: TextStyle @Composable @ReadOnlyComposable get() =
        TextStyle(fontFamily = f.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = tracking)
    val secondary: TextStyle @Composable @ReadOnlyComposable get() =
        TextStyle(fontFamily = f.text, fontSize = 12.sp, fontWeight = FontWeight.Normal)
}

object Space {
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
}

@Composable
fun FitdashTheme(dark: Boolean = false, tokens: ThemeTokens = if (dark) DARK else LOOK, content: @Composable () -> Unit) {
    val t = tokens
    val scheme = if (dark) darkColorScheme(primary = t.accent, background = t.bgBottom, surface = t.card, onBackground = t.text, onSurface = t.text)
    else lightColorScheme(primary = t.accent, background = t.bgBottom, surface = t.card, onBackground = t.text, onSurface = t.text)
    val fonts = when {
        t === BOLD -> BOLD_FONTS
        t === DARK -> NIGHT_FONTS
        else -> CALM_FONTS
    }
    CompositionLocalProvider(LocalTheme provides t, LocalFonts provides fonts) {
        val base = Typography()
        val typography = base.copy(
            bodyLarge = base.bodyLarge.copy(fontFamily = fonts.text),
            bodyMedium = base.bodyMedium.copy(fontFamily = fonts.text),
            labelLarge = base.labelLarge.copy(fontFamily = fonts.text),
        )
        MaterialTheme(colorScheme = scheme, typography = typography, content = content)
    }
}

@Composable
fun ThemedBackground(modifier: Modifier = Modifier) {
    val t = LocalTheme.current
    Canvas(modifier.fillMaxSize()) {
        drawRect(Brush.verticalGradient(listOf(t.bgTop, t.bgMid, t.bgBottom)))
        val yellowR = 150.dp.toPx()
        val yellowC = Offset(size.width, 0f)
        val yellow = t.glowWarm
        drawCircle(Brush.radialGradient(listOf(yellow, yellow.copy(alpha = 0f)), center = yellowC, radius = yellowR), radius = yellowR, center = yellowC)
        val lilacR = 160.dp.toPx()
        val lilacC = Offset(0f, size.height * 0.35f)
        val lilac = t.glowCool
        drawCircle(Brush.radialGradient(listOf(lilac.copy(alpha = 0.6f), lilac.copy(alpha = 0f)), center = lilacC, radius = lilacR), radius = lilacR, center = lilacC)
    }
}

// Accessibility: when on, draw-in, count-up and reveal animations finish immediately and the orb holds still.
val LocalReduceMotion = staticCompositionLocalOf { false }

// Inside a tinted tile the muted and faint text take the tile's own ink, so every child reads on the pastel without knowing about it.
@Composable
fun TintScope(tint: Tint?, content: @Composable () -> Unit) {
    val t = LocalTheme.current
    if (tint == null) return content()
    val ink = t.tintInk[tint.ordinal]
    // Status colours are tuned for the plain card; on a light tint they need to be darker to stay readable.
    val deepen = if (t.bgBottom.luminance() > 0.5f) 0.28f else 0f
    CompositionLocalProvider(LocalTheme provides t.copy(card = t.tints[tint.ordinal], good = lerp(t.good, Color.Black, deepen), warn = lerp(t.warn, Color.Black, deepen), bad = lerp(t.bad, Color.Black, deepen), muted = ink, faint = ink, hairline = t.text.copy(alpha = 0.12f)), content = content)
}
