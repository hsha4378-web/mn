package com.mn.milk.ui

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.mn.milk.MilkVm
import com.mn.milk.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

/** Editable copy of one day; inputs are kept as text so "5." can be typed. */
class EntryEditor(start: LocalDate) {
    var date by mutableStateOf(start)
    var session by mutableStateOf(if (LocalTime.now().hour < 12) Session.AM else Session.PM)
    val am = mutableStateMapOf<Long, String>()
    val pm = mutableStateMapOf<Long, String>()
    var amAll by mutableStateOf("")
    var pmAll by mutableStateOf("")
    var note by mutableStateOf("")
    val media = mutableStateListOf<Media>()
    val feed = mutableStateMapOf<Long, String>()
    var loadedFeed: Map<Long, Double> = emptyMap()
    var exists by mutableStateOf(false)
    var loaded by mutableStateOf(false)
    val newFiles = mutableSetOf<String>()
    val removed = mutableListOf<String>()

    fun load(r: DayRecord?) {
        am.clear(); pm.clear(); media.clear(); removed.clear(); feed.clear()
        loadedFeed = r?.feed ?: emptyMap()
        r?.feed?.forEach { (k, v) -> feed[k] = field(v) }
        r?.am?.forEach { (k, v) -> am[k] = field(v) }
        r?.pm?.forEach { (k, v) -> pm[k] = field(v) }
        amAll = field(r?.amAll); pmAll = field(r?.pmAll)
        note = r?.note ?: ""
        r?.media?.let { media.addAll(it) }
        exists = r != null
        loaded = true
    }

    fun map(s: Session) = if (s == Session.AM) am else pm
    fun bulk(s: Session) = if (s == Session.AM) amAll else pmAll
    fun setBulk(s: Session, v: String) { if (s == Session.AM) amAll = v else pmAll = v }
    fun total(s: Session) = map(s).values.sumOf(::parseLiters) + parseLiters(bulk(s))

    fun toRecord() = DayRecord(
        date.toString(),
        am.mapValues { parseLiters(it.value) }.filterValues { it > 0 },
        pm.mapValues { parseLiters(it.value) }.filterValues { it > 0 },
        parseLiters(amAll), parseLiters(pmAll), note.trim(), media.toList(),
        feed.mapValues { parseLiters(it.value) }.filterValues { it > 0 },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryScreen(vm: MilkVm, start: LocalDate, close: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val ed = remember { EntryEditor(start) }
    val dir = remember { mediaDir(ctx) }
    var picker by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var viewPhoto by remember { mutableStateOf<File?>(null) }

    LaunchedEffect(ed.date) {
        ed.newFiles.forEach { File(dir, it).delete() }
        ed.newFiles.clear()
        ed.load(vm.loadDay(ed.date))
    }

    fun discard() {
        ed.newFiles.forEach { File(dir, it).delete() }
        close()
    }

    // ---- voice ----
    val recorder = remember { AudioRecorder(ctx) }
    var recording by remember { mutableStateOf(false) }
    var seconds by remember { mutableIntStateOf(0) }
    LaunchedEffect(recording) { seconds = 0; while (recording) { delay(1000); seconds++ } }
    fun stopRec() {
        recording = false
        recorder.stop()?.let { ed.media += Media(0, ed.date.toString(), Media.AUDIO, it.name); ed.newFiles += it.name }
    }
    fun startRec() {
        if (recorder.start()) recording = true else Toast.makeText(ctx, "مایکرۆفۆن کار ناکات", Toast.LENGTH_SHORT).show()
    }
    val micPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) startRec() else Toast.makeText(ctx, "ڕێگەی مایکرۆفۆن نەدرا", Toast.LENGTH_SHORT).show()
    }
    DisposableEffect(Unit) { onDispose { if (recording) recorder.stop()?.delete() } }

