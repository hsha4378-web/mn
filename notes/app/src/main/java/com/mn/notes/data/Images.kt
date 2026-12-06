package com.mn.notes.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.LruCache
import android.webkit.MimeTypeMap
import android.widget.ImageView
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/** Photos are copied into the app's private storage, so they stay even if deleted from the gallery. */
object Images {
    fun dir(c: Context) = File(c.filesDir, "images").apply { mkdirs() }
    fun file(c: Context, name: String) = File(dir(c), name)
    fun uri(c: Context, name: String): Uri =
        FileProvider.getUriForFile(c, c.packageName + ".files", file(c, name))

    fun isValidName(n: String) = n.isNotEmpty() && !n.contains('/') && !n.contains('\\') && n != "." && n != ".."

    /** Copies the picture behind [src] into the app. Returns the stored name, or null on failure. */
    fun import(c: Context, src: Uri): String? = try {
        val mime = c.contentResolver.getType(src)
        val ext = mime?.let { MimeTypeMap.getSingleton().getExtensionFromMimeType(it) } ?: "jpg"
        val name = UUID.randomUUID().toString() + "." + ext
        c.contentResolver.openInputStream(src)!!.use { input ->
            file(c, name).outputStream().use { input.copyTo(it) }
        }
        name
    } catch (e: Exception) { null }

    /** A new empty file for the camera to write into. */
    fun newCameraTarget(c: Context): Pair<String, Uri> {
        val name = UUID.randomUUID().toString() + ".jpg"
        file(c, name).createNewFile()
        return name to uri(c, name)
    }

    fun copy(c: Context, name: String): String? {
        val src = file(c, name)
        if (!src.exists()) return null
        val n = UUID.randomUUID().toString() + "." + src.extension.ifEmpty { "jpg" }
        src.copyTo(file(c, n))
        return n
    }

    private val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 8).toInt()) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    /** Decodes a picture no bigger than about [max] pixels on its longest side, rotated upright. */
    fun load(c: Context, name: String, max: Int): Bitmap? {
        val key = "$name@$max"
        cache.get(key)?.let { return it }
        val f = file(c, name)
        if (!f.exists()) return null
        return try {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(f.path, o)
            var sample = 1
            while (maxOf(o.outWidth, o.outHeight) / (sample * 2) >= max) sample *= 2
            var bmp = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })
                ?: return null
            val deg = try {
                ExifInterface(f.path).rotationDegrees
            } catch (e: Exception) { 0 }
            if (deg != 0) {
                val m = Matrix().apply { postRotate(deg.toFloat()) }
                bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
            }
            cache.put(key, bmp)
            bmp
        } catch (e: OutOfMemoryError) { null } catch (e: Exception) { null }
    }

    /** Loads a picture into [iv] in the background. */
    fun bind(scope: CoroutineScope, iv: ImageView, name: String, max: Int) {
        iv.tag = name
        val cached = cache.get("$name@$max")
        if (cached != null) { iv.setImageBitmap(cached); return }
        iv.setImageDrawable(null)
        scope.launch {
            val bmp = withContext(Dispatchers.IO) { load(iv.context.applicationContext, name, max) }
            if (iv.tag == name) iv.setImageBitmap(bmp)
        }
    }

    /** Deletes picture and voice files that no note uses any more. */
    fun deleteUnused(c: Context) {
        val notes = Db.all()
        val used = (notes.flatMap { it.images } + notes.flatMap { it.audio }).toHashSet()
        val old = System.currentTimeMillis() - 30 * 60 * 1000 // keep brand-new files: they may belong to an unsaved note
        (dir(c).listFiles().orEmpty().toList() + Audio.dir(c).listFiles().orEmpty().toList())
            .forEach { if (it.name !in used && it.lastModified() < old) it.delete() }
    }

    fun totalSize(c: Context) = (dir(c).listFiles().orEmpty().toList() + Audio.dir(c).listFiles().orEmpty().toList()).sumOf { it.length() }

    /** Saves a copy into the phone's gallery (Pictures/MyNotes). */
    fun saveToGallery(c: Context, name: String): Boolean = try {
        val f = file(c, name)
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(f.extension) ?: "image/jpeg"
        val v = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "note_" + System.currentTimeMillis() + "." + f.extension)
            put(MediaStore.Images.Media.MIME_TYPE, mime)
            if (Build.VERSION.SDK_INT >= 29) {
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/MyNotes")
            } else {
                @Suppress("DEPRECATION")
                val d = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "MyNotes")
                d.mkdirs()
                @Suppress("DEPRECATION")
                put(MediaStore.Images.Media.DATA, File(d, "note_" + System.currentTimeMillis() + "." + f.extension).path)
            }
        }
        val out = c.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v)!!
        c.contentResolver.openOutputStream(out)!!.use { o -> f.inputStream().use { it.copyTo(o) } }
        true
    } catch (e: Exception) { false }
}
