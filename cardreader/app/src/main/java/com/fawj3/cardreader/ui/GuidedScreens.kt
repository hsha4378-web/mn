package com.fawj3.cardreader.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.fawj3.cardreader.core.*
import com.fawj3.cardreader.data.Repo
import com.fawj3.cardreader.export.Exporter
import com.fawj3.cardreader.export.UpnInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Profiles picked on the roster tab for export (kept in memory between the two screens). */
object GuidedSelection { var upns: List<String> = emptyList() }

@Composable
fun GuidedStateChip(state: Guided.State, done: Int, total: Int) = when (state) {
    Guided.State.NOT_STARTED -> Pill("دەستی پێ نەکراوە", C.dim)
    Guided.State.INCOMPLETE -> Pill("ناتەواو (${Guided.kuNum(done)} لە ${Guided.kuNum(total)})", C.warn)
    Guided.State.COMPLETE -> Pill("✔ تەواو", C.ok)
}

// ====================================================================== roster tab
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun RosterTab(nc: NavController) {
    val ctx = LocalContext.current
    val repo = remember { Repo.get(ctx) }
    val scope = rememberCoroutineScope()
    val lv by repo.listsVersion.collectAsState()
    val roster = remember(lv) { repo.upnList()?.entries.orEmpty().distinctBy { it.upn } }
    val profiles by repo.guided.profiles.collectAsState(emptyMap())
    val slots by repo.guided.allSlots.collectAsState(emptyMap())
    var q by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf<Guided.State?>(null) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var msg by remember { mutableStateOf("") }
    val types = arrayOf("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "text/csv", "text/comma-separated-values", "text/plain", "application/octet-stream")
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) scope.launch { msg = runCatching { repo.importUpn(u) }.fold({ "✔ $it ناو هێنرا — داتای گیراو پارێزراوە" }, { "هەڵە: ${it.message}" }) }
    }

    fun stateOf(upn: String): Triple<Guided.State, Int, Int> {
        val s = slots[upn].orEmpty(); val (d, t) = Guided.progress(s)
        return Triple(Guided.state(profiles[upn], s), d, t)
    }
    val states = remember(roster, profiles, slots) { roster.associate { it.upn to stateOf(it.upn) } }
    val results = remember(roster, q, filter, states) {
        RosterSearch.search(roster, q).filter { filter == null || states[it.upn]?.first == filter }
    }

    Column(Modifier.fillMaxSize()) {
        if (roster.isEmpty()) {
            Text("هێشتا لیستی پێشمەرگەکان نەهێنراوە. ئێکسڵێک بهێنە کە ناو | UPN | ژمارەی کارتی نیشتمانی تێدا بێت.", color = C.dim, modifier = Modifier.padding(vertical = 12.dp))
            Button(onClick = { pick.launch(types) }) { Icon(Icons.Default.GroupAdd, null); Spacer(Modifier.width(6.dp)); Text("هێنانی لیستی پێشمەرگەکان") }
            if (msg.isNotEmpty()) Text(msg, color = C.dim)
            return@Column
        }
        OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), singleLine = true, leadingIcon = { Icon(Icons.Default.Search, null) },
            placeholder = { Text("گەڕان بە ناو، UPN یان ژمارەی نیشتمانی") },
            trailingIcon = { if (q.isNotEmpty()) IconButton(onClick = { q = "" }) { Icon(Icons.Default.Close, null) } })
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            val counts = states.values.groupingBy { it.first }.eachCount()
            FilterChip(filter == null, { filter = null }, { Text("هەموو (${roster.size})", fontSize = 12.sp) })
            FilterChip(filter == Guided.State.NOT_STARTED, { filter = Guided.State.NOT_STARTED }, { Text("نەکراو ${counts[Guided.State.NOT_STARTED] ?: 0}", fontSize = 12.sp) })
            FilterChip(filter == Guided.State.INCOMPLETE, { filter = Guided.State.INCOMPLETE }, { Text("ناتەواو ${counts[Guided.State.INCOMPLETE] ?: 0}", fontSize = 12.sp) })
            FilterChip(filter == Guided.State.COMPLETE, { filter = Guided.State.COMPLETE }, { Text("تەواو ${counts[Guided.State.COMPLETE] ?: 0}", fontSize = 12.sp) })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (selected.isEmpty()) {
                TextButton(onClick = { selected = states.filterValues { it.first == Guided.State.COMPLETE }.keys }) { Text("هەڵبژاردنی هەموو تەواوەکان") }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { pick.launch(types) }) { Icon(Icons.Default.Refresh, null); Text("نوێکردنەوەی لیست", fontSize = 12.sp) }
            } else {
                Text("${selected.size} هەڵبژێردراو", fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { selected = emptySet() }) { Text("پاشگەزبوونەوە") }
                Button(onClick = { GuidedSelection.upns = selected.toList(); nc.navigate("gexport") }) { Icon(Icons.Default.IosShare, null); Spacer(Modifier.width(4.dp)); Text("هەناردن") }
            }
        }
        if (msg.isNotEmpty()) Text(msg, color = C.dim, fontSize = 12.sp)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
            items(results, key = { it.upn }) { e ->
                val (st, d, t) = states[e.upn] ?: Triple(Guided.State.NOT_STARTED, 0, 0)
                val sel = e.upn in selected
                Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = if (sel) C.accent.copy(alpha = 0.18f) else C.surface),
                    modifier = Modifier.fillMaxWidth().combinedClickable(
                        onClick = { if (selected.isNotEmpty()) selected = if (sel) selected - e.upn else selected + e.upn else nc.navigate("profile/" + Uri.encode(e.upn)) },
                        onLongClick = { selected = if (sel) selected - e.upn else selected + e.upn })) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (selected.isNotEmpty()) Checkbox(sel, { selected = if (sel) selected - e.upn else selected + e.upn })
                        Column(Modifier.weight(1f)) {
                            Text(e.name, fontWeight = FontWeight.Bold)
                            Text("UPN ${e.upn}" + (if (e.group.isNotEmpty()) " · ${e.group}" else ""), color = C.dim, fontSize = 12.sp)
                        }
                        GuidedStateChip(st, d, t)
                    }
                }
            }
        }
    }
}

