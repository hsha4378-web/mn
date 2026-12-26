package com.mn.p2paim.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mn.p2paim.core.LatLon
import com.mn.p2paim.device.Site
import java.util.Locale

val Bg = Color(0xFF080C12)
val Panel = Color(0xFF141B25)
val Ink = Color(0xFFF2F6FA)
val Ink2 = Color(0xFFA9B6C4)
val Accent = Color(0xFF22D3EE)
val Good = Color(0xFF4ADE80)
val Warn = Color(0xFFFBBF24)
val Bad = Color(0xFFFF7A70)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent, onPrimary = Bg, secondary = Accent, onSecondary = Bg,
            secondaryContainer = Color(0xFF123B46), onSecondaryContainer = Ink,
            background = Bg, onBackground = Ink, surface = Bg, onSurface = Ink,
            surfaceVariant = Panel, onSurfaceVariant = Ink2, surfaceContainerHighest = Panel,
            surfaceContainerHigh = Panel, surfaceContainer = Panel, surfaceContainerLow = Panel,
            outline = Color(0xFF4A5868), outlineVariant = Color(0xFF263241), error = Bad,
        ),
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Surface(Modifier.fillMaxSize(), color = Bg, contentColor = Ink) {
                Box(Modifier.safeDrawingPadding()) { content() }
            }
        }
    }
}

/** Numbers stay left-to-right inside Kurdish text. */
fun ltr(s: String) = "\u2066$s\u2069"
fun num(v: Double, digits: Int = 0) = ltr(String.format(Locale.US, "%,.${digits}f", v))
fun deg(v: Double, digits: Int = 1) = ltr(String.format(Locale.US, "%.${digits}f°", v))
fun coords(p: LatLon) = ltr(String.format(Locale.US, "%.6f, %.6f", p.lat, p.lon))
fun metres(m: Double) = if (m < 1000) "${num(m)} مەتر" else "${num(m / 1000, 2)} کم"

fun shareSite(context: Context, s: Site) {
    val text = String.format(Locale.US, "%s\nhttps://maps.google.com/?q=%.6f,%.6f", s.name, s.pos.lat, s.pos.lon)
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, "ناردنی شوێن"))
}

@Composable
fun TopBar(title: String, onBack: (() -> Unit)?, actions: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "گەڕانەوە") }
        Text(
            title, Modifier.weight(1f).padding(horizontal = 8.dp), fontSize = 20.sp, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        actions()
    }
}

@Composable
fun Note(text: String, color: Color = Ink2, modifier: Modifier = Modifier) =
    Text(text, modifier, color = color, fontSize = 14.sp, lineHeight = 22.sp)

@Composable
fun BigButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) =
    Button(onClick, modifier.heightIn(min = 52.dp), enabled = enabled, shape = RoundedCornerShape(14.dp)) {
        Text(text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }

@Composable
fun SideButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) =
    OutlinedButton(
        onClick, modifier.heightIn(min = 48.dp), shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(horizontal = 12.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Ink),
    ) { Text(text, fontSize = 15.sp) }

/** Height above the ground, changed in steps of a metre. */
@Composable
fun HeightStepper(label: String, value: Double, onChange: (Double) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontSize = 15.sp)
        FilledTonalIconButton({ onChange((value - 1).coerceAtLeast(0.0)) }) { Text("−", fontSize = 22.sp) }
        Text("${num(value)} م", Modifier.padding(horizontal = 12.dp), fontSize = 17.sp, fontWeight = FontWeight.Bold)
        FilledTonalIconButton({ onChange((value + 1).coerceAtMost(300.0)) }) { Text("+", fontSize = 22.sp) }
    }
}
