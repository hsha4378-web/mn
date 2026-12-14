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
import com.mn.ipcamviewer.alert.AlertHours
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

    // ---------------------------------------------------------------- smart search
    private var fCamera = ""
    private var fColor = ""
    private var fDay = 0L
    private var fHourFrom = -1
    private var fHourTo = -1

    private fun refresh() {
        val raw = search.text.toString().trim()
        val q = Plates.key(Plates.normalize(raw))
        val words = raw.lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val f = filter.checkedRadioButtonId
        val cal = java.util.Calendar.getInstance()
        adapter.items = store.all().filter { e ->
            when (f) {
                R.id.fVehicles -> e.kind == Kind.VEHICLE
                R.id.fPlates -> e.plate.isNotEmpty()
                R.id.fPeople -> e.kind == Kind.PERSON
                else -> true
            } && (fCamera.isEmpty() || e.cameraId == fCamera) &&
                (fColor.isEmpty() || e.color.equals(fColor, true)) &&
                (fDay == 0L || com.mn.ipcamviewer.net.Playback.dayStart(e.time) == fDay) &&
                (fHourFrom < 0 || run { cal.timeInMillis = e.time; AlertHours.inside(cal.get(java.util.Calendar.HOUR_OF_DAY), fHourFrom, fHourTo) }) &&
                (raw.isEmpty() || matches(e, q, words))
        }
        adapter.notifyDataSetChanged()
        count.text = getString(R.string.detections_count, adapter.items.size) + filterSummary()
    }

    /** plate, make / model, camera name, colour or kind, in either language the app shows them in */
    private fun matches(e: AiEvent, q: String, words: List<String>): Boolean {
        if (q.isNotEmpty() && (com.mn.ipcamviewer.ai.PlateSearch.matches(e.plate, q) || e.make.uppercase().contains(q) || e.model.uppercase().contains(q))) return true
        val hay = listOf(e.cameraName, e.color, colorName(this, e.color), e.label, labelName(this, e.label), e.make, e.model)
            .joinToString(" ").lowercase()
        return words.isNotEmpty() && words.all { hay.contains(it) }
    }

    private fun hours(a: Int, b: Int) = String.format(java.util.Locale.US, "%02d:00–%02d:00", a, b)

    private fun filterSummary(): String {
        val parts = mutableListOf<String>()
        if (fCamera.isNotEmpty()) parts += com.mn.ipcamviewer.data.CameraStore.get(this).get(fCamera)?.name ?: fCamera
        if (fColor.isNotEmpty()) parts += colorName(this, fColor)
        if (fDay != 0L) parts += DateFormat.getMediumDateFormat(this).format(Date(fDay))
        if (fHourFrom >= 0) parts += hours(fHourFrom, fHourTo)
        return if (parts.isEmpty()) "" else "  ·  " + parts.joinToString(" · ")
    }

    private fun showFilters() {
        val camName = com.mn.ipcamviewer.data.CameraStore.get(this).get(fCamera)?.name
        val items = arrayOf(
            getString(R.string.filter_camera) + ": " + (camName ?: getString(R.string.all_cameras)),
            getString(R.string.filter_color) + ": " + (if (fColor.isEmpty()) getString(R.string.any) else colorName(this, fColor)),
            getString(R.string.filter_day) + ": " + (if (fDay == 0L) getString(R.string.any) else DateFormat.getMediumDateFormat(this).format(Date(fDay))),
            getString(R.string.filter_hours) + ": " + (if (fHourFrom < 0) getString(R.string.any) else hours(fHourFrom, fHourTo)),
            getString(R.string.clear_filters),
        )
        MaterialAlertDialogBuilder(this).setTitle(R.string.smart_search).setItems(items) { _, i ->
            when (i) {
                0 -> {
                    val cams = com.mn.ipcamviewer.data.CameraStore.get(this).cameras.toList()
                    MaterialAlertDialogBuilder(this).setItems((listOf(getString(R.string.all_cameras)) + cams.map { it.name }).toTypedArray()) { _, j ->
                        fCamera = if (j == 0) "" else cams[j - 1].id; refresh(); showFilters()
                    }.show()
                }
                1 -> {
                    val colors = store.all().map { it.color.lowercase() }.filter { it.isNotEmpty() }.distinct().sorted()
                    MaterialAlertDialogBuilder(this).setItems((listOf(getString(R.string.any)) + colors.map { colorName(this, it) }).toTypedArray()) { _, j ->
                        fColor = if (j == 0) "" else colors[j - 1]; refresh(); showFilters()
                    }.show()
                }
                2 -> {
                    val c = java.util.Calendar.getInstance()
                    android.app.DatePickerDialog(this, { _, y, m, d ->
                        fDay = java.util.Calendar.getInstance().apply { set(y, m, d, 0, 0, 0); set(java.util.Calendar.MILLISECOND, 0) }.timeInMillis
                        refresh(); showFilters()
                    }, c.get(java.util.Calendar.YEAR), c.get(java.util.Calendar.MONTH), c.get(java.util.Calendar.DAY_OF_MONTH)).apply {
                        setButton(android.content.DialogInterface.BUTTON_NEUTRAL, getString(R.string.any)) { _, _ -> fDay = 0L; refresh(); showFilters() }
                    }.show()
                }
                3 -> pickHours()
                4 -> { fCamera = ""; fColor = ""; fDay = 0L; fHourFrom = -1; fHourTo = -1; refresh() }
            }
        }.setPositiveButton(android.R.string.ok, null).show()
    }

    private fun pickHours() {
        val hs = (0..23).map { String.format(java.util.Locale.US, "%02d:00", it) }.toTypedArray()
        MaterialAlertDialogBuilder(this).setTitle(R.string.hours_from).setItems(hs) { _, a ->
            MaterialAlertDialogBuilder(this).setTitle(R.string.hours_to).setItems(hs) { _, b ->
                fHourFrom = a; fHourTo = b; refresh(); showFilters()
            }.show()
        }.setNeutralButton(R.string.any) { _, _ -> fHourFrom = -1; fHourTo = -1; refresh(); showFilters() }.show()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menu.add(0, 3, 0, R.string.smart_search).setIcon(R.drawable.ic_search)
            .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
        menu.add(0, 4, 0, R.string.stats)
        menu.add(0, 2, 0, R.string.plate_lists)
        menu.add(0, 1, 0, R.string.delete_all)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            android.R.id.home -> finish()
            3 -> showFilters()
            4 -> startActivity(android.content.Intent(this, StatsActivity::class.java))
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
            text = details(this@EventsActivity, e) +
                (if (e.plate.isEmpty()) "" else "\n\n" + report(this@EventsActivity, e.plate, store.all()))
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

        /** how often a plate was seen: times, days, first / last, cameras */
        fun report(c: Context, plate: String, events: List<AiEvent>): String {
            val r = com.mn.ipcamviewer.ai.PlateReport.of(plate, events) ?: return c.getString(R.string.plate_never_seen)
            val cams = r.cameras.joinToString(", ") { "${it.first} (${it.second})" }
            return ltr(plate) + "\n" + c.getString(R.string.plate_report, r.times, r.days, time(c, r.first), time(c, r.last), cams)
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
