package com.mn.milk.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.background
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mn.milk.MilkVm
import com.mn.milk.data.*
import java.time.LocalDate

private fun daysText(st: StockInfo): String? = st.daysLeft?.let { "نزیکەی ${Math.max(0, Math.floor(it).toInt())} ڕۆژی ماوە" }

@Composable
fun StockScreen(vm: MilkVm, pad: PaddingValues, open: (Long) -> Unit) {
    var newItem by remember { mutableStateOf(false) }
    var buyFor by remember { mutableStateOf<StockItem?>(null) }
    var sale by remember { mutableStateOf<Sale?>(null) }
    var adj by remember { mutableStateOf<MilkAdj?>(null) }
    LazyColumn(
        Modifier.fillMaxSize().padding(pad),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            ScreenTitle("کۆگا", "عەلەف، کا و پێداویستییەکان") {
                Button({ newItem = true }, shape = RoundedCornerShape(16.dp), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
                    Icon(Icons.Rounded.Add, null)
                    Spacer(Modifier.width(4.dp))
                    Text("کاڵای نوێ", fontWeight = FontWeight.Bold)
                }
            }
        }
        item {
            val today = LocalDate.now().toString()
            val bal = vm.milkBalance
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBox(Icons.Rounded.WaterDrop, P.teal, P.tealSoft, 48)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("کۆگای شیر", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text("بەرهەمهاتوو ${lit(vm.milkProduced)} − فرۆشراو ${lit(vm.milkSold)}" + if (vm.milkAdjs.isNotEmpty()) " − تیاچوو ${lit(vm.milkAdjs.sumOf { it.liters })}" else "", color = P.muted, fontSize = 12.sp)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(lit(bal), fontWeight = FontWeight.Black, fontSize = 26.sp, color = if (bal < 0) P.danger else P.teal)
                        Text("لیتر", color = P.muted, fontSize = 12.sp)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BigButton("فرۆشتنی هەمووی", Icons.Rounded.Sell, P.teal, Modifier.weight(1f)) { sale = draftSale(vm, true) }
                    OutlinedButton({ adj = MilkAdj(date = today, liters = 0.0) }, Modifier.height(56.dp), shape = RoundedCornerShape(16.dp)) {
                        Icon(Icons.Rounded.RemoveCircleOutline, null)
                        Spacer(Modifier.width(6.dp))
                        Text("کەمکردنەوە")
                    }
                }
                vm.milkAdjs.take(3).forEach { a ->
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.fillMaxWidth().clickable { adj = a }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${a.date.toDateOrNull()?.kuShort() ?: a.date} · ${a.note.ifBlank { "کەمکردنەوە" }}", Modifier.weight(1f), color = P.muted, fontSize = 13.sp)
                        Text("−${lit(a.liters)} L", color = P.sunInk, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        item { SectionTitle("عەلەف و پێداویستی") }
        if (vm.stock.isNotEmpty()) item {
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(P.hero).padding(18.dp)) {
                Column {
                    Text("بەهای ئەوەی لە کۆگایە", color = Color.White.copy(.85f), fontSize = 13.sp)
                    Text(money(vm.stock.sumOf { it.value }), color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Black)
                    Text("${vm.stock.size} جۆر کاڵا", color = Color.White.copy(.85f), fontSize = 13.sp)
                }
            }
        }
        if (vm.stock.isEmpty()) item {
            AppCard {
                Text("کۆگا بەتاڵە", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Spacer(Modifier.height(4.dp))
                Text("«کاڵای نوێ» بکە و ناوی عەلەف یان کاکەت بنووسە (بۆ نموونە: جۆ، کێشک، کا)، پاشان کڕینەکانت تۆمار بکە. لە «تۆماری نوێ» دا ڕۆژانە دەنووسیت چەندت داوە و کۆگا خۆی کەم دەبێتەوە.", color = P.muted)
            }
        }
        items(vm.stock, key = { it.item.id }) { st ->
            val low = st.balance <= 0 || (st.daysLeft ?: 99.0) <= 3
            AppCard(onClick = { open(st.item.id) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBox(catIcon(st.item.cat), if (low) P.danger else P.sunInk, if (low) P.dangerSoft else P.sunSoft, 48)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(st.item.name, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            daysText(st)?.let { Pill(it, Icons.Rounded.Schedule, if (low) P.danger else P.tealInk, if (low) P.dangerSoft else P.tealSoft) }
                            if (st.avgPrice > 0) Pill("${money(st.avgPrice)}/${st.item.unit}", null, P.muted, P.segBg)
                        }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(lit(st.balance), fontWeight = FontWeight.Black, fontSize = 24.sp, color = if (st.balance <= 0) P.danger else P.teal)
                        Text(st.item.unit, color = P.muted, fontSize = 12.sp)
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton({ buyFor = st.item }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                    Icon(Icons.Rounded.AddShoppingCart, null)
                    Spacer(Modifier.width(6.dp))
                    Text("کڕینی نوێ", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
    sale?.let { SaleForm(vm, it) { sale = null } }
    adj?.let { MilkAdjForm(vm, it) { adj = null } }
    if (newItem) StockItemForm(vm, StockItem(name = "")) { newItem = false }
    buyFor?.let { StockMoveForm(vm, it, StockMove(itemId = it.id, date = LocalDate.now().toString(), qty = 0.0)) { buyFor = null } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StockDetailScreen(vm: MilkVm, id: Long, close: () -> Unit) {
    BackHandler(onBack = close)
    val st = vm.stock.firstOrNull { it.item.id == id }
    if (st == null) { LaunchedEffect(Unit) { close() }; return }
    var edit by remember { mutableStateOf(false) }
    var buy by remember { mutableStateOf<StockMove?>(null) }
    val today = LocalDate.now()
    val days = (13 downTo 0).map { today.minusDays(it.toLong()) }
    val byDate = vm.year.associateBy { it.date }
    // moves plus every day it was fed, newest first
    val feedDays = remember(vm.year, id) { vm.year.mapNotNull { d -> d.feed[id]?.takeIf { it > 0 }?.let { d.date to it } } }
    val history = (vm.stockMoves.filter { it.itemId == id }.map { it.date to it } + feedDays.map { it.first to it.second })
        .sortedByDescending { it.first }.take(80)

    Scaffold(
        containerColor = P.bg,
        topBar = {
            TopAppBar(
                title = { Text(st.item.name, fontWeight = FontWeight.Bold) },
                navigationIcon = { IconButton(close) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "گەڕانەوە") } },
                actions = { IconButton({ edit = true }) { Icon(Icons.Rounded.Edit, "دەستکاری") } },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = P.bg, titleContentColor = P.ink, navigationIconContentColor = P.ink, actionIconContentColor = P.ink,
                ),
            )
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(P.hero).padding(20.dp)) {
                    Column {
                        Text("ماوە لە کۆگا", color = Color.White.copy(.85f))
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(lit(st.balance), color = Color.White, fontSize = 46.sp, fontWeight = FontWeight.Black)
                            Spacer(Modifier.width(8.dp))
                            Text(st.item.unit, color = Color.White.copy(.85f), fontSize = 18.sp, modifier = Modifier.padding(bottom = 8.dp))
                        }
                        Text(
                            daysText(st)?.let { "$it بەپێی تێکڕای ڕۆژانە" } ?: "هێشتا بەکارهێنان تۆمار نەکراوە",
                            color = Color.White.copy(.85f), fontSize = 13.sp,
                        )
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BigButton("کڕین", Icons.Rounded.AddShoppingCart, P.sun, Modifier.weight(1f)) {
                        buy = StockMove(itemId = id, date = today.toString(), qty = 0.0)
                    }
                    BigButton("ڕاستکردنەوە", Icons.Rounded.Tune, P.moon, Modifier.weight(1f)) {
                        buy = StockMove(itemId = id, date = today.toString(), qty = 0.0, kind = MoveKind.ADJUST)
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Tile("کڕاو", "${lit(st.bought)} ${st.item.unit}", Modifier.weight(1f))
                    Tile("بەکارهاتوو", "${lit(st.used)} ${st.item.unit}", Modifier.weight(1f))
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Tile("کۆی پارەی کڕین", money(st.spent), Modifier.weight(1f))
                    Tile("نرخی تێکڕا", if (st.avgPrice > 0) "${money(st.avgPrice)}/${st.item.unit}" else "—", Modifier.weight(1f))
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Tile("تێکڕای ڕۆژانە", if (st.avgDaily > 0) "${lit(st.avgDaily)} ${st.item.unit}" else "—", Modifier.weight(1f))
                    Tile("خەرجی ڕۆژانە", if (st.avgDaily > 0) money(st.avgDaily * st.avgPrice) else "—", Modifier.weight(1f))
                }
            }
            item {
                AppCard {
                    Text("بەکارهێنانی ١٤ ڕۆژی ڕابردوو", fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(12.dp))
                    BarChart(
                        days.map { byDate[it.toString()]?.feed?.get(id) ?: 0.0 },
                        days.map { if (it.dayOfMonth % 2 == today.dayOfMonth % 2) it.dayOfMonth.toString() else "" }, P.sun,
                    )
                }
            }
            item { SectionTitle("مێژوو") }
            if (history.isEmpty()) item { EmptyText("هیچ کڕین یان بەکارهێنانێک نییە") }
            items(history.size) { i ->
                val (date, v) = history[i]
                val d = date.toDateOrNull()?.let { "${it.weekday()} · ${it.kuShort()}" } ?: date
                if (v is StockMove) {
                    val buyMove = v.kind == MoveKind.BUY
                    AppCard(onClick = { buy = v }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconBox(if (buyMove) Icons.Rounded.AddShoppingCart else Icons.Rounded.Tune, if (buyMove) P.good else P.moon, if (buyMove) P.tealSoft else P.moonSoft, 40)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(if (buyMove) "کڕین" else "ڕاستکردنەوەی کۆگا", fontWeight = FontWeight.SemiBold)
                                Text(listOfNotNull(d, v.note.takeIf { it.isNotBlank() }).joinToString(" · "), color = P.muted, fontSize = 13.sp)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("${if (v.qty > 0) "+" else ""}${lit(v.qty)} ${st.item.unit}", fontWeight = FontWeight.Bold, color = if (v.qty >= 0) P.good else P.danger)
                                if (buyMove && v.cost > 0) Text(money(v.cost), color = P.muted, fontSize = 12.sp)
                            }
                        }
                    }
                } else {
                    AppCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconBox(Icons.Rounded.Grass, P.sunInk, P.sunSoft, 40)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text("دراوە بە مانگاکان", fontWeight = FontWeight.SemiBold)
                                Text(d, color = P.muted, fontSize = 13.sp)
                            }
                            Text("−${lit(v as Double)} ${st.item.unit}", fontWeight = FontWeight.Bold, color = P.sunInk)
                        }
                    }
                }
            }
        }
    }
    if (edit) StockItemForm(vm, st.item, st) { edit = false; if (it) close() }
    buy?.let { m -> StockMoveForm(vm, st.item, m) { buy = null } }
}

@Composable
private fun Tile(label: String, value: String, modifier: Modifier) {
    AppCard(modifier) {
        Text(label, color = P.muted, fontSize = 13.sp)
        Text(value, fontWeight = FontWeight.Black, fontSize = 17.sp, maxLines = 1)
    }
}

@Composable
fun StockItemForm(vm: MilkVm, start: StockItem, info: StockInfo? = null, close: (deleted: Boolean) -> Unit) {
    var i by remember { mutableStateOf(start) }
    var confirm by remember { mutableStateOf(false) }
    FormScreen(
        if (start.id == 0L) "کاڵای نوێ" else "دەستکاریی ${start.name}",
        onDismiss = { close(false) },
        onSave = { vm.saveStockItem(i.copy(name = i.name.trim(), unit = i.unit.trim().ifBlank { "کیلۆ" })); close(false) },
        saveEnabled = i.name.isNotBlank(),
        onDelete = if (start.id != 0L) ({ confirm = true }) else null,
    ) {
        TextInput(i.name, { i = i.copy(name = it) }, "ناوی کاڵا *", icon = Icons.Rounded.Grass)
        ChipPicker(listOf("جۆ", "کێشک", "کا", "زەرەتە", "نەوتە").map { it to it }, i.name) { i = i.copy(name = it) }
        Text("یەکە", fontWeight = FontWeight.Bold)
        ChipPicker(listOf("کیلۆ", "کیس", "تەن", "بەستە", "دانە").map { it to it }, i.unit) { i = i.copy(unit = it) }
        TextInput(i.unit, { i = i.copy(unit = it) }, "یان یەکەی تر بنووسە")
        Text("جۆر (بۆ حسابی خەرجی)", fontWeight = FontWeight.Bold)
        ChipPicker(listOf(ExpenseCat.FEED, ExpenseCat.HAY, ExpenseCat.SUPPLY).map { it to it.label }, i.cat) { i = i.copy(cat = it) }
        if (info != null) Text("کڕینەکانی ئەم کاڵایە بە خۆکار وەک خەرجی لە بەشی دارایی حساب دەکرێن.", color = P.muted, fontSize = 12.sp)
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("سڕینەوەی کاڵا") },
        text = { Text("«${start.name}» لەگەڵ هەموو کڕین و بەکارهێنانەکانی دەسڕدرێتەوە.") },
        confirmButton = { TextButton({ confirm = false; vm.deleteStockItem(start.id); close(true) }) { Text("بیسڕەوە", color = P.danger) } },
        dismissButton = { TextButton({ confirm = false }) { Text("نەخێر") } },
    )
}

