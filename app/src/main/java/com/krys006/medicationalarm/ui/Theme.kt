@file:OptIn(ExperimentalTextApi::class)

package com.krys006.medicationalarm.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.krys006.medicationalarm.R

/** Every color in the app, once for each theme. */
data class Palette(
    val ground: Color, val card: Color, val ink: Color, val muted: Color, val line: Color, val border: Color,
    val main: Color, val onMain: Color, val soft: Color, val onSoft: Color, val off: Color,
    val hero: Color, val heroInner: Color, val heroMuted: Color, val accent: Color,
    val late: Color, val missed: Color,
    val medicines: List<Color>,
)

val LightPalette = Palette(
    ground = Color(0xFFF1F6F6), card = Color.White, ink = Color(0xFF12292B), muted = Color(0xFF4A6265),
    line = Color(0xFFE1EAEA), border = Color(0xFF7C9294),
    main = Color(0xFF00625F), onMain = Color.White, soft = Color(0xFFE3EDED), onSoft = Color(0xFF00494A), off = Color(0xFF6F8789),
    hero = Color(0xFF00494A), heroInner = Color(0xFF0B5D5E), heroMuted = Color(0xFFCBE8E7), accent = Color(0xFF8FF0E6),
    late = Color(0xFF9A5200), missed = Color(0xFFB4233A),
    medicines = listOf(0xFF00625F, 0xFFD97706, 0xFF8B5CF6, 0xFFC2255C, 0xFF2563EB, 0xFF5C6B1E).map { Color(it) },
)

val DarkPalette = Palette(
    ground = Color(0xFF0C1C1E), card = Color(0xFF182C2E), ink = Color(0xFFE6F1F0), muted = Color(0xFFA3BBBB),
    line = Color(0xFF2A4143), border = Color(0xFF7F9999),
    main = Color(0xFF8FF0E6), onMain = Color(0xFF00363A), soft = Color(0xFF29423F), onSoft = Color(0xFFE6F1F0), off = Color(0xFF7F9999),
    hero = Color(0xFF00494A), heroInner = Color(0xFF0B5D5E), heroMuted = Color(0xFFCBE8E7), accent = Color(0xFF8FF0E6),
    late = Color(0xFFFFC46B), missed = Color(0xFFFF9DA8),
    medicines = listOf(0xFF4FD1C5, 0xFFFBBF24, 0xFFB79CFF, 0xFFFF8FB3, 0xFF7FB2FF, 0xFFC5D86D).map { Color(it) },
)

val LocalPalette = staticCompositionLocalOf { LightPalette }

private fun lexend(weight: Int) =
    Font(R.font.lexend, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))

val Lexend = FontFamily(lexend(400), lexend(500), lexend(600))

@Composable
fun AppTheme(dark: Boolean, content: @Composable () -> Unit) {
    val p = if (dark) DarkPalette else LightPalette
    // Used by the date and time pickers.
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val colors = base.copy(
        primary = p.main, onPrimary = p.onMain, primaryContainer = p.soft, onPrimaryContainer = p.onSoft,
        secondaryContainer = p.soft, onSecondaryContainer = p.onSoft, tertiaryContainer = p.soft, onTertiaryContainer = p.onSoft,
        surface = p.card, onSurface = p.ink, onSurfaceVariant = p.muted, background = p.ground, onBackground = p.ink,
        surfaceContainer = p.card, surfaceContainerHigh = p.card, surfaceContainerHighest = p.soft,
        outline = p.border, outlineVariant = p.line,
    )
    val d = Typography()
    fun TextStyle.l() = copy(fontFamily = Lexend)
    val type = Typography(
        d.displayLarge.l(), d.displayMedium.l(), d.displaySmall.l(), d.headlineLarge.l(), d.headlineMedium.l(), d.headlineSmall.l(),
        d.titleLarge.l(), d.titleMedium.l(), d.titleSmall.l(), d.bodyLarge.l(), d.bodyMedium.l(), d.bodySmall.l(),
        d.labelLarge.l(), d.labelMedium.l(), d.labelSmall.l(),
    )
    CompositionLocalProvider(LocalPalette provides p) { MaterialTheme(colors, typography = type, content = content) }
}
