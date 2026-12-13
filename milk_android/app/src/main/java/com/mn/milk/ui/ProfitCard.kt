package com.mn.milk.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mn.milk.MilkVm
import com.mn.milk.data.*

/** Today's costs, the value of today's milk and the resulting profit or loss. */
@Composable
fun DayProfitCard(vm: MilkVm, date: String, liters: Double, feed: Map<Long, Double>, title: String = "حسابی ئەمڕۆ") {
    val d = dayProfit(date, liters, feed, vm.stock, vm.yearExpenses, vm.health, vm.allSales, vm.milkPriceNow)
    val good = d.profit >= 0
    AppCard(color = if (good) P.tealSoft else P.dangerSoft) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBox(if (good) Icons.Rounded.TrendingUp else Icons.Rounded.TrendingDown, if (good) P.good else P.danger, P.card, 40)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, color = P.ink)
                Text(date.toDateOrNull()?.let { "${it.weekday()} · ${it.kuShort()}" } ?: date, color = P.muted, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box3("سەرفیات", money(d.cost), P.danger, Modifier.weight(1f))
            Box3("دەستکەوت", money(d.income), P.good, Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        Text(
            (if (good) "قازانج: " else "زەرەر: ") + money(kotlin.math.abs(d.profit)),
            Modifier.fillMaxWidth(), textAlign = TextAlign.Center, fontWeight = FontWeight.Black, fontSize = 24.sp,
            color = if (good) P.good else P.danger,
        )
        Spacer(Modifier.height(10.dp))
        HorizontalDivider(color = P.line)
        Spacer(Modifier.height(6.dp))
        Line("شیر", if (d.price > 0) "${lit(d.liters)} L × ${money(d.price)}" else "${lit(d.liters)} L")
        d.feed.forEach { Line(it.name, "${lit(it.qty)} ${it.unit} × ${money(it.unitPrice)} = ${money(it.cost)}") }
        if (d.medicine > 0) Line("دەرمان و دکتۆر", money(d.medicine))
        if (d.other > 0) Line("خەرجیی تر", money(d.other))
        if (d.soldLiters > 0) Line("فرۆشراو ئەمڕۆ", "${lit(d.soldLiters)} L = ${money(d.soldAmount)}")
        if (d.price <= 0) Text("نرخی شیر دیاری نەکراوە. لە ڕێکخستن (⚙) نرخی لیترێک دابنێ، یان یەکەم فرۆشتنت تۆمار بکە.", color = P.sunInk, fontSize = 12.sp)
        if (d.missingFeedPrice) Text("نرخی هەندێک عەلەف نازانرێت، چونکە کڕینیان لە کۆگا تۆمار نەکراوە.", color = P.sunInk, fontSize = 12.sp)
        if (d.feed.isEmpty() && vm.stock.isNotEmpty()) Text("عەلەفی ئەمڕۆ تۆمار نەکراوە، بۆیە سەرفیاتەکە ڕاست نییە.", color = P.muted, fontSize = 12.sp)
    }
}

@Composable
private fun Box3(label: String, value: String, c: androidx.compose.ui.graphics.Color, modifier: Modifier) {
    Column(modifier.padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = P.muted, fontSize = 13.sp)
        Text(value, color = c, fontWeight = FontWeight.Black, fontSize = 18.sp, maxLines = 1)
    }
}

@Composable
private fun Line(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(label, Modifier.weight(1f), color = P.muted, fontSize = 13.sp)
        Text(value, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = P.ink)
    }
}
