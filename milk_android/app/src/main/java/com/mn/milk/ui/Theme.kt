package com.mn.milk.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Teal = Color(0xFF0F766E)
val TealDark = Color(0xFF0B4F4A)
val TealSoft = Color(0xFFD5F0EB)
val Sun = Color(0xFFF59E0B)
val SunSoft = Color(0xFFFEF1D6)
val Moon = Color(0xFF6366F1)
val MoonSoft = Color(0xFFE6E7FD)
val Bg = Color(0xFFF3F6F5)
val Ink = Color(0xFF10201D)
val Muted = Color(0xFF5F716D)
val Danger = Color(0xFFDC2626)

val HeroBrush = Brush.linearGradient(listOf(Color(0xFF14958A), TealDark))

private val scheme = lightColorScheme(
    primary = Teal, onPrimary = Color.White,
    primaryContainer = TealSoft, onPrimaryContainer = TealDark,
    secondary = Sun, tertiary = Moon,
    background = Bg, onBackground = Ink,
    surface = Color.White, onSurface = Ink,
    surfaceVariant = Color(0xFFE6EEEC), onSurfaceVariant = Muted,
    surfaceContainer = Color.White, surfaceContainerHigh = Color.White,
    outline = Color(0xFFB9C9C5), error = Danger,
)

@Composable
fun MilkTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = scheme,
    shapes = Shapes(
        small = RoundedCornerShape(12.dp),
        medium = RoundedCornerShape(16.dp),
        large = RoundedCornerShape(24.dp),
    ),
    content = content,
)

private val avatarColors = listOf(
    Color(0xFF0F766E), Color(0xFFB45309), Color(0xFF7C3AED), Color(0xFFBE185D),
    Color(0xFF1D4ED8), Color(0xFF15803D), Color(0xFFC2410C), Color(0xFF0E7490),
)

@Composable
fun CowAvatar(id: Long?, name: String, size: Int = 42) {
    val c = if (id == null) Muted else avatarColors[(id % avatarColors.size).toInt()]
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(c.copy(alpha = .14f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(name.trim().take(1).ifEmpty { "؟" }, color = c, fontWeight = FontWeight.Bold, fontSize = (size / 2.3).sp)
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) = Text(
    text, modifier.padding(top = 8.dp, bottom = 4.dp),
    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Ink,
)

@Composable
fun AppCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val m = modifier.fillMaxWidth()
    val colors = CardDefaults.cardColors(containerColor = Color.White)
    val el = CardDefaults.cardElevation(defaultElevation = 1.dp)
    if (onClick != null) Card(onClick, m, shape = MaterialTheme.shapes.large, colors = colors, elevation = el) { Column(Modifier.padding(16.dp), content = content) }
    else Card(m, shape = MaterialTheme.shapes.large, colors = colors, elevation = el) { Column(Modifier.padding(16.dp), content = content) }
}

data class SegOption<T>(val value: T, val label: String, val icon: ImageVector? = null, val color: Color = Teal)

/** Large two/three-way switch, easy to hit with a thumb. */
@Composable
fun <T> Segmented(options: List<SegOption<T>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFFE3EBE9)).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for (o in options) {
            val on = o.value == selected
            val bg by animateColorAsState(if (on) o.color else Color.Transparent, label = "seg")
            val fg by animateColorAsState(if (on) Color.White else Muted, label = "segfg")
            Row(
                Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(12.dp)).background(bg).clickable { onSelect(o.value) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                if (o.icon != null) {
                    Icon(o.icon, null, tint = fg, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Text(o.label, color = fg, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, fontSize = 15.sp)
            }
        }
    }
}

@Composable
fun Pill(text: String, icon: ImageVector, fg: Color, bg: Color) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = fg, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text(text, color = fg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}
