package com.fawj3.cardreader.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.MergeType
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.fawj3.cardreader.R
import com.fawj3.cardreader.core.*
import com.fawj3.cardreader.data.Files
import com.fawj3.cardreader.data.Repo
import com.fawj3.cardreader.export.Names
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FamilyScreen(nc: NavController, jobId: Long, key: String) {
    val ctx = LocalContext.current
    val repo = remember { Repo.get(ctx) }
    val scope = rememberCoroutineScope()
    val fams by remember(jobId) { repo.families(jobId) }.collectAsState(initial = null)
    val snack = remember { SnackbarHostState() }
    val deletedMsg = stringResource(R.string.deleted); val undoMsg = stringResource(R.string.undo)
    val all = fams
    if (all == null) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }; return }
    // a family can be renamed by edits (e.g. its people moved): fall back to the one that now holds its first member
    val fam = all.firstOrNull { it.key == key }
    var mergeFor by remember { mutableStateOf<Person?>(null) }
    var moveFor by remember { mutableStateOf<Person?>(null) }

    fun edit(nid: String, ch: (PersonEdit) -> PersonEdit) = scope.launch { repo.editPerson(jobId, nid, ch) }
    fun editF(ch: (FamilyEdit) -> FamilyEdit) = scope.launch { repo.editFamily(jobId, key, ch) }

    Scaffold(snackbarHost = { SnackbarHost(snack) }, topBar = {
        TopAppBar(title = { Text(fam?.title?.ifEmpty { null } ?: stringResource(R.string.family), maxLines = 1) },
            navigationIcon = { IconButton(onClick = { nc.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null) } },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = C.bg))
    }) { pad ->
        if (fam == null) { Text(stringResource(R.string.unknown_family), Modifier.padding(pad).padding(16.dp)); return@Scaffold }
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { FamilyHeader(fam, repo, ::editF) }
            items(fam.members, key = { it.nid }) { p ->
                val state = rememberSwipeToDismissBoxState(confirmValueChange = { v ->
                    if (v != SwipeToDismissBoxValue.Settled) {
                        edit(p.nid) { it.copy(deleted = true) }
                        scope.launch {
                            if (snack.showSnackbar(deletedMsg + ": " + p.nid, undoMsg, duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed)
                                repo.editPerson(jobId, p.nid) { it.copy(deleted = false) }
                        }
                        true
                    } else false
                })
                SwipeToDismissBox(state, backgroundContent = {
                    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)).background(C.err.copy(alpha = 0.25f)).padding(20.dp), contentAlignment = Alignment.CenterEnd) {
                        Icon(Icons.Default.Delete, null, tint = C.err)
                    }
                }) {
                    PersonCard(jobId, p,
                        onEdit = { f, v -> edit(p.nid) { e -> e.copy(fields = e.fields + (f to v)) } },
                        onRole = { r -> edit(p.nid) { it.copy(role = r.code) } },
                        onMerge = { mergeFor = p }, onMove = { moveFor = p },
                        onDelete = { edit(p.nid) { it.copy(deleted = true) } })
                }
            }
        }
    }

    mergeFor?.let { src ->
        val others = all.flatMap { it.members }.filter { it.nid != src.nid }
            .sortedBy { if (fam?.members?.contains(it) == true) 0 else 1 }
        PickDialog(stringResource(R.string.merge_into), others.map { "${ltr(it.nid)} · ${Names.full(it).ifEmpty { "—" }}" }, onDismiss = { mergeFor = null }) { i ->
            edit(src.nid) { it.copy(mergedInto = others[i].nid) }; mergeFor = null
        }
    }
    moveFor?.let { p ->
        var newKey by remember { mutableStateOf("") }
        val keys = all.map { it.key }.filter { it != key }
        AlertDialog(onDismissRequest = { moveFor = null }, title = { Text(stringResource(R.string.move_to)) }, text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(newKey, { newKey = it.uppercase().trim() }, label = { Text(stringResource(R.string.new_family_no)) }, singleLine = true)
                keys.forEach { k ->
                    val f = all.first { it.key == k }
                    TextButton(onClick = { edit(p.nid) { it.copy(fam = k) }; moveFor = null }) {
                        Text("${ltr(if (k.startsWith("?")) "—" else k.substringBefore('#'))} · ${f.title.ifEmpty { f.members.first().firstName }}", fontSize = 13.sp)
                    }
                }
            }
        }, confirmButton = { TextButton(enabled = newKey.isNotEmpty(), onClick = { edit(p.nid) { it.copy(fam = newKey) }; moveFor = null }) { Text(stringResource(R.string.ok)) } },
            dismissButton = { TextButton(onClick = { moveFor = null }) { Text(stringResource(R.string.cancel)) } })
    }
}

