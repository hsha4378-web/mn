package krd.fawj3.callerid

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** First-run walk-through: one button per permission / role, ✓ or ✗ beside each. */
class PermissionsActivity : Activity() {
    private class Item(val title: String, val desc: String, val granted: () -> Boolean, val request: () -> Unit)

    private lateinit var box: LinearLayout
    private val items = ArrayList<Item>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val d = { v: Number -> Ui.dp(this, v) }
        buildItems()
        val root = Ui.vbox(this).apply { setBackgroundColor(Ui.BG); setPadding(d(16), d(16), d(16), d(16)) }
        root.addView(Ui.text(this, "🔐 مۆڵەتەکان", 22f, Ui.TEXT, bold = true))
        root.addView(Ui.text(this, "بۆ ئەوەی کاتی پەیوەندی زانیارییەکان دەربکەون، هەموو خاڵەکان با ✓ بن.", 14f, Ui.MUTED),
            Ui.lp(-1, -2).apply { topMargin = d(4); bottomMargin = d(10) })
        box = Ui.vbox(this)
        root.addView(ScrollView(this).apply { addView(box) }, Ui.lp(-1, 0, 1f))
        root.addView(Ui.button(this, "تەواو") { finish() }, Ui.lp(-1, -2).apply { topMargin = d(10) })
        setContentView(root)
    }

    override fun onResume() { super.onResume(); render() }

    private fun has(p: String) = checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("BatteryLife")
    private fun buildItems() {
        items += Item("نیشاندان لەسەر ئەپەکانی تر", "بۆ دەرکەوتنی کارتەکە لەسەر شاشەی پەیوەندی",
            { OverlayManager.canDraw(this) }) {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
        items += Item("تەلەفۆن", "زانینی دەستپێکردن و کۆتاییهاتنی پەیوەندی",
            { has(Manifest.permission.READ_PHONE_STATE) }) {
            requestPermissions(arrayOf(Manifest.permission.READ_PHONE_STATE, Manifest.permission.PROCESS_OUTGOING_CALLS), 1)
        }
        items += Item("تۆماری پەیوەندییەکان", "بۆ وەرگرتنی ژمارەی پەیوەندیکەر (ڕێگای یەدەگ)",
            { has(Manifest.permission.READ_CALL_LOG) }) {
            requestPermissions(arrayOf(Manifest.permission.READ_CALL_LOG), 2)
        }
        if (Build.VERSION.SDK_INT >= 29) {
            val rm = getSystemService(RoleManager::class.java)
            items += Item("ڕۆڵی ناسینەوەی پەیوەندی (Caller ID)", "باشترین ڕێگا بۆ زانینی ژمارەی هاتوو — هیچ پەیوەندییەک ڕاناگیرێت",
                { rm.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) }) {
                runCatching { startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING), 3) }
            }
            items += Item("ڕۆڵی پەیوەندیی دەرچوو", "بۆ زانینی ئەو ژمارەیەی پەیوەندیی پێدەکەیت — پەیوەندییەکە ناگۆڕدرێت",
                { rm.isRoleHeld(RoleManager.ROLE_CALL_REDIRECTION) }) {
                runCatching { startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_CALL_REDIRECTION), 4) }
            }
        }
        if (Build.VERSION.SDK_INT >= 33) items += Item("ئاگادارکردنەوە", "پێویستە بۆ خزمەتگوزاریی پێشەوە",
            { has(Manifest.permission.POST_NOTIFICATIONS) }) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 5)
        }
        items += Item("کوژاندنەوەی سنووری پاتری", "با سامسۆنگ ئەپەکە نەخەوێنێت",
            { getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName) }) {
            runCatching {
                startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
            }.onFailure { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
        }
    }

    private fun render() {
        val d = { v: Number -> Ui.dp(this, v) }
        box.removeAllViews()
        for (it in items) {
            val ok = it.granted()
            val row = Ui.hbox(this).apply {
                background = Ui.bg(this@PermissionsActivity, Ui.CARD, 14, if (ok) 0x6634D399 else 0x66F87171)
                setPadding(d(12), d(10), d(12), d(10)); gravity = android.view.Gravity.CENTER_VERTICAL
            }
            row.addView(TextView(this).apply {
                text = if (ok) "✓" else "✗"; textSize = 24f; setTextColor(if (ok) Ui.OK else Ui.BAD)
                setPadding(0, 0, d(10), 0)
            })
            val col = Ui.vbox(this)
            col.addView(Ui.text(this, it.title, 16f, Ui.TEXT, bold = true))
            col.addView(Ui.text(this, it.desc, 13f, Ui.MUTED))
            row.addView(col, Ui.lp(0, -2, 1f))
            if (!ok) row.addView(Ui.button(this, "ڕێگەدان") { it.request() })
            box.addView(row, Ui.lp(-1, -2).apply { bottomMargin = d(8) })
        }
        box.addView(Ui.text(this, "تێبینی سامسۆنگ: ئەگەر کارتەکە دەرنەکەوت، لە ڕێکخستنی ئەپەکە «پاتری ← بێ سنوور» هەڵبژێرە.", 13f, Ui.MUTED),
            Ui.lp(-1, -2).apply { topMargin = d(6) })
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) = render()

    @Deprecated("framework API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) = render()
}
