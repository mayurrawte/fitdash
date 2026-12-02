package app.fitdash.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import app.fitdash.settings.ThemeChoice

data class ThemeTokens(
    val bgTop: Color, val bgMid: Color, val bgBottom: Color,
    val text: Color, val muted: Color, val faint: Color, val accent: Color, val onAccent: Color,
    val good: Color, val warn: Color, val bad: Color,
    val card: Color, val hairline: Color, val chip: Color, val chipStrong: Color, val navBg: Color,
    val group: Color, val groupDivider: Color,
    val orb1: Color, val orb2: Color, val orb3: Color, val glow: Color, val onOrb: Color,
    val deep: Color, val light: Color, val rem: Color, val awake: Color,
    val glowWarm: Color, val glowCool: Color, val scoreGood: Color, val scoreWarn: Color, val scoreBad: Color,
    // Tile tints in the order of Tint, with a dark ink of each for text on them.
    val tints: List<Color>, val tintInk: List<Color>,
)

// Calm: cream paper, warm ink, a clay accent. The default light look.
val LOOK = ThemeTokens(Color(0xFFF6F1E8), Color(0xFFF6F1E8), Color(0xFFF6F1E8),
    Color(0xFF2B2620), Color(0xFF6B6257), Color(0xFF6E655A), Color(0xFFA4532F), Color(0xFFFFFFFF),
    Color(0xFF3F7A5A), Color(0xFFA86A12), Color(0xFFC23B33),
    Color(0xFFFFFDF8), Color(0x142B2620), Color(0xB0FFFDF8), Color(0x1FA4532F), Color(0xD9FFFDF8),
    Color(0xD1FFFDF8), Color(0xFFEFE8DC),
    Color(0xFFF8E3CF), Color(0xFFF2B27C), Color(0xFFE9895F), Color(0x33F2B27C), Color(0xFF2B2620),
    Color(0xFF7A5CFF), Color(0xFFB79CF0), Color(0xFF58C7FF), Color(0xFFFFB86B),
    Color(0xFFFFF1DE), Color(0xFFECE4D6), Color(0xFF8DB85A), Color(0xFFE3A06F), Color(0xFFD9604F),
    tints = listOf(Color(0xFFE3ECF7), Color(0xFFF4E0E3), Color(0xFFFBE7D6), Color(0xFFECE4D6), Color(0xFFDDEAF2)),
    tintInk = listOf(Color(0xFF285A99), Color(0xFF7A3D5C), Color(0xFF7A4A24), Color(0xFF5E5236), Color(0xFF163B6B)))

// Night: near-black with a single mint accent. The dark look.
val DARK = ThemeTokens(Color(0xFF0B0D0C), Color(0xFF0B0D0C), Color(0xFF0B0D0C),
    Color(0xFFEEF2F0), Color(0xFF9AA5A0), Color(0xFF7D8783), Color(0xFF9FE3C4), Color(0xFF0B0D0C),
    Color(0xFF8FD35A), Color(0xFFF2B544), Color(0xFFF07167),
    Color(0xFF121614), Color(0x1AFFFFFF), Color(0x14FFFFFF), Color(0x339FE3C4), Color(0xE6121614),
    Color(0xD9121614), Color(0x14FFFFFF),
    Color(0xFFC8F2DE), Color(0xFF9FE3C4), Color(0xFF4FA383), Color(0x669FE3C4), Color(0xFF0B0D0C),
    Color(0xFF7A5CFF), Color(0xFFB79CF0), Color(0xFF58C7FF), Color(0xFFFFB86B),
    Color(0xFF101A16), Color(0xFF121614), Color(0xFF8FD35A), Color(0xFFF2B544), Color(0xFFF07167),
    tints = listOf(Color(0xFF141A24), Color(0xFF1C1517), Color(0xFF1C1814), Color(0xFF1A1914), Color(0xFF13241D)),
    tintInk = listOf(Color(0xFFB4C4D8), Color(0xFFB0B0B0), Color(0xFFB0B0B0), Color(0xFFB0B0B0), Color(0xFFB4DCC9)))

// Bold: white paper, navy ink and big colour blocks from the icon.
val BOLD = ThemeTokens(Color(0xFFFBFAF7), Color(0xFFFBFAF7), Color(0xFFFBFAF7),
    Color(0xFF141A33), Color(0xFF4A5070), Color(0xFF555B78), Color(0xFF2D3A6B), Color(0xFFFBFAF7),
    Color(0xFF2F7A55), Color(0xFFA65F12), Color(0xFFC23B33),
    Color(0xFFFFFFFF), Color(0x14141A33), Color(0xFFECE9E2), Color(0x1F2D3A6B), Color(0xF2ECE9E2),
    Color(0xFFFFFFFF), Color(0xFFECE9E2),
    Color(0xFFBFD4FF), Color(0xFFF2B27C), Color(0xFF2D3A6B), Color(0x33F2B27C), Color(0xFF141A33),
    Color(0xFF7A5CFF), Color(0xFFB79CF0), Color(0xFF58C7FF), Color(0xFFFFB86B),
    Color(0xFFFFE9D2), Color(0xFFDCE6FF), Color(0xFF8DB85A), Color(0xFFE3A06F), Color(0xFFD9604F),
    tints = listOf(Color(0xFFBFD4FF), Color(0xFFF6C9D6), Color(0xFFF2B27C), Color(0xFFECE9E2), Color(0xFFC7ECD9)),
    tintInk = listOf(Color(0xFF1B2E66), Color(0xFF6B2140), Color(0xFF5C3110), Color(0xFF3F3A2E), Color(0xFF1F5A3F)))

fun resolveDark(choice: ThemeChoice, systemDark: Boolean) = when (choice) {
    ThemeChoice.SYSTEM -> systemDark
    ThemeChoice.LIGHT, ThemeChoice.BOLD -> false
    ThemeChoice.DARK -> true
}

fun themeTokens(choice: ThemeChoice, systemDark: Boolean) = when {
    choice == ThemeChoice.BOLD -> BOLD
    resolveDark(choice, systemDark) -> DARK
    else -> LOOK
}

val LocalTheme = staticCompositionLocalOf { LOOK }

enum class Tint { SKY, ROSE, PEACH, SAND, WATER }
