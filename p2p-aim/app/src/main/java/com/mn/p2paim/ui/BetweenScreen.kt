package com.mn.p2paim.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mn.p2paim.core.Geo
import com.mn.p2paim.device.Barometer
import com.mn.p2paim.device.Site

/** Two places, one after the other: from the map, from the saved ones, or the phone's own. */
@Composable
fun BetweenScreen(app: AppState, args: Screen.Between) {
    val second = args.first != null || args.firstIsHere
    val firstPos = if (args.firstIsHere) app.location.fix?.pos else args.first?.pos
    fun chosen(s: Site?) {
        app.screen = when {
            !second -> Screen.Between(s, s == null)
            s != null -> Screen.Target(s, args.first, tab = 2)
            // The phone's own place always is the starting end.
            else -> Screen.Target(args.first!!, null, tab = 2)
        }
    }
    val pins = app.store.sites.filter { it.id != args.first?.id }.map { Pin(it.name, it.pos, 0xFFA9B6C4.toInt()) } +
        listOfNotNull(firstPos?.let { Pin("پۆینتی یەکەم", it, 0xFF22D3EE.toInt()) })
    PickOnMap(
        if (second) "پۆینتی دووەم" else "پۆینتی یەکەم", pins,
        firstPos ?: app.location.fix?.pos ?: app.store.sites.firstOrNull()?.pos,
        { app.screen = if (second) Screen.Between() else Screen.Home },
        extra = { at ->
            ground(app.terrain, at)?.let { Note("بەرزی لە ئاستی دەریاوە ${num(it)} مەتر", Good) }
            if (firstPos != null) Note("دووری لە پۆینتی یەکەم ${metres(Geo.distance(firstPos, at))}")
        },
        top = {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
                if (app.location.fix != null && !args.firstIsHere) FilterChip(false, { chosen(null) }, { Text("شوێنی من (GPS)") })
                for (s in app.store.sites) if (s.id != args.first?.id) FilterChip(false, { chosen(s) }, { Text(s.name) })
            }
        },
    ) { p ->
        if (firstPos == null || Geo.distance(firstPos, p) > 20)
            chosen(Site(name = if (second) "پۆینتی دووەم" else "پۆینتی یەکەم", pos = p))
    }
}

/** Measures the antenna's height by carrying the phone up. Shows nothing on phones without the sensor. */
@Composable
fun BarometerButton(barometer: Barometer, onHeight: (Double) -> Unit) {
    if (!barometer.available) return
    var open by remember { mutableStateOf(false) }
    SideButton("بەرزی بە مۆبایل بپێوە", { open = true }, Modifier.fillMaxWidth())
    if (!open) return
    DisposableEffect(Unit) {
        barometer.start()
        onDispose { barometer.stop() }
    }
    var start by remember { mutableStateOf<Double?>(null) }
    val now = barometer.pressure
    val from = start
    val climbed = if (from != null && now != null) Barometer.climb(from, now).coerceAtLeast(0.0) else null
    AlertDialog(
        onDismissRequest = {},
        title = { Text("پێوانی بەرزی") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (climbed == null) Note("مۆبایلەکە لەسەر زەوی دابنێ، چەند چرکەیەک بوەستە، پاشان «لەسەر زەویم» دابگرە.")
                else {
                    Note("ئێستا بچۆ سەرەوە بۆ لای ئەنتێناکە، و دوگمەکە دابگرە. خێرا بیکە، چونکە فشاری هەوا بە کات دەگۆڕێت.")
                    Text("${num(climbed, 1)} مەتر", style = MaterialTheme.typography.headlineMedium)
                    Note("وردی نزیکەی یەک مەتر")
                }
            }
        },
        confirmButton = {
            if (climbed == null) TextButton({ start = now }, enabled = now != null) { Text("لەسەر زەویم") }
            else TextButton({ onHeight(Math.round(climbed).toDouble()); open = false }) { Text("لای ئەنتێنام") }
        },
        dismissButton = { TextButton({ open = false }) { Text("داخستن") } },
    )
}
