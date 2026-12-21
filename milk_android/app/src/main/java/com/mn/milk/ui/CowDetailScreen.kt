package com.mn.milk.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mn.milk.MilkVm
import com.mn.milk.data.*
import java.io.File
import java.time.LocalDate
import java.time.temporal.ChronoUnit

private enum class CowTab { HEALTH, BREED, MILK }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CowDetailScreen(vm: MilkVm, id: Long, close: () -> Unit) {
    val ctx = LocalContext.current
    val c = vm.cow(id)
    BackHandler(onBack = close)
    if (c == null) { LaunchedEffect(Unit) { close() }; return }
    var tab by remember { mutableStateOf(CowTab.HEALTH) }
    var editCow by remember { mutableStateOf(false) }
    var editHealth by remember { mutableStateOf<Health?>(null) }
    var editBreed by remember { mutableStateOf<Breeding?>(null) }
    var viewer by remember { mutableStateOf(false) }
    var insem by remember { mutableStateOf(false) }
    val today = LocalDate.now()
    val health = vm.health.filter { it.cowId == id }
    val breeding = vm.breeding.filter { it.cowId == id }
    val st = reproStats(c, vm.breeding, today)
    val attempt = attemptNumbers(id, vm.breeding)
    val wd = withdrawUntil(id, vm.health, today)

