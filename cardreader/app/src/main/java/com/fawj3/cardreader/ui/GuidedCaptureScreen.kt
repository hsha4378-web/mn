package com.fawj3.cardreader.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavController
import com.fawj3.cardreader.core.*
import com.fawj3.cardreader.data.GuidedStore
import com.fawj3.cardreader.data.Repo
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.Executors

/**
 * v4 capture of ONE side of ONE person's card: card-shaped frame, live hints (fill ≥ 70 %, edges,
 * sharpness, glare, light), auto-capture after ~0.7 s of all-good, manual shutter, torch, gallery.
 * The photo is read at once (warp 1600×1009 + v2 regions) and shown on a confirm sheet.
 */
@Composable
fun GuidedCaptureScreen(nc: NavController, slotId: Long, side: String) {
    val ctx = LocalContext.current
    val repo = remember { Repo.get(ctx) }
    val scope = rememberCoroutineScope()
    var slot by remember { mutableStateOf<GuidedSlot?>(null) }
    var label by remember { mutableStateOf("") }
    LaunchedEffect(slotId) {
        val s = repo.guided.slotNow(slotId); slot = s
        if (s != null) {
            val same = repo.db.guided().slotsNow(s.upn).map { repo.guided.slot(it) }.filter { it.role == s.role }
            val who = s.label(same.indexOfFirst { it.id == s.id }.coerceAtLeast(0))
            val name = if (s.role == SlotRole.PESH) repo.guided.roster(s.upn)?.name.orEmpty() else who
            label = (if (side == "front") "ڕووی کارتی " else "پشتی کارتی ") + name
        }
    }
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) ask.launch(Manifest.permission.CAMERA) }

    var capture by remember { mutableStateOf<GuidedStore.Capture?>(null) }
    var processing by remember { mutableStateOf(false) }
    var failMsg by remember { mutableStateOf("") }

    fun process(file: File) = scope.launch {
        processing = true; failMsg = ""
        try { capture = repo.guided.read(slotId, side, file) } catch (e: Throwable) { failMsg = if (e is com.fawj3.cardreader.data.LicenseExpired) "کاتی کۆدەکە تەواو بووە" else (e.message ?: "error") }
        finally { file.delete(); processing = false }
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            val f = File(ctx.cacheDir, "camera/pick_${System.currentTimeMillis()}.jpg").apply { parentFile?.mkdirs() }
            runCatching { ctx.contentResolver.openInputStream(uri)!!.use { i -> f.outputStream().use { i.copyTo(it) } } }.onSuccess { process(f) }
        }
    }

    val c = capture
    if (c != null) {
        BackHandler { repo.guided.discard(c); capture = null }
        ConfirmSheet(c, label,
            onOk = { edits -> scope.launch { repo.guided.commit(c, edits); nc.popBackStack() } },
            onRetake = { repo.guided.discard(c); capture = null })
        return
    }
    if (!granted) {
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, fontWeight = FontWeight.Bold)
            Button(onClick = { ask.launch(Manifest.permission.CAMERA) }) { Text("ڕێگەدان بە کامێرا") }
            OutlinedButton(onClick = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text("لە گەلەری") }
            if (processing) CircularProgressIndicator()
            if (failMsg.isNotEmpty()) Text(failMsg, color = C.err)
        }
        return
    }
    LiveCamera(label, processing, failMsg, onShot = ::process,
        onGallery = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) })
}

