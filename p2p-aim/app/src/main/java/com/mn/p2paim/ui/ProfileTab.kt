package com.mn.p2paim.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import kotlinx.coroutines.delay
import kotlin.math.abs

/** What is known so far about the ground and buildings between two places. */
class Way(val result: Analysis?, val groundFailed: Boolean, val buildingsLoading: Boolean, val buildingsFailed: Boolean)

@Composable
fun rememberWay(app: AppState, link: Link?, freq: Double): Way {
    val a = link?.let { LatLon(Math.round(it.from.lat * 1e4) / 1e4, Math.round(it.from.lon * 1e4) / 1e4) }
    val b = link?.to?.pos
    var raw by remember(a, b) { mutableStateOf<DoubleArray?>(null) }
    var groundFailed by remember(a, b) { mutableStateOf(false) }
    var mapped by remember(a, b) { mutableStateOf<List<Building>?>(null) }
    var buildingsFailed by remember(a, b) { mutableStateOf(false) }
    if (a != null && b != null) {
        LaunchedEffect(a, b) {
            while (true) {
                app.terrain.along(a, b, SAMPLES)?.let { raw = it; return@LaunchedEffect }
                groundFailed = true
                delay(15_000)
            }
        }
        LaunchedEffect(a, b) {
            delay(1000) // the first position fixes still move
            while (true) {
                app.buildings.along(a, b)?.let { mapped = it; return@LaunchedEffect }
                buildingsFailed = true
                delay(60_000)
            }
        }
    }
    val g = raw
    val byHand = app.store.buildings.toList()
    val result = remember(g, mapped, byHand, link?.fromHeight, link?.to?.height, freq) {
        if (g == null || a == null || b == null) null
        else Analysis(a, b, Profile(g, Geo.distance(a, b), link.fromHeight, link.to.height, freq), mapped.orEmpty() + byHand)
    }
    return Way(result, groundFailed, mapped == null && !buildingsFailed, mapped == null && buildingsFailed)
}

private const val SAMPLES = 300

@Composable
fun ProfileTab(
    app: AppState, link: Link, way: Way, freq: Double, onFreq: (Double) -> Unit,
    onFromHeight: (Double) -> Unit, onToHeight: (Double) -> Unit,
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val r = way.result
        if (r == null) {
            Note(
                if (way.groundFailed) "داتای بەرزیی زەوی دانەبەزی. ئینتەرنێت پێویستە؛ پاش یەک جار دابەزاندن لە مۆبایلەکەدا دەمێنێتەوە."
                else "بەرزیی زەوی دادەبەزێت…", if (way.groundFailed) Warn else Ink2,
            )
            return@Column
        }
        Summary(r, way, link)
        var touch by remember(r.from, r.to) { mutableStateOf<Double?>(null) }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) { Chart(r, link, touch) { touch = it } }
        Touched(app, r, touch)
        Altitudes(link)

        HeightStepper("بەرزیی ئەنتێنا، ${link.fromName}", link.fromHeight, onFromHeight)
        HeightStepper("بەرزیی ئەنتێنا، ${link.to.name}", link.to.height, onToHeight)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (f in listOf(2.4, 5.8, 24.0, 60.0))
                FilterChip(freq == f, { onFreq(f) }, { Text(ltr(if (f % 1 == 0.0) "${f.toInt()} GHz" else "$f GHz")) })
        }
        Note("باڵەخانەکان لە OpenStreetMap ـەوەن و زۆریان لەوێ تۆمار نەکراون. دار حیساب نەکراوە. پێش دامەزراندن بە چاو دڵنیا ببەرەوە.")
    }
}

private fun colorOf(v: Verdict) = when (v) {
    Verdict.CLEAR -> Good
    Verdict.FRESNEL -> Warn
    Verdict.BLOCKED -> Bad
}

