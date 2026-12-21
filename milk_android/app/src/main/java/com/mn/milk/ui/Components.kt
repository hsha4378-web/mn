package com.mn.milk.ui

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.mn.milk.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** System-bar heights measured in the activity window; dialogs cannot measure them themselves. */
val LocalSystemInsets = compositionLocalOf { PaddingValues(0.dp) }

private val avatarColors = listOf(
    Color(0xFF0F766E), Color(0xFFB45309), Color(0xFF7C3AED), Color(0xFFBE185D),
    Color(0xFF1D4ED8), Color(0xFF15803D), Color(0xFFC2410C), Color(0xFF0E7490),
)

@Composable
fun CowAvatar(id: Long?, name: String, size: Int = 42, photo: String = "") {
    val ctx = LocalContext.current
    if (photo.isNotBlank()) {
        Thumb(File(mediaDir(ctx), photo), Modifier.size(size.dp).clip(CircleShape), max = size * 3)
        return
    }
    val c = if (id == null) P.muted else avatarColors[(id % avatarColors.size).toInt()].let { if (P.dark) it.copy(alpha = 1f) else it }
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(c.copy(alpha = if (P.dark) .28f else .14f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(name.trim().take(1).ifEmpty { "؟" }, color = if (P.dark) Color.White else c, fontWeight = FontWeight.Bold, fontSize = (size / 2.3).sp)
    }
}

@Composable
fun CowAvatar(c: Cow, size: Int = 42) = CowAvatar(c.id, c.name, size, c.photo)

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = P.ink)
        action?.invoke()
    }
}

@Composable
fun ScreenTitle(text: String, sub: String? = null, action: (@Composable () -> Unit)? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
        Column(Modifier.weight(1f)) {
            Text(text, fontSize = 26.sp, fontWeight = FontWeight.Black, color = P.ink)
            if (sub != null) Text(sub, color = P.muted, fontSize = 13.sp)
        }
        action?.invoke()
    }
}

@Composable
fun AppCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, color: Color = P.card, content: @Composable ColumnScope.() -> Unit) {
    val m = modifier.fillMaxWidth()
    val colors = CardDefaults.cardColors(containerColor = color, contentColor = P.ink)
    val el = CardDefaults.cardElevation(defaultElevation = if (P.dark) 0.dp else 1.dp)
    if (onClick != null) Card(onClick, m, shape = MaterialTheme.shapes.large, colors = colors, elevation = el) { Column(Modifier.padding(16.dp), content = content) }
    else Card(m, shape = MaterialTheme.shapes.large, colors = colors, elevation = el) { Column(Modifier.padding(16.dp), content = content) }
}

data class SegOption<T>(val value: T, val label: String, val icon: ImageVector? = null, val color: Color? = null)

/** Large switch between a few options, easy to hit with a thumb. */
@Composable
fun <T> Segmented(options: List<SegOption<T>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(P.segBg).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for (o in options) {
            val on = o.value == selected
            val bg by animateColorAsState(if (on) o.color ?: P.teal else Color.Transparent, label = "seg")
            val fg by animateColorAsState(if (on) Color.White else P.muted, label = "segfg")
            Row(
                Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(12.dp)).background(bg).clickable { onSelect(o.value) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                if (o.icon != null) {
                    Icon(o.icon, null, tint = fg, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Text(o.label, color = fg, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, fontSize = 15.sp, maxLines = 1)
            }
        }
    }
}

@Composable
fun Pill(text: String, icon: ImageVector?, fg: Color, bg: Color) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = fg, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
        }
        Text(text, color = fg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
fun IconBox(icon: ImageVector, fg: Color, bg: Color, size: Int = 44) {
    Box(Modifier.size(size.dp).clip(RoundedCornerShape(14.dp)).background(bg), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = fg)
    }
}

@Composable
fun EmptyText(text: String) = Text(
    text, color = P.muted, modifier = Modifier.fillMaxWidth().padding(24.dp), textAlign = TextAlign.Center,
)

@Composable
fun Stepper(label: String, prev: () -> Unit, next: (() -> Unit)?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        FilledTonalIconButton(prev) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "پێشوو") }
        Text(label, Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = P.ink)
        FilledTonalIconButton({ next?.invoke() }, enabled = next != null) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "دواتر") }
    }
}

