package com.mn.ipcamviewer.player

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Saves snapshots / recordings to the phone gallery (Pictures|Movies/IPCamViewer). */
object MediaSaver {
    private const val FOLDER = "IPCamViewer"

    private fun stamp() = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    private fun safe(name: String) = name.replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_").ifEmpty { "camera" }

    /** Lossless PNG at the camera's full resolution. Returns a user-visible location. */
    fun saveSnapshot(ctx: Context, bmp: Bitmap, camName: String): String =
        savePicture(ctx, "${safe(camName)}_${stamp()}.png", "image/png") { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }

    /** The camera's own JPEG, saved byte for byte (not encoded again). Returns a user-visible location. */
    fun saveJpeg(ctx: Context, jpeg: ByteArray, camName: String): String =
        savePicture(ctx, "${safe(camName)}_${stamp()}.jpg", "image/jpeg") { it.write(jpeg) }

    private fun savePicture(ctx: Context, name: String, mime: String, write: (java.io.OutputStream) -> Unit): String {
        if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, name)
                put(MediaStore.Images.Media.MIME_TYPE, mime)
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$FOLDER")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("MediaStore insert failed")
            ctx.contentResolver.openOutputStream(uri)!!.use(write)
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            ctx.contentResolver.update(uri, values, null, null)
            return "${Environment.DIRECTORY_PICTURES}/$FOLDER/$name"
        }
        val dir = File(ctx.getExternalFilesDir(Environment.DIRECTORY_PICTURES), FOLDER).apply { mkdirs() }
        val f = File(dir, name)
        f.outputStream().use(write)
        return f.absolutePath
    }

    /** Folder where libVLC writes a recording while it is running. */
    fun recordingTempDir(ctx: Context): File =
        File(ctx.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: ctx.filesDir, "recording").apply { mkdirs() }

    /** Move a finished recording into the gallery. Returns a user-visible location. */
    fun publishRecording(ctx: Context, file: File, camName: String): String {
        val ext = file.extension.ifEmpty { "mp4" }
        val name = "${safe(camName)}_${stamp()}.$ext"
        if (Build.VERSION.SDK_INT >= 29) {
            val mime = when (ext.lowercase()) { "mkv" -> "video/x-matroska"; "ts" -> "video/mp2t"; "avi" -> "video/x-msvideo"; else -> "video/mp4" }
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, name)
                put(MediaStore.Video.Media.MIME_TYPE, mime)
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/$FOLDER")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val uri = ctx.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: return file.absolutePath
            ctx.contentResolver.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            ctx.contentResolver.update(uri, values, null, null)
            file.delete()
            return "${Environment.DIRECTORY_MOVIES}/$FOLDER/$name"
        }
        val dest = File(File(ctx.getExternalFilesDir(Environment.DIRECTORY_MOVIES), FOLDER).apply { mkdirs() }, name)
        if (!file.renameTo(dest)) { file.copyTo(dest, true); file.delete() }
        return dest.absolutePath
    }
}
