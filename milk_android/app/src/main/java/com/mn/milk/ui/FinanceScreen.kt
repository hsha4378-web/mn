package com.mn.milk.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mn.milk.MilkVm
import com.mn.milk.data.*
import java.io.File
import java.time.LocalDate
import java.time.YearMonth

private enum class FinTab { SUMMARY, EXPENSES, SALES }

fun catIcon(c: ExpenseCat): ImageVector = when (c) {
    ExpenseCat.FEED -> Icons.Rounded.Grass
    ExpenseCat.HAY -> Icons.Rounded.Agriculture
    ExpenseCat.COW -> Icons.Rounded.Pets
    ExpenseCat.VET -> Icons.Rounded.Medication
    ExpenseCat.SUPPLY -> Icons.Rounded.Inventory2
    ExpenseCat.LABOR -> Icons.Rounded.Engineering
    ExpenseCat.OTHER -> Icons.Rounded.MoreHoriz
}

@Composable
fun FinanceScreen(vm: MilkVm, pad: PaddingValues) {
    val ctx = LocalContext.current
    var tab by rememberSaveable { mutableStateOf(FinTab.SUMMARY) }
    var editExp by remember { mutableStateOf<Expense?>(null) }
    var editSale by remember { mutableStateOf<Sale?>(null) }
    val today = LocalDate.now().toString()
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { u ->
        u?.let { vm.exportFinanceCsv(it, false) { m -> Toast.makeText(ctx, m, Toast.LENGTH_SHORT).show() } }
    }
    val newSale = { editSale = draftSale(vm, false) }

    LazyColumn(
        Modifier.fillMaxSize().padding(pad),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { ScreenTitle("دارایی", "خەرجی، فرۆشتن و قازانج") }
        item {
            AppCard {
                Stepper(
                    vm.finMonth.ku(), { vm.updateFinMonth(vm.finMonth.minusMonths(1)) },
                    if (vm.finMonth < YearMonth.now()) ({ vm.updateFinMonth(vm.finMonth.plusMonths(1)) }) else null,
                )
            }
        }
        item {
            Segmented(
                listOf(
                    SegOption(FinTab.SUMMARY, "کورتە", Icons.Rounded.PieChart),
                    SegOption(FinTab.EXPENSES, "خەرجی", Icons.Rounded.ShoppingCart),
                    SegOption(FinTab.SALES, "فرۆشتن", Icons.Rounded.Sell),
                ),
                tab, { tab = it },
            )
        }
        when (tab) {
            FinTab.SUMMARY -> vm.finance?.let { f -> summary(vm, f) { csv.launch("milk_money_${vm.finMonth}.csv") } }
            FinTab.EXPENSES -> {
                item { BigButton("خەرجیی نوێ", Icons.Rounded.Add, P.sun) { editExp = Expense(date = today, cat = ExpenseCat.FEED, amount = 0.0) } }
                if (vm.expenses.isEmpty() && vm.monthStockBuys.isEmpty()) item { EmptyText("لەم مانگەدا هیچ خەرجییەک تۆمار نەکراوە") }
                items(vm.expenses, key = { "e${it.id}" }) { e -> ExpenseCard(e) { editExp = e } }
                if (vm.monthStockBuys.isNotEmpty()) {
                    item { SectionTitle("کڕینی کۆگا (لە بەشی کۆگاوە)") }
                    items(vm.monthStockBuys, key = { "k${it.second.id}" }) { (i, m) ->
                        AppCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconBox(catIcon(i.cat), P.sunInk, P.sunSoft)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(i.name, fontWeight = FontWeight.SemiBold)
                                    Text("${m.date.toDateOrNull()?.kuShort() ?: m.date} · ${lit(m.qty)} ${i.unit}", color = P.muted, fontSize = 13.sp)
                                }
                                Text(money(m.cost), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                val vet = vm.health.filter { it.cost > 0 && it.date.startsWith(vm.finMonth.toString()) }
                if (vet.isNotEmpty()) {
                    item { SectionTitle("تێچووی دەرمان (لە تۆماری تەندروستییەوە)") }
                    items(vet, key = { "v${it.id}" }) { h ->
                        AppCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconBox(Icons.Rounded.Medication, P.danger, P.dangerSoft)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text("${vm.cow(h.cowId)?.name ?: "؟"} · ${h.title}", fontWeight = FontWeight.SemiBold)
                                    Text(h.date.toDateOrNull()?.kuShort() ?: h.date, color = P.muted, fontSize = 13.sp)
                                }
                                Text(money(h.cost), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
            FinTab.SALES -> {
                item { BigButton("فرۆشتنی نوێ", Icons.Rounded.Add, P.teal) { newSale() } }
                if (vm.sales.isEmpty()) item { EmptyText("لەم مانگەدا هیچ فرۆشتنێک تۆمار نەکراوە") }
                items(vm.sales, key = { "s${it.id}" }) { s -> SaleCard(s) { editSale = s } }
            }
        }
    }
    editExp?.let { ExpenseForm(vm, it) { editExp = null } }
    editSale?.let { SaleForm(vm, it) { editSale = null } }
}

private fun androidx.compose.foundation.lazy.LazyListScope.summary(vm: MilkVm, f: FinanceSummary, exportCsv: () -> Unit) {
    item {
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(P.hero).padding(20.dp)) {
            Column {
                Text(if (f.profit >= 0) "قازانجی ئەم مانگە" else "زیانی ئەم مانگە", color = Color.White.copy(.85f))
                Text(money(kotlin.math.abs(f.profit)), color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Black)
                Spacer(Modifier.height(4.dp))
                Text("داهات ${money(f.income)} − خەرجی ${money(f.totalExpense)}", color = Color.White.copy(.85f), fontSize = 13.sp)
            }
        }
    }
    item {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MoneyTile("داهات", f.income, Icons.Rounded.TrendingUp, P.good, P.tealSoft, Modifier.weight(1f))
            MoneyTile("خەرجی", f.totalExpense, Icons.Rounded.TrendingDown, P.danger, P.dangerSoft, Modifier.weight(1f))
        }
    }
    item {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MoneyTile("وەرگیراو", f.collected, Icons.Rounded.Payments, P.teal, P.tealSoft, Modifier.weight(1f))
            MoneyTile("قەرز (نەدراو)", f.debt, Icons.Rounded.HourglassBottom, P.sunInk, P.sunSoft, Modifier.weight(1f))
        }
    }
    item {
        AppCard {
            Row { Text("شیری بەرهەمهاتوو", Modifier.weight(1f), color = P.muted); Text("${lit(f.liters)} L", fontWeight = FontWeight.Bold) }
            Spacer(Modifier.height(6.dp))
            Row { Text("شیری فرۆشراو", Modifier.weight(1f), color = P.muted); Text("${lit(f.soldLiters)} L", fontWeight = FontWeight.Bold) }
            Spacer(Modifier.height(6.dp))
            Row { Text("تێچووی هەر لیترێک", Modifier.weight(1f), color = P.muted); Text(money(f.costPerLiter), fontWeight = FontWeight.Bold) }
            if (vm.milkPrice > 0 && f.liters > 0) {
                Spacer(Modifier.height(6.dp))
                Row { Text("بەهای خەمڵێنراوی هەموو شیرەکە", Modifier.weight(1f), color = P.muted); Text(money(f.liters * vm.milkPrice), fontWeight = FontWeight.Bold) }
            }
        }
    }
    item { SectionTitle("خەرجی بەپێی جۆر") }
    if (f.expenses.isEmpty()) item { EmptyText("هیچ خەرجییەک نییە") }
    items(f.expenses.entries.toList(), key = { "c${it.key}" }) { (cat, v) ->
        AppCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBox(catIcon(cat), P.sunInk, P.sunSoft, 40)
                Spacer(Modifier.width(12.dp))
                Text(cat.label, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                Column(horizontalAlignment = Alignment.End) {
                    Text(money(v), fontWeight = FontWeight.Bold)
                    Text(pct(if (f.totalExpense > 0) v / f.totalExpense * 100 else 0.0), color = P.muted, fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { (if (f.totalExpense > 0) v / f.totalExpense else 0.0).toFloat() },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
                color = P.sun, trackColor = P.sunSoft, strokeCap = StrokeCap.Round, gapSize = 0.dp, drawStopIndicator = {},
            )
        }
    }
    val owed = debts(vm.allSales)
    if (owed.isNotEmpty()) {
        item { SectionTitle("قەرزی کڕیارەکان (هەموو کات)") }
        items(owed, key = { "d${it.first}" }) { (b, d) ->
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CowAvatar(null, b, 40)
                    Spacer(Modifier.width(12.dp))
                    Text(b.ifBlank { "بێ ناو" }, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                    Text(money(d), color = P.sunInk, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
    item {
        OutlinedButton(exportCsv, Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(16.dp)) {
            Icon(Icons.Rounded.FileDownload, null)
            Spacer(Modifier.width(8.dp))
            Text("دابەزاندنی ڕاپۆرتی دارایی (CSV)", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun MoneyTile(label: String, v: Double, icon: ImageVector, fg: Color, bg: Color, modifier: Modifier) {
    AppCard(modifier) {
        IconBox(icon, fg, bg, 38)
        Spacer(Modifier.height(8.dp))
        Text(label, color = P.muted, fontSize = 13.sp)
        Text(money(v), fontWeight = FontWeight.Black, fontSize = 17.sp, maxLines = 1)
    }
}

@Composable
private fun ExpenseCard(e: Expense, onClick: () -> Unit) {
    AppCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBox(catIcon(e.cat), P.sunInk, P.sunSoft)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(e.cat.label, fontWeight = FontWeight.Bold)
                val bits = listOfNotNull(
                    e.date.toDateOrNull()?.kuShort(),
                    if (e.qty > 0) "${lit(e.qty)} ${e.unit}".trim() else null,
                    e.note.takeIf { it.isNotBlank() },
                )
                Text(bits.joinToString(" · "), color = P.muted, fontSize = 13.sp, maxLines = 2)
            }
            if (e.photo.isNotBlank()) Icon(Icons.Rounded.Receipt, null, tint = P.muted, modifier = Modifier.padding(horizontal = 6.dp).size(18.dp))
            Text(money(e.amount), fontWeight = FontWeight.Black)
        }
    }
}

@Composable
private fun SaleCard(s: Sale, onClick: () -> Unit) {
    AppCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBox(Icons.Rounded.Sell, P.teal, P.tealSoft)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(s.buyer.ifBlank { "کڕیار" }, fontWeight = FontWeight.Bold)
                Text("${s.date.toDateOrNull()?.kuShort() ?: s.date} · ${lit(s.liters)} L × ${money(s.price)}", color = P.muted, fontSize = 13.sp)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(money(s.amount), fontWeight = FontWeight.Black)
                if (s.debt > 0.5) Pill("قەرز ${money(s.debt)}", null, P.sunInk, P.sunSoft)
                else Pill("دراوە", Icons.Rounded.Check, P.good, P.tealSoft)
            }
        }
    }
}

@Composable
fun ExpenseForm(vm: MilkVm, start: Expense, close: () -> Unit) {
    val ctx = LocalContext.current
    var e by remember { mutableStateOf(start) }
    var amount by remember { mutableStateOf(if (start.amount > 0) Math.round(start.amount).toString() else "") }
    var qty by remember { mutableStateOf(if (start.qty > 0) lit(start.qty) else "") }
    var viewer by remember { mutableStateOf(false) }
    val photo = rememberPhotoTaker("receipt") { name ->
        if (e.photo.isNotBlank() && e.photo != start.photo) File(mediaDir(ctx), e.photo).delete()
        e = e.copy(photo = name)
    }
    val unitPrice = parseLiters(qty).takeIf { it > 0 }?.let { parseMoney(amount) / it }
    FormScreen(
        if (start.id == 0L) "خەرجیی نوێ" else "دەستکاریی خەرجی",
        onDismiss = {
            if (e.photo.isNotBlank() && e.photo != start.photo) File(mediaDir(ctx), e.photo).delete()
            close()
        },
        onSave = { vm.saveExpense(e.copy(amount = parseMoney(amount), qty = parseLiters(qty), note = e.note.trim()), start.photo); close() },
        saveEnabled = parseMoney(amount) > 0,
        onDelete = if (start.id != 0L) ({ vm.deleteExpense(start); close() }) else null,
    ) {
        Text("جۆر", fontWeight = FontWeight.Bold)
        ChipPicker(ExpenseCat.entries.map { it to it.label }, e.cat) { e = e.copy(cat = it) }
        DateField("بەروار", e.date, { if (it.isNotBlank()) e = e.copy(date = it) })
        NumField(amount, { amount = it }, Modifier.fillMaxWidth(), "د.ع", big = true, label = "بڕی پارە *", money = true)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            NumField(qty, { qty = it }, Modifier.weight(1f), e.unit.ifBlank { " " }, label = "ژمارە / بڕ")
        }
        ChipPicker(listOf("کیلۆ", "کیس", "تەن", "دانە", "بەستە").map { it to it }, e.unit) { e = e.copy(unit = if (e.unit == it) "" else it) }
        unitPrice?.let { Text("نرخی هەر ${e.unit.ifBlank { "یەکەیەک" }}: ${money(it)}", color = P.teal, fontWeight = FontWeight.SemiBold) }
        TextInput(e.note, { e = e.copy(note = it) }, "تێبینی (لە کوێ کڕا، ...)", lines = 2, icon = Icons.Rounded.EditNote)
        Text("وێنەی وەسڵ", fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (e.photo.isNotBlank()) Thumb(File(mediaDir(ctx), e.photo), Modifier.size(84.dp).clip(RoundedCornerShape(14.dp)).clickable { viewer = true })
            OutlinedButton(photo.camera, shape = RoundedCornerShape(14.dp)) { Icon(Icons.Rounded.PhotoCamera, null); Spacer(Modifier.width(6.dp)); Text("وێنە") }
            if (e.photo.isNotBlank()) TextButton({ e = e.copy(photo = "") }) { Text("لابردن", color = P.danger) }
        }
    }
    if (viewer) PhotoViewer(File(mediaDir(ctx), e.photo)) { viewer = false }
}

/** A blank sale; with [all] the litres are everything still unsold in the milk stock. */
fun draftSale(vm: MilkVm, all: Boolean) = Sale(
    date = LocalDate.now().toString(), buyer = "",
    liters = if (all) vm.milkBalance.coerceAtLeast(0.0) else 0.0, price = vm.milkPriceNow, paid = 0.0,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BuyerPicker(vm: MilkVm, value: String, onChange: (String) -> Unit, onPicked: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(value.isNotBlank() && vm.buyerNames.none { it.equals(value, true) }) }
    ExposedDropdownMenuBox(open, { open = it }) {
        OutlinedTextField(
            if (adding) "+ کڕیاری نوێ" else value, {}, Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
            readOnly = true, singleLine = true, label = { Text("کڕیار *") },
            leadingIcon = { Icon(Icons.Rounded.Person, null) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) },
            shape = RoundedCornerShape(14.dp), colors = fieldColors(),
        )
        ExposedDropdownMenu(open, { open = false }) {
            vm.buyerNames.forEach { b ->
                val sales = vm.buyerSales(b)
                val debt = vm.buyerDebt(b)
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(b, fontWeight = FontWeight.SemiBold)
                            if (sales.isNotEmpty()) Text(
                                "پێشتر ${lit(sales.sumOf { it.liters })} L فرۆشراوە" + if (debt > 0.5) " · قەرز ${money(debt)}" else "",
                                color = if (debt > 0.5) P.sunInk else P.muted, fontSize = 12.sp,
                            )
                        }
                    },
                    onClick = { adding = false; open = false; onChange(b); onPicked(b) },
                )
            }
            if (vm.buyerNames.isNotEmpty()) HorizontalDivider()
            DropdownMenuItem(
                text = { Text("+ کڕیاری نوێ", color = P.teal, fontWeight = FontWeight.Bold) },
                leadingIcon = { Icon(Icons.Rounded.PersonAdd, null, tint = P.teal) },
                onClick = { adding = true; open = false; onChange("") },
            )
        }
    }
    if (adding) TextInput(value, onChange, "ناوی کڕیاری نوێ", icon = Icons.Rounded.PersonAdd)
}

