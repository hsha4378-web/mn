package com.mn.milk.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mn.milk.MilkVm
import com.mn.milk.data.*
import java.io.File
import java.time.LocalDate

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun CowsScreen(vm: MilkVm, pad: PaddingValues, open: (Long) -> Unit) {
    var adding by remember { mutableStateOf(false) }
    var showInactive by remember { mutableStateOf(false) }
    val today = LocalDate.now()
    val list = vm.cows.filter { it.active || showInactive }
    LazyColumn(
        Modifier.fillMaxSize().padding(pad),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            ScreenTitle("مانگاکان", "${vm.cows.count { it.active }} چالاک · ${vm.cows.count { !it.active }} ناچالاک") {
                Button({ adding = true }, shape = RoundedCornerShape(16.dp), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
                    Icon(Icons.Rounded.Add, null)
                    Spacer(Modifier.width(4.dp))
                    Text("مانگای نوێ", fontWeight = FontWeight.Bold)
                }
            }
        }
        if (vm.cows.any { !it.active }) item {
            FilterChip(showInactive, { showInactive = !showInactive }, { Text("پیشاندانی ناچالاکەکان") })
        }
        if (vm.cows.isEmpty()) item { AppCard { Text("هێشتا هیچ مانگایەک زیاد نەکراوە.", color = P.muted) } }
        items(list, key = { it.id }) { c ->
            val st = reproStats(c, vm.breeding, today)
            val wd = withdrawUntil(c.id, vm.health, today)
            val sick = isSick(c.id, vm.health)
            AppCard(Modifier.alpha(if (c.active) 1f else .55f), onClick = { open(c.id) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CowAvatar(c, 54)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(c.name, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            if (c.tag.isNotBlank()) Text("  #${c.tag}", color = P.muted, fontSize = 13.sp)
                        }
                        Spacer(Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Pill(c.status.label, null, P.tealInk, P.tealSoft)
                            st.pregnancyNo?.let { Pill("سکی $it", Icons.Rounded.ChildCare, P.moon, P.moonSoft) }
                            if (st.lactation > 0) Pill("دۆشینی ${st.lactation}", Icons.Rounded.WaterDrop, P.sunInk, P.sunSoft)
                            if (sick) Pill("نەخۆش", Icons.Rounded.Sick, P.danger, P.dangerSoft)
                            if (wd != null) Pill("دەرمان", Icons.Rounded.Medication, P.danger, P.dangerSoft)
                            if (!c.active) Pill("ناچالاک", null, P.muted, P.segBg)
                        }
                    }
                }
            }
        }
    }
    if (adding) CowForm(vm, Cow(0, "")) { adding = false }
}

