package com.fawj3.cardreader.ui

import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.fawj3.cardreader.R
import com.fawj3.cardreader.data.Repo
import com.fawj3.cardreader.export.Exporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportScreen(nc: NavController, jobId: Long) {
    val ctx = LocalContext.current
    val repo = remember { Repo.get(ctx) }
    val scope = rememberCoroutineScope()
    val fams by remember(jobId) { repo.families(jobId) }.collectAsState(initial = emptyList())
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<Exporter.Saved?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val exporter = remember { Exporter(ctx) }
    val people = fams.sumOf { it.members.size }
    val review = fams.sumOf { f -> f.members.count { it.needsReview } }

    fun run(block: suspend () -> Exporter.Saved) = scope.launch {
        busy = true; error = null; result = null
        try { result = withContext(Dispatchers.IO) { block() } } catch (e: Throwable) { error = e.message ?: e.javaClass.simpleName }
        busy = false
    }

    Scaffold(topBar = {
        TopAppBar(title = { Text(stringResource(R.string.export)) },
            navigationIcon = { IconButton(onClick = { nc.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null) } },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = C.bg))
    }) { pad ->
        Column(Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Card(colors = CardDefaults.cardColors(containerColor = C.err.copy(alpha = 0.15f))) {
                Text(stringResource(R.string.export_warning), Modifier.padding(14.dp), color = C.err, fontWeight = FontWeight.Bold)
            }
            Text(stringResource(R.string.export_summary, fams.size, people, review), color = C.dim)
            if (review > 0) Text(stringResource(R.string.export_unreviewed, review), color = C.warn, fontSize = 13.sp)
            ExportButton(stringResource(R.string.export_ministry), Icons.Default.TableChart, !busy) { run { exporter.ministry(fams) } }
            ExportButton(stringResource(R.string.export_scancheck), Icons.Default.Description, !busy) { run { exporter.scanCheck(fams) } }
            ExportButton(stringResource(R.string.export_pdfzip), Icons.Default.FolderZip, !busy) { run { exporter.pdfZip(jobId, fams) } }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ExportButton(stringResource(R.string.export_csv), Icons.Default.GridOn, !busy, Modifier.weight(1f)) { run { exporter.csv(fams) } }
                ExportButton(stringResource(R.string.export_json), Icons.Default.DataObject, !busy, Modifier.weight(1f)) { run { exporter.json(fams) } }
            }
            ExportButton(stringResource(R.string.export_debug), Icons.Default.BugReport, !busy) { run { exporter.debug(repo.pageResults(jobId).first()) } }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            result?.let { r ->
                Card(colors = CardDefaults.cardColors(containerColor = C.ok.copy(alpha = 0.12f))) {
                    Column(Modifier.padding(14.dp)) {
                        Text(stringResource(R.string.saved_to, r.name), color = C.ok)
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = { ctx.startActivity(exporter.shareIntent(r)) }) { Icon(Icons.Default.Share, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.share)) }
                    }
                }
            }
            error?.let { Text(stringResource(R.string.export_failed, it), color = C.err) }
        }
    }
}

@Composable
private fun ExportButton(text: String, icon: ImageVector, enabled: Boolean, modifier: Modifier = Modifier.fillMaxWidth(), onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick, enabled = enabled, modifier = modifier.heightIn(min = 56.dp), shape = RoundedCornerShape(12.dp)) {
        Icon(icon, null); Spacer(Modifier.width(8.dp)); Text(text, Modifier.weight(1f))
    }
}
