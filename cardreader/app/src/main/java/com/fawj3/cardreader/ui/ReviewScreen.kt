package com.fawj3.cardreader.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.fawj3.cardreader.R
import com.fawj3.cardreader.core.CardText
import com.fawj3.cardreader.data.Repo

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewScreen(nc: NavController, jobId: Long) {
    val ctx = LocalContext.current
    val repo = remember { Repo.get(ctx) }
    val fams by remember(jobId) { repo.families(jobId) }.collectAsState(initial = emptyList())
    var onlyProblems by rememberSaveable { mutableStateOf(false) }
    var q by rememberSaveable { mutableStateOf("") }
    var group by rememberSaveable { mutableStateOf("") }
    var showMissing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val snack = remember { SnackbarHostState() }
    val importedFmt = stringResource(R.string.imported_n); val failFmt = stringResource(R.string.import_failed)
    val lv by repo.listsVersion.collectAsState()
    val roster = remember(lv) { repo.upnList() }
    val missing = remember(fams, roster) { roster?.missing(fams) ?: emptyList() }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) scope.launch {
            runCatching { repo.importUpn(u) }.onSuccess { snack.showSnackbar(importedFmt.format(it)) }.onFailure { snack.showSnackbar(failFmt.format(it.message)) }
        }
    }

    val shown = fams.filter { f -> !onlyProblems || f.needsReview }.filter { f -> group.isEmpty() || f.info?.group == group }.filter { f ->
        if (q.isBlank()) true else {
            val fq = CardText.fold(q); val digits = q.filter { it.isDigit() }
            f.key.contains(q.trim(), true) || CardText.fold(f.title).contains(fq) && fq.isNotEmpty() || f.upn.contains(q.trim(), true) || f.members.any { p ->
                (digits.length >= 3 && p.nid.contains(digits)) ||
                    (fq.isNotEmpty() && CardText.fold(listOf(p.name, p.father, p.grand).joinToString(" ")).contains(fq))
            }
        }
    }
    Scaffold(snackbarHost = { SnackbarHost(snack) }, topBar = {
        TopAppBar(title = { Text(stringResource(R.string.review)) },
            navigationIcon = { IconButton(onClick = { nc.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null) } },
            actions = {
                IconButton(onClick = { pick.launch(arrayOf("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "text/csv", "text/comma-separated-values", "text/plain", "application/octet-stream")) }) {
                    Icon(Icons.Default.GroupAdd, stringResource(R.string.upn_import)) }
                IconButton(onClick = { nc.navigate("export/$jobId") }) { Icon(Icons.Default.IosShare, stringResource(R.string.export)) } },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = C.bg))
    }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp), singleLine = true,
                leadingIcon = { Icon(Icons.Default.Search, null) }, placeholder = { Text(stringResource(R.string.search)) })
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Switch(onlyProblems, { onlyProblems = it })
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.only_problems))
                Spacer(Modifier.weight(1f))
                Text("${shown.size} / ${fams.size}", color = C.dim)
            }
            val groups = roster?.groups.orEmpty()
            if (groups.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(group.isEmpty(), { group = "" }, label = { Text(stringResource(R.string.all_groups)) })
                groups.forEach { g -> FilterChip(group == g, { group = g }, label = { Text(g) }) }
            }
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (missing.isNotEmpty()) item {
                    Card(colors = CardDefaults.cardColors(containerColor = C.warn.copy(alpha = 0.12f)), modifier = Modifier.fillMaxWidth().clickable { showMissing = !showMissing }) {
                        Column(Modifier.padding(12.dp)) {
                            Text(stringResource(R.string.missing_title, missing.size), color = C.warn, fontWeight = FontWeight.Bold)
                            if (showMissing) missing.forEach { m -> Text(listOf(m.name, m.upn, m.nid, m.group).filter { it.isNotBlank() }.joinToString(" · "), fontSize = 13.sp) }
                        }
                    }
                }
                items(shown, key = { it.key }) { f -> FamilyCard(f, false) { nc.navigate("family/$jobId/${Uri.encode(f.key)}") } }
            }
        }
    }
}
