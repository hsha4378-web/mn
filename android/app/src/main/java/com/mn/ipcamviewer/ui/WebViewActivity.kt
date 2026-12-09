package com.mn.ipcamviewer.ui

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Bundle
import android.text.InputType
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.webkit.HttpAuthHandler
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.mn.ipcamviewer.R

/** A device's own web page inside the app; signs in with the given user / password (Basic or Digest). */
class WebViewActivity : AppCompatActivity() {
    companion object {
        const val EXTRA_URL = "url"
        const val EXTRA_USER = "user"
        const val EXTRA_PASS = "pass"
    }

    private lateinit var web: WebView
    private var user = ""
    private var pass = ""
    private var autoLoginUsed = false

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_webview)
        val tb = findViewById<MaterialToolbar>(R.id.toolbar)
        setSupportActionBar(tb)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        val url = intent.getStringExtra(EXTRA_URL) ?: run { finish(); return }
        user = intent.getStringExtra(EXTRA_USER) ?: ""
        pass = intent.getStringExtra(EXTRA_PASS) ?: ""
        supportActionBar?.title = Uri.parse(url).host
        val bar = findViewById<ProgressBar>(R.id.progress)
        web = findViewById(R.id.web)
        web.settings.apply {
            javaScriptEnabled = true // device web pages are JavaScript apps
            domStorageEnabled = true
            useWideViewPort = true
            loadWithOverviewMode = true
            builtInZoomControls = true
            displayZoomControls = false
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, p: Int) { bar.progress = p; bar.visibility = if (p < 100) View.VISIBLE else View.GONE }
        }
        web.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView, u: String, favicon: Bitmap?) { supportActionBar?.subtitle = u }

            override fun onReceivedHttpAuthRequest(view: WebView, handler: HttpAuthHandler, host: String, realm: String) {
                // first time: the user / password typed before opening; after that (wrong password): ask
                if (!autoLoginUsed && user.isNotEmpty()) { autoLoginUsed = true; handler.proceed(user, pass); return }
                askLogin(handler, realm)
            }

            override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
                // local devices use their own (self-signed) certificate: the user decides
                MaterialAlertDialogBuilder(this@WebViewActivity)
                    .setTitle(R.string.ssl_title)
                    .setMessage(getString(R.string.ssl_text, Uri.parse(error.url).host ?: ""))
                    .setPositiveButton(R.string.ssl_continue) { _, _ -> handler.proceed() }
                    .setNegativeButton(R.string.cancel) { _, _ -> handler.cancel() }
                    .setCancelable(false)
                    .show()
            }
        }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { if (web.canGoBack()) web.goBack() else finish() }
        })
        if (savedInstanceState != null) web.restoreState(savedInstanceState) else web.loadUrl(url)
    }

    private fun askLogin(handler: HttpAuthHandler, realm: String) {
        val pad = (20 * resources.displayMetrics.density).toInt()
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad / 2, pad, 0) }
        val u = EditText(this).apply { hint = getString(R.string.username); setText(user); isSingleLine = true }
        val p = EditText(this).apply { hint = getString(R.string.password); inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD; isSingleLine = true }
        box.addView(u); box.addView(p)
        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.web_login_title, realm))
            .setView(box)
            .setPositiveButton(android.R.string.ok) { _, _ -> user = u.text.toString(); pass = p.text.toString(); handler.proceed(user, pass) }
            .setNegativeButton(R.string.cancel) { _, _ -> handler.cancel() }
            .setCancelable(false)
            .show()
    }

    override fun onSaveInstanceState(outState: Bundle) { super.onSaveInstanceState(outState); web.saveState(outState) }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menu.add(0, 1, 0, R.string.reload).setIcon(android.R.drawable.ic_popup_sync).setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
        menu.add(0, 2, 0, R.string.open_chrome)
        menu.add(0, 3, 0, R.string.copy_address)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        val url = web.url ?: intent.getStringExtra(EXTRA_URL) ?: ""
        when (item.itemId) {
            android.R.id.home -> finish()
            1 -> web.reload()
            2 -> runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            3 -> {
                (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("url", url))
                Toast.makeText(this, getString(R.string.copied_x, url), Toast.LENGTH_SHORT).show()
            }
            else -> return super.onOptionsItemSelected(item)
        }
        return true
    }

    override fun onDestroy() { web.destroy(); super.onDestroy() }
}