@Composable
fun StockMoveForm(vm: MilkVm, item: StockItem, start: StockMove, close: () -> Unit) {
    var m by remember { mutableStateOf(start) }
    val isNew = start.id == 0L
    val balance = vm.stock.firstOrNull { it.item.id == item.id }?.balance ?: 0.0
    var qty by remember { mutableStateOf(if (start.qty != 0.0 && start.kind == MoveKind.BUY) lit(start.qty) else "") }
    var cost by remember { mutableStateOf(if (start.cost > 0) Math.round(start.cost).toString() else "") }
    var counted by remember { mutableStateOf("") }
    val buy = m.kind == MoveKind.BUY
    val q = parseLiters(qty)
    val c = parseMoney(cost)
    val diff = parseLiters(counted) - balance
    FormScreen(
        if (buy) (if (isNew) "کڕینی ${item.name}" else "دەستکاریی کڕین") else "ڕاستکردنەوەی کۆگا",
        onDismiss = close,
        onSave = {
            vm.saveStockMove(if (buy) m.copy(qty = q, cost = c, note = m.note.trim()) else m.copy(qty = diff, note = m.note.trim()))
            close()
        },
        saveEnabled = if (buy) q > 0 else (isNew && counted.isNotBlank() && Math.abs(diff) > 0.0001) || !isNew,
        onDelete = if (!isNew) ({ vm.deleteStockMove(start.id); close() }) else null,
    ) {
        DateField("بەروار", m.date, { if (it.isNotBlank()) m = m.copy(date = it) })
        if (buy) {
            NumField(qty, { qty = it }, Modifier.fillMaxWidth(), item.unit, big = true, label = "چەند کڕدرا؟ *")
            NumField(cost, { cost = it }, Modifier.fillMaxWidth(), "د.ع", label = "کۆی نرخی کڕین (بە چەند کڕدرا)", money = true)
            if (q > 0 && c > 0) AppCard(color = P.tealSoft) {
                Text("نرخی هەر ${item.unit}: ${money(c / q)}", color = P.tealInk, fontWeight = FontWeight.Black, fontSize = 18.sp)
                Text("دوای کڕین لە کۆگا: ${lit(balance + q - (if (isNew) 0.0 else start.qty))} ${item.unit}", color = P.tealInk, fontSize = 13.sp)
            }
        } else if (isNew) {
            Text("لە کۆگا ئێستا بەپێی ئەپ ${lit(balance)} ${item.unit} هەیە. ژمارەی ڕاستەقینە بنووسە و ئەپ جیاوازییەکە ڕاست دەکاتەوە.", color = P.muted)
            NumField(counted, { counted = it }, Modifier.fillMaxWidth(), item.unit, big = true, label = "ڕاستەقینە لە کۆگا")
            if (counted.isNotBlank()) Text(
                if (Math.abs(diff) < 0.0001) "جیاوازی نییە" else "جیاوازی: ${if (diff > 0) "+" else ""}${lit(diff)} ${item.unit}",
                fontWeight = FontWeight.Bold, color = if (diff < 0) P.danger else P.good,
            )
        } else {
            Text("ڕاستکردنەوە: ${if (start.qty > 0) "+" else ""}${lit(start.qty)} ${item.unit}", fontWeight = FontWeight.Bold)
        }
        TextInput(m.note, { m = m.copy(note = it) }, if (buy) "تێبینی (لە کوێ کڕا، ...)" else "هۆکار (تیاچوو، ...)", lines = 2, icon = Icons.Rounded.EditNote)
    }
}

