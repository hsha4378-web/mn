package com.mn.p2paim.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Paint
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.mn.p2paim.core.*
import kotlinx.coroutines.delay
import kotlin.math.*

/** Something in a known direction that the compass is checked against. */
private class Reference(val label: String, val hint: String, val look: () -> Look)

private const val ON_TARGET = 1.0

@Composable
fun AimTab(app: AppState, link: Link, way: Analysis?, askPermissions: () -> Unit) {
    val sensor = app.orientation
    var reference by remember { mutableStateOf<Reference?>(null) }
    var choosing by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    var onDish by remember { mutableStateOf(false) }
    var sound by remember { mutableStateOf(false) }
    var zoom by remember { mutableFloatStateOf(1f) }

    if (!sensor.available) {
        Note("ئەم مۆبایلە هەستەوەری قیبلەنمای نییە، بۆیە کامێرا کار ناکات. لە «نەخشە» هێڵەکە بەکاربهێنە.", Warn, Modifier.padding(16.dp))
        return
    }

    if (picking) {
        BackHandler { picking = false }
        PickOnMap(
            "شتێک هەڵبژێرە کە لێرەوە دەیبینیت",
            listOf(Pin(link.fromName, link.from, 0xFFFFFFFF.toInt())), link.from, { picking = false },
            extra = { p ->
                val d = Geo.distance(link.from, p)
                if (d < 300) Note("زۆر نزیکە (${metres(d)}). شتێک هەڵبژێرە لانی کەم ٣٠٠ مەتر دوور بێت، وەک منارە یان تاوەر.", Warn)
                else Note("دوورە ${metres(d)}", Good)
            },
        ) { p ->
            picking = false
            reference = Reference(
                "شتەکە", "نیشانەی + بخەرە سەر ئەو شتەی لەسەر نەخشە هەڵتبژارد، پاشان دوگمەکە دابگرە.",
                { Geo.look(link.from, 0.0, p, 0.0) },
            )
        }
        return
    }

    if (sound) Beeper { sensor.pose?.let { missBy(it, link) } }

    val ref = reference
    BackHandler(ref != null) { reference = null }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth().clipToBounds().background(Color.Black)) {
            if (onDish && ref == null) Bullseye(app, link)
            else CameraView(app, link, ref?.look, ref?.label, zoom, { zoom = it }, askPermissions)
        }
        Column(
            Modifier.fillMaxWidth().heightIn(max = 340.dp).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (ref != null) {
                Note(ref.hint, Ink)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BigButton("ڕێک لەسەریەتی", {
                        sensor.calibrate(ref.label, ref.look().azimuth)
                        reference = null
                    }, Modifier.weight(1f))
                    SideButton("پاشگەزبوونەوە", { reference = null })
                }
            } else {
                Readout(app, link)
                when (way?.verdict) {
                    Verdict.BLOCKED -> Note("✕ شتێک لە نێوانیاندایە. لە «بەربەست» ببینە.", Bad)
                    Verdict.FRESNEL -> Note("! هێڵەکە بەسەر شتێکەوە زۆر نزمە. لە «بەربەست» ببینە.", Warn)
                    else -> Unit
                }
                CompassState(app) { choosing = true }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SideButton(if (onDish) "کامێرا" else "لەسەر ئەنتێنا", { onDish = !onDish }, Modifier.weight(1f))
                    SideButton(if (sound) "دەنگ: هەیە" else "دەنگ: نییە", { sound = !sound }, Modifier.weight(1f))
                }
                if (onDish) Note("پشتی مۆبایلەکە ڕێک بخەرە سەر پشتی ئەنتێناکە (یان ئەو ڕووەی تەختە)، و ئەنتێناکە بجوڵێنە تا خاڵەکە دەکەوێتە ناوەڕاست.")
            }
        }
    }

    if (choosing) {
        val sun = Sun.position(System.currentTimeMillis(), link.from)
        AlertDialog(
            onDismissRequest = { choosing = false },
            title = { Text("ڕاستکردنەوەی ئاراستە") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Note("ئاسن و تاوەر قیبلەنمای مۆبایل دەشێوێنن. ئەگەر کامێرا بکەیتە شتێک کە شوێنەکەی زانراوە، هەڵەکە لادەچێت.")
                    if (sun.elevation in 3.0..65.0) {
                        BigButton("بە خۆر", {
                            choosing = false
                            reference = Reference(
                                "خۆر", "تەنها سەیری شاشەکە بکە، نەک خۆر خۆی. نیشانەی + بخەرە سەر خۆر، پاشان دوگمەکە دابگرە.",
                                { Sun.position(System.currentTimeMillis(), link.from) },
                            )
                        }, Modifier.fillMaxWidth())
                    } else Note(if (sun.elevation < 3) "خۆر ئێستا نزمە یان ئاوا بووە، بەکار نایەت." else "خۆر ئێستا زۆر بەرزە، بەکار نایەت.")
                    BigButton("بە شتێکی دیار لەسەر نەخشە", { choosing = false; picking = true }, Modifier.fillMaxWidth())
                    for (s in app.store.sites) if (s.id != link.to.id && Geo.distance(link.from, s.pos) > 300)
                        SideButton("بە «${s.name}»، ئەگەر دەیبینیت", {
                            choosing = false
                            reference = Reference(
                                s.name, "نیشانەی + بخەرە سەر «${s.name}»، پاشان دوگمەکە دابگرە.",
                                { Geo.look(link.from, 0.0, s.pos, 0.0) },
                            )
                        }, Modifier.fillMaxWidth())
                    if (sensor.calibration != null)
                        TextButton({ sensor.clearCalibration(); choosing = false }) { Text("بگەڕێوە بۆ قیبلەنما") }
                }
            },
            confirmButton = { TextButton({ choosing = false }) { Text("داخستن") } },
        )
    }
}

