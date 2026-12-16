package krd.fawj3.callerid

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Intent
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.text.InputType
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.ByteArrayOutputStream
import java.io.File

/** ➕ new person / ✏️ edit person. */
class EditActivity : Activity() {
    private lateinit var c: Contact
    private var isNew = false
    private var newPhoto: ByteArray? = null
    private var removePhoto = false
    private lateinit var photoView: ImageView
    private lateinit var phonesBox: LinearLayout
    private val fields = HashMap<String, EditText>()
    private lateinit var statusGroup: RadioGroup
    private var statusTouched = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ContactRepo.ensureLoaded(this)
        val existing = ContactRepo.byId(intent.getStringExtra("id"))
        isNew = existing == null
        c = existing?.copy() ?: Contact("", emptyList())
        val d = { v: Number -> Ui.dp(this, v) }

        val root = Ui.vbox(this).apply { setBackgroundColor(Ui.BG); setPadding(d(16), d(16), d(16), d(24)) }
        root.addView(Ui.text(this, if (isNew) "➕ کەسی نوێ" else "✏️ دەستکاری", 22f, Ui.TEXT, bold = true))

        // photo
        photoView = ImageView(this)
        root.addView(photoView, LinearLayout.LayoutParams(d(120), d(120)).apply { gravity = android.view.Gravity.CENTER_HORIZONTAL; topMargin = d(10) })
        showPhoto()
        val pr = Ui.hbox(this)
        pr.addView(Ui.button(this, "🖼 گەلەری", false) { pickImage() }, Ui.lp(0, -2, 1f, d(3)))
        pr.addView(Ui.button(this, "📷 کامێرا", false) { takePhoto() }, Ui.lp(0, -2, 1f, d(3)))
        pr.addView(Ui.button(this, "لابردن", false) { removePhoto = true; newPhoto = null; showPhoto() }, Ui.lp(0, -2, 0.7f, d(3)))
        root.addView(pr)

        fun field(key: String, label: String, value: String, type: Int = InputType.TYPE_CLASS_TEXT, lines: Int = 1) {
            root.addView(Ui.text(this, label, 14f, Ui.MUTED), Ui.lp(-1, -2).apply { topMargin = d(10) })
            val e = input(value, type, lines)
            fields[key] = e
            root.addView(e, Ui.lp(-1, -2))
        }
        field("name", "ناوی تەواو *", c.name)

        root.addView(Ui.text(this, "ژمارەی مۆبایل * (07xxxxxxxxx یان ‎+964…)", 14f, Ui.MUTED), Ui.lp(-1, -2).apply { topMargin = d(10) })
        phonesBox = Ui.vbox(this)
        root.addView(phonesBox)
        (c.phones.ifEmpty { listOf("") }).forEach { addPhoneRow(it) }
        root.addView(Ui.button(this, "+ ژمارەیەکی تر", false) { addPhoneRow("") }, Ui.lp(-2, -2).apply { topMargin = d(4) })

        val num = InputType.TYPE_CLASS_NUMBER
        field("rank", "پلە", c.rank)
        field("z", "ز", c.z, num)
        field("upn", "UPN", c.upn, num)
        field("sariya", "سریە", c.sariya)
        field("workplace", "شوێنکار", c.workplace.ifBlank { c.place })
        field("unit", "یەکە", c.unit)
        field("group", "گرووپ", c.group)
        field("residence", "شوێنی نیشتەجێبوون", c.residence)
        field("wife", "هاوسەر (ژمارە)", c.wife.toString(), num)
        field("children", "منداڵ (ژمارە)", c.children.toString(), num)
        field("salary", "مووچە (دینار)", c.salary, num)
        field("subAmount", "ئابوونە — بڕ", c.subAmount, num)

        root.addView(Ui.text(this, "ئابوونە — بار", 14f, Ui.MUTED), Ui.lp(-1, -2).apply { topMargin = d(10) })
        statusGroup = RadioGroup(this).apply {
            orientation = RadioGroup.HORIZONTAL
            listOf("✓ دراوە", "✗ نەدراوە", "نازانرێت").forEachIndexed { i, t ->
                addView(RadioButton(this@EditActivity).apply { id = 200 + i; text = t; setTextColor(Ui.TEXT); textSize = 15f })
            }
            check(when (c.subPaid()) { true -> 200; false -> 201; null -> 202 })
            setOnCheckedChangeListener { _, _ -> statusTouched = true }
        }
        root.addView(statusGroup)
        field("subMonth", "ئابوونە — دوایین مانگی دراو", c.subMonth)
        field("note", "تێبینی", c.note, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE, 3)

