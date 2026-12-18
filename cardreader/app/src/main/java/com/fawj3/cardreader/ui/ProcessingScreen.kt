package com.fawj3.cardreader.ui

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.fawj3.cardreader.R
import com.fawj3.cardreader.core.Family
import com.fawj3.cardreader.data.JobEntity
import com.fawj3.cardreader.data.Json
import com.fawj3.cardreader.data.PageEntity
import com.fawj3.cardreader.data.Repo
import com.fawj3.cardreader.export.Names
import com.fawj3.cardreader.work.Jobs
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProcessingScreen(nc: NavController, jobId: Long) {
    val ctx = LocalContext.current
    val repo = remember { Repo.get(ctx) }
    val scope = rememberCoroutineScope()
    val job by repo.dao.job(jobId).collectAsState(initial = null)
    val pages by repo.dao.pages(jobId).collectAsState(initial = emptyList())
    val fams by remember(jobId) { repo.families(jobId) }.collectAsState(initial = emptyList())
    val aiInfo by remember(jobId) { WorkManager.getInstance(ctx).getWorkInfosForUniqueWorkFlow(Jobs.aiName(jobId)) }
        .collectAsState(initial = emptyList())
    val aiErr = remember(aiInfo) { ctx.getSharedPreferences("ai_status", Context.MODE_PRIVATE).getString("err", "") ?: "" }

    val total = maxOf(job?.pageCount ?: 0, pages.size)
    val done = pages.count { it.status != PageEntity.PENDING }
    val failed = pages.count { it.status == PageEntity.FAILED }
    val recent = pages.filter { it.status == PageEntity.DONE }.sortedByDescending { it.doneAt }.take(5)
    val avg = if (recent.isNotEmpty()) recent.map { it.millis }.average() else 0.0
    val remainingMin = ((total - done) * avg / 60000.0)
    val last = pages.filter { it.status != PageEntity.PENDING }.maxByOrNull { it.doneAt }
    val lastRes = remember(last?.resultJson) { last?.let { runCatching { Json.page(it.resultJson) }.getOrNull() } }
    val running = job?.status == JobEntity.STATUS_RUNNING || job?.status == JobEntity.STATUS_QUEUED

    Scaffold(topBar = {
        TopAppBar(title = { Text(job?.title ?: "", maxLines = 1) },
            navigationIcon = { IconButton(onClick = { nc.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null) } },
            actions = { if (job?.sourceType == "camera") IconButton(onClick = { nc.navigate("camera/$jobId") }) { Icon(Icons.Default.PhotoCamera, null) } },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = C.bg))
    }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = C.surface)) {
                    Column(Modifier.padding(16.dp)) {
                        Text(stringResource(R.string.page_x_of_y, done, total), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        if (done < total && avg > 0) Text(
                            if (remainingMin < 1) stringResource(R.string.remaining_less_min) else stringResource(R.string.remaining_min, Math.ceil(remainingMin).toInt()),
                            color = C.dim)
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(progress = { if (total == 0) 0f else done.toFloat() / total }, Modifier.fillMaxWidth().height(8.dp))
                        if (failed > 0) Text(stringResource(R.string.failed_pages, failed), color = C.err, modifier = Modifier.padding(top = 6.dp))
                        Spacer(Modifier.height(10.dp))
                        val canWork = repo.license.status.collectAsState().value.canWork
                        if (!canWork) Text(stringResource(R.string.lic_blocked), color = C.err, fontSize = 13.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (running && done < total) {
                                OutlinedButton(onClick = { scope.launch { repo.dao.setStatus(jobId, JobEntity.STATUS_PAUSED); Jobs.stop(ctx, jobId) } }) {
                                    Icon(Icons.Default.Pause, null); Text(stringResource(R.string.pause)) }
                                OutlinedButton(onClick = { scope.launch { repo.dao.setStatus(jobId, JobEntity.STATUS_STOPPED); Jobs.stop(ctx, jobId) } },
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = C.err)) { Icon(Icons.Default.Stop, null); Text(stringResource(R.string.stop)) }
                            } else if (done < total) {
                                Button(enabled = canWork, onClick = { scope.launch { repo.dao.setStatus(jobId, JobEntity.STATUS_QUEUED); Jobs.start(ctx, jobId) } }) {
                                    Icon(Icons.Default.PlayArrow, null); Text(stringResource(R.string.resume)) }
                            }
                            if (failed > 0 && !(running && done < total)) OutlinedButton(enabled = canWork, onClick = { scope.launch {
                                repo.dao.retryFailed(jobId); repo.dao.setStatus(jobId, JobEntity.STATUS_QUEUED); Jobs.start(ctx, jobId) } }) {
                                Text(stringResource(R.string.retry_failed)) }
                        }
                        val ai = aiInfo.firstOrNull()
                        if (ai != null && ai.state == WorkInfo.State.RUNNING) {
                            val d = ai.progress.getInt("done", 0); val t = ai.progress.getInt("total", 0)
                            Text(stringResource(R.string.ai_progress, d, t), color = C.accent, modifier = Modifier.padding(top = 8.dp))
                        }
                        if (canWork && repo.settings.geminiReady && done > 0 && ai?.state != WorkInfo.State.RUNNING && ai?.state != WorkInfo.State.ENQUEUED)
                            TextButton(onClick = { Jobs.startAi(ctx, jobId) }) { Icon(Icons.Default.AutoAwesome, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.run_ai_now)) }
                        if (aiErr.isNotEmpty() && ai?.state == WorkInfo.State.FAILED) Text(stringResource(R.string.ai_error, aiErr), color = C.err, fontSize = 12.sp)
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { nc.navigate("review/$jobId") }, Modifier.weight(1f)) { Text(stringResource(R.string.go_review)) }
                            Button(onClick = { nc.navigate("export/$jobId") }, Modifier.weight(1f)) { Text(stringResource(R.string.go_export)) }
                        }
                    }
                }
            }
            if (last != null) item {
                Card(colors = CardDefaults.cardColors(containerColor = C.surface)) {
                    Column(Modifier.padding(12.dp)) {
                        Text(stringResource(R.string.last_page) + " — " + (last.page + 1), fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        Row {
                            PageThumb(jobId, last.page, Modifier.width(110.dp).heightIn(max = 160.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                if (last.status == PageEntity.FAILED) Text(last.error, color = C.err, fontSize = 12.sp)
                                val r = lastRes
                                if (r != null && r.backs.isEmpty() && r.fronts.isEmpty()) Text(stringResource(R.string.nothing_found), color = C.warn)
                                r?.backs?.forEach { b ->
                                    val m = b.mrz
                                    Text(ltr(m.nid ?: "????????????"), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    Text("DOB ${m.birth ?: "—"} ${if (m.okBirth) "✔" else "✘"} · EXP ${m.expiry ?: "—"} ${if (m.okExpiry) "✔" else "✘"}",
                                        fontSize = 12.sp, color = if (m.okBirth && m.okExpiry) C.ok else C.warn)
                                    Text("${b.issueTxt ?: b.dates.firstOrNull() ?: "—"} · ${b.fam ?: "—"} · ${m.name ?: ""} · ${m.docNo ?: ""}", fontSize = 12.sp, color = C.dim)
                                    Spacer(Modifier.height(4.dp))
                                }
                                r?.fronts?.forEach { f ->
                                    val n = f.namesAi ?: f.names
                                    Text("${ltr(f.nid)} ${f.docNo?.let { "· " + it } ?: ""} · ${listOfNotNull(n?.name, n?.father, n?.grand).joinToString(" ")}", fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
            item {
                // per page: cards found by colour, fronts, backs and how many became a front+back pair
                var open by remember { mutableStateOf(false) }
                val results by remember(jobId) { repo.pageResults(jobId) }.collectAsState(initial = emptyList())
                val people = fams.flatMap { it.members }
                val rows = results.sortedBy { it.page }.map { r ->
                    val pairs = people.count { it.hasFront && it.hasBack && (it.frontPage == r.page || it.backPage == r.page) }
                    listOf(r.page + 1, r.cards, r.fronts.size, r.backs.size, pairs)
                }
                val odd = rows.count { it[2] != it[3] || it[4] < maxOf(it[2], it[3]) }
                TextButton(onClick = { open = !open }) {
                    Text(stringResource(R.string.page_counts_title) + if (odd > 0) " · ⚠ $odd" else "", color = if (odd > 0) C.warn else C.dim, fontSize = 13.sp)
                }
                if (open) Column {
                    rows.forEach { r ->
                        val bad = r[2] != r[3] || r[4] < maxOf(r[2], r[3])
                        Text(stringResource(R.string.page_counts, r[0], r[1], r[2], r[3], r[4]), fontSize = 12.sp, color = if (bad) C.warn else C.dim)
                    }
                }
            }
            item { SectionTitle(stringResource(R.string.families_n, fams.size)) }
            val touched = { f: Family -> last != null && f.members.any { it.backPage == last.page || it.frontPage == last.page } }
            val ordered = fams.sortedByDescending { touched(it) }
            items(ordered, key = { it.key }) { f -> FamilyCard(f, touched(f)) { nc.navigate("family/$jobId/${Uri.encode(f.key)}") } }
        }
    }
}

@Composable
fun FamilyCard(f: Family, highlight: Boolean, onClick: () -> Unit) {
    val problems = f.members.sumOf { p -> p.flags.count { it.severity != com.fawj3.cardreader.core.Severity.INFO } } + f.flags.size
    Card(colors = CardDefaults.cardColors(containerColor = C.surface), shape = RoundedCornerShape(12.dp),
        border = if (highlight) BorderStroke(2.dp, C.ok) else null, modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(f.title.ifEmpty { f.members.firstOrNull()?.let { Names.full(it).ifEmpty { it.nid } } ?: "" },
                    fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1)
                if (f.info != null) { Pill("✔ " + stringResource(R.string.in_list), C.accent); Spacer(Modifier.width(4.dp)) }
                if (problems > 0) Pill(stringResource(R.string.flag_count, problems), C.warn) else Pill(stringResource(R.string.all_good), C.ok)
            }
            Text(listOfNotNull(f.upn.takeIf { it.isNotEmpty() }?.let { "UPN " + ltr(it) }, f.info?.group?.takeIf { it.isNotEmpty() },
                    ltr(if (f.key.startsWith("?")) stringResource(R.string.unknown_family) else f.key.substringBefore('#')),
                    stringResource(R.string.people_n, f.members.size)).joinToString(" · "),
                color = C.dim, fontSize = 12.sp)
            Text(f.members.joinToString("، ") { (it.firstName.ifEmpty { "؟" }) + " (" + roleShort(it.role) + ")" }, fontSize = 13.sp, maxLines = 2)
        }
    }
}

fun roleShort(r: com.fawj3.cardreader.core.Role) = when (r) {
    com.fawj3.cardreader.core.Role.PESHMERGA -> "پ"; com.fawj3.cardreader.core.Role.WIFE -> "ه"; com.fawj3.cardreader.core.Role.CHILD -> "م"
}
