package krd.fawj3.callerid

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.widget.CompoundButton
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.Switch
import android.widget.Toast

class SettingsActivity : Activity() {
    private var designStateView: android.widget.TextView? = null

    /** sample person with money values filled in, so the design can be checked */
    private fun sample(): Contact? {
        ContactRepo.ensureLoaded(this)
        val all = ContactRepo.all()
        val c = all.firstOrNull { ContactRepo.photoFile(this, it) != null && it.sariya.isNotBlank() } ?: all.firstOrNull() ?: return null
        return c.copy(
            salary = c.salary.ifBlank { "1234000" }, subAmount = c.subAmount.ifBlank { "25000" },
            subStatus = c.subStatus.ifBlank { "دراوە" }, subMonth = c.subMonth.ifBlank { "11" },
        )
    }

    private fun previewBanner() {
        if (!OverlayManager.canDraw(this)) {
            Toast.makeText(this, "سەرەتا مۆڵەتی «نیشاندان لەسەر ئەپەکانی تر» بدە", Toast.LENGTH_LONG).show()
            startActivity(Intent(this, PermissionsActivity::class.java)); return
        }
        val c = sample() ?: return Toast.makeText(this, "هیچ کەسێک نییە", Toast.LENGTH_SHORT).show()
        OverlayManager.showContact(this, c, Ui.DIR_IN, emptyList(), "preview")
    }

    private fun preview() {
        ContactRepo.ensureLoaded(this)
        val all = ContactRepo.all()
        val c = all.firstOrNull { ContactRepo.photoFile(this, it) != null && it.sariya.isNotBlank() } ?: all.firstOrNull()
            ?: return Toast.makeText(this, "هیچ کەسێک نییە", Toast.LENGTH_SHORT).show()
        // sample money values so the design can be checked
        val sample = c.copy(
            salary = c.salary.ifBlank { "1234000" }, subAmount = c.subAmount.ifBlank { "25000" },
            subStatus = c.subStatus.ifBlank { "دراوە" }, subMonth = c.subMonth.ifBlank { "11" },
        )
        showCardDialog(this, sample, Ui.DIR_IN, emptyList())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val p = Prefs(this)
        val d = { v: Number -> Ui.dp(this, v) }
        val root = Ui.vbox(this).apply { setBackgroundColor(Ui.BG); setPadding(d(16), d(16), d(16), d(16)) }
        root.addView(Ui.text(this, "⚙️ ڕێکخستن", 22f, Ui.TEXT, bold = true), Ui.lp(-1, -2).apply { bottomMargin = d(12) })

        fun switch(label: String, value: Boolean, set: (Boolean) -> Unit) = Switch(this).apply {
            text = label; isChecked = value; textSize = 16f; setTextColor(Ui.TEXT)
            setPadding(d(4), d(10), d(4), d(10))
            setOnCheckedChangeListener { _: CompoundButton, v: Boolean -> set(v) }
        }
        root.addView(switch("📞 پیشاندان بۆ پەیوەندیی هاتوو", p.incoming) { p.incoming = it })
        root.addView(switch("📤 پیشاندان بۆ پەیوەندیی دەرچوو", p.outgoing) { p.outgoing = it })

        fun section(t: String) = root.addView(Ui.text(this, t, 16f, Ui.ACCENT, bold = true), Ui.lp(-1, -2).apply { topMargin = d(16) })
        fun radios(options: List<String>, selected: Int, set: (Int) -> Unit) = RadioGroup(this).apply {
            options.forEachIndexed { i, o ->
                addView(RadioButton(this@SettingsActivity).apply {
                    id = 100 + i; text = o; textSize = 15f; setTextColor(Ui.TEXT); isChecked = i == selected
                })
            }
            setOnCheckedChangeListener { _, id -> set(id - 100) }
        }

        section("داخستنی خۆکار")
        val secs = listOf(10, 15, 20, 30, 45, 60, 0)
        root.addView(radios(secs.map { if (it == 0) "تەنها کاتێک پەیوەندی کۆتایی هات" else "دوای ${Ui.ku(it)} چرکە" },
            secs.indexOf(p.autoCloseSec).coerceAtLeast(0)) { p.autoCloseSec = secs[it] })

        root.addView(switch("💬 بمێنێتەوە لە کاتی قسەکردن", p.stayWhileTalking) { p.stayWhileTalking = it },
            Ui.lp(-1, -2).apply { topMargin = d(10) })

        section("🎨 دیزاین")
        val designState = Ui.text(this, "", 14f, Ui.MUTED)
        fun refreshDesign() { designState.text = if (CardTemplate.hasCustom(this)) "دیزاینی ئێستا: دیزاینی خۆت" else "دیزاینی ئێستا: بنەڕەت" }
        refreshDesign(); root.addView(designState)
        root.addView(Ui.button(this, "📂 دانانی دیزاینی نوێ (HTML)") {
            runCatching { startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 23) }
        }, Ui.lp(-1, -2).apply { topMargin = d(6) })
        root.addView(Ui.button(this, "🎬 پێشبینینی بانەر لەسەر شاشە", false) { previewBanner() }, Ui.lp(-1, -2).apply { topMargin = d(6) })
        root.addView(Ui.button(this, "👁 پێشبینینی کارت لەناو ئەپ", false) { preview() }, Ui.lp(-1, -2).apply { topMargin = d(6) })
        root.addView(Ui.button(this, "↩️ گەڕاندنەوەی دیزاینی بنەڕەت", false) {
            CardTemplate.reset(this); refreshDesign(); Toast.makeText(this, "✓ دیزاینی بنەڕەت", Toast.LENGTH_SHORT).show()
        }, Ui.lp(-1, -2).apply { topMargin = d(6) })
        root.addView(Ui.button(this, "📋 لیستی خانەکان", false) {
            val t = CardTemplate.guideText()
            AlertDialog.Builder(this).setTitle("📋 لیستی خانەکان")
                .setView(ScrollView(this).apply {
                    addView(Ui.text(this@SettingsActivity, t, 14f, 0xFF222222.toInt()).apply {
                        setTextIsSelectable(true); val p = d(16); setPadding(p, p, p, p); textDirection = android.view.View.TEXT_DIRECTION_RTL
                    })
                })
                .setPositiveButton("📋 کۆپی") { _, _ ->
                    (getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager)
                        .setPrimaryClip(android.content.ClipData.newPlainText("placeholders", t))
                    Toast.makeText(this, "✓ کۆپی کرا", Toast.LENGTH_SHORT).show()
                }.setNegativeButton("داخستن", null).show()
        }, Ui.lp(-1, -2).apply { topMargin = d(6) })
        designStateView = designState