@Composable
fun MilkAdjForm(vm: MilkVm, start: MilkAdj, close: () -> Unit) {
    var a by remember { mutableStateOf(start) }
    var liters by remember { mutableStateOf(if (start.liters > 0) lit(start.liters) else "") }
    FormScreen(
        if (start.id == 0L) "کەمکردنەوەی شیر" else "دەستکاریی کەمکردنەوە",
        onDismiss = close,
        onSave = { vm.saveMilkAdj(a.copy(liters = parseLiters(liters), note = a.note.trim())); close() },
        saveEnabled = parseLiters(liters) > 0,
        onDelete = if (start.id != 0L) ({ vm.deleteMilkAdj(start.id); close() }) else null,
    ) {
        Text("بۆ ئەو شیرەی نەفرۆشراوە: بەکارهێنانی ماڵەوە، تیاچوون، یان بەخشین.", color = P.muted, fontSize = 13.sp)
        DateField("بەروار", a.date, { if (it.isNotBlank()) a = a.copy(date = it) })
        NumField(liters, { liters = it }, Modifier.fillMaxWidth(), "L", big = true, label = "چەند لیتر؟ *")
        ChipPicker(listOf("بەکارهێنانی ماڵەوە", "تیاچوو", "بەخشین", "بۆ گوێرەکە").map { it to it }, a.note) { a = a.copy(note = it) }
        TextInput(a.note, { a = a.copy(note = it) }, "تێبینی", icon = Icons.Rounded.EditNote)
    }
}