@Composable
private fun LiveCamera(label: String, processing: Boolean, failMsg: String, onShot: (File) -> Unit, onGallery: () -> Unit) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val exec = remember { Executors.newSingleThreadExecutor() }
    val imageCapture = remember { ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).build() }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var torch by remember { mutableStateOf(false) }
    var hints by remember { mutableStateOf<List<LiveCheck.Hint>>(listOf(LiveCheck.Hint.NO_CARD)) }
    var okSince by remember { mutableLongStateOf(0L) }
    var shooting by remember { mutableStateOf(false) }
    val viewSize = remember { intArrayOf(0, 0) }
    // the analyzer and shutter run outside composition: always read the latest values
    val busy by rememberUpdatedState(processing)
    val onShotNow by rememberUpdatedState(onShot)

    fun shoot() {
        if (shooting || busy) return
        shooting = true
        val f = File(ctx.cacheDir, "camera/g_${System.currentTimeMillis()}.jpg").apply { parentFile?.mkdirs() }
        imageCapture.takePicture(ImageCapture.OutputFileOptions.Builder(f).build(), ContextCompat.getMainExecutor(ctx), object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(o: ImageCapture.OutputFileResults) { shooting = false; okSince = 0; onShotNow(f) }
            override fun onError(e: ImageCaptureException) { shooting = false }
        })
    }
    DisposableEffect(Unit) { onDispose { exec.shutdown() } }

    Box(Modifier.fillMaxSize().background(Color.Black).onSizeChanged { viewSize[0] = it.width; viewSize[1] = it.height }) {
        AndroidView(factory = { cx ->
            val view = PreviewView(cx).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
            val providerF = ProcessCameraProvider.getInstance(cx)
            providerF.addListener({
                val provider = providerF.get()
                val preview = Preview.Builder().build().also { it.surfaceProvider = view.surfaceProvider }
                val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888).build()
                var last = 0L
                analysis.setAnalyzer(exec) { proxy ->
                    try {
                        val now = System.currentTimeMillis()
                        if (shooting || busy || now - last < 150) return@setAnalyzer
                        last = now
                        val full = proxy.toBitmap()
                        val rot = proxy.imageInfo.rotationDegrees
                        val s = 360f / maxOf(full.width, full.height)
                        val m = Matrix().apply { postScale(s, s); postRotate(rot.toFloat()) }
                        val small = Bitmap.createBitmap(full, 0, 0, full.width, full.height, m, true)
                        full.recycle()
                        val w = small.width; val h = small.height
                        val px = IntArray(w * h); small.getPixels(px, 0, w, 0, 0, w, h); small.recycle()
                        val r = LiveCheck.check(px, w, h, LiveCheck.frameInImage(w, h, viewSize[0], viewSize[1]))
                        hints = r.hints
                        if (r.ok) {
                            if (okSince == 0L) okSince = now
                            else if (now - okSince >= LiveCheck.HOLD_MS) ContextCompat.getMainExecutor(cx).execute { shoot() }
                        } else okSince = 0L
                    } catch (_: Throwable) {
                    } finally { proxy.close() }
                }
                provider.unbindAll()
                camera = provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture, analysis)
            }, ContextCompat.getMainExecutor(cx))
            view
        }, modifier = Modifier.fillMaxSize())

        val ok = hints.isEmpty()
        Box(Modifier.align(Alignment.Center).fillMaxWidth(0.9f).aspectRatio(1.586f)
            .border(3.dp, if (ok) C.ok else C.warn, RoundedCornerShape(14.dp)))

        Column(Modifier.align(Alignment.TopCenter).fillMaxWidth().background(Color.Black.copy(alpha = 0.6f)).statusBarsPadding().padding(12.dp)) {
            Text(label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            if (ok) Text("✔ ئامادەیە — دەگیرێت…", color = C.ok, fontWeight = FontWeight.Bold)
            else hints.forEach { Text("• " + it.ku, color = C.warn, fontSize = 14.sp) }
            if (failMsg.isNotEmpty()) Text(failMsg, color = C.err)
        }
        if (processing) Column(Modifier.align(Alignment.Center).background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(12.dp)).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(); Spacer(Modifier.height(8.dp)); Text("دەخوێندرێتەوە…", color = Color.White)
        }
        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.Black.copy(alpha = 0.6f)).navigationBarsPadding().padding(16.dp),
            horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { torch = !torch; camera?.cameraControl?.enableTorch(torch) }) {
                Icon(if (torch) Icons.Default.FlashOn else Icons.Default.FlashOff, "چرا", tint = Color.White) }
            FilledIconButton(onClick = { shoot() }, enabled = !processing, modifier = Modifier.size(72.dp)) { Icon(Icons.Default.Camera, "گرتن", Modifier.size(36.dp)) }
            TextButton(onClick = onGallery, enabled = !processing) { Icon(Icons.Default.PhotoLibrary, null, tint = Color.White); Text(" لە گەلەری", color = Color.White) }
        }
    }
}

