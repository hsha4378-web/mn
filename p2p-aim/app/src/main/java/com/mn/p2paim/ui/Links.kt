package com.mn.p2paim.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mn.p2paim.core.Geo
import com.mn.p2paim.core.LatLon
import com.mn.p2paim.device.SavedLink
import com.mn.p2paim.device.Site
import java.util.Locale

/** The end of a link where the phone is, or null when it is at neither. */
fun endNear(here: LatLon?, a: Site, b: Site): Site? {
    if (here == null) return null
    val end = if (Geo.distance(here, a.pos) <= Geo.distance(here, b.pos)) a else b
    val length = Geo.distance(a.pos, b.pos)
    return end.takeIf { Geo.distance(here, it.pos) < minOf(100.0, length / 3) }
}

@Composable
fun LinkCard(app: AppState, link: SavedLink) {
    val a = app.store.site(link.a) ?: return
    val b = link.b?.let(app.store::site)
    var editing by remember { mutableStateOf(false) }
    val at = if (b != null) endNear(app.location.fix?.pos, a, b) else null
    val other = if (at?.id == b?.id) a else b
    val open = {
        app.screen = when {
            b == null -> Screen.Edit(null, second = link)
            at != null -> Screen.Target(other!!, at)
            else -> Screen.Target(b, a)
        }
    }
    Surface(open, color = Panel, shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, top = 10.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(link.name ?: "${a.name} ⇄ ${b?.name ?: "؟"}", Modifier.weight(1f), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                IconButton({ editing = true }) { Icon(Icons.Filled.MoreVert, "زیاتر", tint = Ink2) }
            }
            if (b == null) {
                Note("«${a.name}» هەڵگیراوە. کە گەیشتیتە پۆینتی دووەم، لێرە دابگرە.", Warn)
            } else {
                val go = Geo.look(a.pos, 0.0, b.pos, 0.0)
                Note("${metres(go.distance)}، ئاراستە لە «${a.name}» ${deg(go.azimuth, 0)}، لە «${b.name}» ${deg(Geo.look(b.pos, 0.0, a.pos, 0.0).azimuth, 0)}")
                if (at != null) Note("تۆ لای «${at.name}»یت. دابگرە بۆ دۆزینەوەی «${other!!.name}».", Good)
            }
            if (link.note.isNotBlank()) Note(link.note, Ink)
        }
    }
    if (editing) LinkDialog(app, link, a, b) { editing = false }
}

@Composable
private fun LinkDialog(app: AppState, link: SavedLink, a: Site, b: Site?, close: () -> Unit) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(link.name.orEmpty()) }
    var note by remember { mutableStateOf(link.note) }
    var sure by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("${a.name} ⇄ ${b?.name ?: "؟"}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("ناوی لینک") }, singleLine = true)
                OutlinedTextField(note, { note = it }, label = { Text("تێبینی (جۆری ئامێر، کەناڵ، …)") }, maxLines = 5)
                for (s in listOfNotNull(a, b)) SideButton("ڕێگا بۆ «${s.name}» لە نەخشەی مۆبایل", { navigate(context, s) }, Modifier.fillMaxWidth())
                if (!sure) TextButton({ sure = true }) { Text("سڕینەوەی لینک", color = Bad) }
                else TextButton({ app.store.deleteLink(link.id); close() }) { Text("بەڵێ، بیسڕەوە (شوێنەکان دەمێننەوە)", color = Bad) }
            }
        },
        confirmButton = {
            TextButton({ app.store.saveLink(link.copy(name = name.trim().ifEmpty { null }, note = note.trim())); close() }) { Text("هەڵگرتن") }
        },
        dismissButton = { TextButton(close) { Text("داخستن") } },
    )
}

private fun navigate(context: Context, s: Site) {
    val at = String.format(Locale.US, "%.6f,%.6f", s.pos.lat, s.pos.lon)
    val chooser = Intent.createChooser(Intent(Intent.ACTION_VIEW, Uri.parse("geo:$at?q=$at")), "ڕێگا")
        // This app opens such links too, but to save a place.
        .putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(android.content.ComponentName(context, "com.mn.p2paim.MainActivity")))
    context.startActivity(chooser)
}

/** Saving everything to a file, and reading it back on this or a new phone. */
@Composable
fun BackupMenu(app: AppState) {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    fun say(s: String) = Toast.makeText(context, s, Toast.LENGTH_LONG).show()
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) runCatching {
            context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(app.store.export().toByteArray()) }
        }.fold({ say("هەڵگیرا") }, { say("فایلەکە هەڵنەگیرا") })
    }
    val read = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching {
            app.store.import(context.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() })
        }.fold({ say("$it شوێن گەڕێندرایەوە") }, { say("ئەمە فایلی پاشەکەوتی ئەم بەرنامەیە نییە") })
    }
    fun launch(f: () -> Unit) {
        open = false
        try { f() } catch (_: ActivityNotFoundException) { say("ئەم مۆبایلە بەرنامەی فایلی نییە") }
    }
    Box {
        IconButton({ open = true }) { Icon(Icons.Filled.MoreVert, "پاشەکەوت") }
        DropdownMenu(open, { open = false }) {
            DropdownMenuItem({ Text("پاشەکەوتکردن بۆ فایل") }, { launch { save.launch("p2p-aim-backup.json") } })
            DropdownMenuItem({ Text("گەڕاندنەوە لە فایل") }, { launch { read.launch(arrayOf("*/*")) } })
        }
    }
}