@Composable
private fun FamilyHeader(f: Family, repo: Repo, edit: (( FamilyEdit) -> FamilyEdit) -> Unit) {
    val upn = remember(f.key) { repo.upnList() }
    Card(colors = CardDefaults.cardColors(containerColor = C.surface)) {
        Column(Modifier.padding(12.dp)) {
            Text(ltr(if (f.key.startsWith("?")) stringResource(R.string.unknown_family) else f.key.substringBefore('#')), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
            f.info?.let { i -> Text("✔ " + stringResource(R.string.in_list) + ": " + listOf(i.name, i.rank, i.group, i.unit).filter { it.isNotBlank() }.joinToString(" · "), color = C.accent, fontSize = 13.sp) }
            f.flags.forEach { FlagLine(it) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EditField(stringResource(R.string.upn), f.upn, Modifier.weight(1f)) { v -> edit { it.copy(upn = v) } }
                EditField(stringResource(R.string.mobile), f.mobile, Modifier.weight(1f), KeyboardType.Phone) { v -> edit { it.copy(mobile = v) } }
            }
            if (upn != null && (f.info == null || f.infoPicked || f.flags.any { it.code == "list_by_name" })) {
                var pick by remember { mutableStateOf(false) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (f.info == null) Text(stringResource(R.string.pesh_not_in_list), color = C.warn, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    else if (f.infoPicked) Text(stringResource(R.string.picked_from_roster), color = C.dim, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    else Spacer(Modifier.weight(1f))
                    if (f.infoPicked) TextButton(onClick = { edit { it.copy(rosterNid = "") } }) { Text(stringResource(R.string.clear_pick)) }
                    TextButton(onClick = { pick = true }) { Icon(Icons.Default.PersonSearch, null); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.pick_from_roster), fontSize = 13.sp) }
                }
                if (pick) RosterPicker(upn.entries, onDismiss = { pick = false }) { e -> edit { it.copy(rosterNid = e.nid) }; pick = false }
            }
            if (f.children.isNotEmpty()) ChildrenTable(f)
            if (f.wife != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EditField(stringResource(R.string.marriage_date), f.marriageDate, Modifier.weight(1f)) { v -> edit { it.copy(marriageDate = normDate(v)) } }
                EditField(stringResource(R.string.contract_no), f.contractNo, Modifier.weight(1f)) { v -> edit { it.copy(contractNo = v) } }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(f.newlyMarried, { v -> edit { it.copy(newlyMarried = v) } })
                Text(stringResource(R.string.newly_married))
            }
        }
    }
}

/** Searchable roster list (name, UPN or number). */
@Composable
private fun RosterPicker(entries: List<com.fawj3.cardreader.export.UpnInfo>, onDismiss: () -> Unit, onPick: (com.fawj3.cardreader.export.UpnInfo) -> Unit) {
    var q by remember { mutableStateOf("") }
    val shown = remember(q, entries) {
        val fq = CardText.fold(q); val dq = CardText.asciiDigits(q).trim()
        entries.filter { e -> q.isBlank() || CardText.fold(e.name).contains(fq) || e.upn.contains(dq, true) || (dq.length >= 3 && e.nid.contains(dq)) }.take(200)
    }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(R.string.pick_from_roster)) }, text = {
        Column {
            OutlinedTextField(q, { q = it }, singleLine = true, label = { Text(stringResource(R.string.search_roster)) }, modifier = Modifier.fillMaxWidth())
            LazyColumn(Modifier.heightIn(max = 380.dp)) {
                items(shown) { e ->
                    TextButton(onClick = { onPick(e) }, Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth()) {
                            Text(e.name, fontWeight = FontWeight.Bold)
                            Text(ltr(listOf(e.upn, e.nid).filter { it.isNotBlank() }.joinToString(" · ")), fontSize = 12.sp, color = C.dim, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            }
        }
    }, confirmButton = {}, dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } })
}