    // ---- camera ----
    val camFile = remember { File(ctx.cacheDir, "cam/capture.jpg").apply { parentFile?.mkdirs() } }
    val camUri: Uri = remember { FileProvider.getUriForFile(ctx, ctx.packageName + ".files", camFile) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) scope.launch {
            val out = File(dir, "img_${System.currentTimeMillis()}.jpg")
            val done = withContext(Dispatchers.IO) { Images.compress(camFile, out).also { camFile.delete() } }
            if (done) { ed.media += Media(0, ed.date.toString(), Media.PHOTO, out.name); ed.newFiles += out.name }
        }
    }

    // ---- audio playback ----
    var playing by remember { mutableStateOf<String?>(null) }
    val player = remember { arrayOfNulls<MediaPlayer>(1) }
    fun stopPlay() { player[0]?.release(); player[0] = null; playing = null }
    fun play(name: String) {
        if (playing == name) { stopPlay(); return }
        stopPlay()
        runCatching {
            player[0] = MediaPlayer().apply {
                setDataSource(File(dir, name).path)
                setOnCompletionListener { stopPlay() }
                prepare(); start()
            }
            playing = name
        }
    }
    DisposableEffect(Unit) { onDispose { stopPlay() } }

    fun removeMedia(m: Media) {
        if (playing == m.file) stopPlay()
        ed.media.remove(m)
        if (ed.newFiles.remove(m.file)) File(dir, m.file).delete() else ed.removed += m.file
    }

    fun save() {
        if (recording) stopRec()
        stopPlay()
        vm.saveDay(ed.toRecord(), ed.removed.toList()) {
            ed.newFiles.clear()
            Toast.makeText(ctx, "پاشەکەوت کرا ✓", Toast.LENGTH_SHORT).show()
            close()
        }
    }

    BackHandler { if (recording) stopRec(); discard() }

    Scaffold(
        containerColor = P.bg,
        topBar = {
            TopAppBar(
                title = { Text(if (ed.exists) "دەستکاریی تۆمار" else "تۆماری نوێ", fontWeight = FontWeight.Bold) },
                navigationIcon = { IconButton(::discard) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "گەڕانەوە") } },
                actions = {
                    if (ed.exists) IconButton({ confirmDelete = true }) { Icon(Icons.Rounded.DeleteOutline, "سڕینەوە", tint = P.danger) }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = P.bg, titleContentColor = P.ink, navigationIconContentColor = P.ink),
            )
        },
        bottomBar = {
            Surface(color = P.card, shadowElevation = 12.dp, shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)) {
                Column(Modifier.navigationBarsPadding().imePadding().padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("کۆی ${if (ed.session == Session.AM) "بەیانی" else "ئێوارە"}", color = P.muted, fontSize = 13.sp)
                            Text("${lit(ed.total(ed.session))} لیتر", fontWeight = FontWeight.Black, fontSize = 26.sp, color = P.teal)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("بەیانی ${lit(ed.total(Session.AM))} · ئێوارە ${lit(ed.total(Session.PM))}", color = P.muted, fontSize = 13.sp)
                            Text("کۆی ڕۆژ: ${lit(ed.total(Session.AM) + ed.total(Session.PM))} L", fontWeight = FontWeight.Bold)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Button(
                        ::save, Modifier.fillMaxWidth().height(58.dp), enabled = ed.loaded,
                        shape = RoundedCornerShape(18.dp), colors = ButtonDefaults.buttonColors(containerColor = P.teal),
                    ) {
                        Icon(Icons.Rounded.Check, null)
                        Spacer(Modifier.width(8.dp))
                        Text("پاشەکەوتکردن", fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                AppCard(onClick = { picker = true }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(P.tealSoft), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.CalendarMonth, null, tint = P.teal)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(if (ed.date == LocalDate.now()) "ئەمڕۆ" else ed.date.weekday(), color = P.muted, fontSize = 13.sp)
                            Text(ed.date.ku(), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        }
                        Text("گۆڕین", color = P.teal, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            item {
                Segmented(
                    listOf(
                        SegOption(Session.AM, "بەیانی", Icons.Rounded.WbSunny, P.sun),
                        SegOption(Session.PM, "ئێوارە", Icons.Rounded.DarkMode, P.moon),
                    ),
                    ed.session, { ed.session = it },
                )
            }
            item {
                Segmented(
                    listOf(
                        SegOption(EntryMode.COW, "مانگا بە مانگا", Icons.Rounded.FormatListNumbered),
                        SegOption(EntryMode.ALL, "هەمووی پێکەوە", Icons.Rounded.Functions),
                    ),
                    vm.mode, vm::updateMode,
                )
            }
            val s = ed.session
            if (vm.mode == EntryMode.ALL) {
                item {
                    AppCard {
                        Text("کۆی شیری ${if (s == Session.AM) "بەیانی" else "ئێوارە"}", fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(10.dp))
                        NumField(ed.bulk(s), { ed.setBulk(s, it) }, Modifier.fillMaxWidth(), big = true)
                    }
                }
            } else {
                val list = vm.cows.filter { it.active || parseLiters(ed.map(s)[it.id] ?: "") > 0 }
                if (list.isEmpty()) item {
                    AppCard { Text("هیچ مانگایەکی چالاک نییە. لە بەشی «مانگاکان» زیادیان بکە، یان «هەمووی پێکەوە» هەڵبژێرە.", color = P.muted) }
                }
                items(list, key = { "${s}_${it.id}" }) { c ->
                    AppCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CowAvatar(c)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(c.name, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                                withdrawUntil(c.id, vm.health, ed.date)?.let {
                                    Text("دەرمان تا ${it.kuShort()} · مەیفرۆشە", color = P.danger, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            NumField(ed.map(s)[c.id] ?: "", { ed.map(s)[c.id] = it }, Modifier.width(130.dp))
                        }
                    }
                }
                if (parseLiters(ed.bulk(s)) > 0) item {
                    Text("+ ${lit(parseLiters(ed.bulk(s)))} لیتر بە شێوازی «هەمووی پێکەوە» تۆمار کراوە", color = P.muted, fontSize = 13.sp)
                }
            }
            item {
                AppCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBox(Icons.Rounded.Grass, P.sunInk, P.sunSoft, 40)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("عەلەفی ئەمڕۆ", fontWeight = FontWeight.Bold)
                            Text("ئەوەی دراوە بە مانگاکان؛ لە کۆگا کەم دەبێتەوە", color = P.muted, fontSize = 12.sp)
                        }
                    }
                    if (vm.stock.isEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text("هێشتا هیچ کاڵایەک لە کۆگا نییە. لە بەشی «کۆگا» عەلەف و کاکان زیاد بکە.", color = P.muted, fontSize = 13.sp)
                    }
                    vm.stock.forEach { st ->
                        val id = st.item.id
                        val left = st.balance + (ed.loadedFeed[id] ?: 0.0) - parseLiters(ed.feed[id] ?: "")
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(st.item.name, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                                Text("ماوە: ${lit(left)} ${st.item.unit}", color = if (left < 0) P.danger else P.muted, fontSize = 12.sp)
                                if (st.avgDaily > 0) Text(
                                    "تێکڕا ${lit(st.avgDaily)}", color = P.teal, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.clickable { ed.feed[id] = field(Math.round(st.avgDaily * 10) / 10.0) },
                                )
                            }
                            NumField(ed.feed[id] ?: "", { ed.feed[id] = it }, Modifier.width(150.dp), st.item.unit)
                        }
                    }
                }
            }
            item {
                DayProfitCard(
                    vm, ed.date.toString(), ed.total(Session.AM) + ed.total(Session.PM),
                    ed.feed.mapValues { parseLiters(it.value) },
                    if (ed.date == LocalDate.now()) "حسابی ئەمڕۆ" else "حسابی ئەم ڕۆژە",
                )
            }
            item {
                AppCard {
                    Text("هاوپێچەکان", fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        val recColor = if (recording) P.danger else P.moon
                        Button(
                            onClick = {
                                when {
                                    recording -> stopRec()
                                    ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED -> startRec()
                                    else -> micPerm.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            modifier = Modifier.weight(1f).height(56.dp), shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = recColor),
                        ) {
                            Icon(if (recording) Icons.Rounded.Stop else Icons.Rounded.Mic, null)
                            Spacer(Modifier.width(6.dp))
                            Text(if (recording) "%d:%02d".format(seconds / 60, seconds % 60) else "دەنگ", fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = { runCatching { camera.launch(camUri) }.onFailure { Toast.makeText(ctx, "کامێرا نییە", Toast.LENGTH_SHORT).show() } },
                            modifier = Modifier.weight(1f).height(56.dp), shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = P.sun),
                        ) {
                            Icon(Icons.Rounded.PhotoCamera, null)
                            Spacer(Modifier.width(6.dp))
                            Text("وێنە", fontWeight = FontWeight.Bold)
                        }
                    }
                    ed.media.filter { !it.isPhoto }.forEachIndexed { i, m ->
                        Spacer(Modifier.height(8.dp))
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(P.moonSoft).padding(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FilledIconButton({ play(m.file) }, colors = IconButtonDefaults.filledIconButtonColors(containerColor = P.moon)) {
                                Icon(if (playing == m.file) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null)
                            }
                            Spacer(Modifier.width(8.dp))
                            Text("تێبینیی دەنگی ${i + 1}", Modifier.weight(1f), color = P.moon, fontWeight = FontWeight.SemiBold)
                            IconButton({ removeMedia(m) }) { Icon(Icons.Rounded.Close, "سڕینەوە", tint = P.muted) }
                        }
                    }
                    val photos = ed.media.filter { it.isPhoto }
                    if (photos.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(photos, key = { it.file }) { m ->
                                Box {
                                    Thumb(File(dir, m.file), Modifier.size(96.dp).clip(RoundedCornerShape(14.dp)).clickable { viewPhoto = File(dir, m.file) })
                                    Box(
                                        Modifier.padding(4.dp).size(26.dp).clip(CircleShape).background(Color.Black.copy(.55f)).clickable { removeMedia(m) },
                                        contentAlignment = Alignment.Center,
                                    ) { Icon(Icons.Rounded.Close, null, tint = Color.White, modifier = Modifier.size(16.dp)) }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        ed.note, { ed.note = it }, Modifier.fillMaxWidth(),
                        placeholder = { Text("تێبینی (ئارەزوومەندانە)") },
                        leadingIcon = { Icon(Icons.Rounded.EditNote, null) },
                        shape = RoundedCornerShape(14.dp), maxLines = 3,
                    )
                }
            }
        }
    }

    if (picker) {
        val st = rememberDatePickerState(
            initialSelectedDateMillis = ed.date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { picker = false },
            confirmButton = {
                TextButton({
                    st.selectedDateMillis?.let { ed.date = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    picker = false
                }) { Text("باشە") }
            },
            dismissButton = { TextButton({ picker = false }) { Text("پاشگەزبوونەوە") } },
        ) { DatePicker(st, showModeToggle = false) }
    }

    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("سڕینەوەی تۆمار") },
        text = { Text("تۆماری ${ed.date.ku()} بە وێنە و دەنگەکانییەوە دەسڕدرێتەوە.") },
        confirmButton = {
            TextButton({
                confirmDelete = false
                stopPlay()
                ed.newFiles.forEach { File(dir, it).delete() }
                vm.deleteDay(ed.date.toString(), close)
            }) { Text("بیسڕەوە", color = P.danger) }
        },
        dismissButton = { TextButton({ confirmDelete = false }) { Text("نەخێر") } },
    )

    PhotoViewer(viewPhoto) { viewPhoto = null }
}