@Composable
fun CowForm(vm: MilkVm, start: Cow, close: () -> Unit) {
    val ctx = LocalContext.current
    var c by remember { mutableStateOf(start) }
    var viewer by remember { mutableStateOf(false) }
    val photo = rememberPhotoTaker("cow") { name ->
        if (c.photo.isNotBlank() && c.photo != start.photo) File(mediaDir(ctx), c.photo).delete()
        c = c.copy(photo = name)
    }
    FormScreen(
        if (start.id == 0L) "مانگای نوێ" else "دەستکاریی ${start.name}",
        onDismiss = {
            if (c.photo.isNotBlank() && c.photo != start.photo) File(mediaDir(ctx), c.photo).delete()
            close()
        },
        onSave = { vm.saveCow(c.copy(name = c.name.trim()), start.photo); close() },
        saveEnabled = c.name.isNotBlank(),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.clip(RoundedCornerShape(50)).clickable(enabled = c.photo.isNotBlank()) { viewer = true }) {
                CowAvatar(c.id.takeIf { it > 0 }, c.name, 84, c.photo)
            }
            Spacer(Modifier.width(16.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(photo.camera, shape = RoundedCornerShape(14.dp)) { Icon(Icons.Rounded.PhotoCamera, null); Spacer(Modifier.width(6.dp)); Text("وێنەگرتن") }
                OutlinedButton(photo.gallery, shape = RoundedCornerShape(14.dp)) { Icon(Icons.Rounded.Image, null); Spacer(Modifier.width(6.dp)); Text("لە گەلەری") }
            }
        }
        TextInput(c.name, { c = c.copy(name = it) }, "ناوی مانگا *", icon = Icons.Rounded.Pets)
        TextInput(c.tag, { c = c.copy(tag = it) }, "ژمارەی گوێچکە", icon = Icons.Rounded.Tag)
        DateField("بەرواری لەدایکبوون", c.birth, { c = c.copy(birth = it) }, optional = true)
        c.birth.toDateOrNull()?.let { Text("تەمەن: ${ageText(it)}", color = P.muted, fontSize = 13.sp) }
        TextInput(c.mother, { c = c.copy(mother = it) }, "ناوی دایکی ئەم مانگایە (ئارەزوومەندانە)", icon = Icons.Rounded.FamilyRestroom)
        NumField(
            if (c.calvings0 > 0) c.calvings0.toString() else "", { c = c.copy(calvings0 = it.filter(Char::isDigit).take(2).toIntOrNull() ?: 0) },
            Modifier.fillMaxWidth(), "جار", label = "چەند جار زاوە؟ (پێش بەکارهێنانی ئەپ)", money = true,
        )
        Text("دۆخ", fontWeight = FontWeight.Bold)
        ChipPicker(CowStatus.entries.map { it to it.label }, c.status) { c = c.copy(status = it) }
        TextInput(c.note, { c = c.copy(note = it) }, "تێبینی", lines = 3, icon = Icons.Rounded.EditNote)
        if (start.id != 0L) AppCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("چالاک", fontWeight = FontWeight.Bold)
                    Text("مانگای ناچالاک لە فۆڕمی تۆماردا دەرناکەوێت (فرۆشراو، مردوو...)", color = P.muted, fontSize = 13.sp)
                }
                Switch(c.active, { c = c.copy(active = it) }, colors = SwitchDefaults.colors(checkedTrackColor = P.teal))
            }
        }
    }
    if (viewer) PhotoViewer(File(mediaDir(ctx), c.photo)) { viewer = false }
}

/** One-tap "inseminated today" with a confirmation that shows the expected calving date. */
@Composable
fun InseminateDialog(vm: MilkVm, c: Cow, close: () -> Unit) {
    val today = LocalDate.now()
    val stats = reproStats(c, vm.breeding, today)
    val recent = vm.breeding.firstOrNull { it.cowId == c.id && it.type == BreedType.INSEM }
        ?.takeIf { it.date.toDateOrNull()?.let { d -> d >= today.minusDays(21) } == true }
    AlertDialog(
        onDismissRequest = close,
        icon = { Icon(Icons.Rounded.Favorite, null, tint = P.moon) },
        title = { Text("تۆوکردنی ئەمڕۆ بۆ ${c.name}؟") },
        text = {
            Column {
                Text("جاری ${stats.attempts + 1} ی تۆوکردنە لەم خولەدا · ${today.ku()}", fontWeight = FontWeight.SemiBold)
                if (stats.active?.result == InsemResult.PENDING) Text("تۆوکردنی پێشوو وەک «سەرنەکەوتوو» تۆمار دەکرێت.", color = P.sunInk, fontSize = 13.sp)
                Text("زانی چاوەڕوانکراو: ${today.plusDays(GESTATION_DAYS).ku()}", color = P.moon, fontWeight = FontWeight.Bold)
                Text("پشکنینی سک: ${today.plusDays(60).kuShort()} (دوای ٦٠ ڕۆژ)", color = P.muted, fontSize = 13.sp)
                recent?.let { Text("ئاگادار: پێشتر لە ${it.date.toDateOrNull()?.kuShort()} تۆو کراوە.", color = P.sunInk, fontSize = 13.sp) }
            }
        },
        confirmButton = { TextButton({ vm.inseminate(c.id); close() }) { Text("بەڵێ، تۆو کرا") } },
        dismissButton = { TextButton(close) { Text("نەخێر") } },
    )
}