/** Degrees off target; only sideways while the tilt is unknown. */
private fun missBy(p: Pose, link: Link): Double {
    val side = abs(sideways(p, link))
    return if (link.tiltKnown) hypot(side, link.look.elevation - p.elevation) else side
}

/** Positive means the target is to the right. */
private fun sideways(p: Pose, link: Link) =
    Geo.norm180(link.look.azimuth - p.azimuth).let { if (abs(it) < 90) it * cos(Math.toRadians(link.look.elevation)) else it }

@Composable
private fun Readout(app: AppState, link: Link) {
    val p = app.orientation.pose
    val side = p?.let { sideways(it, link) }
    val up = if (p != null && link.tiltKnown) link.look.elevation - p.elevation else null
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Direction("لاوە", side, "بۆ ڕاست", "بۆ چەپ")
        Direction("سەرەوخوار", up, "بۆ سەرەوە", "بۆ خوارەوە")
        Column {
            Note("دووری")
            Text(metres(link.look.distance), fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
    }
    val tilt = when {
        !link.tiltKnown -> "گۆشەی سەرەوخوار نازانرێت (ئینتەرنێت پێویستە)"
        abs(link.look.elevation) < 0.05 -> "ئەنتێنا ڕێک ئاسۆیی"
        link.look.elevation > 0 -> "ئەنتێنا ${deg(link.look.elevation)} بەرەو سەرەوە"
        else -> "ئەنتێنا ${deg(-link.look.elevation)} بەرەو خوارەوە"
    }
    Note("ئاراستە ${deg(link.look.azimuth)}، $tilt")
    if (link.gpsError > 2) Note("شوێنەکان نزیکن لە یەک، بۆیە هەڵەی GPS دەتوانێت ${deg(link.gpsError)} لابدات. بۆ وردی لەسەر نەخشە دیارییان بکە.", Warn)
}

@Composable
private fun Direction(title: String, v: Double?, plus: String, minus: String) = Column {
    Note(title)
    val ok = v != null && abs(v) < ON_TARGET
    Text(if (v == null) "—" else if (ok) "ڕێکە" else deg(abs(v)), fontSize = 24.sp, fontWeight = FontWeight.Bold, color = if (ok) Good else Ink)
    Note(if (v == null || ok) "" else if (v > 0) plus else minus, Accent)
}

@Composable
private fun CompassState(app: AppState, onFix: () -> Unit) {
    val s = app.orientation
    val c = s.calibration
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(c) { while (true) { now = SystemClock.elapsedRealtime(); delay(5000) } }
    val minutes = if (c != null) max(0, now - c.at) / 60_000 else 0
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        when {
            c == null && s.fieldIsOdd -> Note("ئاسن یان موگناتیس نزیکە: قیبلەنما هەڵەیە. ڕاستی بکەرەوە.", Bad, Modifier.weight(1f))
            c == null -> Note("تەنها قیبلەنما: دەکرێت ٥ بۆ ١٥ پلە هەڵە بێت.", Warn, Modifier.weight(1f))
            minutes >= 5 -> Note("${num(minutes.toDouble())} خولەک لەمەوبەر ڕاستکراوەتەوە. دووبارەی بکەرەوە.", Warn, Modifier.weight(1f))
            else -> Note("ڕاستکراوەتەوە بە ${c.label}.", Good, Modifier.weight(1f))
        }
        Button(onFix) { Text("ڕاستکردنەوە") }
    }
}

