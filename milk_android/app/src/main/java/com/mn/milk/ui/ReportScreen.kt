package com.mn.milk.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mn.milk.MilkVm
import com.mn.milk.data.CowRow
import com.mn.milk.data.*
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun ReportScreen(vm: MilkVm, pad: PaddingValues) {
    val ctx = LocalContext.current
    val r = vm.report
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        uri?.let { vm.exportCsv(it) { m -> Toast.makeText(ctx, m, Toast.LENGTH_SHORT).show() } }
    }
    LazyColumn(
        Modifier.fillMaxSize().padding(pad),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            ScreenTitle("ڕاپۆرتی شیر")
        }
        item {
            Segmented(
                listOf(
                    SegOption(RangeType.DAY, "ڕۆژانە"),
                    SegOption(RangeType.WEEK, "هەفتانە"),
                    SegOption(RangeType.MONTH, "مانگانە"),
                ),
                vm.range, vm::updateRange,
            )
        }
        item { RangeBar(vm) }
        if (r != null) {
            item {
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(P.hero).padding(20.dp)) {
                    Column {
                        Text("کۆی گشتیی شیر", color = Color.White.copy(.85f))
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(lit(r.total), color = Color.White, fontSize = 44.sp, fontWeight = FontWeight.Black)
                            Spacer(Modifier.width(8.dp))
                            Text("لیتر", color = Color.White.copy(.85f), fontSize = 18.sp, modifier = Modifier.padding(bottom = 8.dp))
                        }
                        Text("${r.dayCount} ڕۆژ تۆمار کراوە · تێکڕا ${lit(r.dailyAvg)} لیتر/ڕۆژ", color = Color.White.copy(.85f), fontSize = 13.sp)
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatTile(Icons.Rounded.WbSunny, "بەیانی", r.am, r.total, P.sun, P.sunSoft, Modifier.weight(1f))
                    StatTile(Icons.Rounded.DarkMode, "ئێوارە", r.pm, r.total, P.moon, P.moonSoft, Modifier.weight(1f))
                }
            }
            item { SectionTitle("بەپێی مانگا") }
            if (r.rows.isEmpty()) item {
                Text("لەم ماوەیەدا هیچ داتایەک نییە", color = P.muted, modifier = Modifier.fillMaxWidth().padding(24.dp), textAlign = TextAlign.Center)
            }
            itemsIndexed(r.rows) { i, row -> CowStatCard(vm, i + 1, row) }
            item {
                val months = monthlyTotals(vm.year, YearMonth.now())
                AppCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("بەراوردی مانگەکان", fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                        Text("${lit(months.last().second)} L ئەم مانگە", color = P.teal, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                    Spacer(Modifier.height(12.dp))
                    BarChart(months.map { it.second }, months.map { it.first.monthValue.toString() }, P.teal)
                }
            }
            item {
                OutlinedButton(
                    {
                        val (f, t) = vm.reportRange()
                        csv.launch(if (f == t) "milk_$f.csv" else "milk_${f}_$t.csv")
                    },
                    Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(16.dp),
                ) {
                    Icon(Icons.Rounded.FileDownload, null)
                    Spacer(Modifier.width(8.dp))
                    Text("دابەزاندن بە CSV (Excel)", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private fun <T> androidx.compose.foundation.lazy.LazyListScope.itemsIndexed(list: List<T>, content: @Composable (Int, T) -> Unit) =
    items(list.size) { content(it, list[it]) }

@Composable
private fun RangeBar(vm: MilkVm) {
    val today = LocalDate.now()
    AppCard {
        when (vm.range) {
            RangeType.DAY -> Stepper(
                if (vm.reportDay == today) "ئەمڕۆ · ${today.ku()}" else "${vm.reportDay.weekday()} · ${vm.reportDay.ku()}",
                { vm.updateReportDay(vm.reportDay.minusDays(1)) },
                if (vm.reportDay < today) ({ vm.updateReportDay(vm.reportDay.plusDays(1)) }) else null,
            )
            RangeType.WEEK -> {
                val (f, t) = vm.reportRange()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.DateRange, null, tint = P.teal)
                    Spacer(Modifier.width(10.dp))
                    Text("٧ ڕۆژی کۆتایی: ${f.kuShort()} – ${t.kuShort()}", fontWeight = FontWeight.SemiBold)
                }
            }
            RangeType.MONTH -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(vm.reportMonth == null, { vm.updateReportMonth(null) }, { Text("٣٠ ڕۆژی کۆتایی") })
                    FilterChip(vm.reportMonth != null, { if (vm.reportMonth == null) vm.updateReportMonth(YearMonth.now()) }, { Text("مانگێک هەڵبژێرە") })
                }
                vm.reportMonth?.let { m ->
                    Spacer(Modifier.height(8.dp))
                    Stepper(
                        m.ku(),
                        { vm.updateReportMonth(m.minusMonths(1)) },
                        if (m < YearMonth.now()) ({ vm.updateReportMonth(m.plusMonths(1)) }) else null,
                    )
                }
            }
        }
    }
}

@Composable
private fun StatTile(icon: ImageVector, label: String, v: Double, total: Double, fg: Color, bg: Color, modifier: Modifier) {
    AppCard(modifier) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(bg), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = fg)
        }
        Spacer(Modifier.height(10.dp))
        Text(label, color = P.muted, fontSize = 13.sp)
        Text("${lit(v)} L", fontWeight = FontWeight.Black, fontSize = 22.sp)
        Text(pct(if (total == 0.0) 0.0 else v / total * 100), color = fg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun CowStatCard(vm: MilkVm, rank: Int, x: CowRow) {
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CowAvatar(x.cowId, x.name, photo = vm.cow(x.cowId ?: -1)?.photo ?: "")
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(x.name, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text("ڕیزی $rank", color = P.muted, fontSize = 12.sp)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("${lit(x.total)} L", fontWeight = FontWeight.Black, fontSize = 20.sp, color = P.teal)
                Text(pct(x.percent), color = P.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Spacer(Modifier.height(10.dp))
        LinearProgressIndicator(
            progress = { (x.percent / 100).toFloat().coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
            color = P.teal, trackColor = P.tealSoft, strokeCap = StrokeCap.Round, gapSize = 0.dp, drawStopIndicator = {},
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Pill(lit(x.am), Icons.Rounded.WbSunny, P.sunInk, P.sunSoft)
            Pill(lit(x.pm), Icons.Rounded.DarkMode, P.moon, P.moonSoft)
            Pill("${lit(x.avg)} /ڕۆژ", Icons.Rounded.Timeline, P.tealInk, P.tealSoft)
        }
    }
}
