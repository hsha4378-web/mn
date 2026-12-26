package com.mn.p2paim.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mn.p2paim.core.CoordParser
import com.mn.p2paim.core.Geo
import com.mn.p2paim.core.LatLon
import com.mn.p2paim.device.LinkResolver
import com.mn.p2paim.device.SavedLink
import com.mn.p2paim.device.Site
import kotlinx.coroutines.launch

@Composable
fun EditScreen(app: AppState, args: Screen.Edit, askPermissions: () -> Unit) {
    val old = args.site
    var name by remember { mutableStateOf(old?.name ?: args.shared?.let(CoordParser::nameIn).orEmpty()) }
    var pos by remember { mutableStateOf(old?.pos) }
    var accuracy by remember { mutableStateOf(old?.accuracy) }
    var altitude by remember { mutableStateOf(old?.gpsAltitude) }
    var height by remember { mutableDoubleStateOf(old?.height ?: 6.0) }
    var link by remember { mutableStateOf(args.shared.orEmpty()) }
    val ofLink = args.newLink || args.second != null
    var measuring by remember { mutableStateOf(ofLink) }
    var picking by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun place(p: LatLon) {
        measuring = false; pos = p; accuracy = null; altitude = null; error = null
    }

    fun readLink() {
        if (link.isBlank() || busy) return
        busy = true; error = null
        scope.launch {
            val p = LinkResolver.find(link)
            busy = false
            if (p != null) place(p)
            else error = "شوێن لەم نووسینەدا نەدۆزرایەوە. ئەگەر لینکی کورتە ئینتەرنێت پێویستە؛ یان ژمارەکان بنووسە، وەک ${ltr("35.5613, 45.4304")}"
        }
    }

    LaunchedEffect(Unit) {
        if (args.shared != null) readLink()
        if (ofLink) app.location.restartAverage()
    }

    if (measuring) app.location.fix?.let { f ->
        LaunchedEffect(f) { pos = f.pos; accuracy = f.accuracy; altitude = f.altitude }
    }

    if (picking) {
        BackHandler { picking = false }
        PickOnMap(
            "شوێنی ئامێرەکە", app.store.sites.filter { it.id != old?.id }.map { Pin(it.name, it.pos, 0xFFFBBF24.toInt()) },
            pos ?: app.location.fix?.pos ?: app.store.sites.firstOrNull()?.pos, { picking = false },
        ) { place(it); picking = false }
        return
    }

    Column(Modifier.fillMaxSize()) {
        val title = when {
            args.newLink -> "لینکی نوێ: پۆینتی یەکەم"
            args.second != null -> "پۆینتی دووەم"
            old == null -> "شوێنێکی نوێ"
            else -> "دەستکاریی شوێن"
        }
        TopBar(title, { app.screen = Screen.Home })
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (args.newLink) Note("لای ئامێری یەکەم بوەستە و هەڵیبگرە. پاشان بڕۆ بۆ پۆینتی دووەم و لەوێش هەمان شت بکە.")
            if (args.second != null) Note("ئەگەر گەیشتوویت، لای ئامێرەکە بوەستە. ئەگەر هێشتا نەچوویت، دەتوانیت لەسەر نەخشە دیاری بکەیت.")
            OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("ناوی شوێن") }, singleLine = true, shape = RoundedCornerShape(14.dp))

            Text("شوێنەکە لە کوێیە؟", fontWeight = FontWeight.Bold, fontSize = 17.sp)
            SideButton(if (measuring) "پێوانە بوەستێنە" else "من ئێستا لەوێم: بە GPS بیپێوە", {
                if (!measuring) app.location.restartAverage()
                measuring = !measuring
            }, Modifier.fillMaxWidth())
            if (measuring) {
                val f = app.location.fix
                if (f == null) LocationStatus(app, askPermissions)
                else Note(
                    "${num(f.count.toDouble())} پێوانە، وردی نزیکەی ${num(f.accuracy)} مەتر. " +
                        if (f.count < 60) "مۆبایلەکە لە تەنیشت ئامێرەکە دابنێ و نزیکەی یەک خولەک بوەستە." else "تەواوە، دەتوانیت هەڵیبگریت.",
                    if (f.count < 60) Warn else Good,
                )
            }
            SideButton("لەسەر نەخشەی سەتەلایت دیاری بکە", { picking = true }, Modifier.fillMaxWidth())
            OutlinedTextField(
                link, { link = it }, Modifier.fillMaxWidth(), label = { Text("لینکی Google Maps یان ژمارەی شوێن") },
                maxLines = 4, shape = RoundedCornerShape(14.dp),
            )
            if (link.isNotBlank()) SideButton(if (busy) "دەگەڕێم…" else "شوێن لە لینکەکە وەربگرە", ::readLink, Modifier.fillMaxWidth())
            error?.let { Note(it, Bad) }

            pos?.let { Note("شوێن: ${coords(it)}" + (accuracy?.let { a -> "\nوردی GPS نزیکەی ${num(a)} مەتر" } ?: ""), Good) }

            HeightStepper("بەرزیی ئەنتێنا لە زەوییەوە", height) { height = it }
            BarometerButton(app.barometer) { height = it }
            Note("باڵەخانە یان تاوەر لەگەڵ دارەکە حیساب بکە؛ بۆ گۆشەی سەرەوخوار پێویستە.")
            Spacer(Modifier.height(8.dp))
        }
        val first = args.second?.let { app.store.site(it.a) }
        val same = first != null && pos?.let { Geo.distance(it, first.pos) < 20 } == true
        if (same) Note("هێشتا لای «${first!!.name}»یت. بڕۆ بۆ پۆینتی دووەم، یان لەسەر نەخشە دیاری بکە.", Warn, Modifier.padding(horizontal = 16.dp))
        BigButton("هەڵگرتن", {
            val site = Site(
                name = name.trim().ifEmpty { if (args.newLink) "پۆینتی یەکەم" else if (args.second != null) "پۆینتی دووەم" else "شوێنی ${app.store.sites.size + 1}" }, pos = pos!!, height = height,
                accuracy = accuracy, gpsAltitude = altitude,
            )
            app.store.save(if (old != null) site.copy(id = old.id) else site)
            if (args.newLink) app.store.saveLink(SavedLink(a = site.id))
            if (args.second != null) app.store.saveLink(args.second.copy(b = site.id))
            app.screen = when {
                first == null -> Screen.Home
                // Measured here, so the phone is at the second end and has to find the first.
                accuracy != null -> Screen.Target(first, site)
                else -> Screen.Target(site, first)
            }
        }, Modifier.fillMaxWidth().padding(16.dp), enabled = pos != null && !same)
    }
}