/** Region crops next to the value read, «✔ ڕاستە» / «🔄 دووبارە بگرە» / «✏ دەستکاری». */
@Composable
private fun ConfirmSheet(c: GuidedStore.Capture, label: String, onOk: (Map<String, String>) -> Unit, onRetake: () -> Unit) {
    var editing by remember { mutableStateOf(false) }
    val values = remember(c) { mutableStateMapOf<String, String>() }
    val rows: List<Triple<String, String, String>> = remember(c) {   // region, label, value (edit key in values)
        val b = c.back; val f = c.front
        if (b != null) listOf(
            Triple("issue_date", "دەرچوون", b.issueTxt.orEmpty()),
            Triple("expiry_date", "بەسەرچوون", b.mrz.expiry ?: b.expiryTxt.orEmpty()),
            Triple("birth_date", "لەدایکبوون", b.mrz.birth ?: b.birthTxt.orEmpty()),
            Triple("family_no", "ژ. خێزانی", b.fam.orEmpty()),
            Triple("MRZ_line1_docno_NID", "MRZ: ژ. نیشتمانی / بەڵگەنامە", "${b.mrz.nid.orEmpty()} / ${b.mrz.docNo.orEmpty()}"),
            Triple("MRZ_line3_name_latin", "MRZ: ناو", b.mrz.name.orEmpty()),
        ) else if (f != null) listOf(
            Triple("nid_front", "ژ. نیشتمانی", f.nid),
            Triple("doc_no_front", "ژ. بەڵگەنامە", f.docNo.orEmpty()),
            Triple("name", "ناو", f.names?.name.orEmpty()),
            Triple("father", "باوک", f.names?.father.orEmpty()),
            Triple("grandfather", "باپیر", f.names?.grand.orEmpty()),
            Triple("mother", "دایک", f.names?.mother.orEmpty()),
            Triple("mother_father", "باوکی دایک", f.names?.motherFather.orEmpty()),
        ) else emptyList()
    }
    // region → edit key understood by the assembler
    val editKey = mapOf("issue_date" to "issue", "expiry_date" to "expiry", "birth_date" to "birth", "family_no" to "fam",
        "name" to "name", "father" to "father", "grandfather" to "grand", "mother" to "mother", "mother_father" to "motherFather")
    Column(Modifier.fillMaxSize().background(C.bg).statusBarsPadding().navigationBarsPadding().padding(12.dp)) {
        Text(label, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            if (c.cardFile.exists()) CropImage(c.cardFile, null, Modifier.fillMaxWidth().aspectRatio(1.586f).padding(vertical = 6.dp), 1000)
            c.error?.let { Card(colors = CardDefaults.cardColors(containerColor = C.err.copy(alpha = 0.18f)), modifier = Modifier.fillMaxWidth()) {
                Text("✘ $it", color = C.err, fontWeight = FontWeight.Bold, modifier = Modifier.padding(12.dp)) } }
            for ((region, title, value) in rows) {
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(title, color = C.dim, fontSize = 12.sp)
                        val k = editKey[region]
                        if (editing && k != null) OutlinedTextField(values[k] ?: value, { values[k] = it }, Modifier.fillMaxWidth(), singleLine = true)
                        else Text((k?.let { values[it] } ?: value).ifEmpty { "—" }, fontWeight = FontWeight.Bold)
                    }
                    c.crops[region]?.let { CropImage(it, null, Modifier.weight(1.2f).heightIn(max = 70.dp), 600) }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(onClick = { onOk(values.toMap().filterValues { it.isNotBlank() }) }, enabled = c.error == null, modifier = Modifier.weight(1f)) { Text("✔ ڕاستە") }
            OutlinedButton(onClick = onRetake, modifier = Modifier.weight(1f)) { Text("🔄 دووبارە بگرە") }
            OutlinedButton(onClick = { editing = !editing }, enabled = c.error == null, modifier = Modifier.weight(1f)) { Text("✏ دەستکاری") }
        }
    }
}
