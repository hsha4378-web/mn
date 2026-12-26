package com.mn.p2paim.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mn.p2paim.core.*
import com.mn.p2paim.device.SavedLink
import com.mn.p2paim.device.Site
import com.mn.p2paim.device.Terrain
import kotlinx.coroutines.delay
import kotlin.math.atan2

/** Everything known about the way from here to the other device. */
data class Link(
    val from: LatLon, val fromName: String, val fromHeight: Double, val fromAltitude: Double,
    val to: Site, val look: Look,
    /** False when no height data could be had: then [look] assumes level ground. */
    val tiltKnown: Boolean,
    /** Ground above sea level at both ends. */
    val fromGround: Double?, val toGround: Double?,
    /** Degrees by which the position errors alone can turn the direction. */
    val gpsError: Double,
)

@Composable
fun ground(terrain: Terrain, p: LatLon?): Double? {
    // About ten metres, so that a wandering fix does not ask again every second.
    val near = p?.let { LatLon(Math.round(it.lat * 1e4) / 1e4, Math.round(it.lon * 1e4) / 1e4) }
    var h by remember { mutableStateOf<Double?>(null) }
    LaunchedEffect(near) {
        h = null
        if (near == null) return@LaunchedEffect
        delay(300) // not for every place that a moving map passes
        while (true) {
            terrain.elevation(near)?.let { h = it; return@LaunchedEffect }
            delay(15_000)
        }
    }
    return h
}

@Composable
fun rememberLink(app: AppState, to: Site, from: Site?): Link? {
    val fix = app.location.fix
    val pos = from?.pos ?: fix?.pos
    val g1 = ground(app.terrain, pos)
    val g2 = ground(app.terrain, to.pos)
    if (pos == null) return null
    val alt = if (from != null) from.gpsAltitude else fix?.altitude
    val height = from?.height ?: app.hereHeight
    // GPS heights share the same offset at both ends, so their difference still serves without internet.
    val ends = when {
        g1 != null && g2 != null -> g1 to g2
        alt != null && to.gpsAltitude != null -> alt to to.gpsAltitude
        else -> null
    }
    val h1 = (ends?.first ?: 0.0) + height
    val h2 = if (ends != null) ends.second + to.height else h1
    val look = Geo.look(pos, h1, to.pos, h2)
    val error = (if (from != null) from.accuracy ?: 5.0 else fix!!.accuracy) + (to.accuracy ?: 5.0)
    return Link(
        pos, from?.name ?: "شوێنی من", height, ends?.first ?: 0.0, to, look, ends != null, g1, g2,
        Math.toDegrees(atan2(error, look.distance)),
    )
}

@Composable
fun TargetScreen(app: AppState, args: Screen.Target, askPermissions: () -> Unit) {
    val context = LocalContext.current
    val saved = app.store.sites
    val site = saved.firstOrNull { it.id == args.to.id } ?: args.to
    val from = args.from?.let { f -> saved.firstOrNull { it.id == f.id } ?: f }
    var tab by remember { mutableIntStateOf(args.tab) }
    var freq by remember { mutableDoubleStateOf(5.8) }
    val link = rememberLink(app, site, from)
    val way = rememberWay(app, link, freq)
    /** Places that are not saved live only as long as this screen. */
    fun change(s: Site) {
        if (saved.any { it.id == s.id }) app.store.save(s)
        else app.screen = if (s.id == site.id) args.copy(to = s) else args.copy(from = s)
    }
    LaunchedEffect(link != null) { link?.let { app.orientation.setPlace(it.from, it.fromAltitude) } }

    Column(Modifier.fillMaxSize()) {
        TopBar(site.name, { app.screen = Screen.Home }) {
            IconButton({ shareSite(context, site) }) { Icon(Icons.Filled.Share, "ناردن", tint = Ink2) }
            IconButton({ app.screen = Screen.Edit(site) }) { Icon(Icons.Filled.Edit, "دەستکاری", tint = Ink2) }
        }
        if (from != null && app.store.linkOf(site, from) == null) SideButton("ئەم دوو پۆینتە وەک لینک هەڵبگرە", {
            for (s in listOf(from, site)) if (saved.none { it.id == s.id }) app.store.save(s)
            app.store.saveLink(SavedLink(a = from.id, b = site.id))
        }, Modifier.fillMaxWidth().padding(horizontal = 16.dp))
        val others = (listOfNotNull(from) + saved).distinctBy { it.id }.filter { it.id != site.id }
        if (others.isNotEmpty()) Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Note("لە")
            FilterChip(from == null, { app.screen = args.copy(from = null) }, { Text("شوێنی من (GPS)") })
            for (o in others) FilterChip(from?.id == o.id, { app.screen = args.copy(from = o) }, { Text(o.name) })
        }
        TabRow(tab, containerColor = Bg) {
            for ((i, t) in listOf("کامێرا", "نەخشە", "بەربەست").withIndex())
                Tab(tab == i, { tab = i }, text = { Text(t, fontSize = 16.sp) })
        }
        if (link == null) LocationStatus(app, askPermissions, Modifier.padding(16.dp))
        else when (tab) {
            0 -> AimTab(app, link, way.result, askPermissions)
            1 -> MapTab(link, way.result)
            else -> ProfileTab(app, link, way, freq, { freq = it }, {
                if (from != null) change(from.copy(height = it)) else app.changeHereHeight(it)
            }) { change(site.copy(height = it)) }
        }
    }
}

private fun obstaclePins(way: Analysis?): List<Pin> {
    if (way == null) return emptyList()
    val bad = 0xFFFF7A70.toInt()
    val hill = if (way.profile.verdict != Verdict.CLEAR) listOf(Pin("بەربەستی زەوی", way.at(way.profile.worstDistance), bad)) else emptyList()
    return hill + way.inTheWay.take(10).map { Pin("${num(it.building.height!!)} م", way.at(it.distance), bad) }
}

@Composable
private fun MapTab(link: Link, way: Analysis?) {
    val control = remember { MapControl() }
    Column(Modifier.fillMaxSize()) {
        SatMap(
            listOf(Pin(link.fromName, link.from, 0xFFFFFFFF.toInt()), Pin(link.to.name, link.to.pos, 0xFFFBBF24.toInt())) +
                obstaclePins(way),
            Modifier.weight(1f).fillMaxWidth(), control, line = true,
            low = way?.run { low.map { at(it.start) to at(it.endInclusive) } }.orEmpty(),
        )
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Note("${metres(link.look.distance)}، ئاراستە ${deg(link.look.azimuth)} لە باکووری ڕاستەقینەوە")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SideButton("لای من", { control.goTo(link.from) }, Modifier.weight(1f))
                SideButton("لای ئەو", { control.goTo(link.to.pos) }, Modifier.weight(1f))
                SideButton("هەمووی", { control.showAll(listOf(link.from, link.to.pos)) }, Modifier.weight(1f))
            }
            if (way != null && way.low.isNotEmpty()) Note("بەشی زەردی هێڵەکە نزمە: لەوێ باڵەخانەیەکی سێ نهۆمی دەتوانێت بیگرێت. نزیکی بکەرەوە و سەیری بکە.", Warn)
            else Note("«لای من» بکەرەوە و ببینە هێڵەکە بەسەر کام ماڵ یان ڕێگادا دەڕوات؛ بەوە بەبێ قیبلەنماش ئاراستەکە دەدۆزیتەوە.")
        }
    }
}
