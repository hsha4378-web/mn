package com.fawj3.cardreader.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Camera
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.navigation.NavController
import com.fawj3.cardreader.R
import com.fawj3.cardreader.core.CardText
import com.fawj3.cardreader.core.MrzParser
import com.fawj3.cardreader.core.PageAnalyzer
import com.fawj3.cardreader.data.Repo
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.Executors

/**
 * Live capture, one card side at a time. A back is captured automatically once both MRZ date
 * checksums pass on two frames in a row; a front once its 12-digit number is read twice.
 */
@Composable
fun CameraScreen(nc: NavController, jobId: Long) {
    val ctx = LocalContext.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) ask.launch(Manifest.permission.CAMERA) }
    if (!granted) {
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.camera_permission))
            Button(onClick = { ask.launch(Manifest.permission.CAMERA) }) { Text(stringResource(R.string.grant)) }
        }
        return
    }
    CameraContent(nc, jobId)
}

@OptIn(ExperimentalGetImage::class)
@Composable
private fun CameraContent(nc: NavController, jobId: Long) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val repo = remember { Repo.get(ctx) }
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("") }
    var captured by remember { mutableIntStateOf(0) }
    var flash by remember { mutableStateOf(false) }
    val capture = remember { ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).build() }
    val exec = remember { Executors.newSingleThreadExecutor() }
    val recognizer = remember { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    val backFmt = stringResource(R.string.camera_back_ok); val frontFmt = stringResource(R.string.camera_front_ok)

    var lastKey by remember { mutableStateOf("") }; var streak by remember { mutableIntStateOf(0) }
    var lastShotKey by remember { mutableStateOf("") }; var lastShotAt by remember { mutableLongStateOf(0L) }
    var shooting by remember { mutableStateOf(false) }

    fun shoot(key: String) {
        if (shooting) return
        shooting = true
        val f = File(ctx.cacheDir, "camera/shot_${System.currentTimeMillis()}.jpg").apply { parentFile?.mkdirs() }
        capture.takePicture(ImageCapture.OutputFileOptions.Builder(f).build(), ContextCompat.getMainExecutor(ctx), object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(o: ImageCapture.OutputFileResults) {
                scope.launch { if (runCatching { repo.addCameraShot(jobId, f) }.isFailure) { f.delete(); shooting = false; status = ctx.getString(R.string.lic_blocked); return@launch }; captured++; flash = true; lastShotKey = key; lastShotAt = System.currentTimeMillis(); shooting = false }
            }
            override fun onError(e: ImageCaptureException) { shooting = false; status = e.message ?: "error" }
        })
    }

    DisposableEffect(Unit) { onDispose { exec.shutdown(); recognizer.close() } }
    LaunchedEffect(flash) { if (flash) { kotlinx.coroutines.delay(250); flash = false } }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(factory = { c ->
            val view = PreviewView(c)
            val providerF = ProcessCameraProvider.getInstance(c)
            providerF.addListener({
                val provider = providerF.get()
                val preview = Preview.Builder().build().also { it.surfaceProvider = view.surfaceProvider }
                val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
                analysis.setAnalyzer(exec) { proxy ->
                    val media = proxy.image
                    if (media == null || shooting) { proxy.close(); return@setAnalyzer }
                    recognizer.process(InputImage.fromMediaImage(media, proxy.imageInfo.rotationDegrees))
                        .addOnSuccessListener { r ->
                            val text = r.text
                            var key = ""; var label = ""
                            val m = MrzParser.parse(text)
                            if (m != null && m.okBirth && m.okExpiry && m.nid != null) { key = "B" + m.nid; label = backFmt.format(m.nid) }
                            else {
                                val nid = r.textBlocks.flatMap { it.lines }.map { CardText.asciiDigits(it.text).replace(" ", "") }
                                    .firstOrNull { Regex("^[12]\\d{11}$").matches(it) && !PageAnalyzer.isMrz1(it) }
                                if (nid != null) { key = "F$nid"; label = frontFmt.format(nid) }
                            }
                            if (key.isNotEmpty() && key == lastKey) streak++ else { streak = if (key.isEmpty()) 0 else 1 }
                            lastKey = key
                            status = label
                            val recent = key == lastShotKey && System.currentTimeMillis() - lastShotAt < 8000
                            if (key.isNotEmpty() && streak >= 2 && !recent) { streak = 0; shoot(key) }
                        }
                        .addOnCompleteListener { proxy.close() }
                }
                provider.unbindAll()
                provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, capture, analysis)
            }, ContextCompat.getMainExecutor(c))
            view
        }, modifier = Modifier.fillMaxSize())

        // card-shaped guide frame
        Box(Modifier.align(Alignment.Center).fillMaxWidth(0.9f).aspectRatio(1.585f)
            .border(3.dp, if (status.isNotEmpty()) C.ok else C.accent, RoundedCornerShape(14.dp)))
        if (flash) Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.5f)))

        Column(Modifier.align(Alignment.TopCenter).fillMaxWidth().background(Color.Black.copy(alpha = 0.55f)).padding(12.dp)) {
            Text(stringResource(R.string.camera_hint), color = Color.White)
            if (status.isNotEmpty()) Text(status, color = C.ok, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.camera_captured, captured), color = C.accent)
        }
        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.Black.copy(alpha = 0.55f)).padding(16.dp),
            horizontalArrangement = Arrangement.SpaceEvenly) {
            FilledTonalButton(onClick = { shoot("M" + System.currentTimeMillis()) }, Modifier.height(56.dp)) {
                Icon(Icons.Default.Camera, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.camera_shoot)) }
            Button(onClick = { nc.navigate("job/$jobId") { popUpTo("home") } }, Modifier.height(56.dp)) {
                Icon(Icons.Default.Check, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.camera_done)) }
        }
    }
}