@Composable
private fun Beeper(off: () -> Double?) {
    LaunchedEffect(Unit) {
        val tone = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 90) }.getOrNull() ?: return@LaunchedEffect
        try {
            while (true) {
                val d = off()
                when {
                    d == null || d > 45 -> delay(400)
                    d < ON_TARGET * 1.5 -> { tone.startTone(ToneGenerator.TONE_DTMF_D, 180); delay(190) }
                    else -> { tone.startTone(ToneGenerator.TONE_PROP_BEEP, 60); delay((120 + d * 35).toLong()) }
                }
            }
        } finally {
            tone.release()
        }
    }
}

@Composable
private fun CameraView(
    app: AppState, link: Link, ref: (() -> Look)?, refLabel: String?, zoom: Float, onZoom: (Float) -> Unit, askPermissions: () -> Unit,
) {
    val context = LocalContext.current
    // Read again whenever the location permission changes: both are asked for together.
    val allowed = remember(app.location.permitted, app.orientation.pose == null) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    }
    var optics by remember { mutableStateOf(Optics()) }
    var failed by remember { mutableStateOf(false) }
    if (allowed) CameraPreview(zoom, { optics = it }, { failed = true }, Modifier.fillMaxSize())

    val pose = app.orientation.pose
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; isFakeBoldText = true } }
    Canvas(Modifier.fillMaxSize()) {
        val f = optics.focalPixels(size.width, size.height)
        if (pose != null) {
            if (ref == null) {
                for (s in app.store.sites) if (s.id != link.to.id) {
                    val look = Geo.look(link.from, 0.0, s.pos, 0.0)
                    if (look.distance > 100) project(pose, look.azimuth, 0.0, f)?.let {
                        drawCircle(Color.Black, 6.dp.toPx(), it)
                        drawCircle(Ink2, 4.dp.toPx(), it)
                        label(paint, s.name, it.x, it.y - 12.dp.toPx(), 13.sp.toPx(), Ink2)
                    }
                }
                val hit = missBy(pose, link) < ON_TARGET * 1.5
                val color = if (hit) Good else Warn
                // Without a tilt the marker follows the phone's own, so that only left and right count.
                val el = if (link.tiltKnown) link.look.elevation else pose.elevation
                val at = project(pose, link.look.azimuth, el, f)
                if (at != null) {
                    ring(at, 26.dp.toPx(), color)
                    label(paint, link.to.name, at.x, at.y - 38.dp.toPx(), 17.sp.toPx(), Color.White)
                } else edgeArrow(pose.toDevice(link.look.azimuth, el), color)
            } else {
                // Shown where the compass now believes the reference to be, to help find it.
                val look = ref()
                project(pose, look.azimuth, if (look.elevation > 3) look.elevation else 0.0, f)?.let {
                    ring(it, 20.dp.toPx(), Ink2)
                    label(paint, refLabel.orEmpty(), it.x, it.y - 30.dp.toPx(), 14.sp.toPx(), Ink2)
                }
            }
        }
        cross(if (ref != null) Accent else Color.White)
    }

    if (allowed && !failed) Row(Modifier.fillMaxSize().padding(8.dp), Arrangement.spacedBy(6.dp), Alignment.Top) {
        for (z in listOf(1f, 2f, 5f)) if (z <= optics.maxZoom)
            FilterChip(zoom == z, { onZoom(z) }, { Text(ltr("${z.toInt()}×")) }, colors = FilterChipDefaults.filterChipColors(containerColor = Bg.copy(alpha = 0.7f)))
    }
    if (!allowed) Column(Modifier.padding(16.dp)) {
        Note("کامێرا ڕێگەی پێ نەدراوە، بەڵام نیشانەکان هەر کار دەکەن.", Warn)
        SideButton("ڕێگە بدە", askPermissions)
    }
    if (failed) Note("کامێرا نەکرایەوە. ئەگەر بەرنامەیەکی تر بەکاری دەهێنێت دایبخە.", Warn, Modifier.padding(16.dp))
}