@Composable
private fun Summary(r: Analysis, way: Way, link: Link) {
    val p = r.profile
    fun from(d: Double) = "${metres(d)} لە «${link.fromName}»ـەوە"
    val ground = when (p.verdict) {
        Verdict.CLEAR -> "✓ هیچ شاخ یان گردێک لە نێوانیاندا نییە"
        Verdict.FRESNEL -> "! زەوی زۆر نزیکە لە هێڵەکە"
        Verdict.BLOCKED -> "✕ شاخ یان گرد لە نێوانیاندایە"
    }
    Text(ground, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = colorOf(p.verdict))
    if (p.verdict == Verdict.CLEAR) Note("نزیکترین شوێنی زەوی ${from(p.worstDistance)}، ${num(p.clearance)} مەتر لە ژێر هێڵەکەوە.")
    else Note("کێشەکە ${from(p.worstDistance)}. لەوێ هێڵەکە پێویستە ${num(p.lift)} مەتر بەرزتر بێت.")

    val worst = r.inTheWay.firstOrNull()
    val anyMapped = r.crossings.any { !it.building.byHand }
    val (text, color) = when {
        worst != null && worst.verdict == Verdict.BLOCKED -> "✕ باڵەخانەیەک لە نێوانیاندایە" to Bad
        worst != null -> "! باڵەخانەیەک زۆر نزیکە لە هێڵەکە" to Warn
        way.buildingsLoading -> "باڵەخانەکان دەپشکنرێن…" to Ink2
        way.buildingsFailed -> "! باڵەخانەکان نەپشکنران (ئینتەرنێت پێویستە)" to Warn
        p.verdict != Verdict.BLOCKED && r.low.isNotEmpty() -> "! باڵەخانە: پێویستە خۆت بیپشکنیت" to Warn
        r.low.isEmpty() -> "✓ هێڵەکە لە باڵەخانەی سێ نهۆمی بەرزترە" to Good
        else -> "باڵەخانەیەکی بەرزی تۆمارکراو نییە" to Ink2
    }
    Text(text, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = color)
    for (c in r.inTheWay.take(3)) {
        val name = c.building.name?.let { "«$it»، " } ?: ""
        Note("$name${num(c.building.height!!)} مەتر بەرزە، ${from(c.distance)}. هێڵەکە پێویستە ${num(c.missing)} مەتر بەرزتر بێت.")
    }
    if (r.unsure.isNotEmpty()) Note(
        "${num(r.unsure.size.toDouble())} باڵەخانە لەژێر بەشە نزمەکانی هێڵەکەن و بەرزییان نەزانراوە. یەکەمیان ${from(r.unsure.first().distance)}.", Warn,
    )
    if (p.verdict != Verdict.BLOCKED && r.low.isNotEmpty()) {
        val parts = r.low.sortedByDescending { it.endInclusive - it.start }.take(3).sortedBy { it.start }
            .joinToString("، ") { "${metres(it.start)} تا ${metres(it.endInclusive)}" }
        Note("بەشە نزمەکان (لە «${link.fromName}»ـەوە): $parts. لەوێ باڵەخانەیەکی سێ نهۆمی دەتوانێت بیگرێت؛ لە نەخشەدا بە زەرد دیارن.")
    }
    if (!way.buildingsLoading && !way.buildingsFailed && !anyMapped)
        Note("لەسەر ئەم هێڵە هیچ باڵەخانەیەک لە نەخشەی گشتیدا تۆمار نەکراوە، ئەمە مانای ئەوە نییە کە نییە.")
}

@Composable
private fun Altitudes(link: Link) {
    val a = link.fromGround ?: return
    val b = link.toGround ?: return
    Text("بەرزی لە ئاستی دەریاوە", fontWeight = FontWeight.Bold, fontSize = 17.sp)
    Note("${link.fromName}: ${num(a)} مەتر\n${link.to.name}: ${num(b)} مەتر", Ink)
    val d = b - a
    Note(if (abs(d) < 1) "هەردووکیان لە یەک ئاستدان" else "${link.to.name} ${num(abs(d))} مەتر ${if (d > 0) "بەرزترە" else "نزمترە"}")
}

