package krd.fawj3.callerid

import android.app.Activity
import android.app.AlertDialog
import android.app.Dialog
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.LruCache
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var list: ListView
    private lateinit var count: TextView
    private lateinit var search: EditText
    private val adapter = ContactAdapter()
    private var shown: List<Contact> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val d = { v: Number -> Ui.dp(this, v) }
        val root = Ui.vbox(this).apply { setBackgroundColor(Ui.BG); setPadding(d(14), d(14), d(14), 0) }

        val header = Ui.hbox(this)
        header.addView(Ui.text(this, getString(R.string.app_name), 22f, Ui.TEXT, bold = true), Ui.lp(0, -2, 1f))
        count = Ui.text(this, "", 14f, Ui.ACCENT)
        header.addView(count)
        root.addView(header)

        val row1 = Ui.hbox(this).apply { setPadding(0, d(10), 0, 0) }
        row1.addView(Ui.button(this, "🧪 تاقیکردنەوە") { testPopup() }, Ui.lp(0, -2, 1f, d(3)))
        row1.addView(Ui.button(this, "➕ کەسی نوێ") { startActivity(Intent(this, EditActivity::class.java)) }, Ui.lp(0, -2, 1f, d(3)))
        root.addView(row1)
        val row2 = Ui.hbox(this)
        row2.addView(Ui.button(this, "📥 نوێکردنەوە", false) { chooseImport() }, Ui.lp(0, -2, 1.2f, d(3)))
        row2.addView(Ui.button(this, "🔐", false) { startActivity(Intent(this, PermissionsActivity::class.java)) }, Ui.lp(0, -2, 0.5f, d(3)))
        row2.addView(Ui.button(this, "⚙️", false) { startActivity(Intent(this, SettingsActivity::class.java)) }, Ui.lp(0, -2, 0.5f, d(3)))
        root.addView(row2)

        search = EditText(this).apply {
            hint = "🔍 گەڕان: ناو / ژمارە / ز"
            setHintTextColor(Ui.MUTED); setTextColor(Ui.TEXT); textSize = 16f
            background = Ui.bg(this@MainActivity, Ui.CARD, 14, 0xFF1F2A3A.toInt())
            setPadding(d(14), d(12), d(14), d(12)); isSingleLine = true
            textDirection = View.TEXT_DIRECTION_ANY_RTL
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) = refresh()
            })
        }
        root.addView(search, Ui.lp(-1, -2).apply { topMargin = d(10); bottomMargin = d(6) })

        list = ListView(this).apply {
            adapter = this@MainActivity.adapter
            divider = ColorDrawable(0xFF1A2433.toInt()); dividerHeight = 1
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setOnItemClickListener { _, _, pos, _ -> showCard(shown[pos]) }
        }
        root.addView(list, Ui.lp(-1, 0, 1f))
        setContentView(root)

        count.text = "…"
        Thread {
            ContactRepo.ensureLoaded(this)
            runOnUiThread { refresh() }
        }.start()

        if (!Prefs(this).firstRunDone) {
            Prefs(this).firstRunDone = true
            startActivity(Intent(this, PermissionsActivity::class.java))
        }
    }

    override fun onResume() {
        super.onResume()
        if (::search.isInitialized && count.text != "…") refresh()
    }

    private fun refresh() {
        shown = ContactRepo.search(search.text.toString())
        count.text = Ui.ku(shown.size) + " کەس"
        adapter.notifyDataSetChanged()
    }

    private fun showCard(c: Contact) {
        val dlg = Dialog(this)
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val others = c.phones.flatMap { ContactRepo.owners(it, c.id) }.distinct()
        val card = Ui.card(this, c, Ui.DIR_NONE, others,
            onEdit = { dlg.dismiss(); startActivity(Intent(this, EditActivity::class.java).putExtra("id", c.id)) },
            onDelete = {
                AlertDialog.Builder(this).setMessage("«${c.name}» بسڕدرێتەوە؟")
                    .setPositiveButton("🗑 سڕینەوە") { _, _ -> ContactRepo.delete(this, c.id); dlg.dismiss(); refresh() }
                    .setNegativeButton("نەخێر", null).show()
            }) { dlg.dismiss() }
        dlg.setContentView(ScrollView(this).apply { addView(card) })
        dlg.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dlg.show()
    }

    private fun testPopup() {
        if (!OverlayManager.canDraw(this)) {
            Toast.makeText(this, "سەرەتا مۆڵەتی «نیشاندان لەسەر ئەپەکانی تر» بدە", Toast.LENGTH_LONG).show()
            startActivity(Intent(this, PermissionsActivity::class.java)); return
        }
        val all = ContactRepo.all()
        val c = all.firstOrNull { ContactRepo.photoFile(this, it) != null } ?: all.firstOrNull()
            ?: return Toast.makeText(this, "هیچ ناوێک نییە", Toast.LENGTH_SHORT).show()
        OverlayManager.showContact(this, c, Ui.DIR_IN, emptyList(), "test")
        moveTaskToBack(true) // so the card is seen floating over other apps
    }

    // ---------- update (Storage Access Framework) ----------
    private fun chooseImport() {
        AlertDialog.Builder(this).setTitle("📥 نوێکردنەوە")
            .setItems(arrayOf("JSON یان VCF (زانیاریی کەسەکان / وێنە)", "Excel یان CSV (مووچە و ئابوونە)")) { _, w -> pickFile(if (w == 0) 7 else 8) }
            .show()
    }

    private fun pickFile(code: Int) {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
        runCatching { startActivityForResult(i, code) }
    }

    @Deprecated("framework API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data ?: return
        if (resultCode != RESULT_OK) return
        when (requestCode) {
            8 -> startActivity(Intent(this, ExcelImportActivity::class.java).setData(uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
            7 -> AlertDialog.Builder(this)
                .setTitle("هێنانی زانیاری")
                .setMessage("نوێکردنەوە: کەسە نوێکان زیاد دەکرێن و کۆنەکان نوێ دەکرێنەوە.\nگۆڕینی هەمووی: هەر کەسێک لە فایلەکەدا نەبێت لادەبرێت.\nکەسانێک کە خۆت زیادت کردوون یان دەستکاریت کردوون هەرگیز ناسڕێنەوە.")
                .setPositiveButton("نوێکردنەوە") { _, _ -> runImport(uri, false) }
                .setNegativeButton("گۆڕینی هەمووی") { _, _ -> runImport(uri, true) }
                .setNeutralButton("پاشگەزبوونەوە", null)
                .show()
        }
    }

    private fun runImport(uri: android.net.Uri, replace: Boolean) {
        val wait = waitDialog()
        Thread {
            val msg = try {
                val bytes = contentResolver.openInputStream(uri)!!.use { it.readBytes() }
                if (ContactRepo.isBackup(bytes)) "ئەمە فایلی باکئەپە — لە ⚙️ ڕێکخستن «گەڕاندنەوەی باکئەپ» بەکاربهێنە."
                else {
                    val parsed = ContactRepo.parseAny(bytes)
                    val r = ContactRepo.apply(this, parsed, replace)
                    "✓ ${Ui.ku(parsed.size)} تۆمار خوێندرایەوە\n\nزیادکراو: ${Ui.ku(r.added)}\nنوێکراوە: ${Ui.ku(r.updated)}\nپەڕێنراو (دەستکاریکراو/سڕاوە): ${Ui.ku(r.skipped)}"
                }
            } catch (e: Exception) {
                "✗ هەڵە: فایلەکە VCF یان JSON نییە (${e.message})"
            }
            runOnUiThread {
                wait.dismiss(); refresh()
                AlertDialog.Builder(this).setMessage(msg).setPositiveButton("باشە", null).show()
            }
        }.start()
    }

    private fun waitDialog() = AlertDialog.Builder(this).setView(FrameLayout(this).apply {
        val p = Ui.dp(this@MainActivity, 24); setPadding(p, p, p, p)
        addView(ProgressBar(this@MainActivity))
    }).setCancelable(false).show()

    // ---------- list ----------
    inner class ContactAdapter : BaseAdapter() {
        private val cache = LruCache<String, android.graphics.Bitmap>(120)
        override fun getCount() = shown.size
        override fun getItem(p: Int) = shown[p]
        override fun getItemId(p: Int) = p.toLong()
        override fun getView(p: Int, convert: View?, parent: ViewGroup): View {
            val ctx = this@MainActivity
            val c = shown[p]
            val row = (convert as? LinearLayout) ?: Ui.hbox(ctx).apply {
                setPadding(Ui.dp(ctx, 4), Ui.dp(ctx, 10), Ui.dp(ctx, 4), Ui.dp(ctx, 10))
                gravity = android.view.Gravity.CENTER_VERTICAL
                addView(ImageView(ctx), LinearLayout.LayoutParams(Ui.dp(ctx, 52), Ui.dp(ctx, 52)))
                val col = Ui.vbox(ctx).apply { setPadding(Ui.dp(ctx, 12), 0, 0, 0) }
                col.addView(Ui.text(ctx, "", 16f, Ui.TEXT, bold = true))
                col.addView(Ui.text(ctx, "", 13f, Ui.MUTED))
                addView(col, Ui.lp(0, -2, 1f))
            }
            val img = row.getChildAt(0) as ImageView
            val col = row.getChildAt(1) as LinearLayout
            (col.getChildAt(0) as TextView).text = c.name
            (col.getChildAt(1) as TextView).text = listOf(c.rank, if (c.z.isNotBlank()) "ز " + Ui.ku(c.z) else "", c.sariya.ifBlank { c.workplace.ifBlank { c.place } })
                .filter { it.isNotBlank() }.joinToString("  ·  ")
            val key = c.photo ?: ("#" + c.name)
            val bmp = cache.get(key) ?: run {
                val size = Ui.dp(ctx, 52)
                val b = Ui.loadBitmap(ContactRepo.photoFile(ctx, c), size)?.let { Ui.round(it, size) } ?: letterBitmap(c, size)
                cache.put(key, b); b
            }
            img.setImageBitmap(bmp)
            return row
        }

        private fun letterBitmap(c: Contact, size: Int): android.graphics.Bitmap {
            val v = Ui.avatar(this@MainActivity, c, 52, false)
            v.measure(View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY))
            v.layout(0, 0, size, size)
            val b = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
            v.draw(android.graphics.Canvas(b))
            return b
        }
    }
}