/** The four child fields that matter most, with ✔ ⚠ ✘ each. */
@Composable
private fun ChildrenTable(f: Family) {
    Spacer(Modifier.height(6.dp))
    Text(stringResource(R.string.children_table), color = C.accent, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    val head = listOf(stringResource(R.string.f_name), stringResource(R.string.f_nid), stringResource(R.string.f_birth), stringResource(R.string.f_issue), stringResource(R.string.f_expiry))
    Row(Modifier.fillMaxWidth()) { head.forEachIndexed { i, h -> Text(h, Modifier.weight(if (i == 1) 1.6f else 1f), fontSize = 11.sp, color = C.dim) } }
    for (c in f.children) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(c.firstName.ifEmpty { "—" }, Modifier.weight(1f), fontSize = 12.sp, color = if (c.counted) Color.Unspecified else C.dim)
            for ((k, v, w) in listOf(Triple("nid", c.nid, 1.6f), Triple("birth", c.birth, 1f), Triple("issue", c.issue, 1f), Triple("expiry", c.expiry, 1f))) {
                val st = c.fieldStatus[k]
                Text(ltr((st?.toString() ?: "") + " " + v.ifEmpty { "—" }), Modifier.weight(w), fontSize = 11.sp, fontFamily = FontFamily.Monospace,
                    color = when (st) { '✔' -> C.ok; '⚠' -> C.warn; '✘' -> C.err; else -> C.dim })
            }
        }
    }
}

/** Accepts 2008/6/1, 1-6-2008, 2008-06-01 … → 2008-06-01 */
fun normDate(s: String): String {
    val t = CardText.asciiDigits(s.trim())
    Regex("^(\\d{4})\\D(\\d{1,2})\\D(\\d{1,2})$").find(t)?.let { m ->
        val (y, mo, d) = m.destructured; if (Dates.valid(y.toInt(), mo.toInt(), d.toInt())) return Dates.iso(y.toInt(), mo.toInt(), d.toInt()) }
    Regex("^(\\d{1,2})\\D(\\d{1,2})\\D(\\d{4})$").find(t)?.let { m ->
        val (d, mo, y) = m.destructured; if (Dates.valid(y.toInt(), mo.toInt(), d.toInt())) return Dates.iso(y.toInt(), mo.toInt(), d.toInt()) }
    return t
}

@Composable
fun EditField(label: String, value: String, modifier: Modifier = Modifier, kb: KeyboardType = KeyboardType.Text,
              flagged: Severity? = null, onSave: (String) -> Unit) {
    var t by remember(value) { mutableStateOf(value) }
    val changed = t.trim() != value
    OutlinedTextField(t, { t = it }, modifier, label = { Text(label, fontSize = 12.sp) }, singleLine = true,
        isError = flagged == Severity.ERROR,
        colors = if (flagged == Severity.WARN) OutlinedTextFieldDefaults.colors(unfocusedBorderColor = C.warn, focusedBorderColor = C.warn) else OutlinedTextFieldDefaults.colors(),
        keyboardOptions = KeyboardOptions(keyboardType = kb), keyboardActions = KeyboardActions(onDone = { if (changed) onSave(t.trim()) }),
        trailingIcon = if (changed) ({ IconButton(onClick = { onSave(t.trim()) }) { Icon(Icons.Default.Check, null, tint = C.ok) } }) else null)
}