    Scaffold(
        containerColor = P.bg,
        topBar = {
            TopAppBar(
                title = { Text(c.name, fontWeight = FontWeight.Bold) },
                navigationIcon = { IconButton(close) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "گەڕانەوە") } },
                actions = { IconButton({ editCow = true }) { Icon(Icons.Rounded.Edit, "دەستکاری") } },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = P.bg, titleContentColor = P.ink, navigationIconContentColor = P.ink, actionIconContentColor = P.ink,
                ),
            )
        },
        floatingActionButton = {
            if (tab != CowTab.MILK) ExtendedFloatingActionButton(
                onClick = {
                    if (tab == CowTab.HEALTH) editHealth = Health(cowId = id, date = today.toString(), type = HealthType.SICK, title = "")
                    else editBreed = Breeding(cowId = id, date = today.toString(), type = BreedType.INSEM)
                },
                containerColor = P.teal, contentColor = Color.White,
                icon = { Icon(Icons.Rounded.Add, null) },
                text = { Text(if (tab == CowTab.HEALTH) "تۆماری تەندروستی" else "تۆماری زاوزێ", fontWeight = FontWeight.Bold) },
            )
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                AppCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.clip(RoundedCornerShape(50)).clickable(enabled = c.photo.isNotBlank()) { viewer = true }) { CowAvatar(c, 76) }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(c.name, fontWeight = FontWeight.Black, fontSize = 22.sp)
                            val bits = listOfNotNull(
                                c.tag.takeIf { it.isNotBlank() }?.let { "#$it" },
                                c.birth.toDateOrNull()?.let { ageText(it) },
                                c.mother.takeIf { it.isNotBlank() }?.let { "دایکی: $it" },
                            )
                            if (bits.isNotEmpty()) Text(bits.joinToString(" · "), color = P.muted, fontSize = 13.sp)
                            Spacer(Modifier.height(6.dp))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Pill(c.status.label, null, P.tealInk, P.tealSoft)
                                st.pregnancyNo?.let { Pill("سکی $it", Icons.Rounded.ChildCare, P.moon, P.moonSoft) }
                                if (st.lactation > 0) Pill("جاری دۆشینی ${st.lactation}", Icons.Rounded.WaterDrop, P.sunInk, P.sunSoft)
                                if (!c.active) Pill("ناچالاک", null, P.muted, P.segBg)
                            }
                        }
                    }
                    if (c.note.isNotBlank()) { Spacer(Modifier.height(8.dp)); Text(c.note, color = P.muted, fontSize = 14.sp) }
                }
            }
            if (wd != null) item {
                AppCard(color = P.dangerSoft) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Medication, null, tint = P.danger)
                        Spacer(Modifier.width(10.dp))
                        Text("ماوەی دەرمان: شیرەکەی تا ${wd.ku()} مەفرۆشە", color = P.danger, fontWeight = FontWeight.Bold)
                    }
                }
            }
            item {
                Segmented(
                    listOf(
                        SegOption(CowTab.HEALTH, "تەندروستی", Icons.Rounded.HealthAndSafety),
                        SegOption(CowTab.BREED, "زاوزێ", Icons.Rounded.ChildCare),
                        SegOption(CowTab.MILK, "شیر", Icons.Rounded.WaterDrop),
                    ),
                    tab, { tab = it },
                )
            }
            when (tab) {
                CowTab.HEALTH -> {
                    if (health.isEmpty()) item { EmptyText("هیچ تۆمارێکی تەندروستی نییە") }
                    items(health, key = { "h${it.id}" }) { h -> HealthCard(h, today) { editHealth = h } }
                }
                CowTab.BREED -> {
                    item { BreedingSummary(vm, c, st, today) { insem = true } }
                    if (breeding.isEmpty()) item { EmptyText("هیچ تۆمارێکی زاوزێ نییە") }
                    items(breeding, key = { "b${it.id}" }) { b ->
                        val (icon, fg, bg) = when (b.type) {
                            BreedType.INSEM -> Triple(Icons.Rounded.Favorite, P.moon, P.moonSoft)
                            BreedType.CALVING -> Triple(Icons.Rounded.ChildCare, P.teal, P.tealSoft)
                            BreedType.DRY -> Triple(Icons.Rounded.WaterDrop, P.sunInk, P.sunSoft)
                        }
                        AppCard(onClick = { editBreed = b }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconBox(icon, fg, bg)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(if (b.type == BreedType.INSEM) "تۆوکردن · جاری ${attempt[b.id] ?: 1}" else b.type.label, fontWeight = FontWeight.Bold)
                                    Text(b.date.toDateOrNull()?.ku() ?: b.date, color = P.muted, fontSize = 13.sp)
                                    if (b.type == BreedType.INSEM) {
                                        val calved = breeding.any { it.type == BreedType.CALVING && it.date > b.date }
                                        Spacer(Modifier.height(4.dp))
                                        when {
                                            b.result == InsemResult.FAILED -> Pill("سەرنەکەوتوو", Icons.Rounded.Close, P.danger, P.dangerSoft)
                                            calved -> Pill("سەرکەوتوو · زاو", Icons.Rounded.Check, P.good, P.tealSoft)
                                            b.result == InsemResult.PREGNANT -> Pill("سکپڕ", Icons.Rounded.Check, P.good, P.tealSoft)
                                            else -> Pill("چاوەڕێی پشکنین", Icons.Rounded.Schedule, P.moon, P.moonSoft)
                                        }
                                        if (b.result != InsemResult.FAILED && !calved) b.date.toDateOrNull()?.let {
                                            Text("زانی چاوەڕوانکراو: ${it.plusDays(GESTATION_DAYS).ku()}", color = P.moon, fontSize = 13.sp)
                                        }
                                    }
                                    if (b.note.isNotBlank()) Text(b.note, color = P.muted, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }
                CowTab.MILK -> item { CowMilk(vm, id, today) }
            }
        }
    }

    if (editCow) CowForm(vm, c) { editCow = false }
    if (insem) InseminateDialog(vm, c) { insem = false }
    editHealth?.let { h -> HealthForm(vm, h) { editHealth = null } }
    editBreed?.let { b -> BreedingForm(vm, b) { editBreed = null } }
    if (viewer) PhotoViewer(File(mediaDir(ctx), c.photo)) { viewer = false }
}

@Composable
private fun StatRow(label: String, value: String, strong: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), color = P.muted)
        Text(value, fontWeight = if (strong) FontWeight.Black else FontWeight.SemiBold, color = if (strong) P.moon else P.ink)
    }
}