// ====================================================================== profile
private val FIELD_KU = linkedMapOf("name" to "ناو", "father" to "باوک", "grand" to "باپیر", "mother" to "دایک", "motherFather" to "باوکی دایک",
    "nid" to "ژ. نیشتمانی", "birth" to "لەدایکبوون", "issue" to "دەرچوون", "expiry" to "بەسەرچوون", "fam" to "ژ. خێزانی", "sex" to "ڕەگەز")

/** ✔ ⚠ ✘ for one field of one person (children: the v2 per-field status; others: from the flags). */
fun fieldMark(p: Person, field: String, value: String): Char {
    p.fieldStatus[field]?.let { return it }
    p.nameStatus[field]?.let { return it }
    val fl = p.flags.filter { it.field == field || (field == "name" && it.field == "roster") }
    return when {
        fl.any { it.severity == Severity.ERROR } -> '✘'
        value.isEmpty() -> '✘'
        fl.any { it.severity == Severity.WARN } -> '⚠'
        else -> '✔'
    }
}

private fun valueOf(p: Person, f: String) = when (f) {
    "name" -> p.name; "father" -> p.father; "grand" -> p.grand; "mother" -> p.mother; "motherFather" -> p.motherFather
    "nid" -> p.nid; "birth" -> p.birth; "issue" -> p.issue; "expiry" -> p.expiry; "fam" -> p.fam
    "sex" -> when (p.sex) { "M" -> "نێر"; "F" -> "مێ"; else -> "" }
    else -> ""
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(nc: NavController, upn: String) {
    val ctx = LocalContext.current
    val repo = remember { Repo.get(ctx) }
    val store = repo.guided
    val scope = rememberCoroutineScope()
    val info: UpnInfo? = remember(upn) { store.roster(upn) }
    val profile by store.profileFlow(upn).collectAsState(null)
    val slots by store.slotsFlow(upn).collectAsState(emptyList())
    val lic by repo.license.status.collectAsState()
    var family by remember { mutableStateOf<Family?>(null) }
    LaunchedEffect(slots, profile) { family = runCatching { store.family(upn) }.getOrNull() }
    var setupShown by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<GuidedSlot?>(null) }
    var editing by remember { mutableStateOf<Pair<GuidedSlot, Person?>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf<Exporter.Saved?>(null) }
    var err by remember { mutableStateOf("") }
    val loaded = remember { mutableStateOf(false) }
    LaunchedEffect(profile) { if (!loaded.value) { kotlinx.coroutines.delay(300); loaded.value = true } }
    val needsSetup = profile?.setupDone != true

    Scaffold(topBar = {
        TopAppBar(title = { Text(info?.name ?: upn, maxLines = 1) },
            navigationIcon = { IconButton(onClick = { nc.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null) } },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = C.bg))
    }) { pad ->
        Column(Modifier.padding(pad).padding(horizontal = 16.dp).fillMaxSize().verticalScroll(rememberScrollState())) {
            Card(colors = CardDefaults.cardColors(containerColor = C.surface), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text(info?.name.orEmpty(), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text("UPN: $upn" + (if (!info?.zNo.isNullOrEmpty()) "   ·   ز: ${info!!.zNo}" else ""), color = C.dim)
                    Text("ژمارەی نیشتمانی: ${info?.nid.orEmpty()}", color = C.dim)
                    val (d, t) = Guided.progress(slots)
                    Spacer(Modifier.height(4.dp)); GuidedStateChip(Guided.state(profile, slots), d, t)
                }
            }
            if (!lic.canWork) Text("کاتی کۆدەکە تەواو بووە — گرتنی کارتی نوێ ڕاگیراوە؛ داتاکان دەبینرێن و هەناردە دەکرێن.", color = C.err, fontSize = 13.sp,
                modifier = Modifier.padding(top = 8.dp))
            if (needsSetup && loaded.value) {
                Spacer(Modifier.height(12.dp))
                Button(onClick = { setupShown = true }, enabled = lic.canWork, modifier = Modifier.fillMaxWidth()) { Text("دەستپێکردن: هاوسەر و منداڵەکان دیاری بکە") }
            }
            val counts = HashMap<SlotRole, Int>()
            for (s in slots) {
                val idx = counts.getOrDefault(s.role, 0); counts[s.role] = idx + 1
                val person = family?.members?.firstOrNull { it.nid == s.nid && s.nid.isNotEmpty() }
                SlotCard(s, s.label(idx), person, lic.canWork,
                    onCapture = { side -> nc.navigate("gcap/${s.id}/$side") },
                    onDelete = { toDelete = s }, onEdit = { editing = s to person })
            }
            if (!needsSetup) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                OutlinedButton(onClick = { scope.launch { store.addChild(upn) } }) { Text("+ منداڵ") }
                OutlinedButton(onClick = { scope.launch { store.addWife(upn) } }) { Text("+ هاوسەر") }
            }
            family?.let { f ->
                val fl = f.flags.filter { it.severity != Severity.INFO }
                if (fl.isNotEmpty()) { SectionTitle("تێبینی خێزان"); fl.forEach { FlagLine(it) } }
            }
            if (!needsSetup) ExtraFields(profile, info) { md, mc, mob -> scope.launch { store.saveProfile(upn, md, mc, mob) } }
            Spacer(Modifier.height(8.dp))
            Button(onClick = {
                scope.launch {
                    busy = true; err = ""
                    try {
                        val bytes = store.dossierPdf(upn)
                        saved = withContext(Dispatchers.IO) { Exporter(ctx).saveAs(Guided.fileName(info ?: UpnInfo(upn, upn)), "application/pdf") { it.write(bytes) } }
                    } catch (e: Throwable) { err = e.message ?: "error" }
                    busy = false
                }
            }, enabled = !busy && slots.any { it.frontPath.isNotEmpty() || it.backPath.isNotEmpty() }, modifier = Modifier.fillMaxWidth()) {
                Text("📄 PDFی دۆسیە")
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            saved?.let { r -> TextButton(onClick = { ctx.startActivity(Exporter(ctx).shareIntent(r)) }) { Icon(Icons.Default.Share, null); Text(" ${r.name}") } }
            if (err.isNotEmpty()) Text(err, color = C.err)
            CreditFooter()
        }
    }

    if (setupShown) SetupDialog(onDismiss = { setupShown = false }) { w, c -> setupShown = false; scope.launch { runCatching { store.setup(upn, w, c) } } }
    toDelete?.let { s ->
        AlertDialog(onDismissRequest = { toDelete = null }, title = { Text("سڕینەوەی ${s.role.ku}") },
            text = { Text("ئەم خانەیە و وێنەکانی دەسڕدرێنەوە. دڵنیایت؟") },
            confirmButton = { TextButton(onClick = { scope.launch { store.deleteSlot(s.id) }; toDelete = null }) { Text("بەڵێ، بیسڕەوە", color = C.err) } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("پاشگەزبوونەوە") } })
    }
    editing?.let { (s, p) ->
        EditFieldsDialog(s.role, p, s.edits, onDismiss = { editing = null }) { m -> editing = null; scope.launch { store.saveEdits(s.id, m) } }
    }
}