@Composable
fun BigButton(text: String, icon: ImageVector, color: Color = P.teal, modifier: Modifier = Modifier.fillMaxWidth(), onClick: () -> Unit) {
    Button(
        onClick, modifier.height(56.dp), shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.White),
    ) {
        Icon(icon, null)
        Spacer(Modifier.width(8.dp))
        Text(text, fontWeight = FontWeight.Bold, fontSize = 16.sp)
    }
}

@Composable
fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = P.teal, unfocusedBorderColor = P.line,
    focusedContainerColor = P.card, unfocusedContainerColor = P.card,
)

@Composable
fun NumField(
    value: String, onChange: (String) -> Unit, modifier: Modifier, suffix: String = "L",
    big: Boolean = false, label: String? = null, money: Boolean = false,
) {
    OutlinedTextField(
        value, { v -> if (v.length <= (if (money) 12 else 7)) onChange(v) }, modifier,
        singleLine = true,
        label = label?.let { { Text(it) } },
        placeholder = { Text("0", Modifier.fillMaxWidth(), textAlign = TextAlign.Center, color = P.muted.copy(.5f)) },
        suffix = { Text(suffix, color = P.muted) },
        textStyle = TextStyle(fontSize = if (big) 28.sp else 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, color = P.ink),
        keyboardOptions = KeyboardOptions(keyboardType = if (money) KeyboardType.Number else KeyboardType.Decimal, imeAction = ImeAction.Next),
        shape = RoundedCornerShape(14.dp),
        colors = fieldColors(),
    )
}

@Composable
fun TextInput(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier.fillMaxWidth(), lines: Int = 1, icon: ImageVector? = null) {
    OutlinedTextField(
        value, onChange, modifier, label = { Text(label) }, singleLine = lines == 1, maxLines = lines,
        leadingIcon = icon?.let { { Icon(it, null) } },
        shape = RoundedCornerShape(14.dp), colors = fieldColors(),
    )
}

/** Tappable date box; [value] is yyyy-MM-dd or empty when [optional]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier.fillMaxWidth(), optional: Boolean = false) {
    var open by remember { mutableStateOf(false) }
    val d = value.toDateOrNull()
    Row(
        modifier.clip(RoundedCornerShape(14.dp)).background(P.card).clickable { open = true }
            .padding(1.dp).clip(RoundedCornerShape(13.dp)).background(P.segBg.copy(alpha = .5f)).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.CalendarMonth, null, tint = P.teal)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(label, color = P.muted, fontSize = 12.sp)
            Text(d?.let { "${it.weekday()} · ${it.ku()}" } ?: "دیاری نەکراوە", color = if (d == null) P.muted else P.ink, fontWeight = FontWeight.SemiBold)
        }
        if (optional && d != null) IconButton({ onChange("") }, Modifier.size(32.dp)) { Icon(Icons.Rounded.Close, "سڕینەوە", tint = P.muted) }
    }
    if (open) {
        val st = rememberDatePickerState(initialSelectedDateMillis = (d ?: LocalDate.now()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton({
                    st.selectedDateMillis?.let { onChange(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString()) }
                    open = false
                }) { Text("باشە") }
            },
            dismissButton = { TextButton({ open = false }) { Text("پاشگەزبوونەوە") } },
        ) { DatePicker(st, showModeToggle = false) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> ChipPicker(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEach { (v, l) ->
            FilterChip(
                v == selected, { onSelect(v) }, { Text(l) },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = P.teal, selectedLabelColor = Color.White),
            )
        }
    }
}

/** Full-screen form with a close button, optional delete and a big save button. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormScreen(
    title: String,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    saveEnabled: Boolean = true,
    onDelete: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    var confirm by remember { mutableStateOf(false) }
    val sys = LocalSystemInsets.current
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true)) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Scaffold(
                containerColor = P.bg,
                topBar = {
                    TopAppBar(
                        modifier = Modifier.padding(top = sys.calculateTopPadding()),
                        windowInsets = WindowInsets(0, 0, 0, 0),
                        title = { Text(title, fontWeight = FontWeight.Bold) },
                        navigationIcon = { IconButton(onDismiss) { Icon(Icons.Rounded.Close, "داخستن") } },
                        actions = { if (onDelete != null) IconButton({ confirm = true }) { Icon(Icons.Rounded.DeleteOutline, "سڕینەوە", tint = P.danger) } },
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = P.bg, titleContentColor = P.ink, navigationIconContentColor = P.ink),
                    )
                },
                bottomBar = {
                    val ime = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
                    Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = maxOf(sys.calculateBottomPadding(), ime) + 16.dp)) {
                        Button(
                            onSave, Modifier.fillMaxWidth().height(56.dp), enabled = saveEnabled,
                            shape = RoundedCornerShape(16.dp), colors = ButtonDefaults.buttonColors(containerColor = P.teal),
                        ) {
                            Icon(Icons.Rounded.Check, null)
                            Spacer(Modifier.width(8.dp))
                            Text("پاشەکەوتکردن", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                },
            ) { pad ->
                Column(
                    Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp), content = content,
                )
            }
            if (confirm && onDelete != null) AlertDialog(
                onDismissRequest = { confirm = false },
                title = { Text("سڕینەوە") },
                text = { Text("دڵنیایت لە سڕینەوەی ئەم تۆمارە؟") },
                confirmButton = { TextButton({ confirm = false; onDelete() }) { Text("بیسڕەوە", color = P.danger) } },
                dismissButton = { TextButton({ confirm = false }) { Text("نەخێر") } },
            )
        }
    }
}

@Composable
fun Thumb(file: File, modifier: Modifier, max: Int = 300, crop: Boolean = true) {
    val img by produceState<ImageBitmap?>(null, file) {
        value = withContext(Dispatchers.IO) { Images.decode(file, max)?.asImageBitmap() }
    }
    img?.let { Image(it, null, modifier, contentScale = if (crop) ContentScale.Crop else ContentScale.Fit) }
        ?: Box(modifier.background(P.segBg))
}

@Composable
fun PhotoViewer(file: File?, close: () -> Unit) {
    if (file == null) return
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black).clickable(onClick = close), contentAlignment = Alignment.Center) {
            Thumb(file, Modifier.fillMaxWidth(), max = 1600, crop = false)
        }
    }
}

/** Camera and gallery launchers that store a shrunk JPEG in the media folder and return its name. */
class PhotoTaker(val camera: () -> Unit, val gallery: () -> Unit)

