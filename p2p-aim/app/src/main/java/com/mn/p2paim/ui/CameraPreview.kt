package com.mn.p2paim.ui

import android.hardware.camera2.CameraCharacteristics
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.AspectRatio
import androidx.camera.core.Camera
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.max

/**
 * What is needed to place a direction on the picture. [focal] is the focal length divided by the long side
 * of the 4:3 picture; the default suits an ordinary phone camera.
 */
data class Optics(val focal: Float = 0.75f, val zoom: Float = 1f, val maxZoom: Float = 1f) {
    /** The picture is upright and fills the view; what does not fit is cut off. */
    fun focalPixels(w: Float, h: Float) = max(h, w * 4 / 3) * focal * zoom
}

@OptIn(ExperimentalCamera2Interop::class)
private fun focalOf(info: CameraInfo): Float? = runCatching {
    val c = Camera2CameraInfo.from(info)
    val f = c.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)!!.first()
    val s = c.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)!!
    val long = max(s.width, s.height)
    val short = minOf(s.width, s.height)
    f / minOf(long, short * 4 / 3) // a wider sensor is cropped to 4:3
}.getOrNull()?.takeIf { it in 0.3f..3f }

@Composable
fun CameraPreview(zoom: Float, onOptics: (Optics) -> Unit, onError: () -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var camera by remember { mutableStateOf<Camera?>(null) }
    val view = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    DisposableEffect(owner) {
        val future = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        var gone = false
        val preview = Preview.Builder().setResolutionSelector(
            ResolutionSelector.Builder()
                .setAspectRatioStrategy(AspectRatioStrategy(AspectRatio.RATIO_4_3, AspectRatioStrategy.FALLBACK_RULE_AUTO)).build()
        ).build()
        future.addListener({
            if (gone) return@addListener
            try {
                provider = future.get()
                preview.surfaceProvider = view.surfaceProvider
                camera = provider!!.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview)
            } catch (_: Exception) {
                onError()
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose { gone = true; provider?.unbind(preview) }
    }
    LaunchedEffect(camera, zoom) {
        val c = camera ?: return@LaunchedEffect
        val most = c.cameraInfo.zoomState.value?.maxZoomRatio ?: 1f
        val z = zoom.coerceIn(1f, max(1f, most))
        c.cameraControl.setZoomRatio(z)
        onOptics(Optics(focalOf(c.cameraInfo) ?: Optics().focal, z, most))
    }
    AndroidView({ view }, modifier)
}
