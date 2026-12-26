package com.mn.p2paim.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mn.p2paim.core.*
import com.mn.p2paim.device.Site
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun ProfileTab(app: AppState, link: Link, from: Site?) {
    var raw by remember { mutableStateOf<DoubleArray?>(null) }
    var failed by remember { mutableStateOf(false) }
    var freq by remember { mutableDoubleStateOf(5.8) }
    val a = LatLon(Math.round(link.from.lat * 1e4) / 1e4, Math.round(link.from.lon * 1e4) / 1e4)
    LaunchedEffect(a, link.to.pos) {
        while (true) {
            app.terrain.along(a, link.to.pos, 200)?.let { raw = it; failed = false; return@LaunchedEffect }
            failed = true
            delay(15_000)
        }
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val g = raw
        if (g == null) {
            Note(
                if (failed) "داتای بەرزیی زەوی دانەبەزی. ئینتەرنێت پێویستە؛ پاش یەک جار دابەزاندن لە مۆبایلەکەدا دەمێنێتەوە."
                else "بەرزیی زەوی دادەبەزێت…", if (failed) Warn else Ink2,
            )
            return@Column
        }
        val p = remember(g, link.fromHeight, link.to.height, freq, link.look.distance) {
            Profile(g, link.look.distance, link.fromHeight, link.to.height, freq)
        }
        val (title, color) = when (p.verdict) {
            Verdict.CLEAR -> "✓ ڕێگاکە کراوەیە" to Good
            Verdict.FRESNEL -> "! زەوی زۆر نزیکە لە هێڵەکە" to Warn
            Verdict.BLOCKED -> "✕ گرد یان شاخ ڕێگاکەی گرتووە" to Bad
        }
        Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = color)
        when (p.verdict) {
            Verdict.CLEAR -> Note("نزیکترین شوێن ${metres(p.worstDistance)} لە «${link.fromName}»ـەوە، ${num(p.clearance)} مەتر لە ژێر هێڵەکەوە.")
            else -> Note("کێشەکە ${metres(p.worstDistance)} لە «${link.fromName}»ـەوەیە. لەوێ هێڵەکە پێویستە ${num(p.lift)} مەتر بەرزتر بێت بۆ سیگناڵی تەواو.")
        }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) { Chart(p, link, color) }

        HeightStepper("بەرزیی ئەنتێنا، ${link.fromName}", link.fromHeight) {
            if (from != null) app.store.save(from.copy(height = it)) else app.changeHereHeight(it)
        }
        HeightStepper("بەرزیی ئەنتێنا، ${link.to.name}", link.to.height) { app.store.save(link.to.copy(height = it)) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (f in listOf(2.4, 5.8, 24.0, 60.0))
                FilterChip(freq == f, { freq = f }, { Text(ltr(if (f % 1 == 0.0) "${f.toInt()} GHz" else "$f GHz")) })
        }
        Note("ئەمە تەنها بەرزیی زەوییە. دار و باڵەخانە حیساب نەکراون، بۆیە بە چاو یان بە کامێرا دڵنیا ببەرەوە.")
    }
}

/** Ground, link line and the zone the signal needs. Touch it to read the values at one place. */
@Composable
private fun Chart(p: Profile, link: Link, status: Color) {
    var touch by remember(p.ground.size) { mutableStateOf<Int?>(null) }
    val n = p.ground.size
    val top = maxOf(p.ground.max(), p.startH, p.endH, (0 until n).maxOf { p.line(it) + p.fresnel(it) })
    val low = p.ground.min()
    val span = (top - low).coerceAtLeast(20.0)
    Column {
        Canvas(
            Modifier.fillMaxWidth().height(220.dp)
                .pointerInput(n) { detectTapGestures { touch = (it.x / size.width * (n - 1)).roundToInt().coerceIn(0, n - 1) } }
                .pointerInput(n) {
                    detectHorizontalDragGestures { c, _ -> touch = (c.position.x / size.width * (n - 1)).roundToInt().coerceIn(0, n - 1) }
                },
        ) {
            fun x(i: Int) = size.width * i / (n - 1)
            fun y(h: Double) = (size.height * (0.95 - 0.9 * (h - low) / span)).toFloat()
            val zone = Path().apply {
                moveTo(x(0), y(p.line(0)))
                for (i in 1 until n) lineTo(x(i), y(p.line(i) + p.fresnel(i)))
                for (i in n - 1 downTo 0) lineTo(x(i), y(p.line(i) - p.fresnel(i)))
                close()
            }
            drawPath(zone, Accent.copy(alpha = 0.18f))
            val earth = Path().apply {
                moveTo(0f, size.height)
                for (i in 0 until n) lineTo(x(i), y(p.ground[i]))
                lineTo(size.width, size.height); close()
            }
            drawPath(earth, Color(0xFF5B6B7C))
            drawLine(Accent, Offset(x(0), y(p.startH)), Offset(x(n - 1), y(p.endH)), 2.dp.toPx())
            for ((i, h) in listOf(0 to p.startH, n - 1 to p.endH)) {
                drawLine(Ink, Offset(x(i), y(p.ground[i])), Offset(x(i), y(h)), 4.dp.toPx())
            }
            if (p.verdict != Verdict.CLEAR) {
                val at = Offset(x(p.worst), y(p.ground[p.worst]))
                drawCircle(Bg, 8.dp.toPx(), at)
                drawCircle(status, 6.dp.toPx(), at)
            }
            touch?.let { drawLine(Ink, Offset(x(it), 0f), Offset(x(it), size.height), 1.dp.toPx()) }
            drawLine(Color(0xFF4A5868), Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx(), alpha = 0.6f)
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.SpaceBetween) {
            Note(link.fromName); Note(link.to.name)
        }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            val i = touch
            Note(
                if (i == null) "هێڵی شین: ڕێگای سیگناڵ. ناوچەی کاڵ: ئەو بۆشاییەی سیگناڵ پێویستیەتی. دەست لێبدە بۆ ژمارەکان."
                else "${metres(p.distance * i / (n - 1))}: زەوی ${num(p.ground[i])} مەتر، هێڵ ${num(p.line(i))} مەتر، بۆشایی ${num(p.line(i) - p.ground[i])} مەتر",
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