@Composable
private fun SlotCard(s: GuidedSlot, label: String, p: Person?, canWork: Boolean, onCapture: (String) -> Unit, onDelete: () -> Unit, onEdit: () -> Unit) {
    Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = C.surface), modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                if (p != null) IconButton(onClick = onEdit) { Icon(Icons.Default.Edit, "دەستکاری") }
                if (s.role != SlotRole.PESH) IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, "سڕینەوە", tint = C.err) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SideBox("📷 ڕووی کارت", s.frontPath, canWork, Modifier.weight(1f)) { onCapture("front") }
                SideBox("📷 پشتی کارت", s.backPath, canWork, Modifier.weight(1f)) { onCapture("back") }
            }
            if (p != null) {
                Spacer(Modifier.height(6.dp))
                val fields = when (s.role) {
                    SlotRole.PESH -> listOf("name", "father", "grand", "nid", "birth", "issue", "expiry", "fam")
                    SlotRole.WIFE -> listOf("name", "father", "grand", "nid", "birth", "issue", "expiry", "fam")
                    SlotRole.CHILD -> listOf("name", "father", "grand", "mother", "sex", "nid", "birth", "issue", "expiry", "fam")
                }
                for (f in fields) {
                    val v = valueOf(p, f)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusMark(fieldMark(p, f, v))
                        Text(FIELD_KU[f].orEmpty(), color = C.dim, fontSize = 13.sp, modifier = Modifier.width(92.dp).padding(start = 4.dp))
                        Text(v.ifEmpty { "—" }, fontSize = 14.sp)
                    }
                }
                if (!p.counted && s.role == SlotRole.CHILD) Pill("حیساب ناکرێت: ${p.notCountedReason}", C.dim)
                p.flags.filter { it.severity != Severity.INFO }.forEach { FlagLine(it) }
            }
        }
    }
}

