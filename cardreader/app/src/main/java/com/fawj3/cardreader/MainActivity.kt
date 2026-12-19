package com.fawj3.cardreader

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.fawj3.cardreader.data.Repo
import com.fawj3.cardreader.ui.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.fawj3.cardreader.core.License

class MainActivity : FragmentActivity() {
    private var locked by mutableStateOf(false)
    private var stoppedAt = 0L
    private var nav: NavHostController? = null
    private var pendingRoute by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // ID data on every screen: no screenshots, no previews in the app switcher
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge()
        val repo = Repo.get(this)
        locked = repo.settings.pinHash.isNotEmpty()
        if (Build.VERSION.SDK_INT >= 33 && savedInstanceState == null)
            registerForActivityResult(ActivityResultContracts.RequestPermission()) {}.launch(Manifest.permission.POST_NOTIFICATIONS)
        if (savedInstanceState == null) handleIntent(intent)
        // v3: lastSeen on every start/resume and every hour while running
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.RESUMED) { while (true) { repo.license.refresh(); delay(3_600_000L) } } }

        setContent {
            AppTheme {
                Surface(Modifier.fillMaxSize()) {
                    val lic by repo.license.status.collectAsState()
                    if (locked) LockScreen(repo.settings, this) { locked = false }
                    else if (lic == License.Status.None) ActivationLock()
                    else {
                        val nc = rememberNavController(); nav = nc
                        LaunchedEffect(pendingRoute) { pendingRoute?.let { nc.navigate(it); pendingRoute = null } }
                        AppNav(nc)
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(i: Intent?) {
        i ?: return
        val repo = Repo.get(this)
        val job = i.getLongExtra("job", -1)
        if (job >= 0) { pendingRoute = "job/$job"; return }
        val uris: List<Uri> = when (i.action) {
            Intent.ACTION_VIEW -> listOfNotNull(i.data)
            Intent.ACTION_SEND -> listOfNotNull(if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java) else @Suppress("DEPRECATION") i.getParcelableExtra(Intent.EXTRA_STREAM))
            Intent.ACTION_SEND_MULTIPLE -> (if (Build.VERSION.SDK_INT >= 33) i.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java) else @Suppress("DEPRECATION") i.getParcelableArrayListExtra(Intent.EXTRA_STREAM)) ?: emptyList()
            else -> emptyList()
        }
        if (uris.isEmpty()) return
        if (!repo.license.canWork()) return   // expired: no new work from shared files
        lifecycleScope.launch {
            val isPdf = (i.type ?: contentResolver.getType(uris[0]) ?: "").contains("pdf")
            val id = runCatching { if (isPdf) repo.newPdfJob(uris[0]) else repo.newImagesJob(uris) }.getOrNull() ?: return@launch
            pendingRoute = "job/$id"
        }
    }

    override fun onStop() { super.onStop(); stoppedAt = SystemClock.elapsedRealtime() }

    override fun onStart() {
        super.onStart()
        val repo = Repo.get(this)
        if (stoppedAt > 0 && repo.settings.pinHash.isNotEmpty() && SystemClock.elapsedRealtime() - stoppedAt > 60_000) locked = true
    }
}

@Composable
fun AppNav(nc: NavHostController) {
    val jobArg = listOf(navArgument("id") { type = NavType.LongType })
    NavHost(nc, startDestination = "home") {
        composable("home") { HomeScreen(nc) }
        composable("job/{id}", jobArg) { ProcessingScreen(nc, it.arguments!!.getLong("id")) }
        composable("review/{id}", jobArg) { ReviewScreen(nc, it.arguments!!.getLong("id")) }
        composable("family/{id}/{key}", jobArg + navArgument("key") { type = NavType.StringType }) {
            FamilyScreen(nc, it.arguments!!.getLong("id"), Uri.decode(it.arguments!!.getString("key")!!))
        }
        composable("export/{id}", jobArg) { ExportScreen(nc, it.arguments!!.getLong("id")) }
        composable("camera/{id}", jobArg) { CameraScreen(nc, it.arguments!!.getLong("id")) }
        composable("settings") { SettingsScreen(nc) }
        composable("accuracy") { AccuracyScreen(nc) }
        composable("profile/{upn}", listOf(navArgument("upn") { type = NavType.StringType })) { ProfileScreen(nc, Uri.decode(it.arguments!!.getString("upn")!!)) }
        composable("gcap/{slot}/{side}", listOf(navArgument("slot") { type = NavType.LongType }, navArgument("side") { type = NavType.StringType })) {
            GuidedCaptureScreen(nc, it.arguments!!.getLong("slot"), it.arguments!!.getString("side")!!)
        }
        composable("gexport") { GuidedExportScreen(nc) }
    }
}