/** For holding the phone flat against the antenna, where the camera sees nothing. */
@Composable
private fun Bullseye(app: AppState, link: Link) {
    val pose = app.orientation.pose
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER } }
    Canvas(Modifier.fillMaxSize()) {
        val full = min(size.width, size.height) / 2 * 0.92f
        val range = 20.0
        for (d in listOf(5, 10, 20)) {
            val r = (full * d / range).toFloat()
            drawCircle(Color(0xFF4A5868), r, center, style = Stroke(1.dp.toPx()))
            label(paint, "$d°", center.x + r * 0.71f, center.y + r * 0.71f, 12.sp.toPx(), Ink2)
        }
        drawCircle(Good.copy(alpha = 0.35f), (full * 1.5 / range).toFloat(), center)
        cross(Color.White)
        if (pose == null) return@Canvas
        val dx = sideways(pose, link)
        val dy = if (link.tiltKnown) link.look.elevation - pose.elevation else 0.0
        val m = hypot(dx, dy)
        val k = if (m > range) range / m else 1.0
        val at = center + Offset((dx * k / range * full).toFloat(), (-dy * k / range * full).toFloat())
        val color = if (m < ON_TARGET * 1.5) Good else Warn
        drawCircle(Color.Black, 16.dp.toPx(), at)
        drawCircle(color, 13.dp.toPx(), at)
    }
}

/** Where a direction appears on the screen, or null when it is outside. */
private fun DrawScope.project(p: Pose, az: Double, el: Double, focal: Float): Offset? {
    val v = p.toDevice(az, el)
    if (v[2] > -0.05) return null
    val x = center.x + (focal * v[0] / -v[2]).toFloat()
    val y = center.y - (focal * v[1] / -v[2]).toFloat()
    return if (x in 0f..size.width && y in 0f..size.height) Offset(x, y) else null
}

private fun DrawScope.ring(at: Offset, r: Float, color: Color) {
    drawCircle(Color.Black.copy(alpha = 0.6f), r, at, style = Stroke(7.dp.toPx()))
    drawCircle(color, r, at, style = Stroke(4.dp.toPx()))
    drawCircle(color, 3.dp.toPx(), at)
}

private fun DrawScope.cross(color: Color) {
    val a = 8.dp.toPx()
    val b = 34.dp.toPx()
    for ((w, c) in listOf(4.dp.toPx() to Color.Black.copy(alpha = 0.6f), 2.dp.toPx() to color))
        for ((x, y) in listOf(1f to 0f, -1f to 0f, 0f to 1f, 0f to -1f))
            drawLine(c, center + Offset(x * a, y * a), center + Offset(x * b, y * b), w)
}

/** A large arrow at the edge: turn that way. */
private fun DrawScope.edgeArrow(v: DoubleArray, color: Color) {
    val n = hypot(v[0], v[1])
    val dx = if (n < 1e-3) 1f else (v[0] / n).toFloat()
    val dy = if (n < 1e-3) 0f else (-v[1] / n).toFloat()
    val margin = 48.dp.toPx()
    val s = min(
        if (abs(dx) < 1e-3) Float.MAX_VALUE else (size.width / 2 - margin) / abs(dx),
        if (abs(dy) < 1e-3) Float.MAX_VALUE else (size.height / 2 - margin) / abs(dy),
    )
    val at = center + Offset(dx * s, dy * s)
    val u = 34.dp.toPx()
    val path = Path().apply {
        moveTo(at.x + u, at.y); lineTo(at.x - u * 0.6f, at.y - u * 0.8f)
        lineTo(at.x - u * 0.2f, at.y); lineTo(at.x - u * 0.6f, at.y + u * 0.8f); close()
    }
    rotate(Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat(), at) {
        drawPath(path, Color.Black.copy(alpha = 0.6f), style = Stroke(6.dp.toPx()))
        drawPath(path, color)
    }
}

private fun DrawScope.label(p: Paint, text: String, x: Float, y: Float, px: Float, color: Color) {
    p.textSize = px
    p.style = Paint.Style.STROKE
    p.strokeWidth = px / 4
    p.color = android.graphics.Color.BLACK
    drawContext.canvas.nativeCanvas.drawText(text, x, y, p)
    p.style = Paint.Style.FILL
    p.color = android.graphics.Color.argb((color.alpha * 255).toInt(), (color.red * 255).toInt(), (color.green * 255).toInt(), (color.blue * 255).toInt())
    drawContext.canvas.nativeCanvas.drawText(text, x, y, p)
}