/** Reproduction numbers worked out from the records, plus the rarely-used insemination button. */
@Composable
private fun BreedingSummary(vm: MilkVm, c: Cow, st: ReproStats, today: LocalDate, insem: () -> Unit) {
    AppCard {
        Text("ئامارەکانی زاوزێ", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Spacer(Modifier.height(6.dp))
        StatRow("ژمارەی زان", "${st.calvings}")
        StatRow("جاری دۆشین", if (st.calvings > 0) "${st.lactation}" else "—")
        StatRow("ڕۆژی شیر لە دوای زان", st.daysInMilk?.let { "$it ڕۆژ" } ?: "—")
        HorizontalDivider(Modifier.padding(vertical = 6.dp), color = P.line)
        if (st.active != null) {
            StatRow("ئێستا", "سکی ${st.pregnancyNo}", strong = true)
            StatRow("جاری تۆوکردن لەم خولەدا", "${st.attempts}")
            st.daysPregnant?.let { StatRow("تەمەنی سک", "$it ڕۆژ لە $GESTATION_DAYS") }
            st.due?.let {
                val left = ChronoUnit.DAYS.between(today, it)
                StatRow("زانی چاوەڕوانکراو", it.ku())
                StatRow("ماوە", if (left >= 0) "$left ڕۆژ" else "${-left} ڕۆژ دواکەوتووە")
                StatRow("پشکنینی سک", it.minusDays(GESTATION_DAYS - 60).kuShort())
            }
            if (st.active.result == InsemResult.PENDING) {
                Spacer(Modifier.height(8.dp))
                Text("ئەنجامی پشکنین چی بوو؟", color = P.muted, fontSize = 13.sp)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        { vm.saveBreeding(st.active.copy(result = InsemResult.PREGNANT)) }, Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = P.teal),
                    ) { Text("سکپڕە", fontWeight = FontWeight.Bold) }
                    OutlinedButton({ vm.saveBreeding(st.active.copy(result = InsemResult.FAILED)) }, Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) {
                        Text("سەرنەکەوت", color = P.danger, fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else {
            StatRow("ئێستا", "سکپڕ نییە", strong = true)
            StatRow("جاری تۆوکردن لەم خولەدا", if (st.attempts > 0) "${st.attempts} (هەمووی سەرنەکەوتوو)" else "هێشتا تۆو نەکراوە")
            if (c.active) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(insem, Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                    Icon(Icons.Rounded.Favorite, null, tint = P.moon)
                    Spacer(Modifier.width(8.dp))
                    Text("تۆوکردن (ئەمڕۆ)", color = P.moon, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun HealthCard(h: Health, today: LocalDate, onClick: () -> Unit) {
    val (icon, fg, bg) = when (h.type) {
        HealthType.SICK -> Triple(Icons.Rounded.Sick, P.danger, P.dangerSoft)
        HealthType.VACCINE -> Triple(Icons.Rounded.Vaccines, P.moon, P.moonSoft)
        HealthType.CHECK -> Triple(Icons.Rounded.MedicalServices, P.teal, P.tealSoft)
    }
    AppCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.Top) {
            IconBox(icon, fg, bg)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(h.title.ifBlank { h.type.label }, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    if (h.cost > 0) Text(money(h.cost), color = P.muted, fontSize = 13.sp)
                }
                Text("${h.type.label} · ${h.date.toDateOrNull()?.ku() ?: h.date}", color = P.muted, fontSize = 13.sp)
                if (h.medicine.isNotBlank()) Text("دەرمان: ${h.medicine}", fontSize = 14.sp)
                if (h.vet.isNotBlank()) Text("دکتۆر: ${h.vet}", color = P.muted, fontSize = 13.sp)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (h.type == HealthType.SICK) {
                        if (h.healed) Pill("چاک بووەتەوە", Icons.Rounded.Check, P.good, P.tealSoft) else Pill("لە چارەسەردایە", null, P.danger, P.dangerSoft)
                    }
                    h.withdrawUntil.toDateOrNull()?.takeIf { it >= today }?.let { Pill("شیر تا ${it.kuShort()}", Icons.Rounded.Block, P.danger, P.dangerSoft) }
                    h.nextDue.toDateOrNull()?.let { Pill("دواتر ${it.kuShort()}", Icons.Rounded.Event, P.moon, P.moonSoft) }
                }
                if (h.note.isNotBlank()) Text(h.note, color = P.muted, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun CowMilk(vm: MilkVm, id: Long, today: LocalDate) {
    val days = (13 downTo 0).map { today.minusDays(it.toLong()) }
    val byDate = vm.year.associateBy { it.date }
    val vals = days.map { byDate[it.toString()]?.cow(id) ?: 0.0 }
    fun stat(n: Long): Pair<Double, Int> {
        val f = today.minusDays(n - 1).toString()
        val l = vm.year.filter { it.date >= f }.mapNotNull { it.cow(id) }
        return l.sum() to l.size
    }
    val (w, wn) = stat(7)
    val (m, mn) = stat(30)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AppCard(Modifier.weight(1f)) {
                Text("٧ ڕۆژ", color = P.muted, fontSize = 13.sp)
                Text("${lit(w)} L", fontWeight = FontWeight.Black, fontSize = 22.sp)
                Text("تێکڕا ${lit(if (wn > 0) w / wn else 0.0)} /ڕۆژ", color = P.teal, fontSize = 13.sp)
            }
            AppCard(Modifier.weight(1f)) {
                Text("٣٠ ڕۆژ", color = P.muted, fontSize = 13.sp)
                Text("${lit(m)} L", fontWeight = FontWeight.Black, fontSize = 22.sp)
                Text("تێکڕا ${lit(if (mn > 0) m / mn else 0.0)} /ڕۆژ", color = P.teal, fontSize = 13.sp)
            }
        }
        AppCard {
            Text("١٤ ڕۆژی ڕابردوو", fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            BarChart(vals, days.map { if (it.dayOfMonth % 2 == today.dayOfMonth % 2) it.dayOfMonth.toString() else "" }, P.teal)
        }
        milkDrop(id, vm.year, today)?.let { (r, b) ->
            AppCard(color = P.sunSoft) {
                Text("⚠ شیرەکەی کەم بووەتەوە: لە ${lit(b)} بۆ ${lit(r)} لیتر لە ڕۆژێکدا. ڕەنگە نەخۆش بێت.", color = P.sunInk, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun HealthForm(vm: MilkVm, start: Health, close: () -> Unit) {
    var h by remember { mutableStateOf(start) }
    var cost by remember { mutableStateOf(if (start.cost > 0) Math.round(start.cost).toString() else "") }
    val presets = when (h.type) {
        HealthType.SICK -> listOf("شیرە (ماستایتس)", "تا", "سکچوون", "لاوازی", "پێ و سم")
        HealthType.VACCINE -> listOf("تەبەقە (FMD)", "برۆسێلا", "ئەنتراکس", "دەرمانی کرم")
        HealthType.CHECK -> listOf("پشکنینی گشتی", "پشکنینی سک", "ڤیتامین")
    }
    FormScreen(
        if (start.id == 0L) "تۆماری تەندروستی" else "دەستکاریی تۆمار",
        onDismiss = close,
        onSave = { vm.saveHealth(h.copy(title = h.title.trim(), cost = parseMoney(cost))); close() },
        saveEnabled = h.title.isNotBlank(),
        onDelete = if (start.id != 0L) ({ vm.deleteHealth(start.id); close() }) else null,
    ) {
        Segmented(HealthType.entries.map { SegOption(it, it.label.substringBefore(" /")) }, h.type, { h = h.copy(type = it) })
        DateField("بەروار", h.date, { if (it.isNotBlank()) h = h.copy(date = it) })
        TextInput(h.title, { h = h.copy(title = it) }, if (h.type == HealthType.VACCINE) "ناوی ڤاکسین *" else "نەخۆشی / ناونیشان *", icon = Icons.Rounded.HealthAndSafety)
        ChipPicker(presets.map { it to it }, h.title) { h = h.copy(title = it) }
        TextInput(h.medicine, { h = h.copy(medicine = it) }, "دەرمان و بڕ", icon = Icons.Rounded.Medication)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NumField(cost, { cost = it }, Modifier.weight(1f), "د.ع", label = "تێچوو", money = true)
            TextInput(h.vet, { h = h.copy(vet = it) }, "دکتۆر", Modifier.weight(1f))
        }
        DateField("ماوەی بەربەستی شیر تا (شیر مەفرۆشە)", h.withdrawUntil, { h = h.copy(withdrawUntil = it) }, optional = true)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(3, 5, 7).forEach { d ->
                AssistChip({ h.date.toDateOrNull()?.let { h = h.copy(withdrawUntil = it.plusDays(d.toLong()).toString()) } }, { Text("+$d ڕۆژ") })
            }
        }
        DateField(if (h.type == HealthType.VACCINE) "ڤاکسینی داهاتوو" else "سەردانی داهاتوو", h.nextDue, { h = h.copy(nextDue = it) }, optional = true)
        if (h.type == HealthType.VACCINE) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(3 to "٣ مانگ", 6 to "٦ مانگ", 12 to "ساڵێک").forEach { (m, l) ->
                AssistChip({ h.date.toDateOrNull()?.let { h = h.copy(nextDue = it.plusMonths(m.toLong()).toString()) } }, { Text(l) })
            }
        }
        if (h.type == HealthType.SICK) AppCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("چاک بووەتەوە", Modifier.weight(1f), fontWeight = FontWeight.Bold)
                Switch(h.healed, { h = h.copy(healed = it) }, colors = SwitchDefaults.colors(checkedTrackColor = P.teal))
            }
        }
        TextInput(h.note, { h = h.copy(note = it) }, "تێبینی", lines = 3, icon = Icons.Rounded.EditNote)
        Text("تێچووی دەرمان بە خۆکار لە بەشی دارایی وەک «دەرمان و دکتۆر» حساب دەکرێت.", color = P.muted, fontSize = 12.sp)
    }
}

@Composable
fun BreedingForm(vm: MilkVm, start: Breeding, close: () -> Unit) {
    var b by remember { mutableStateOf(start) }
    val cow = vm.cow(start.cowId)
    val attempt = if (start.id != 0L) attemptNumbers(start.cowId, vm.breeding)[start.id] ?: 1
    else (cow?.let { reproStats(it, vm.breeding, LocalDate.now()).attempts } ?: 0) + 1
    FormScreen(
        if (start.id == 0L) "تۆماری زاوزێ" else "دەستکاریی تۆمار",
        onDismiss = close,
        onSave = { vm.saveBreeding(b.copy(note = b.note.trim())); close() },
        onDelete = if (start.id != 0L) ({ vm.deleteBreeding(start.id); close() }) else null,
    ) {
        Segmented(BreedType.entries.map { SegOption(it, it.label) }, b.type, { b = b.copy(type = it) })
        DateField("بەروار", b.date, { if (it.isNotBlank()) b = b.copy(date = it) })
        if (b.type == BreedType.INSEM) {
            AppCard(color = P.moonSoft) {
                Text("جاری $attempt ی تۆوکردنە لەم خولەدا", color = P.moon, fontWeight = FontWeight.Black)
                b.date.toDateOrNull()?.let {
                    Text("زانی چاوەڕوانکراو: ${it.plusDays(GESTATION_DAYS).ku()}", color = P.moon, fontWeight = FontWeight.Bold)
                    Text("پشکنینی سک: ${it.plusDays(60).kuShort()}", color = P.moon, fontSize = 13.sp)
                }
            }
            Text("ئەنجام", fontWeight = FontWeight.Bold)
            ChipPicker(InsemResult.entries.map { it to it.label }, b.result) { b = b.copy(result = it) }
            if (start.id == 0L && attempt > 1) Text("ئەگەر تۆوکردنی پێشوو هێشتا «چاوەڕێی پشکنین» بێت، بە خۆکار دەبێتە «سەرنەکەوتوو».", color = P.muted, fontSize = 12.sp)
        }
        if (b.type == BreedType.CALVING) Text("دوای تۆمارکردنی زان، دۆخی مانگاکە خۆکار دەبێتە «دۆشراو» و ژمارەی زان و جاری دۆشین زیاد دەبێت.", color = P.muted, fontSize = 13.sp)
        if (b.type == BreedType.DRY) Text("دۆخی مانگاکە خۆکار دەبێتە «وشک».", color = P.muted, fontSize = 13.sp)
        TextInput(b.note, { b = b.copy(note = it) }, if (b.type == BreedType.INSEM) "تێبینی (جۆری تۆو، دکتۆر...)" else "تێبینی (نێر/مێ، ...)", lines = 3, icon = Icons.Rounded.EditNote)
    }
}
