package com.fawj3.cardreader.ui

import android.net.Uri
import androidx.compose.foundation.layout.*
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

    val shown = fams.filter { f -> !onlyProblems || f.needsReview }.filter { f ->
        if (q.isBlank()) true else {
            val fq = CardText.fold(q); val digits = q.filter { it.isDigit() }
            f.key.contains(q.trim(), true) || f.members.any { p ->
                (digits.length >= 3 && p.nid.contains(digits)) ||
                    (fq.isNotEmpty() && CardText.fold(listOf(p.name, p.father, p.grand).joinToString(" ")).contains(fq))
            }
        }
    }
    Scaffold(topBar = {
        TopAppBar(title = { Text(stringResource(R.string.review)) },
            navigationIcon = { IconButton(onClick = { nc.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null) } },
            actions = { IconButton(onClick = { nc.navigate("export/$jobId") }) { Icon(Icons.Default.IosShare, stringResource(R.string.export)) } },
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
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(shown, key = { it.key }) { f -> FamilyCard(f, false) { nc.navigate("family/$jobId/${Uri.encode(f.key)}") } }
            }
        }
    }
}
