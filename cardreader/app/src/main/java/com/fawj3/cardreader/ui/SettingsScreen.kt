package com.fawj3.cardreader.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.fawj3.cardreader.BuildConfig
import com.fawj3.cardreader.R
import com.fawj3.cardreader.data.Repo
import com.fawj3.cardreader.ocr.Gemini
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun SettingsScreen(nc: NavController) {
    val ctx = LocalContext.current
    val repo = remember { Repo.get(ctx) }
    val s = repo.settings
    val scope = rememberCoroutineScope()
    val snack = remember { SnackbarHostState() }
    var online by remember { mutableStateOf(s.onlineEnabled && s.consentGiven) }
    var key by remember { mutableStateOf(s.geminiKey) }
    var model by remember { mutableStateOf(s.geminiModel) }
    var preferAi by remember { mutableStateOf(s.preferAi) }
    var askConsent by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    var pinDialog by remember { mutableStateOf(false) }
    var hasPin by remember { mutableStateOf(s.pinHash.isNotEmpty()) }
    var dictN by remember { mutableIntStateOf(repo.dictionary()?.size ?: 0) }
    var upnN by remember { mutableIntStateOf(repo.upnList()?.entries?.size ?: 0) }
    var taps by remember { mutableIntStateOf(0) }
    val importedFmt = stringResource(R.string.imported_n); val failFmt = stringResource(R.string.import_failed)
    val keyOk = stringResource(R.string.key_ok); val clearedMsg = stringResource(R.string.cleared); val devMsg = stringResource(R.string.dev_enabled)
    val types = arrayOf("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "text/csv", "text/comma-separated-values", "text/plain", "application/octet-stream")

    val dictPick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) scope.launch {
            runCatching { repo.importDictionary(u) }.onSuccess { dictN = it; snack.showSnackbar(importedFmt.format(it)) }
                .onFailure { snack.showSnackbar(failFmt.format(it.message)) }
        }
    }
    val upnPick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) scope.launch {
            runCatching { repo.importUpn(u) }.onSuccess { upnN = it; snack.showSnackbar(importedFmt.format(it)) }
                .onFailure { snack.showSnackbar(failFmt.format(it.message)) }
        }
    }

    Scaffold(snackbarHost = { SnackbarHost(snack) }, topBar = {
        TopAppBar(title = { Text(stringResource(R.string.settings)) },
            navigationIcon = { IconButton(onClick = { nc.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null) } },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = C.bg))
    }) { pad ->
        Column(Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState())) {
            SectionTitle(stringResource(R.string.lic_section))
            ActivationPanel()

            SectionTitle(stringResource(R.string.ocr_engine))
            Row(Modifier.fillMaxWidth().selectable(!online, onClick = { online = false; s.onlineEnabled = false }), verticalAlignment = Alignment.CenterVertically) {
                RadioButton(!online, { online = false; s.onlineEnabled = false }); Text(stringResource(R.string.engine_offline_only))
            }
            Row(Modifier.fillMaxWidth().selectable(online, onClick = { if (!s.consentGiven) askConsent = true else { online = true; s.onlineEnabled = true } }),
                verticalAlignment = Alignment.CenterVertically) {
                RadioButton(online, { if (!s.consentGiven) askConsent = true else { online = true; s.onlineEnabled = true } })
                Text(stringResource(R.string.engine_online))
            }
            if (online) {
                OutlinedTextField(key, { key = it; s.geminiKey = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.gemini_key)) },
                    singleLine = true, visualTransformation = PasswordVisualTransformation(),
                    supportingText = { Text(stringResource(R.string.gemini_key_hint)) })
                OutlinedTextField(model, { model = it; s.geminiModel = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.gemini_model)) }, singleLine = true)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(preferAi, { preferAi = it; s.preferAi = it; repo.listsVersion.value++ }); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.prefer_ai))
                }
                OutlinedButton(enabled = repo.license.status.collectAsState().value.canWork, onClick = { scope.launch {
                    val r = withContext(Dispatchers.IO) { runCatching {
                        Gemini(s.geminiKey, s.geminiModel).read(listOf(android.graphics.Bitmap.createBitmap(64, 32, android.graphics.Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.WHITE) }))
                    } }
                    snack.showSnackbar(r.fold({ keyOk }, { it.message ?: "error" }))
                } }) { Text(stringResource(R.string.test_key)) }
            }

            SectionTitle(stringResource(R.string.name_dict))
            Text(stringResource(R.string.name_dict_n, dictN), color = C.dim)
            OutlinedButton(onClick = { dictPick.launch(types) }) { Text(stringResource(R.string.name_dict_import)) }

            SectionTitle(stringResource(R.string.upn_list))
            Text(stringResource(R.string.upn_help), color = C.dim, fontSize = 13.sp)
            Text(stringResource(R.string.upn_n, upnN), color = C.dim)
            OutlinedButton(onClick = { upnPick.launch(types) }) { Text(stringResource(R.string.upn_import)) }
            if (dictN > 0 || upnN > 0) TextButton(onClick = { repo.clearLists(); dictN = 0; upnN = 0 }) { Text(stringResource(R.string.clear_lists), color = C.err) }

            SectionTitle(stringResource(R.string.app_pin))
            if (hasPin) OutlinedButton(onClick = { s.setPin(""); hasPin = false }) { Text(stringResource(R.string.remove_pin)) }
            else OutlinedButton(onClick = { pinDialog = true }) { Text(stringResource(R.string.set_pin)) }

            Spacer(Modifier.height(24.dp))
            Button(onClick = { confirmClear = true }, colors = ButtonDefaults.buttonColors(containerColor = C.err), modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.clear_all))
            }
            Spacer(Modifier.height(24.dp))
            // long-press (or 7 taps) on the version opens the developer accuracy test
            Text(stringResource(R.string.version, BuildConfig.VERSION_NAME), color = C.dim, fontSize = 12.sp,
                modifier = Modifier.combinedClickable(onClick = {
                    if (++taps >= 7) { s.devMode = true; scope.launch { snack.showSnackbar(devMsg) } }
                }, onLongClick = { s.devMode = true; nc.navigate("accuracy") }))
            if (s.devMode) TextButton(onClick = { nc.navigate("accuracy") }) { Text(stringResource(R.string.accuracy)) }
            CreditFooter()
        }
    }

    if (askConsent) AlertDialog(onDismissRequest = { askConsent = false }, title = { Text(stringResource(R.string.consent_title)) },
        text = { Text(stringResource(R.string.consent_body)) },
        confirmButton = { TextButton(onClick = { s.consentGiven = true; s.onlineEnabled = true; online = true; askConsent = false }) { Text(stringResource(R.string.consent_yes)) } },
        dismissButton = { TextButton(onClick = { askConsent = false }) { Text(stringResource(R.string.consent_no)) } })

    if (confirmClear) AlertDialog(onDismissRequest = { confirmClear = false }, title = { Text(stringResource(R.string.clear_all)) },
        text = { Text(stringResource(R.string.clear_all_q)) },
        confirmButton = { TextButton(onClick = { confirmClear = false; scope.launch {
            repo.clearAll(); CropCache.clear(); online = false; key = ""; hasPin = false; dictN = 0; upnN = 0; snack.showSnackbar(clearedMsg) } }) {
            Text(stringResource(R.string.yes_delete), color = C.err) } },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(stringResource(R.string.cancel)) } })

    if (pinDialog) {
        var pin by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { pinDialog = false }, title = { Text(stringResource(R.string.set_pin)) }, text = {
            OutlinedTextField(pin, { pin = it.filter { c -> c.isDigit() }.take(8) }, label = { Text(stringResource(R.string.pin_hint)) }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
        }, confirmButton = { TextButton(enabled = pin.length >= 4, onClick = { s.setPin(pin); hasPin = true; pinDialog = false }) { Text(stringResource(R.string.save)) } },
            dismissButton = { TextButton(onClick = { pinDialog = false }) { Text(stringResource(R.string.cancel)) } })
    }
}