@Composable
fun rememberPhotoTaker(prefix: String = "img", onSaved: (String) -> Unit): PhotoTaker {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val camFile = remember { File(ctx.cacheDir, "cam/capture.jpg").apply { parentFile?.mkdirs() } }
    val camUri: Uri = remember { FileProvider.getUriForFile(ctx, ctx.packageName + ".files", camFile) }
    val save = rememberUpdatedState(onSaved)
    fun store(uri: Uri) = scope.launch {
        val name = withContext(Dispatchers.IO) { Images.saveFromUri(ctx, uri, prefix) }
        if (name != null) save.value(name) else Toast.makeText(ctx, "وێنەکە نەخوێندرایەوە", Toast.LENGTH_SHORT).show()
    }
    val cam = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) store(camUri) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { store(it) } }
    return remember {
        PhotoTaker(
            camera = { runCatching { cam.launch(camUri) }.onFailure { Toast.makeText(ctx, "کامێرا نییە", Toast.LENGTH_SHORT).show() } },
            gallery = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        )
    }
}

/** Simple right-to-left bar chart; [values] are oldest first. */
@Composable
fun BarChart(values: List<Double>, labels: List<String>, color: Color, highlightLast: Boolean = true, height: Int = 120) {
    val max = (values.maxOrNull() ?: 0.0).coerceAtLeast(1.0)
    val track = P.line
    val dim = color.copy(alpha = .45f)
    Canvas(Modifier.fillMaxWidth().height(height.dp)) {
        val n = values.size.coerceAtLeast(1)
        val slot = size.width / n
        val bw = slot * .55f
        val r = CornerRadius(bw / 3, bw / 3)
        values.forEachIndexed { i, v ->
            val x = size.width - (i + 1) * slot + (slot - bw) / 2
            val h = (v / max * size.height).toFloat()
            drawRoundRect(track, Offset(x, 0f), Size(bw, size.height), r)
            if (h > 0) drawRoundRect(if (!highlightLast || i == values.lastIndex) color else dim, Offset(x, size.height - h), Size(bw, h), r)
        }
    }
    Spacer(Modifier.height(6.dp))
    Row(Modifier.fillMaxWidth()) {
        labels.forEach { Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 11.sp, color = P.muted, maxLines = 1) }
    }
}