@Composable
private fun SideBox(label: String, path: String, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        if (path.isNotEmpty()) CropImage(File(path), null, Modifier.fillMaxWidth().aspectRatio(1.586f), 500)
        OutlinedButton(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
            Text(if (path.isEmpty()) label else "$label 🔄", fontSize = 12.sp, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun SetupDialog(onDismiss: () -> Unit, onOk: (Int, Int) -> Unit) {
    var wives by remember { mutableIntStateOf(1) }
    var kids by remember { mutableIntStateOf(0) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("زانیاری خێزان") }, text = {
        Column {
            Text("هاوسەری هەیە؟")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0 to "نەخێر", 1 to "١", 2 to "٢").forEach { (n, t) -> FilterChip(wives == n, { wives = n }, { Text(t) }) }
            }
            Spacer(Modifier.height(12.dp))
            Text("چەند منداڵی هەیە؟")
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { if (kids > 0) kids-- }) { Icon(Icons.Default.Remove, null) }
                Text(Guided.kuNum(kids), fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(48.dp), textAlign = TextAlign.Center)
                IconButton(onClick = { if (kids < 12) kids++ }) { Icon(Icons.Default.Add, null) }
            }
        }
    }, confirmButton = { Button(onClick = { onOk(wives, kids) }) { Text("دروستکردن") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("پاشگەزبوونەوە") } })
}

@Composable
private fun ExtraFields(p: GuidedProfile?, info: UpnInfo?, onSave: (String, String, String) -> Unit) {
    var md by remember(p) { mutableStateOf(p?.marriageDate.orEmpty()) }
    var mc by remember(p) { mutableStateOf(p?.contractNo.orEmpty()) }
    var mob by remember(p) { mutableStateOf(p?.mobile?.ifEmpty { info?.mobile.orEmpty() }.orEmpty()) }
    SectionTitle("زانیاری زیادە (ئارەزوومەندانە)")
    OutlinedTextField(md, { md = it }, Modifier.fillMaxWidth(), label = { Text("بەرواری زەواج (YYYY-MM-DD)") }, singleLine = true)
    OutlinedTextField(mc, { mc = it.filter { c -> c.isDigit() } }, Modifier.fillMaxWidth(), label = { Text("ژمارەی گرێبەست (تەنها ژمارە)") }, singleLine = true)
    OutlinedTextField(mob, { mob = it }, Modifier.fillMaxWidth(), label = { Text("مۆبایل") }, singleLine = true)
    TextButton(onClick = { onSave(md, mc, mob) }) { Text("پاشەکەوتکردن") }
}