@Composable
private fun PersonCard(jobId: Long, p: Person, onEdit: (String, String) -> Unit, onRole: (Role) -> Unit,
                       onMerge: () -> Unit, onMove: () -> Unit, onDelete: () -> Unit) {
    val ctx = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    var roleMenu by remember { mutableStateOf(false) }
    fun sev(field: String) = p.flags.filter { it.field == field && it.severity != Severity.INFO }.maxByOrNull { it.severity.ordinal }?.severity
    Card(colors = CardDefaults.cardColors(containerColor = C.surface), shape = RoundedCornerShape(12.dp)) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box {
                    AssistChip(onClick = { roleMenu = true }, label = { Text(roleName(p.role), fontWeight = FontWeight.Bold) },
                        leadingIcon = { Icon(Icons.Default.Person, null) })
                    DropdownMenu(roleMenu, { roleMenu = false }) {
                        Role.entries.forEach { r -> DropdownMenuItem(text = { Text(roleName(r)) }, onClick = { onRole(r); roleMenu = false }) }
                    }
                }
                Spacer(Modifier.width(8.dp))
                Text(ltr(p.nid), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                if (!p.counted) { Pill(stringResource(R.string.not_counted) + " · " + p.notCountedReason, C.dim); Spacer(Modifier.width(4.dp)) }
                if (p.nameEngine.isNotEmpty()) Pill(when (p.nameEngine) { "gemini" -> stringResource(R.string.engine_gemini); "user" -> stringResource(R.string.engine_user)
                        "roster" -> stringResource(R.string.engine_roster); "mrz" -> stringResource(R.string.engine_mrz); else -> stringResource(R.string.engine_tesseract) },
                    when (p.nameEngine) { "gemini" -> C.accent; "user", "roster" -> C.ok; else -> C.warn })
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, null) }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.merge_into)) }, leadingIcon = { Icon(Icons.AutoMirrored.Filled.MergeType, null) }, onClick = { menu = false; onMerge() })
                        DropdownMenuItem(text = { Text(stringResource(R.string.move_to)) }, leadingIcon = { Icon(Icons.AutoMirrored.Filled.DriveFileMove, null) }, onClick = { menu = false; onMove() })
                        DropdownMenuItem(text = { Text(stringResource(R.string.delete_person), color = C.err) }, leadingIcon = { Icon(Icons.Default.Delete, null, tint = C.err) }, onClick = { menu = false; onDelete() })
                    }
                }
            }
            // where the values were read
            if (p.frontPage >= 0 && p.frontNid != null && !Files.fieldCrop(ctx, jobId, p.frontPage, p.frontNid!!, "name").exists()) {
                val f = Files.nameCrop(ctx, jobId, p.frontPage, p.frontNid!!)
                CropImage(if (f.exists()) f else Files.pageImage(ctx, jobId, p.frontPage), if (f.exists()) null else p.nameBox, Modifier.fillMaxWidth().heightIn(max = 150.dp))
            }
            if (p.backPage >= 0 && p.mrzBox != null) {
                Spacer(Modifier.height(4.dp))
                CropImage(Files.pageImage(ctx, jobId, p.backPage), p.mrzBox!!.let { Box(it.x0 - 10, it.y0 - 10, it.x1 + 10, it.y1 + 10) }, Modifier.fillMaxWidth().heightIn(max = 70.dp))
            }
            if (p.backPage >= 0 && p.backBox != null && p.mrzBox != null) {
                // header of the back (dates + family number)
                val b = p.backBox!!; val m = p.mrzBox!!
                CropImage(Files.pageImage(ctx, jobId, p.backPage), Box(b.x0, b.y0, b.x1, m.y0), Modifier.fillMaxWidth().heightIn(max = 110.dp).padding(top = 4.dp))
            }
            Spacer(Modifier.height(6.dp))
            val fields = listOf(Triple("name", "name", R.string.f_name), Triple("father", "father", R.string.f_father), Triple("grand", "grandfather", R.string.f_grand),
                Triple("mother", "mother", R.string.f_mother), Triple("motherFather", "mother_father", R.string.f_mother_father))
            val hasFieldCrops = p.frontPage >= 0 && p.frontNid != null && Files.fieldCrop(ctx, jobId, p.frontPage, p.frontNid!!, "name").exists()
            for ((field, cropName, label) in fields) {
                val value = when (field) { "name" -> p.name; "father" -> p.father; "grand" -> p.grand; "mother" -> p.mother; else -> p.motherFather }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (hasFieldCrops) {
                        val cf = Files.fieldCrop(ctx, jobId, p.frontPage, p.frontNid!!, cropName)
                        if (cf.exists()) CropImage(cf, null, Modifier.weight(1f).heightIn(max = 48.dp)) else Spacer(Modifier.weight(1f))
                    }
                    StatusMark(p.nameStatus[field])
                    EditField(stringResource(label), value, Modifier.weight(1f), flagged = sev(field)) { onEdit(field, it) }
                }
            }
            if (p.mrzName.isNotEmpty()) Text(stringResource(R.string.f_mrz) + ": " + ltr(p.mrzName), color = C.dim, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                EditField(stringResource(R.string.f_birth), p.birth, Modifier.weight(1f), KeyboardType.Number, sev("birth")) { onEdit("birth", normDate(it)) }
                EditField(stringResource(R.string.f_issue), p.issue, Modifier.weight(1f), KeyboardType.Number, sev("issue")) { onEdit("issue", normDate(it)) }
                EditField(stringResource(R.string.f_expiry), p.expiry, Modifier.weight(1f), KeyboardType.Number, sev("expiry")) { onEdit("expiry", normDate(it)) }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(p.sex == "M", { onEdit("sex", "M") }, label = { Text(stringResource(R.string.male)) })
                FilterChip(p.sex == "F", { onEdit("sex", "F") }, label = { Text(stringResource(R.string.female)) })
                EditField(stringResource(R.string.f_fam), p.fam, Modifier.weight(1f), flagged = sev("fam")) { onEdit("fam", it.uppercase()) }
            }
            if (p.issueFlag.isNotEmpty() && p.issueFlag != "ok") Text(stringResource(R.string.f_issue) + ": " + p.issueFlag, color = C.warn, fontSize = 12.sp)
            p.flags.forEach { fl ->
                val field = fl.field
                val cur = when (field) { "name" -> p.name; "father" -> p.father; "grand" -> p.grand; "mother" -> p.mother; else -> "" }
                FlagLine(fl, field?.let { f -> { onEdit(f, fl.suggestion!!) } },
                    if (field != null && field in setOf("name", "father", "grand", "mother")) { a -> onEdit(field, (listOf(a) + cur.trim().split(' ').drop(1)).joinToString(" ").trim()) } else null)
            }
        }
    }
}

@Composable
fun roleName(r: Role) = when (r) {
    Role.PESHMERGA -> stringResource(R.string.role_s); Role.WIFE -> stringResource(R.string.role_w); Role.CHILD -> stringResource(R.string.role_c)
}

@Composable
fun PickDialog(title: String, options: List<String>, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title) }, text = {
        LazyColumn(Modifier.heightIn(max = 420.dp)) {
            items(options.size) { i -> TextButton(onClick = { onPick(i) }, Modifier.fillMaxWidth()) { Text(options[i], fontSize = 13.sp) } }
        }
    }, confirmButton = {}, dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } })
}
