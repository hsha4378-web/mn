package com.mn.milk

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import org.json.JSONObject

class MainActivity : ComponentActivity() {

    private lateinit var web: WebView
    private lateinit var root: FrameLayout
    private lateinit var store: Store
    private val ui by lazy { getSharedPreferences("ui", MODE_PRIVATE) }

    private val pickBackup = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) restoreFrom(uri)
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(applicationContext)

        WindowCompat.setDecorFitsSystemWindows(window, false)

        web = WebView(this)
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = true
        }
        web.addJavascriptInterface(Bridge(), "Android")
        web.webViewClient = object : WebViewClient() {
            // links never navigate away from the app
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
        }

        root = FrameLayout(this)
        root.addView(web)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val b = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            v.setPadding(b.left, b.top, b.right, b.bottom)
            WindowInsetsCompat.CONSUMED
        }
        setContentView(root)
        applyTheme(ui.getString("theme", "auto") ?: "auto")

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE), 1)
        }

        if (savedInstanceState == null) web.loadUrl("file:///android_asset/index.html")
        else web.restoreState(savedInstanceState)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        web.saveState(outState)
    }

    private fun systemNight() =
        (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    /** mode is "auto" (follow the phone), "light" or "dark"; also colours the status bar and background. */
    private fun applyTheme(mode: String) {
        val night = mode == "dark" || (mode != "light" && systemNight())
        val bg = if (night) Color.parseColor("#0E1522") else Color.parseColor("#F4F6F9")
        web.setBackgroundColor(bg)
        root.setBackgroundColor(bg)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !night
            isAppearanceLightNavigationBars = !night
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        applyTheme(ui.getString("theme", "auto") ?: "auto")
        web.evaluateJavascript("window.onSystemTheme&&window.onSystemTheme()", null)
    }

    override fun onStop() {
        super.onStop()
        store.flush()
    }

    private fun restoreFrom(uri: Uri) {
        val text = try {
            contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
        } catch (e: Exception) {
            null
        }
        if (text == null) {
            Toast.makeText(this, "فایلەکە نەخوێندرایەوە", Toast.LENGTH_LONG).show()
            return
        }
        web.evaluateJavascript("window.onRestore(${JSONObject.quote(text)})", null)
    }

    /** What the page can call as window.Android.* */
    inner class Bridge {
        @JavascriptInterface
        fun load(): String = store.load()

        @JavascriptInterface
        fun save(json: String) = store.save(json)

        @JavascriptInterface
        fun systemDark(): Boolean = systemNight()

        @JavascriptInterface
        fun setTheme(mode: String) = runOnUiThread {
            ui.edit().putString("theme", mode).apply()
            applyTheme(mode)
        }

        @JavascriptInterface
        fun backupNow(): Boolean = store.backupNow()

        @JavascriptInterface
        fun backupInfo(): String = store.info()

        @JavascriptInterface
        fun pickRestore() = runOnUiThread {
            pickBackup.launch(arrayOf("application/json", "text/plain", "application/octet-stream", "*/*"))
        }

        @JavascriptInterface
        fun share(text: String) = runOnUiThread {
            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
            startActivity(Intent.createChooser(send, null))
        }
    }
}
