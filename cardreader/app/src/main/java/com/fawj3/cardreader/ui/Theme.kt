package com.fawj3.cardreader.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

object C {
    val bg = Color(0xFF0A0F16)
    val surface = Color(0xFF111923)
    val surface2 = Color(0xFF17212D)
    val accent = Color(0xFF22D3EE)
    val ok = Color(0xFF34D399)
    val warn = Color(0xFFFBBF24)
    val err = Color(0xFFF87171)
    val text = Color(0xFFE5EDF5)
    val dim = Color(0xFF8BA0B5)
}

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val scheme = darkColorScheme(
        primary = C.accent, onPrimary = Color(0xFF00222A), secondary = C.accent,
        background = C.bg, onBackground = C.text, surface = C.surface, onSurface = C.text,
        surfaceVariant = C.surface2, onSurfaceVariant = C.dim, error = C.err,
        surfaceContainer = C.surface, surfaceContainerHigh = C.surface2, surfaceContainerHighest = C.surface2,
        surfaceContainerLow = C.surface, outline = Color(0xFF2B3A4A),
    )
    // the whole UI is Kurdish (RTL) whatever the phone language is
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
