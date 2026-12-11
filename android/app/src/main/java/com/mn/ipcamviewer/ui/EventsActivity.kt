package com.mn.ipcamviewer.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.text.format.DateFormat
import android.util.LruCache
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.RadioGroup
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.mn.ipcamviewer.R
import com.mn.ipcamviewer.ai.AiEvent
import com.mn.ipcamviewer.ai.AiEventStore
import com.mn.ipcamviewer.ai.Kind
import com.mn.ipcamviewer.ai.Plates
import java.util.Date
import java.util.concurrent.Executors

/** Log of everything the AI found: people, vehicles, number plates. Search by plate. */
class EventsActivity : AppCompatActivity() {
    private lateinit var store: AiEventStore
    private lateinit var adapter: Adapter
    private lateinit var search: EditText
    private lateinit var filter: RadioGroup
    private lateinit var count: TextView
    private val onChange: () -> Unit = { runOnUiThread { refresh() } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_events)
        val tb = findViewById<MaterialToolbar>(R.id.toolbar)
        setSupportActionBar(tb)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        store = AiEventStore.get(this)
        search = findViewById(R.id.search)
        filter = findViewById(R.id.filter)
        count = findViewById(R.id.count)
        adapter = Adapter(this)
        val list = findViewById<ListView>(R.id.list)
        list.adapter = adapter
        list.setOnItemClickListener { _, _, pos, _ -> showEvent(adapter.items[pos]) }
        search.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) = refresh()
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        filter.setOnCheckedChangeListener { _, _ -> refresh() }
        refresh()
    }

    override fun onStart() { super.onStart(); store.addListener(onChange); refresh() }
    override fun onStop() { store.removeListener(onChange); super.onStop() }

    private fun refresh() {
        val q = Plates.key(Plates.normalize(search.text.toString()))
        val f = filter.checkedRadioButtonId
        adapter.items = store.all().filter { e ->
            when (f) {
                R.id.fVehicles -> e.kind == Kind.VEHICLE
                R.id.fPlates -> e.plate.isNotEmpty()
                R.id.fPeople -> e.kind == Kind.PERSON
                else -> true
            } && (q.isEmpty() || Plates.key(e.plate).contains(q) || e.make.uppercase().contains(q) || e.model.uppercase().contains(q))
        }
        adapter.notifyDataSetChanged()
        count.text = getString(R.string.detections_count, adapter.items.size)
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menu.add(0, 2, 0, R.string.plate_lists)
        menu.add(0, 1, 0, R.string.delete_all)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            android.R.id.home -> finish()
            2 -> PlateListsDialog.show(this)
            1 -> MaterialAlertDialogBuilder(this).setMessage(R.string.delete_all_confirm)
                .setPositiveButton(R.string.delete) { _, _ -> store.clear() }
                .setNegativeButton(R.string.cancel, null).show()
        }
        return true
    }

    private fun showEvent(e: AiEvent) {
        val img = ImageView(this).apply {
            adjustViewBounds = true
            setImageBitmap(BitmapFactory.decodeFile(store.image(e).path))
        }
        val text = TextView(this).apply {
            text = details(this@EventsActivity, e)
            setPadding(48, 24, 48, 0)
            textSize = 15f
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(img); addView(text)
        }
        val b = MaterialAlertDialogBuilder(this)
            .setTitle(title(this, e))
            .setView(box)
            .setPositiveButton(android.R.string.ok, null)
            .setNegativeButton(R.string.delete) { _, _ -> store.delete(e.id) }
        if (e.plate.isNotEmpty()) b.setNeutralButton(R.string.add_to_list) { _, _ -> PlateListsDialog.addFromEvent(this, e.plate) }
        b.show()
    }

    companion object {
        /** plates and make/model are left-to-right even inside Kurdish text */
        fun ltr(s: String): String = android.text.BidiFormatter.getInstance().unicodeWrap(s, android.text.TextDirectionHeuristics.LTR)

        fun labelName(c: Context, label: String) = when (label) {
            "person" -> c.getString(R.string.label_person)
            "car" -> c.getString(R.string.label_car)
            "truck" -> c.getString(R.string.label_truck)
            "bus" -> c.getString(R.string.label_bus)
            "motorcycle" -> c.getString(R.string.label_motorcycle)
            else -> label
        }

        fun colorName(c: Context, color: String): String {
            val id = c.resources.getIdentifier("color_" + color.lowercase(), "string", c.packageName)
            return if (id != 0) c.getString(id) else color
        }

        fun title(c: Context, e: AiEvent) = when {
            e.plate.isEmpty() -> labelName(c, e.label)
            e.listed == "black" -> "⛔ " + ltr(e.plate)
            else -> ltr(e.plate)
        }

        private fun time(c: Context, t: Long) =
            DateFormat.getMediumDateFormat(c).format(Date(t)) + " " + DateFormat.getTimeFormat(c).format(Date(t))

        fun details(c: Context, e: AiEvent) = buildString {
            append(labelName(c, e.label))
            if (e.color.isNotEmpty()) append(" · ").append(colorName(c, e.color))
            val mm = listOf(e.make, e.model).filter { it.isNotEmpty() }.joinToString(" ")
            if (mm.isNotEmpty()) append(" · ").append(ltr(mm))
            if (e.plate.isNotEmpty()) {
                append("\n").append(c.getString(R.string.plate)).append(": ").append(ltr(e.plate))
                append(" (").append(c.getString(if (e.plateSource == "cloud") R.string.read_online else R.string.read_on_phone)).append(")")
            }
            if (e.listed == "black") append("\n⛔ ").append(c.getString(R.string.on_black_list))
            append("\n").append(e.cameraName)
            append("\n").append(time(c, e.time))
            // the same vehicle stayed or came back: when it was seen last
            if (e.lastSeen - e.time > 60_000L) append("\n").append(c.getString(R.string.last_seen)).append(": ").append(time(c, e.lastSeen))
        }
    }

    private class Adapter(val ctx: EventsActivity) : BaseAdapter() {
        var items: List<AiEvent> = emptyList()
        private val cache = LruCache<String, Bitmap>(80)
        private val loader = Executors.newSingleThreadExecutor()

        override fun getCount() = items.size
        override fun getItem(p: Int) = items[p]
        override fun getItemId(p: Int) = p.toLong()

        override fun getView(p: Int, convert: View?, parent: ViewGroup): View {
            val v = convert ?: ctx.layoutInflater.inflate(R.layout.row_event, parent, false)
            val e = items[p]
            v.findViewById<TextView>(R.id.title).text = title(ctx, e)
            v.findViewById<TextView>(R.id.sub).text = buildString {
                if (e.plate.isNotEmpty()) append(labelName(ctx, e.label))
                if (e.color.isNotEmpty()) { if (isNotEmpty()) append(" · "); append(colorName(ctx, e.color)) }
                val mm = listOf(e.make, e.model).filter { it.isNotEmpty() }.joinToString(" ")
                if (mm.isNotEmpty()) { if (isNotEmpty()) append(" · "); append(ltr(mm)) }
                if (isNotEmpty()) append(" · ")
                append(e.cameraName)
            }
            v.findViewById<TextView>(R.id.time).text =
                DateFormat.getMediumDateFormat(ctx).format(Date(e.time)) + " " + DateFormat.getTimeFormat(ctx).format(Date(e.time))
            val iv = v.findViewById<ImageView>(R.id.thumb)
            iv.tag = e.id
            val cached = cache.get(e.id)
            if (cached != null) iv.setImageBitmap(cached) else {
                iv.setImageDrawable(null)
                val file = ctx.store.image(e)
                loader.execute {
                    val o = BitmapFactory.Options().apply { inSampleSize = 4 }
                    val b = BitmapFactory.decodeFile(file.path, o) ?: return@execute
                    cache.put(e.id, b)
                    ctx.runOnUiThread { if (iv.tag == e.id) iv.setImageBitmap(b) }
                }
            }
            return v
        }
    }
}