/** ✏ typed values for one slot; they win over everything read. */
@Composable
fun EditFieldsDialog(role: SlotRole, p: Person?, edits: Map<String, String>, onDismiss: () -> Unit, onOk: (Map<String, String>) -> Unit) {
    val fields = when (role) {
        SlotRole.CHILD -> listOf("name", "mother", "birth", "issue", "expiry", "fam")
        else -> listOf("name", "father", "grand", "mother", "birth", "issue", "expiry", "fam")
    }
    val values = remember { mutableStateMapOf<String, String>().apply { fields.forEach { put(it, edits[it] ?: p?.let { x -> valueOf(x, it) }.orEmpty()) } } }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("✏ دەستکاری") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            fields.forEach { f -> OutlinedTextField(values[f].orEmpty(), { values[f] = it }, Modifier.fillMaxWidth(), label = { Text(FIELD_KU[f].orEmpty()) }, singleLine = true) }
        }
    }, confirmButton = { Button(onClick = {
        val orig = fields.associateWith { f -> edits[f] ?: p?.let { valueOf(it, f) }.orEmpty() }
        onOk(values.filter { (k, v) -> v.trim() != orig[k] || k in edits }.mapValues { it.value.trim() })
    }) { Text("پاشەکەوت") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("پاشگەزبوونەوە") } })
}

// ====================================================================== export
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GuidedExportScreen(nc: NavController) {
    val ctx = LocalContext.current
    val repo = remember { Repo.get(ctx) }
    val scope = rememberCoroutineScope()
    val exporter = remember { Exporter(ctx) }
    var fams by remember { mutableStateOf<List<Family>?>(null) }
    LaunchedEffect(Unit) { fams = repo.guided.families(GuidedSelection.upns) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<Exporter.Saved?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<(suspend () -> Exporter.Saved)?>(null) }

    fun run(block: suspend () -> Exporter.Saved) = scope.launch {
        busy = true; error = null; result = null
        try { result = withContext(Dispatchers.IO) { block() } } catch (e: Throwable) { error = e.message ?: e.javaClass.simpleName }
        busy = false
    }
    val withErrors = fams.orEmpty().filter { Guided.hasErrors(it) }
    fun ask(block: suspend () -> Exporter.Saved) { if (withErrors.isNotEmpty()) pending = block else run(block) }

    Scaffold(topBar = {
        TopAppBar(title = { Text("هەناردنی پێشمەرگەکان") },
            navigationIcon = { IconButton(onClick = { nc.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null) } },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = C.bg))
    }) { pad ->
        Column(Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val f = fams
            if (f == null) { LinearProgressIndicator(Modifier.fillMaxWidth()); return@Column }
            Text("${f.size} خێزان · ${f.sumOf { it.members.size }} کەس", color = C.dim)
            if (withErrors.isNotEmpty()) Card(colors = CardDefaults.cardColors(containerColor = C.err.copy(alpha = 0.15f))) {
                Column(Modifier.padding(12.dp)) {
                    Text("✘ ئەم خێزانانە هەڵەیان تێدایە:", color = C.err, fontWeight = FontWeight.Bold)
                    withErrors.forEach { Text("• " + it.title, color = C.err, fontSize = 13.sp) }
                }
            }
            FilledTonalButton(onClick = { ask { exporter.ministry(f) } }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("ئێکسڵی وەزارەت (٣ شیت)") }
            FilledTonalButton(onClick = { ask { exporter.scanCheck(f) } }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("پاچی Scan_Check") }
            FilledTonalButton(onClick = { ask { exporter.csv(f) } }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("CSV") }
            FilledTonalButton(onClick = { ask { exporter.guidedZip(f) } }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("ZIPی PDF (هەر پێشمەرگەیەک) + index.json") }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            result?.let { r ->
                Text("✔ ${r.name}", color = C.ok)
                Button(onClick = { ctx.startActivity(exporter.shareIntent(r)) }) { Icon(Icons.Default.Share, null); Spacer(Modifier.width(6.dp)); Text("ناردن") }
            }
            error?.let { Text("هەڵە: $it", color = C.err) }
        }
    }
    pending?.let { block ->
        AlertDialog(onDismissRequest = { pending = null }, title = { Text("⚠ هەڵە هەیە") },
            text = { Text("${withErrors.size} خێزان خانەی ✘یان هەیە:\n" + withErrors.joinToString("\n") { "• " + it.title } + "\n\nهەر هەناردە بکرێت؟") },
            confirmButton = { TextButton(onClick = { pending = null; run(block) }) { Text("بەڵێ، هەناردە بکە") } },
            dismissButton = { TextButton(onClick = { pending = null }) { Text("پاشگەزبوونەوە") } })
    }
}

