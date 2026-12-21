package com.mn.milk.ui

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** All colours the screens use; one set for light and one for dark. */
data class Palette(
    val dark: Boolean,
    val bg: Color,
    val card: Color,
    val ink: Color,
    val muted: Color,
    val line: Color,
    val segBg: Color,
    val teal: Color,
    val tealSoft: Color,
    val tealInk: Color,
    val sun: Color,
    val sunSoft: Color,
    val sunInk: Color,
    val moon: Color,
    val moonSoft: Color,
    val danger: Color,
    val dangerSoft: Color,
    val good: Color,
    val hero: Brush,
)

val LightPalette = Palette(
    dark = false,
    bg = Color(0xFFF3F6F5), card = Color.White, ink = Color(0xFF10201D), muted = Color(0xFF5F716D),
    line = Color(0xFFE6EEEC), segBg = Color(0xFFE3EBE9),
    teal = Color(0xFF0F766E), tealSoft = Color(0xFFD5F0EB), tealInk = Color(0xFF0B4F4A),
    sun = Color(0xFFF59E0B), sunSoft = Color(0xFFFEF1D6), sunInk = Color(0xFFB45309),
    moon = Color(0xFF6366F1), moonSoft = Color(0xFFE6E7FD),
    danger = Color(0xFFDC2626), dangerSoft = Color(0xFFFDE4E4), good = Color(0xFF15803D),
    hero = Brush.linearGradient(listOf(Color(0xFF14958A), Color(0xFF0B4F4A))),
)

val DarkPalette = Palette(
    dark = true,
    bg = Color(0xFF0D1412), card = Color(0xFF17211E), ink = Color(0xFFE5EFEC), muted = Color(0xFF93A6A1),
    line = Color(0xFF25322E), segBg = Color(0xFF1F2B28),
    teal = Color(0xFF2BB3A3), tealSoft = Color(0xFF173F3A), tealInk = Color(0xFF8DE3D7),
    sun = Color(0xFFF5A524), sunSoft = Color(0xFF3B2D12), sunInk = Color(0xFFFBBF24),
    moon = Color(0xFF818CF8), moonSoft = Color(0xFF272A4F),
    danger = Color(0xFFF87171), dangerSoft = Color(0xFF3F1D1D), good = Color(0xFF4ADE80),
    hero = Brush.linearGradient(listOf(Color(0xFF138074), Color(0xFF0A3532))),
)

val LocalPalette = staticCompositionLocalOf { LightPalette }

val P: Palette
    @Composable @ReadOnlyComposable get() = LocalPalette.current

@Composable
fun MilkTheme(dark: Boolean, content: @Composable () -> Unit) {
    val p = if (dark) DarkPalette else LightPalette
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val scheme = base.copy(
        primary = p.teal, onPrimary = Color.White, primaryContainer = p.tealSoft, onPrimaryContainer = p.tealInk,
        secondary = p.sun, tertiary = p.moon, secondaryContainer = p.tealSoft, onSecondaryContainer = p.tealInk,
        background = p.bg, onBackground = p.ink, surface = p.card, onSurface = p.ink,
        surfaceVariant = p.segBg, onSurfaceVariant = p.muted,
        surfaceContainer = p.card, surfaceContainerHigh = p.card, surfaceContainerHighest = p.segBg,
        surfaceContainerLow = p.card, surfaceContainerLowest = p.card,
        outline = if (dark) Color(0xFF3A4A46) else Color(0xFFB9C9C5), outlineVariant = p.line, error = p.danger,
    )
    CompositionLocalProvider(LocalPalette provides p) {
        MaterialTheme(
            colorScheme = scheme,
            shapes = Shapes(small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(16.dp), large = RoundedCornerShape(24.dp)),
            content = content,
        )
    }
}
