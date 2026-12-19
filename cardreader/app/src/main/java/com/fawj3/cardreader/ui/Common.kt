package com.fawj3.cardreader.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fawj3.cardreader.core.Box
import com.fawj3.cardreader.core.Flag
import com.fawj3.cardreader.core.Severity
import com.fawj3.cardreader.data.Files
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Small LRU so scrolling lists do not decode the same crop again. */
object CropCache {
    private val cache = object : android.util.LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    fun get(k: String): Bitmap? = cache.get(k)
    fun put(k: String, b: Bitmap) { cache.put(k, b) }
    fun clear() = cache.evictAll()
}

fun decodeRegion(file: File, box: Box?, maxW: Int): Bitmap? {
    if (!file.exists()) return null
    if (box == null) {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, o)
        var s = 1; while (o.outWidth / (s * 2) >= maxW) s *= 2
        return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = s })
    }
    @Suppress("DEPRECATION")
    val dec = if (Build.VERSION.SDK_INT >= 31) BitmapRegionDecoder.newInstance(file.path) else BitmapRegionDecoder.newInstance(file.path, false)
    return try {
        val r = Rect(box.x0.coerceAtLeast(0), box.y0.coerceAtLeast(0), box.x1.coerceAtMost(dec!!.width), box.y1.coerceAtMost(dec.height))
        if (r.width() <= 0 || r.height() <= 0) return null
        var s = 1; while (r.width() / (s * 2) >= maxW) s *= 2
        dec.decodeRegion(r, BitmapFactory.Options().apply { inSampleSize = s })
    } finally { dec?.recycle() }
}

/** Shows the part of a page image where a value was read, so the user can check it by eye. */
@Composable
fun CropImage(file: File, box: Box?, modifier: Modifier = Modifier, maxW: Int = 900) {
    val key = file.path + "|" + box?.encode() + "|" + maxW + "|" + file.lastModified()
    var bmp by remember(key) { mutableStateOf(CropCache.get(key)) }
    LaunchedEffect(key) {
        if (bmp == null) bmp = withContext(Dispatchers.IO) { runCatching { decodeRegion(file, box, maxW) }.getOrNull() }?.also { CropCache.put(key, it) }
    }
    val b = bmp
    if (b != null) Image(b.asImageBitmap(), null, modifier.clip(RoundedCornerShape(6.dp)).background(Color.White), contentScale = ContentScale.Fit)
    else Box(modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(6.dp)).background(C.surface2))
}

@Composable
fun PageThumb(jobId: Long, page: Int, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    CropImage(Files.pageImage(ctx, jobId, page), null, modifier, 500)
}

fun sevColor(s: Severity) = when (s) { Severity.ERROR -> C.err; Severity.WARN -> C.warn; Severity.INFO -> C.dim }

@Composable
fun FlagLine(f: Flag, onApply: (() -> Unit)? = null, onPick: ((String) -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(sevColor(f.severity)))
            Spacer(Modifier.width(8.dp))
            Text(f.message, color = sevColor(f.severity), fontSize = 13.sp, modifier = Modifier.weight(1f))
            if (onApply != null && f.suggestion != null && f.alts.isEmpty()) {
                TextButton(onClick = onApply, contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Text("${f.suggestion} ←", fontSize = 13.sp, color = C.accent, fontWeight = FontWeight.Bold)
                }
            }
        }
        // top suggestions as chips (one tap = use it)
        if (onPick != null && f.alts.isNotEmpty()) Row(Modifier.padding(start = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            f.alts.take(3).forEach { a -> SuggestionChip(onClick = { onPick(a) }, label = { Text(a, fontSize = 13.sp, color = C.accent) }) }
        }
    }
}

/** ✔ ⚠ ✘ mark of a checked value. */
@Composable
fun StatusMark(c: Char?) {
    if (c == null) return
    Text(c.toString(), fontSize = 16.sp, fontWeight = FontWeight.Bold,
        color = when (c) { '✔' -> C.ok; '⚠' -> C.warn; else -> C.err }, modifier = Modifier.padding(horizontal = 4.dp))
}

@Composable
fun SectionTitle(t: String, modifier: Modifier = Modifier) =
    Text(t, color = C.accent, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = modifier.padding(vertical = 8.dp))

@Composable
fun Pill(text: String, color: Color) {
    Text(text, color = color, fontSize = 12.sp, modifier = Modifier.clip(RoundedCornerShape(10.dp))
        .background(color.copy(alpha = 0.15f)).padding(horizontal = 8.dp, vertical = 2.dp))
}

@Composable
fun BigButton(text: String, icon: @Composable (() -> Unit)? = null, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick = onClick, enabled = enabled, modifier = modifier.heightIn(min = 64.dp), shape = RoundedCornerShape(14.dp)) {
        if (icon != null) { icon(); Spacer(Modifier.width(8.dp)) }
        Text(text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

/** Western digits for numbers, but keeps the text RTL-friendly. */
fun ltr(s: String) = "\u2066$s\u2069"

/** Small credit line shown at the bottom of the main screens. */
@Composable
fun CreditFooter(modifier: Modifier = Modifier) {
    Text(androidx.compose.ui.res.stringResource(com.fawj3.cardreader.R.string.credit), color = C.dim.copy(alpha = 0.7f), fontSize = 11.sp,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = modifier.fillMaxWidth().padding(vertical = 8.dp))
}