/** Values at the touched place, and a building there entered by hand. */
@Composable
private fun Touched(app: AppState, r: Analysis, touch: Double?) {
    if (touch == null) {
        Note("هێڵی شین: ڕێگای سیگناڵ. ناوچەی کاڵ: ئەو بۆشاییەی سیگناڵ پێویستیەتی. دەست لە وێنەکە بدە بۆ بینینی بەرزییەکان یان زیادکردنی باڵەخانە.")
        return
    }
    val p = r.profile
    // The profile raises the ground by the earth's bulge; people expect the real altitude.
    val bulge = touch * (p.distance - touch) / (2 * Geo.K * Geo.EARTH_R)
    Note("لە ${metres(touch)}: زەوی ${num(p.groundAt(touch) - bulge)} مەتر، هێڵەکە ${num(p.lineAt(touch) - p.groundAt(touch))} مەتر لە سەرووی زەوییەوە", Ink)
    val near = r.crossings.filter { it.building.byHand }.minByOrNull { abs(it.distance - touch) }
        ?.takeIf { abs(it.distance - touch) < p.distance / 60 }
    HeightStepper("باڵەخانەیەک لێرە هەیە؟ بەرزی", near?.building?.height ?: 0.0) { app.store.setBuilding(near?.building, r.at(touch), it) }
}

/** Ground, buildings of known height, the link and the zone the signal needs. Touch it to read one place. */
@Composable
private fun Chart(r: Analysis, link: Link, touch: Double?, onTouch: (Double) -> Unit) {
    val p = r.profile
    val n = p.ground.size
    val known = r.crossings.filter { it.building.height != null }
    val top = maxOf(
        (0 until n).maxOf { maxOf(p.ground[it], p.line(it) + p.fresnel(it)) },
        known.maxOfOrNull { p.groundAt(it.distance) + it.building.height!! } ?: -1e4,
    )
    val low = p.ground.min()
    val span = (top - low).coerceAtLeast(20.0)
    val touched by rememberUpdatedState(onTouch)
    Column {
        Canvas(
            Modifier.fillMaxWidth().height(220.dp)
                .pointerInput(p.distance) { detectTapGestures { touched((it.x / size.width).coerceIn(0f, 1f) * p.distance) } }
                .pointerInput(p.distance) {
                    detectHorizontalDragGestures { c, _ -> touched((c.position.x / size.width).coerceIn(0f, 1f) * p.distance) }
                },
        ) {
            fun x(i: Int) = size.width * i / (n - 1)
            fun x(d: Double) = (size.width * d / p.distance).toFloat()
            fun y(h: Double) = (size.height * (0.95 - 0.9 * (h - low) / span)).toFloat()
            val zone = Path().apply {
                moveTo(x(0), y(p.line(0)))
                for (i in 1 until n) lineTo(x(i), y(p.line(i) + p.fresnel(i)))
                for (i in n - 1 downTo 0) lineTo(x(i), y(p.line(i) - p.fresnel(i)))
                close()
            }
            drawPath(zone, Accent.copy(alpha = 0.18f))
            for (c in known) {
                val g = p.groundAt(c.distance)
                val color = when (c.verdict) { Verdict.CLEAR, null -> Ink2; else -> colorOf(c.verdict) }
                drawLine(color, Offset(x(c.distance), y(g)), Offset(x(c.distance), y(g + c.building.height!!)), 5.dp.toPx())
            }
            val earth = Path().apply {
                moveTo(0f, size.height)
                for (i in 0 until n) lineTo(x(i), y(p.ground[i]))
                lineTo(size.width, size.height); close()
            }
            drawPath(earth, Color(0xFF5B6B7C))
            drawLine(Accent, Offset(x(0), y(p.startH)), Offset(x(n - 1), y(p.endH)), 2.dp.toPx())
            for ((i, h) in listOf(0 to p.startH, n - 1 to p.endH))
                drawLine(Ink, Offset(x(i), y(p.ground[i])), Offset(x(i), y(h)), 4.dp.toPx())
            if (p.verdict != Verdict.CLEAR) {
                val at = Offset(x(p.worst), y(p.ground[p.worst]))
                drawCircle(Bg, 8.dp.toPx(), at)
                drawCircle(colorOf(p.verdict), 6.dp.toPx(), at)
            }
            touch?.let { drawLine(Ink, Offset(x(it), 0f), Offset(x(it), size.height), 1.dp.toPx()) }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.SpaceBetween) {
            Note(link.fromName); Note(link.to.name)
        }
    }
}
