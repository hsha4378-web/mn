package com.mn.p2paim

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import com.mn.p2paim.ui.App
import com.mn.p2paim.ui.AppState
import com.mn.p2paim.ui.Screen
import org.osmdroid.config.Configuration
import java.io.File

class MainActivity : ComponentActivity() {
    private lateinit var app: AppState
    private val wanted = arrayOf(
        Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.CAMERA,
    )
    private val request = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        app.location.start()
        // Android shows no dialog any more after two refusals; only its settings page can help then.
        val refused = result.filterValues { !it }.keys
        if (refused.isNotEmpty() && askedByHand && refused.none(::shouldShowRequestPermissionRationale)) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
        }
    }
    private var askedByHand = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dark = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(dark, dark)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        Configuration.getInstance().apply {
            userAgentValue = packageName
            osmdroidBasePath = File(filesDir, "map")
            osmdroidTileCache = File(filesDir, "map/tiles")
        }
        app = AppState(applicationContext)
        setContent { App(app) { askedByHand = true; request.launch(wanted) } }
        if (savedInstanceState == null) {
            receive(intent)
            request.launch(wanted)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        receive(intent)
    }

    private fun receive(intent: Intent) {
        val text = when (intent.action) {
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
            Intent.ACTION_VIEW -> intent.dataString?.let(Uri::decode)
            else -> null
        } ?: return
        app.screen = Screen.Edit(null, text)
    }

    override fun onStart() {
        super.onStart()
        app.location.start()
        app.orientation.start()
    }

    override fun onStop() {
        app.location.stop()
        app.orientation.stop()
        super.onStop()
    }
}