        val br = Ui.hbox(this).apply { setPadding(0, d(16), 0, 0) }
        br.addView(Ui.button(this, "💾 پاشەکەوتکردن") { save() }, Ui.lp(0, -2, 1f, d(3)))
        br.addView(Ui.button(this, "پاشگەزبوونەوە", false) { finish() }, Ui.lp(0, -2, 1f, d(3)))
        root.addView(br)

        setContentView(ScrollView(this).apply { setBackgroundColor(Ui.BG); addView(root) })
    }

    private fun input(value: String, type: Int, lines: Int = 1) = EditText(this).apply {
        setText(value); inputType = type; setTextColor(Ui.TEXT); textSize = 16f
        background = Ui.bg(this@EditActivity, Ui.CARD, 12, 0xFF1F2A3A.toInt())
        setPadding(Ui.dp(context, 12), Ui.dp(context, 10), Ui.dp(context, 12), Ui.dp(context, 10))
        textDirection = View.TEXT_DIRECTION_ANY_RTL
        if (lines > 1) { minLines = lines; isSingleLine = false } else isSingleLine = true
    }

    private fun addPhoneRow(v: String) {
        val row = Ui.hbox(this).apply { gravity = android.view.Gravity.CENTER_VERTICAL }
        val e = input(v, InputType.TYPE_CLASS_PHONE).apply { textDirection = View.TEXT_DIRECTION_LTR }
        row.addView(e, Ui.lp(0, -2, 1f))
        row.addView(TextView(this).apply {
            text = "✕"; textSize = 20f; setTextColor(Ui.BAD); setPadding(Ui.dp(context, 12), 0, Ui.dp(context, 6), 0)
            setOnClickListener { if (phonesBox.childCount > 1) phonesBox.removeView(row) else e.setText("") }
        })
        phonesBox.addView(row, Ui.lp(-1, -2).apply { topMargin = Ui.dp(this@EditActivity, 4) })
    }

    private fun showPhoto() {
        val size = Ui.dp(this, 120)
        val bmp = newPhoto?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
            ?: if (removePhoto) null else Ui.loadBitmap(ContactRepo.photoFile(this, c), size)
        if (bmp != null) photoView.setImageBitmap(Ui.round(bmp, size))
        else photoView.setImageDrawable(android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.OVAL; setColor(Ui.CARD2); setStroke(Ui.dp(this@EditActivity, 2), Ui.ACCENT)
        })
    }

    // ---------- photo ----------
    private fun pickImage() {
        runCatching { startActivityForResult(Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE), 11) }
    }

    private fun takePhoto() {
        val f = CameraProvider.file(this); f.delete()
        val uri = CameraProvider.uri()
        val i = Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT, uri)
            .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        i.clipData = ClipData.newRawUri("photo", uri)
        try { startActivityForResult(i, 12) } catch (e: Exception) {
            Toast.makeText(this, "کامێرا نەدۆزرایەوە", Toast.LENGTH_SHORT).show()
        }
    }

    @Deprecated("framework API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val bytes = runCatching {
            when (requestCode) {
                11 -> data?.data?.let { u -> contentResolver.openInputStream(u)!!.use { it.readBytes() } }
                12 -> CameraProvider.file(this).takeIf { it.length() > 0 }?.readBytes()
                    ?: (data?.extras?.get("data") as? Bitmap)?.let { b -> ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray() }
                else -> null
            }
        }.getOrNull() ?: return
        newPhoto = compress(bytes) ?: return Toast.makeText(this, "وێنەکە نەخوێندرایەوە", Toast.LENGTH_SHORT).show()
        removePhoto = false
        showPhoto()
    }

    /** Max 640 px, rotated upright, JPEG 85. */
    private fun compress(bytes: ByteArray): ByteArray? = runCatching {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        var s = 1
        while (maxOf(o.outWidth, o.outHeight) / (s * 2) >= 640) s *= 2
        var b = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = s })!!
        val rot = when (ExifInterface(bytes.inputStream()).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f; ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f; else -> 0f
        }
        val scale = minOf(1f, 640f / maxOf(b.width, b.height))
        if (rot != 0f || scale < 1f) {
            val m = Matrix().apply { postScale(scale, scale); postRotate(rot) }
            b = Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true)
        }
        ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
    }.getOrNull()

    // ---------- save ----------
    private fun cleanPhone(s: String): String {
        val t = s.trim()
        return (if (t.startsWith("+")) "+" else "") + ContactRepo.digits(t)
    }

    private fun validPhone(p: String) = Regex("^07\\d{9}$").matches(p) || Regex("^(\\+|00)9647\\d{9}$").matches(p)

    private fun save(confirmedDuplicate: Boolean = false) {
        val get = { k: String -> fields[k]!!.text.toString().trim() }
        val name = get("name")
        if (name.isBlank()) return err("ناو بنووسە")
        val phones = (0 until phonesBox.childCount).map {
            ((phonesBox.getChildAt(it) as LinearLayout).getChildAt(0) as EditText).text.toString()
        }.map { cleanPhone(it) }.filter { it.isNotEmpty() && it != "+" }.distinct()
        if (phones.isEmpty()) return err("بەلایەنی کەمەوە یەک ژمارە پێویستە")
        phones.firstOrNull { !validPhone(it) }?.let { return err("ژمارەی هەڵە: $it\nدەبێت 07xxxxxxxxx یان ‎+9647xxxxxxxxx بێت") }
        if (!confirmedDuplicate) {
            val dup = phones.flatMap { ContactRepo.owners(it, c.id) }.distinct()
            if (dup.isNotEmpty()) {
                AlertDialog.Builder(this).setTitle("⚠ ژمارەکە هی کەسێکی ترە")
                    .setMessage(dup.joinToString("\n") { "• " + it.name } + "\n\nهەر پاشەکەوت بکرێت؟")
                    .setPositiveButton("بەڵێ") { _, _ -> save(true) }.setNegativeButton("نەخێر", null).show()
                return
            }
        }
        c.name = name; c.phones = phones
        c.rank = get("rank"); c.z = ContactRepo.digits(get("z")).ifEmpty { get("z") }; c.upn = get("upn")
        c.sariya = get("sariya"); c.workplace = get("workplace"); c.unit = get("unit"); c.group = get("group")
        c.residence = get("residence")
        c.wife = get("wife").let { ContactRepo.digits(it).toIntOrNull() ?: 0 }
        c.children = get("children").let { ContactRepo.digits(it).toIntOrNull() ?: 0 }
        c.salary = get("salary"); c.subAmount = get("subAmount"); c.subMonth = get("subMonth"); c.note = fields["note"]!!.text.toString()
        // untouched radio keeps the imported text as it was
        if (statusTouched) c.subStatus = when (statusGroup.checkedRadioButtonId) { 200 -> "دراوە"; 201 -> "نەدراوە"; else -> "" }
        if (removePhoto) c.photo = null
        ContactRepo.upsert(this, c, newPhoto)
        Toast.makeText(this, "✓ پاشەکەوت کرا", Toast.LENGTH_SHORT).show()
        setResult(RESULT_OK); finish()
    }

    private fun err(m: String) { AlertDialog.Builder(this).setMessage(m).setPositiveButton("باشە", null).show() }
}

/** Minimal file provider so the camera app can write the full-size photo (no androidx). */
class CameraProvider : ContentProvider() {
    companion object {
        const val AUTH = "krd.fawj3.callerid.camera"
        fun file(ctx: android.content.Context) = File(ctx.cacheDir, "camera.jpg")
        fun uri(): Uri = Uri.parse("content://$AUTH/camera.jpg")
    }
    override fun onCreate() = true
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val f = file(context!!)
        if (!f.exists()) f.createNewFile()
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.parseMode(mode))
    }
    override fun getType(uri: Uri) = "image/jpeg"
    override fun query(u: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? = null
    override fun insert(u: Uri, v: ContentValues?): Uri? = null
    override fun delete(u: Uri, s: String?, a: Array<out String>?) = 0
    override fun update(u: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = 0
}
