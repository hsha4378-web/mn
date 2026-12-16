package krd.fawj3.callerid

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.widget.CompoundButton
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.Switch
import android.widget.Toast

class SettingsActivity : Activity() {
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

        section("شوێنی کارتەکە لەسەر شاشە")
        root.addView(radios(listOf("سەرەوە", "ناوەڕاست", "خوارەوە"), p.position) { p.position = it })

        section("زانیاری")
        root.addView(Ui.button(this, "♻️ گەڕاندنەوەی زانیارییە بنەڕەتییەکان (٤٣٤ کەس)", false) {
            AlertDialog.Builder(this).setMessage("هەموو گۆڕانکارییە هێنراوەکان دەسڕێنەوە. دڵنیایت؟")
                .setPositiveButton("بەڵێ") { _, _ ->
                    Thread {
                        ContactRepo.importBundled(this)
                        runOnUiThread { Toast.makeText(this, "✓ " + Ui.ku(ContactRepo.all().size) + " کەس", Toast.LENGTH_LONG).show() }
                    }.start()
                }.setNegativeButton("نەخێر", null).show()
        }, Ui.lp(-1, -2).apply { topMargin = d(6) })

        setContentView(ScrollView(this).apply { setBackgroundColor(Ui.BG); addView(root) })
    }
}
