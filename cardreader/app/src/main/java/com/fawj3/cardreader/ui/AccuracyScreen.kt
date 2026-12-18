package com.fawj3.cardreader.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.fawj3.cardreader.R
import com.fawj3.cardreader.core.Accuracy
import com.fawj3.cardreader.data.Repo
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONArray

/** Developer screen: per-field accuracy against a known ground-truth JSON. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccuracyScreen(nc: NavController) {
    val ctx = LocalContext.current
    val repo = remember { Repo.get(ctx) }
    val scope = rememberCoroutineScope()
    val jobs by repo.dao.jobs().collectAsState(initial = emptyList())
    var jobId by remember { mutableStateOf<Long?>(null) }
    var report by remember { mutableStateOf<Accuracy.Report?>(null) }
    var err by remember { mutableStateOf("") }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        val j = jobId ?: jobs.firstOrNull()?.id
        if (u != null && j != null) scope.launch {
            try {
                val arr = JSONArray(ctx.contentResolver.openInputStream(u)!!.bufferedReader().readText())
                val truth = (0 until arr.length()).map { arr.getJSONObject(it) }.map { o ->
                    Accuracy.Truth(o.optString("nid"), o.optString("birth"), o.optString("expiry"), o.optString("issue"),
                        o.optString("famno"), o.optString("name"), o.optString("role"))
                }
                report = Accuracy.compare(truth, repo.families(j).first())
                err = ""
            } catch (e: Exception) { err = e.message ?: "error" }
        }
    }
    Scaffold(topBar = {
        TopAppBar(title = { Text(stringResource(R.string.accuracy)) },
            navigationIcon = { IconButton(onClick = { nc.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null) } })
    }) { pad ->
        LazyColumn(Modifier.padding(pad).padding(16.dp)) {
            item {
                Text(stringResource(R.string.accuracy_job), color = C.dim)
                jobs.take(10).forEach { j ->
                    Row { RadioButton((jobId ?: jobs.first().id) == j.id, { jobId = j.id }); Text(j.title, Modifier.padding(top = 12.dp)) }
                }
                Button(onClick = { pick.launch(arrayOf("application/json", "text/plain", "*/*")) }, enabled = jobs.isNotEmpty()) {
                    Text(stringResource(R.string.accuracy_import)) }
                if (err.isNotEmpty()) Text(err, color = C.err)
            }
            report?.let { r ->
                item {
                    Spacer(Modifier.height(12.dp))
                    r.perField.forEach { (f, v) ->
                        val pct = if (v.second == 0) 0.0 else 100.0 * v.first / v.second
                        Text("$f: ${"%.1f".format(pct)}%  (${v.first}/${v.second})", fontWeight = FontWeight.Bold,
                            color = if (pct >= 98) C.ok else if (pct >= 90) C.warn else C.err)
                    }
                    if (r.missing.isNotEmpty()) Text(stringResource(R.string.accuracy_missing, r.missing.joinToString(", ")), color = C.err, fontSize = 12.sp)
                    Spacer(Modifier.height(8.dp))
                }
                items(r.mismatches) { Text(it, fontSize = 12.sp) }
            }
        }
    }
}
