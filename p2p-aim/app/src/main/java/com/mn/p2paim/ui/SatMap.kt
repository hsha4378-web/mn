package com.mn.p2paim.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Point
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.mn.p2paim.core.LatLon
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.Projection
import org.osmdroid.views.overlay.Overlay

data class Pin(val name: String, val pos: LatLon, val color: Int)

private val satellite = object : OnlineTileSourceBase(
    "EsriWorldImagery", 0, 18, 256, "",
    arrayOf("https://services.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/"),
) {
    override fun getTileURLString(i: Long) =
        "$baseUrl${MapTileIndex.getZoom(i)}/${MapTileIndex.getY(i)}/${MapTileIndex.getX(i)}"
}

private fun LatLon.geo() = GeoPoint(lat, lon)

class MapControl {
    internal var view: MapView? = null
    fun goTo(p: LatLon, zoom: Double = 18.0) = view?.controller?.run { setZoom(zoom); setCenter(p.geo()) }
    fun showAll(points: List<LatLon>, animate: Boolean = true) {
        val v = view ?: return
        if (points.isNotEmpty()) v.zoomToBoundingBox(BoundingBox.fromGeoPoints(points.map { it.geo() }), animate, 120)
    }
}

/** Satellite pictures with pins; [line] joins the first two pins. [onCenter] turns on a cross in the middle. */
@Composable
fun SatMap(
    pins: List<Pin>, modifier: Modifier = Modifier, control: MapControl = remember { MapControl() },
    line: Boolean = false, low: List<Pair<LatLon, LatLon>> = emptyList(), start: LatLon? = null, startZoom: Double = 17.0, onCenter: ((LatLon) -> Unit)? = null,
) {
    val context = LocalContext.current
    val currentPins by rememberUpdatedState(pins)
    val currentLow by rememberUpdatedState(low)
    val center by rememberUpdatedState(onCenter)
    val view = remember {
        MapView(context).apply {
            setTileSource(satellite)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            minZoomLevel = 3.0
            maxZoomLevel = 21.0
            isTilesScaledToDpi = true
            setBackgroundColor(android.graphics.Color.rgb(20, 27, 37))
            overlays.add(PinOverlay(resources.displayMetrics.density, line, { currentLow }) { currentPins })
            addMapListener(object : MapListener {
                override fun onScroll(e: ScrollEvent?) = moved()
                override fun onZoom(e: ZoomEvent?) = moved()
                private fun moved(): Boolean {
                    center?.invoke(LatLon(mapCenter.latitude, mapCenter.longitude))
                    return false
                }
            })
            control.view = this
            if (start != null) control.goTo(start, startZoom)
            else addOnFirstLayoutListener { _, _, _, _, _ -> control.showAll(currentPins.map { it.pos }, false) }
        }
    }
    DisposableEffect(view) {
        view.onResume()
        onDispose { view.onPause(); view.onDetach(); control.view = null }
    }
    Box(modifier.clipToBounds()) {
        AndroidView({ view }, Modifier.fillMaxSize(), update = { pins.size; low.size; it.invalidate() })
        if (onCenter != null) Canvas(Modifier.align(Alignment.Center).size(56.dp)) {
            val c = this.center
            for ((w, col) in listOf(5.dp.toPx() to Color.Black, 2.dp.toPx() to Color.White)) {
                drawLine(col, Offset(0f, c.y), Offset(c.x * 0.7f, c.y), w)
                drawLine(col, Offset(c.x * 1.3f, c.y), Offset(size.width, c.y), w)
                drawLine(col, Offset(c.x, 0f), Offset(c.x, c.y * 0.7f), w)
                drawLine(col, Offset(c.x, c.y * 1.3f), Offset(c.x, size.height), w)
            }
            drawCircle(Accent, 3.dp.toPx(), c)
        }
        Text("Esri, Maxar, Earthstar Geographics", Modifier.align(Alignment.BottomEnd).padding(4.dp), fontSize = 10.sp, color = Color.White)
    }
}

private class PinOverlay(private val dp: Float, private val line: Boolean, private val low: () -> List<Pair<LatLon, LatLon>>, private val pins: () -> List<Pin>) : Overlay() {
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 14 * dp; textAlign = Paint.Align.CENTER; isFakeBoldText = true }

    override fun draw(c: Canvas, p: Projection) {
        val list = pins()
        val at = list.map { p.toPixels(it.pos.geo(), Point()) }
        if (line && at.size >= 2) for ((w, col) in listOf(6f to android.graphics.Color.BLACK, 3f to 0xFF22D3EE.toInt())) {
            stroke.strokeWidth = w * dp
            stroke.color = col
            c.drawLine(at[0].x.toFloat(), at[0].y.toFloat(), at[1].x.toFloat(), at[1].y.toFloat(), stroke)
        }
        stroke.strokeWidth = 4 * dp
        stroke.color = 0xFFFBBF24.toInt()
        for ((u, v) in low()) {
            val a = p.toPixels(u.geo(), Point())
            val b = p.toPixels(v.geo(), Point())
            c.drawLine(a.x.toFloat(), a.y.toFloat(), b.x.toFloat(), b.y.toFloat(), stroke)
        }
        for ((i, pin) in list.withIndex()) {
            val x = at[i].x.toFloat()
            val y = at[i].y.toFloat()
            fill.color = android.graphics.Color.BLACK
            c.drawCircle(x, y, 9 * dp, fill)
            fill.color = pin.color
            c.drawCircle(x, y, 7 * dp, fill)
            text.style = Paint.Style.STROKE
            text.strokeWidth = 4 * dp
            text.color = android.graphics.Color.BLACK
            c.drawText(pin.name, x, y - 14 * dp, text)
            text.style = Paint.Style.FILL
            text.color = android.graphics.Color.WHITE
            c.drawText(pin.name, x, y - 14 * dp, text)
        }
    }
}

/** Full-screen choice of a place on the map. */
@Composable
fun PickOnMap(title: String, pins: List<Pin>, start: LatLon?, onCancel: () -> Unit, extra: @Composable (LatLon) -> Unit = {}, top: @Composable () -> Unit = {}, onPick: (LatLon) -> Unit) {
    // Without any known position the map opens over the Kurdistan Region.
    val first = start ?: LatLon(35.9, 44.6)
    var at by remember { mutableStateOf(first) }
    Column(Modifier.fillMaxSize()) {
        TopBar(title, onCancel)
        top()
        SatMap(pins, Modifier.weight(1f).fillMaxWidth(), start = first, startZoom = if (start == null) 8.0 else 17.0, onCenter = { at = it })
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Note("نەخشەکە بجوڵێنە تا نیشانەی + دەکەوێتە سەر شوێنەکە.  ${coords(at)}")
            extra(at)
            BigButton("ئەم شوێنە هەڵبژێرە", { onPick(at) }, Modifier.fillMaxWidth())
        }
    }
}
