package com.fawj3.cardreader.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.fawj3.cardreader.R
import com.fawj3.cardreader.data.JobEntity
import com.fawj3.cardreader.data.Repo
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(nc: NavController) {
    val ctx = LocalContext.current
    val repo = remember { Repo.get(ctx) }
    val scope = rememberCoroutineScope()
    val jobs by repo.dao.jobs().collectAsState(initial = emptyList())
    var busy by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<JobEntity?>(null) }
    val lic by repo.license.status.collectAsState()
    val canWork = lic.canWork

    val pdf = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch { busy = true; val id = runCatching { repo.newPdfJob(uri) }.getOrNull(); busy = false; if (id != null) nc.navigate("job/$id") }
    }
    val images = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        if (uris.isNotEmpty()) scope.launch { busy = true; val id = runCatching { repo.newImagesJob(uris) }.getOrNull(); busy = false; if (id != null) nc.navigate("job/$id") }
    }

    Scaffold(bottomBar = { CreditFooter(Modifier.navigationBarsPadding()) }, topBar = {
        TopAppBar(title = { Text(stringResource(R.string.app_name), fontWeight = FontWeight.Bold) },
            actions = {
                Pill(if (repo.settings.geminiReady) stringResource(R.string.online_badge) else stringResource(R.string.offline_badge),
                    if (repo.settings.geminiReady) C.accent else C.ok)
                IconButton(onClick = { nc.navigate("settings") }) { Icon(Icons.Default.Settings, stringResource(R.string.settings)) }
            }, colors = TopAppBarDefaults.topAppBarColors(containerColor = C.bg))
    }) { pad ->
        Column(Modifier.padding(pad).padding(horizontal = 16.dp).fillMaxSize()) {
            LicenseBanner { nc.navigate("settings") }
            var tab by rememberSaveable { mutableIntStateOf(0) }
            TabRow(tab, containerColor = C.bg, modifier = Modifier.padding(vertical = 4.dp)) {
                Tab(tab == 0, { tab = 0 }, text = { Text("کارەکان (PDF/وێنە)") })
                Tab(tab == 1, { tab = 1 }, text = { Text("پێشمەرگەکان") })
            }
            if (tab == 1) { RosterTab(nc); return@Column }
            Spacer(Modifier.height(8.dp))
            BigButton(stringResource(R.string.pick_pdf), { Icon(Icons.Default.PictureAsPdf, null) }, Modifier.fillMaxWidth(), canWork) {
                pdf.launch(arrayOf("application/pdf"))
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BigButton(stringResource(R.string.pick_images), { Icon(Icons.Default.PhotoLibrary, null) }, Modifier.weight(1f), canWork) {
                    images.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
                BigButton(stringResource(R.string.camera), { Icon(Icons.Default.PhotoCamera, null) }, Modifier.weight(1f), canWork) {
                    scope.launch { runCatching { repo.newCameraJob() }.onSuccess { nc.navigate("camera/$it") } }
                }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 12.dp))
            SectionTitle(stringResource(R.string.recent_jobs), Modifier.padding(top = 12.dp))
            if (jobs.isEmpty()) Text(stringResource(R.string.no_jobs), color = C.dim)
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                items(jobs, key = { it.id }) { j ->
                    Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = C.surface),
                        modifier = Modifier.fillMaxWidth().combinedClickable(
                            onClick = { nc.navigate(if (j.status == JobEntity.STATUS_DONE) "review/${j.id}" else "job/${j.id}") },
                            onLongClick = { toDelete = j })) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(when (j.sourceType) { "pdf" -> Icons.Default.PictureAsPdf; "camera" -> Icons.Default.PhotoCamera; else -> Icons.Default.Image }, null, tint = C.accent)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(j.title, fontWeight = FontWeight.Bold, maxLines = 1)
                                Text(SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(j.createdAt)) + " · " +
                                    stringResource(R.string.job_pages, j.pageCount), color = C.dim, fontSize = 12.sp)
                            }
                            StatusPill(j.status)
                            IconButton(onClick = { nc.navigate("job/${j.id}") }) { Icon(Icons.Default.Timeline, null, tint = C.dim) }
                        }
                    }
                }
            }
        }
    }
    toDelete?.let { j ->
        AlertDialog(onDismissRequest = { toDelete = null }, title = { Text(stringResource(R.string.delete_job)) },
            text = { Text(stringResource(R.string.delete_job_q) + "\n\n" + j.title) },
            confirmButton = { TextButton(onClick = { scope.launch { repo.deleteJob(j.id) }; toDelete = null }) { Text(stringResource(R.string.yes_delete), color = C.err) } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text(stringResource(R.string.cancel)) } })
    }
}

@Composable
fun StatusPill(s: String) = when (s) {
    JobEntity.STATUS_RUNNING -> Pill(stringResource(R.string.status_running), C.accent)
    JobEntity.STATUS_PAUSED -> Pill(stringResource(R.string.status_paused), C.warn)
    JobEntity.STATUS_DONE -> Pill(stringResource(R.string.status_done), C.ok)
    JobEntity.STATUS_STOPPED -> Pill(stringResource(R.string.status_stopped), C.err)
    else -> Pill(stringResource(R.string.status_queued), C.dim)
}