        section("باکئەپ")
        root.addView(Ui.button(this, "📤 باکئەپ (هەموو زانیاری و وێنەکان)") {
            val name = "fawj3_backup_" + java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date()) + ".json"
            runCatching {
                startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("application/json").putExtra(Intent.EXTRA_TITLE, name), 21)
            }
        }, Ui.lp(-1, -2).apply { topMargin = d(6) })
        root.addView(Ui.button(this, "📥 گەڕاندنەوەی باکئەپ", false) {
            runCatching { startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 22) }
        }, Ui.lp(-1, -2).apply { topMargin = d(6) })

        section("زانیاری")
        root.addView(Ui.button(this, "♻️ نوێکردنەوە لە زانیارییە بنەڕەتییەکانی ئەپ", false) {
            AlertDialog.Builder(this).setMessage("زانیارییە بنەڕەتییەکان دووبارە دەهێنرێنەوە. ئەو کەسانەی خۆت زیادت کردوون یان دەستکاریت کردوون دەمێننەوە. دڵنیایت؟")
                .setPositiveButton("بەڵێ") { _, _ ->
                    Thread {
                        ContactRepo.importBundled(this)
                        runOnUiThread { Toast.makeText(this, "✓ " + Ui.ku(ContactRepo.all().size) + " کەس", Toast.LENGTH_LONG).show() }
                    }.start()
                }.setNegativeButton("نەخێر", null).show()
        }, Ui.lp(-1, -2).apply { topMargin = d(6) })

        setContentView(ScrollView(this).apply { setBackgroundColor(Ui.BG); addView(root) })
    }

    @Deprecated("framework API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data ?: return
        if (resultCode != RESULT_OK) return
        when (requestCode) {
            21 -> work {
                contentResolver.openOutputStream(uri, "wt")!!.use { it.write(ContactRepo.exportBackup(this)) }
                "✓ باکئەپ پاشەکەوت کرا (" + Ui.ku(ContactRepo.all().size) + " کەس)"
            }
            23 -> {
                val html = runCatching { contentResolver.openInputStream(uri)!!.use { String(it.readBytes(), Charsets.UTF_8) } }.getOrNull()
                if (html == null || !html.contains("<", ignoreCase = true) || html.length < 20) {
                    AlertDialog.Builder(this).setMessage("✗ ئەمە فایلی HTML نییە").setPositiveButton("باشە", null).show()
                } else {
                    CardTemplate.setCustom(this, html)
                    designStateView?.text = "دیزاینی ئێستا: دیزاینی خۆت"
                    Toast.makeText(this, "✓ دیزاینی نوێ دانرا", Toast.LENGTH_SHORT).show()
                    preview()
                }
            }
            22 -> AlertDialog.Builder(this).setMessage("هەموو زانیارییەکانی ئێستا بە باکئەپەکە دەگۆڕدرێن. دڵنیایت؟")
                .setPositiveButton("بەڵێ") { _, _ ->
                    work {
                        val bytes = contentResolver.openInputStream(uri)!!.use { it.readBytes() }
                        if (!ContactRepo.isBackup(bytes)) "✗ ئەمە فایلی باکئەپی ئەم ئەپە نییە"
                        else "✓ " + Ui.ku(ContactRepo.restoreBackup(this, bytes)) + " کەس گەڕێنرایەوە"
                    }
                }.setNegativeButton("نەخێر", null).show()
        }
    }

    private fun work(job: () -> String) {
        val wait = AlertDialog.Builder(this).setMessage("…").setCancelable(false).show()
        Thread {
            val msg = try { job() } catch (e: Exception) { "✗ هەڵە: ${e.message}" }
            runOnUiThread { wait.dismiss(); AlertDialog.Builder(this).setMessage(msg).setPositiveButton("باشە", null).show() }
        }.start()
    }
}
