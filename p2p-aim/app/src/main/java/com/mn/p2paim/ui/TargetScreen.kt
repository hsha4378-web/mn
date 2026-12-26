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
    /** Degrees by which the position errors alone can turn the direction. */
    val gpsError: Double,
)

@Composable
private fun ground(terrain: Terrain, p: LatLon?): Double? {
    // About ten metres, so that a wandering fix does not ask again every second.
    val near = p?.let { LatLon(Math.round(it.lat * 1e4) / 1e4, Math.round(it.lon * 1e4) / 1e4) }
    var h by remember { mutableStateOf<Double?>(null) }
    LaunchedEffect(near) {
        if (near == null) return@LaunchedEffect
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
        pos, from?.name ?: "شوێنی من", height, ends?.first ?: 0.0, to, look, ends != null,
        Math.toDegrees(atan2(error, look.distance)),
    )
}

@Composable
fun TargetScreen(app: AppState, site: Site, askPermissions: () -> Unit) {
    val context = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    var fromId by remember { mutableStateOf<String?>(null) }
    val from = app.store.sites.firstOrNull { it.id == fromId }
    val link = rememberLink(app, site, from)
    LaunchedEffect(link != null) { link?.let { app.orientation.setPlace(it.from, it.fromAltitude) } }

    Column(Modifier.fillMaxSize()) {
        TopBar(site.name, { app.screen = Screen.Home }) {
            IconButton({ shareSite(context, site) }) { Icon(Icons.Filled.Share, "ناردن", tint = Ink2) }
            IconButton({ app.screen = Screen.Edit(site) }) { Icon(Icons.Filled.Edit, "دەستکاری", tint = Ink2) }
        }
        val others = app.store.sites.filter { it.id != site.id }
        if (others.isNotEmpty()) Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Note("لە")
            FilterChip(from == null, { fromId = null }, { Text("شوێنی من (GPS)") })
            for (o in others) FilterChip(fromId == o.id, { fromId = o.id }, { Text(o.name) })
        }
        TabRow(tab, containerColor = Bg) {
            for ((i, t) in listOf("کامێرا", "نەخشە", "بەربەست").withIndex())
                Tab(tab == i, { tab = i }, text = { Text(t, fontSize = 16.sp) })
        }
        if (link == null) LocationStatus(app, askPermissions, Modifier.padding(16.dp))
        else when (tab) {
            0 -> AimTab(app, link, askPermissions)
            1 -> MapTab(link)
            else -> ProfileTab(app, link, from)
        }
    }
}

@Composable
private fun MapTab(link: Link) {
    val control = remember { MapControl() }
    Column(Modifier.fillMaxSize()) {
        SatMap(
            listOf(Pin(link.fromName, link.from, 0xFFFFFFFF.toInt()), Pin(link.to.name, link.to.pos, 0xFFFBBF24.toInt())),
            Modifier.weight(1f).fillMaxWidth(), control, line = true,
        )
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Note("${metres(link.look.distance)}، ئاراستە ${deg(link.look.azimuth)} لە باکووری ڕاستەقینەوە")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SideButton("لای من", { control.goTo(link.from) }, Modifier.weight(1f))
                SideButton("لای ئەو", { control.goTo(link.to.pos) }, Modifier.weight(1f))
                SideButton("هەمووی", { control.showAll(listOf(link.from, link.to.pos)) }, Modifier.weight(1f))
            }
            Note("«لای من» بکەرەوە و ببینە هێڵەکە بەسەر کام ماڵ یان ڕێگادا دەڕوات؛ بەوە بەبێ قیبلەنماش ئاراستەکە دەدۆزیتەوە.")
        }
    }
}
