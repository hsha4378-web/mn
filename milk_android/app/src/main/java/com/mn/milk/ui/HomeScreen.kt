package com.mn.milk.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mn.milk.MilkVm
import com.mn.milk.data.*
import java.time.LocalDate

@Composable
fun HomeScreen(vm: MilkVm, pad: PaddingValues, open: (LocalDate) -> Unit, openCow: (Long) -> Unit, openSettings: () -> Unit, openMilkStock: () -> Unit) {
    val today = LocalDate.now()
    val todayRec = vm.year.firstOrNull { it.date == today.toString() }
    LazyColumn(
        Modifier.fillMaxSize().padding(pad),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            ScreenTitle("شیرەکەم") {
                IconButton(openSettings) { Icon(Icons.Rounded.Settings, "ڕێکخستن", tint = P.muted) }
            }
        }
        item { TodayHero(today, todayRec) }
        item { DayProfitCard(vm, today.toString(), todayRec?.total ?: 0.0, todayRec?.feed ?: emptyMap()) }
        item {
            AppCard(onClick = openMilkStock) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBox(Icons.Rounded.WaterDrop, P.teal, P.tealSoft, 40)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("شیری نەفرۆشراو", fontWeight = FontWeight.Bold)
                        Text("لە کۆگای شیر", color = P.muted, fontSize = 12.sp)
                    }
                    Text("${lit(vm.milkBalance)} L", fontWeight = FontWeight.Black, fontSize = 22.sp, color = if (vm.milkBalance < 0) P.danger else P.teal)
                }
            }
        }
        item {
            Button(
                onClick = { open(today) },
                modifier = Modifier.fillMaxWidth().height(68.dp),
                shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.buttonColors(containerColor = P.sun, contentColor = Color.White),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 3.dp),
            ) {
                Icon(Icons.Rounded.Add, null, Modifier.size(30.dp))
                Spacer(Modifier.width(8.dp))
                Text("تۆماری نوێ", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
        }
        if (vm.cows.isEmpty()) item {
            AppCard {
                Text("بەخێربێیت 👋", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Spacer(Modifier.height(4.dp))
                Text("سەرەتا لە بەشی «مانگاکان» ناوی مانگاکانت زیاد بکە، یان بە شێوازی «هەمووی پێکەوە» کۆی شیرەکە تۆمار بکە.", color = P.muted)
            }
        }
        if (vm.alerts.isNotEmpty()) {
            item { SectionTitle("ئاگادارییەکان") }
            items(vm.alerts) { a -> AlertCard(a) { a.cowId?.let(openCow) } }
        }
        item {
            val days = (6 downTo 0).map { today.minusDays(it.toLong()) }
            val byDate = vm.week.associateBy { it.date }
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("٧ ڕۆژی ڕابردوو", fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    Text("${lit(vm.week.sumOf { it.total })} L", color = P.teal, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(12.dp))
                BarChart(days.map { byDate[it.toString()]?.total ?: 0.0 }, days.map { it.dayOfMonth.toString() }, P.teal)
            }
        }
        item { SectionTitle("دوایین تۆمارەکان") }
        if (vm.recent.isEmpty()) item { EmptyText("هێشتا هیچ تۆمارێک نییە") }
        items(vm.recent, key = { it.date }) { d -> DayCard(d) { open(LocalDate.parse(d.date)) } }
    }
}

@Composable
private fun AlertCard(a: Alert, onClick: () -> Unit) {
    val (icon, fg, bg) = when (a.kind) {
        AlertKind.WITHDRAW -> Triple(Icons.Rounded.Medication, P.danger, P.dangerSoft)
        AlertKind.SICK -> Triple(Icons.Rounded.Sick, P.danger, P.dangerSoft)
        AlertKind.VACCINE -> Triple(Icons.Rounded.Vaccines, P.moon, P.moonSoft)
        AlertKind.CALVING -> Triple(Icons.Rounded.ChildCare, P.teal, P.tealSoft)
        AlertKind.MILK_DROP -> Triple(Icons.Rounded.TrendingDown, P.sunInk, P.sunSoft)
        AlertKind.STOCK -> Triple(Icons.Rounded.Inventory2, P.sunInk, P.sunSoft)
        AlertKind.PREG_CHECK -> Triple(Icons.Rounded.Favorite, P.moon, P.moonSoft)
    }
    AppCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBox(icon, fg, bg)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(a.title, fontWeight = FontWeight.Bold)
                Text(a.detail, color = P.muted, fontSize = 13.sp)
            }
            if (a.urgent) Box(Modifier.size(10.dp).clip(RoundedCornerShape(50)).background(P.danger))
        }
    }
}

@Composable
private fun TodayHero(today: LocalDate, rec: DayRecord?) {
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(P.hero).padding(20.dp)) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.WaterDrop, null, tint = Color.White.copy(.85f), modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text("ئەمڕۆ · ${today.weekday()} ${today.ku()}", color = Color.White.copy(.85f), fontSize = 14.sp)
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(lit(rec?.total ?: 0.0), color = Color.White, fontSize = 48.sp, fontWeight = FontWeight.Black)
                Spacer(Modifier.width(8.dp))
                Text("لیتر", color = Color.White.copy(.85f), fontSize = 18.sp, modifier = Modifier.padding(bottom = 10.dp))
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HeroStat(Icons.Rounded.WbSunny, "بەیانی", rec?.total(Session.AM) ?: 0.0, Modifier.weight(1f))
                HeroStat(Icons.Rounded.DarkMode, "ئێوارە", rec?.total(Session.PM) ?: 0.0, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun HeroStat(icon: ImageVector, label: String, v: Double, modifier: Modifier) {
    Row(
        modifier.clip(RoundedCornerShape(16.dp)).background(Color.White.copy(.14f)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Color.White)
        Spacer(Modifier.width(8.dp))
        Column {
            Text(label, color = Color.White.copy(.8f), fontSize = 12.sp)
            Text("${lit(v)} L", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        }
    }
}

@Composable
private fun DayCard(d: DayRecord, onClick: () -> Unit) {
    val date = LocalDate.parse(d.date)
    AppCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background(P.tealSoft), contentAlignment = Alignment.Center) {
                Text(date.dayOfMonth.toString(), fontWeight = FontWeight.Black, fontSize = 20.sp, color = P.tealInk)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("${date.weekday()} · ${date.kuShort()}", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Pill(lit(d.total(Session.AM)), Icons.Rounded.WbSunny, P.sunInk, P.sunSoft)
                    Pill(lit(d.total(Session.PM)), Icons.Rounded.DarkMode, P.moon, P.moonSoft)
                    if (d.photos > 0) Icon(Icons.Rounded.PhotoCamera, null, tint = P.muted, modifier = Modifier.size(18.dp))
                    if (d.audios > 0) Icon(Icons.Rounded.Mic, null, tint = P.muted, modifier = Modifier.size(18.dp))
                    if (d.note.isNotBlank()) Icon(Icons.Rounded.EditNote, null, tint = P.muted, modifier = Modifier.size(18.dp))
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(lit(d.total), fontWeight = FontWeight.Black, fontSize = 22.sp, color = P.teal)
                Text("لیتر", fontSize = 12.sp, color = P.muted)
            }
        }
    }
}
