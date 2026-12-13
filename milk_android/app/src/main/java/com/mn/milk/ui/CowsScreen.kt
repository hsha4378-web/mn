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
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mn.milk.MilkVm
import com.mn.milk.data.Cow
import java.time.LocalDate

@Composable
fun CowsScreen(vm: MilkVm, pad: PaddingValues) {
    val ctx = LocalContext.current
    val toast: (String) -> Unit = { Toast.makeText(ctx, it, Toast.LENGTH_LONG).show() }
    var dialog by remember { mutableStateOf<Cow?>(null) }   // id 0 = new cow
    var askRestore by remember { mutableStateOf<android.net.Uri?>(null) }

    val backup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { u -> u?.let { vm.backup(it, toast) } }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> askRestore = u }
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { u -> u?.let { vm.exportAllCsv(it, toast) } }

    LazyColumn(
        Modifier.fillMaxSize().padding(pad),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("مانگاکان", fontSize = 26.sp, fontWeight = FontWeight.Black)
                    Text("${vm.cows.count { it.active }} چالاک · ${vm.cows.count { !it.active }} ناچالاک", color = Muted, fontSize = 13.sp)
                }
                Button({ dialog = Cow(0, "", true) }, shape = RoundedCornerShape(16.dp), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
                    Icon(Icons.Rounded.Add, null)
                    Spacer(Modifier.width(4.dp))
                    Text("مانگای نوێ", fontWeight = FontWeight.Bold)
                }
            }
        }
        if (vm.cows.isEmpty()) item {
            AppCard { Text("هێشتا هیچ مانگایەک زیاد نەکراوە.", color = Muted) }
        }
        items(vm.cows, key = { it.id }) { c ->
            AppCard(Modifier.alpha(if (c.active) 1f else .6f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CowAvatar(c.id, c.name, 46)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c.name, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text(if (c.active) "چالاک" else "ناچالاک", color = if (c.active) Teal else Muted, fontSize = 13.sp)
                    }
                    IconButton({ dialog = c }) { Icon(Icons.Rounded.Edit, "گۆڕینی ناو", tint = Muted) }
                    Switch(
                        c.active, { vm.updateCow(c.copy(active = it)) },
                        colors = SwitchDefaults.colors(checkedTrackColor = Teal),
                    )
                }
            }
        }
        item { SectionTitle("پاشەکەوت و گواستنەوە", Modifier.padding(top = 12.dp)) }
        item {
            AppCard {
                Text("هەموو تۆمار و مانگا و وێنە و دەنگەکان لە یەک فایلی ZIP دا.", color = Muted, fontSize = 14.sp)
                Spacer(Modifier.height(12.dp))
                ActionRow(Icons.Rounded.Backup, "Backup", "پاشەکەوتکردنی هەموو داتاکان", Teal) { backup.launch("milk_backup_${LocalDate.now()}.zip") }
                HorizontalDivider(Modifier.padding(vertical = 6.dp), color = Color(0xFFEDF2F1))
                ActionRow(Icons.Rounded.Restore, "Restore", "گەڕاندنەوەی داتا لە فایلی Backup", Moon) { restore.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) }
                HorizontalDivider(Modifier.padding(vertical = 6.dp), color = Color(0xFFEDF2F1))
                ActionRow(Icons.Rounded.TableChart, "CSV (Excel)", "هەموو تۆمارەکان وەک خشتە", Sun) { csv.launch("milk_all_${LocalDate.now()}.csv") }
            }
        }
        item {
            Text("هەموو داتاکان تەنها لەسەر ئەم مۆبایلە دەمێننەوە و پێویستیان بە ئینتەرنێت نییە.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(8.dp))
        }
    }

    dialog?.let { c ->
        var name by remember(c) { mutableStateOf(c.name) }
        AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text(if (c.id == 0L) "مانگای نوێ" else "گۆڕینی ناو") },
            text = {
                OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("ناوی مانگا") }, shape = RoundedCornerShape(14.dp))
            },
            confirmButton = {
                TextButton({
                    val n = name.trim()
                    if (n.isNotEmpty()) { if (c.id == 0L) vm.addCow(n) else vm.updateCow(c.copy(name = n)) }
                    dialog = null
                }) { Text("پاشەکەوت") }
            },
            dismissButton = { TextButton({ dialog = null }) { Text("پاشگەزبوونەوە") } },
        )
    }

    askRestore?.let { u ->
        AlertDialog(
            onDismissRequest = { askRestore = null },
            icon = { Icon(Icons.Rounded.Warning, null, tint = Danger) },
            title = { Text("گەڕاندنەوەی Backup") },
            text = { Text("هەموو داتای ئێستا دەسڕدرێتەوە و داتای ناو فایلەکە جێگەی دەگرێتەوە. بەردەوام دەبیت؟") },
            confirmButton = { TextButton({ askRestore = null; vm.restore(u, toast) }) { Text("بەڵێ، بیگەڕێنەوە", color = Danger) } },
            dismissButton = { TextButton({ askRestore = null }) { Text("نەخێر") } },
        )
    }
}

@Composable
private fun ActionRow(icon: ImageVector, title: String, sub: String, c: Color, onClick: () -> Unit) {
    Surface(onClick = onClick, color = Color.Transparent, shape = RoundedCornerShape(14.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(c.copy(.12f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = c)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold)
                Text(sub, color = Muted, fontSize = 13.sp)
            }
        }
    }
}
