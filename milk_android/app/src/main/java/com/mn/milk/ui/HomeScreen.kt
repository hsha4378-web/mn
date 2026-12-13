package com.mn.milk.ui

import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mn.milk.MilkVm
import com.mn.milk.data.DayRecord
import com.mn.milk.data.Session
import java.time.LocalDate

@Composable
fun HomeScreen(vm: MilkVm, pad: PaddingValues, open: (LocalDate) -> Unit) {
    val today = LocalDate.now()
    val todayRec = vm.week.firstOrNull { it.date == today.toString() }
    LazyColumn(
        Modifier.fillMaxSize().padding(pad),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { TodayHero(today, todayRec) }
        item {
            Button(
                onClick = { open(today) },
                modifier = Modifier.fillMaxWidth().height(68.dp),
                shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Sun, contentColor = Color.White),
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
                Text("سەرەتا لە بەشی «مانگاکان» ناوی مانگاکانت زیاد بکە، یان بە شێوازی «هەمووی پێکەوە» کۆی شیرەکە تۆمار بکە.", color = Muted)
            }
        }
        item { WeekChart(vm.week, today) }
        item { SectionTitle("دوایین تۆمارەکان") }
        if (vm.recent.isEmpty()) item {
            Text("هێشتا هیچ تۆمارێک نییە", color = Muted, modifier = Modifier.fillMaxWidth().padding(24.dp), textAlign = TextAlign.Center)
        }
        items(vm.recent, key = { it.date }) { d -> DayCard(d) { open(LocalDate.parse(d.date)) } }
    }
}

@Composable
private fun TodayHero(today: LocalDate, rec: DayRecord?) {
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(HeroBrush).padding(20.dp)) {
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
private fun HeroStat(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, v: Double, modifier: Modifier) {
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
private fun WeekChart(week: List<DayRecord>, today: LocalDate) {
    val days = (6 downTo 0).map { today.minusDays(it.toLong()) }
    val byDate = week.associateBy { it.date }
    val vals = days.map { byDate[it.toString()] }
    val max = (vals.maxOfOrNull { it?.total ?: 0.0 } ?: 0.0).coerceAtLeast(1.0)
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("٧ ڕۆژی ڕابردوو", fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
            Text("${lit(week.sumOf { it.total })} L", color = Teal, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(12.dp))
        Canvas(Modifier.fillMaxWidth().height(120.dp)) {
            val slot = size.width / 7
            val bw = slot * .5f
            val r = CornerRadius(bw / 3, bw / 3)
            vals.forEachIndexed { i, d ->
                // right-to-left: the oldest day sits on the right
                val x = size.width - (i + 1) * slot + (slot - bw) / 2
                val am = ((d?.total(Session.AM) ?: 0.0) / max * size.height).toFloat()
                val pm = ((d?.total(Session.PM) ?: 0.0) / max * size.height).toFloat()
                drawRoundRect(Color(0xFFEDF2F1), Offset(x, 0f), Size(bw, size.height), r)
                if (am + pm > 0) {
                    drawRoundRect(Moon, Offset(x, size.height - am - pm), Size(bw, am + pm), r)
                    drawRoundRect(Sun, Offset(x, size.height - am), Size(bw, am), r)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth()) {
            days.forEach {
                Text(
                    it.dayOfMonth.toString(), Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 12.sp,
                    color = if (it == today) Teal else Muted, fontWeight = if (it == today) FontWeight.Bold else FontWeight.Normal,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Legend(Sun, "بەیانی"); Legend(Moon, "ئێوارە")
        }
    }
}

@Composable
private fun Legend(c: Color, t: String) = Row(verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(c))
    Spacer(Modifier.width(6.dp))
    Text(t, fontSize = 12.sp, color = Muted)
}

@Composable
private fun DayCard(d: DayRecord, onClick: () -> Unit) {
    val date = LocalDate.parse(d.date)
    AppCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background(TealSoft),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(date.dayOfMonth.toString(), fontWeight = FontWeight.Black, fontSize = 20.sp, color = TealDark)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("${date.weekday()} · ${date.kuShort()}", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Pill(lit(d.total(Session.AM)), Icons.Rounded.WbSunny, Color(0xFFB45309), SunSoft)
                    Pill(lit(d.total(Session.PM)), Icons.Rounded.DarkMode, Moon, MoonSoft)
                    if (d.photos > 0) Icon(Icons.Rounded.PhotoCamera, null, tint = Muted, modifier = Modifier.size(18.dp))
                    if (d.audios > 0) Icon(Icons.Rounded.Mic, null, tint = Muted, modifier = Modifier.size(18.dp))
                    if (d.note.isNotBlank()) Icon(Icons.Rounded.EditNote, null, tint = Muted, modifier = Modifier.size(18.dp))
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(lit(d.total), fontWeight = FontWeight.Black, fontSize = 22.sp, color = Teal)
                Text("لیتر", fontSize = 12.sp, color = Muted)
            }
        }
    }
}