@Composable
fun SaleForm(vm: MilkVm, start: Sale, close: () -> Unit) {
    var s by remember { mutableStateOf(start) }
    var liters by remember { mutableStateOf(if (start.liters > 0) lit(start.liters) else "") }
    var price by remember { mutableStateOf(if (start.price > 0) Math.round(start.price).toString() else "") }
    var paid by remember { mutableStateOf(if (start.paid > 0) Math.round(start.paid).toString() else "") }
    val amount = parseLiters(liters) * parseMoney(price)
    val available = (vm.milkBalance + if (start.id != 0L) start.liters else 0.0).coerceAtLeast(0.0)
    FormScreen(
        if (start.id == 0L) "فرۆشتنی شیر" else "دەستکاریی فرۆشتن",
        onDismiss = close,
        onSave = {
            val p = parseMoney(price)
            if (p > 0 && vm.milkPrice == 0.0) vm.updatePrice(p)
            vm.saveSale(s.copy(buyer = s.buyer.trim(), liters = parseLiters(liters), price = p, paid = parseMoney(paid), note = s.note.trim()))
            close()
        },
        saveEnabled = amount > 0 && s.buyer.isNotBlank(),
        onDelete = if (start.id != 0L) ({ vm.deleteSale(start.id); close() }) else null,
    ) {
        DateField("بەروار", s.date, { if (it.isNotBlank()) s = s.copy(date = it) })
        BuyerPicker(vm, s.buyer, { s = s.copy(buyer = it) }) { b ->
            // reuse what this buyer paid last time
            val last = vm.buyerLastPrice(b)
            if (last > 0 && start.id == 0L) price = Math.round(last).toString()
        }
        AppCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("شیری نەفرۆشراو لە کۆگا", Modifier.weight(1f), color = P.muted)
                Text("${lit(available)} L", fontWeight = FontWeight.Black, color = P.teal)
            }
            Spacer(Modifier.height(8.dp))
            Button(
                { liters = lit(available) }, Modifier.fillMaxWidth().height(52.dp), enabled = available > 0,
                shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = P.teal),
            ) {
                Icon(Icons.Rounded.DoneAll, null)
                Spacer(Modifier.width(8.dp))
                Text("هەمووم فرۆشتووە (${lit(available)} L)", fontWeight = FontWeight.Bold)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NumField(liters, { liters = it }, Modifier.weight(1f), "L", label = "لیتر *")
            NumField(price, { price = it }, Modifier.weight(1f), "د.ع", label = "نرخی لیترێک *", money = true)
        }
        if (parseLiters(liters) > available + 0.0001) Text("لە کۆگا ${lit(available)} L ماوە؛ ئەمە زیاترە.", color = P.sunInk, fontSize = 13.sp)
        AppCard(color = P.tealSoft) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("کۆی پارە", Modifier.weight(1f), color = P.tealInk)
                Text(money(amount), fontWeight = FontWeight.Black, fontSize = 22.sp, color = P.tealInk)
            }
        }
        NumField(paid, { paid = it }, Modifier.fillMaxWidth(), "د.ع", label = "پارەی وەرگیراو", money = true)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AssistChip({ paid = Math.round(amount).toString() }, { Text("هەمووی دراوە") }, leadingIcon = { Icon(Icons.Rounded.Check, null) })
            AssistChip({ paid = "" }, { Text("قەرز") })
        }
        val debt = (amount - parseMoney(paid)).coerceAtLeast(0.0)
        if (debt > 0.5) Text("قەرز: ${money(debt)}", color = P.sunInk, fontWeight = FontWeight.Bold)
        TextInput(s.note, { s = s.copy(note = it) }, "تێبینی", lines = 2, icon = Icons.Rounded.EditNote)
    }
}
