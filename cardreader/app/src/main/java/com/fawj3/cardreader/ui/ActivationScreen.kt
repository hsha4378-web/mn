package com.fawj3.cardreader.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Share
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fawj3.cardreader.R
import com.fawj3.cardreader.core.License
import com.fawj3.cardreader.data.Repo

private val Orange = Color(0xFFFB923C)

/** Device code with copy and share buttons (the person sends it to the owner to get a code). */
@Composable
fun DeviceCodeRow(code: String) {
    val ctx = LocalContext.current
    val share = stringResource(R.string.lic_share_text, code)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.lic_device_code), color = C.dim)
        Spacer(Modifier.width(8.dp))
        Text(code, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 20.sp)
        IconButton(onClick = {
            (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("device", code))
        }) { Icon(Icons.Default.ContentCopy, stringResource(R.string.copy)) }
        IconButton(onClick = {
            ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, share) }, null))
        }) { Icon(Icons.Default.Share, stringResource(R.string.share)) }
    }
}

/** Device code, current state, multi-line code box and «چالاککردن». Used on the lock screen and in Settings. */
@Composable
fun ActivationPanel(onActivated: () -> Unit = {}) {
    val ctx = LocalContext.current
    val repo = remember { Repo.get(ctx) }
    val st by repo.license.status.collectAsState()
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var okMsg by remember { mutableStateOf(false) }
    Column {
        DeviceCodeRow(repo.license.deviceCode)
        LicenseStateLine(st)
        OutlinedTextField(text, { text = it; error = null; okMsg = false }, Modifier.fillMaxWidth().heightIn(min = 120.dp),
            label = { Text(stringResource(R.string.lic_enter)) }, minLines = 3, isError = error != null,
            textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 14.sp))
        error?.let { Text(it, color = C.err, modifier = Modifier.padding(top = 4.dp)) }
        if (okMsg) Text(stringResource(R.string.lic_ok), color = C.ok, modifier = Modifier.padding(top = 4.dp))
        Spacer(Modifier.height(8.dp))
        Button(onClick = {
            val e = repo.license.activate(text)
            if (e == null) { text = ""; okMsg = true; onActivated() } else error = e
        }, enabled = text.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.lic_activate)) }
    }
}

@Composable
fun LicenseStateLine(st: License.Status) = when (st) {
    is License.Status.Active -> Text(
        if (st.unlimited) stringResource(R.string.lic_unlimited) else stringResource(R.string.lic_active_until, License.day(st.endMs), st.daysLeft),
        color = if (st.warn) Orange else C.ok)
    is License.Status.Expired -> Text(stringResource(R.string.lic_expired_full), color = C.err)
    License.Status.Clock -> Text(stringResource(R.string.lic_clock), color = C.err)
    License.Status.None -> Text(stringResource(R.string.lic_none), color = C.dim)
}

/** Shown instead of the app until a valid code has been entered once on this device. */
@Composable
fun ActivationLock() {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).systemBarsPadding().padding(24.dp),
        verticalArrangement = Arrangement.Center) {
        Text(stringResource(R.string.lic_title), fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(stringResource(R.string.lic_help), color = C.dim, fontSize = 13.sp)
        Spacer(Modifier.height(16.dp))
        ActivationPanel()
        Spacer(Modifier.height(24.dp))
        CreditFooter()
    }
}

/** Home banner: active (orange in the last 2 days), or expired/clock with the device code and a way to enter a new code. */
@Composable
fun LicenseBanner(onEnterCode: () -> Unit) {
    val ctx = LocalContext.current
    val repo = remember { Repo.get(ctx) }
    val st by repo.license.status.collectAsState()
    when (val s = st) {
        is License.Status.Active -> if (!s.unlimited) Text(stringResource(R.string.lic_active_until, License.day(s.endMs), s.daysLeft),
            color = if (s.warn) Color.Black else C.ok, fontSize = 12.sp,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                .background(if (s.warn) Orange else C.ok.copy(alpha = 0.12f)).padding(horizontal = 10.dp, vertical = 4.dp))
        is License.Status.Expired, License.Status.Clock -> Card(colors = CardDefaults.cardColors(containerColor = C.err.copy(alpha = 0.15f)),
            modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp)) {
                Text(stringResource(if (s is License.Status.Clock) R.string.lic_clock else R.string.lic_expired_full), color = C.err, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.lic_view_only), color = C.dim, fontSize = 12.sp)
                DeviceCodeRow(repo.license.deviceCode)
                Button(onClick = onEnterCode) { Text(stringResource(R.string.lic_enter_new)) }
            }
        }
        License.Status.None -> {}
    }
}
