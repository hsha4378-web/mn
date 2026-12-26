package com.mn.p2paim.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mn.p2paim.core.Geo
import com.mn.p2paim.device.Site

@Composable
fun HomeScreen(app: AppState, askPermissions: () -> Unit) {
    val context = LocalContext.current
    var deleting by remember { mutableStateOf<Site?>(null) }
    Column(Modifier.fillMaxSize()) {
        TopBar("ئاراستەی P2P", null)
        LocationStatus(app, askPermissions, Modifier.padding(horizontal = 16.dp))
        LazyColumn(
            Modifier.weight(1f), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (app.store.sites.isEmpty()) item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("چۆن کار دەکات؟", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Note("١. شوێنی ئامێرەکەی تر زیاد بکە: یان لەوێ بە GPS، یان لەسەر نەخشەی سەتەلایت، یان ئەو لینکەی هاوکارەکەت بە واتساپ ناردوویەتی.")
                    Note("٢. بڕۆ بۆ لای ئەم ئامێرە و ناوی شوێنەکە دابگرە.")
                    Note("٣. مۆبایلەکە بەرز بکەرەوە: کامێرا پیشانت دەدات شوێنەکە لە کوێیە، چەند پلە لاڕاستە یان لاچەپە، و چەند سەرەوخوارە.")
                }
            }
            items(app.store.sites, key = { it.id }) { s ->
                Surface({ app.screen = Screen.Target(s) }, color = Panel, shape = RoundedCornerShape(16.dp)) {
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(s.name, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            val d = app.location.fix?.let { Geo.distance(it.pos, s.pos) }
                            Note(if (d != null) "دوورە ${metres(d)}" else coords(s.pos))
                            ground(app.terrain, s.pos)?.let { Note("بەرزی لە ئاستی دەریاوە ${num(it)} م") }
                        }
                        IconButton({ shareSite(context, s) }) { Icon(Icons.Filled.Share, "ناردن", tint = Ink2) }
                        IconButton({ app.screen = Screen.Edit(s) }) { Icon(Icons.Filled.Edit, "دەستکاری", tint = Ink2) }
                        IconButton({ deleting = s }) { Icon(Icons.Filled.Delete, "سڕینەوە", tint = Ink2) }
                    }
                }
            }
        }
        Row(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp)) {
            SideButton("لە نێوان دوو پۆینت", { app.screen = Screen.Between() }, Modifier.weight(1f).heightIn(min = 52.dp))
            BigButton("+ شوێنێکی نوێ", { app.screen = Screen.Edit(null) }, Modifier.weight(1f))
        }
    }
    deleting?.let { s ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("«${s.name}» بسڕدرێتەوە؟") },
            confirmButton = { TextButton({ app.store.delete(s.id); deleting = null }) { Text("بیسڕەوە", color = Bad) } },
            dismissButton = { TextButton({ deleting = null }) { Text("نەخێر") } },
        )
    }
}

@Composable
fun LocationStatus(app: AppState, askPermissions: () -> Unit, modifier: Modifier = Modifier) {
    val l = app.location
    val fix = l.fix
    when {
        !l.permitted -> Column(modifier) {
            Note("بەرنامەکە پێویستی بە ڕێگەپێدانی شوێنی ورد (Precise) و کامێرایە.", Warn)
            SideButton("ڕێگە بدە", askPermissions, Modifier.padding(top = 6.dp))
        }
        l.gpsOff -> Note("GPS کوژاوەتەوە. لە ڕێکخستنی مۆبایل «Location» هەڵبکە.", Warn, modifier)
        fix == null -> Note("چاوەڕێی GPS… بڕۆ ژێر ئاسمانی کراوە.", Ink2, modifier)
        else -> Column(modifier) {
            Note("GPS ئامادەیە، وردی نزیکەی ${num(fix.accuracy)} مەتر", Good)
            val h = ground(app.terrain, fix.pos)
            if (h != null) Text("ئێستا ${num(h)} مەتر لە ئاستی دەریاوە بەرزیت", fontSize = 17.sp, fontWeight = FontWeight.Bold)
            // GPS measures from an ideal ellipsoid, which differs from sea level by some tens of metres.
            else fix.altitude?.let { Note("بەرزی نزیکەی ${num(it)} مەتر (تەنها GPS، دەکرێت دەیان مەتر جیاواز بێت)") }
        }
    }
}
