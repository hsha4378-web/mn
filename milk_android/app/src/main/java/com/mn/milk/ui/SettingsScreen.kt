package com.mn.milk.ui

import android.Manifest
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mn.milk.MilkVm
import com.mn.milk.data.*
import java.time.LocalDate

@Composable
fun SettingsScreen(vm: MilkVm, pad: PaddingValues) {
    val ctx = LocalContext.current
    val toast: (String) -> Unit = { Toast.makeText(ctx, it, Toast.LENGTH_LONG).show() }
    var askRestore by remember { mutableStateOf<Uri?>(null) }
    var price by remember { mutableStateOf(if (vm.milkPrice > 0) Math.round(vm.milkPrice).toString() else "") }

    val backup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { u -> u?.let { vm.backup(it, toast) } }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> askRestore = u }
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { u -> u?.let { vm.exportAllCsv(it, toast) } }
    val finCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { u -> u?.let { vm.exportFinanceCsv(it, true, toast) } }
    val notifPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        vm.updateReminder(ok, vm.reminderHour)
        if (!ok) toast("ڕێگەی ئاگادارکردنەوە نەدرا")
    }

    LazyColumn(
        Modifier.fillMaxSize().padding(pad),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { ScreenTitle("ڕێکخستن") }
        item {
            AppCard {
                Text("ڕووکار", fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                Segmented(
                    listOf(
                        SegOption(ThemeMode.LIGHT, "ڕووناک", Icons.Rounded.LightMode),
                        SegOption(ThemeMode.DARK, "تاریک", Icons.Rounded.DarkMode),
                        SegOption(ThemeMode.SYSTEM, "مۆبایل", Icons.Rounded.PhoneAndroid),
                    ),
                    vm.theme, vm::updateTheme,
                )
            }
        }
        item {
            AppCard {
                Text("نرخی بنەڕەتیی لیترێک شیر", fontWeight = FontWeight.Bold)
                Text("لە فۆڕمی فرۆشتندا خۆی دادەنرێت", color = P.muted, fontSize = 13.sp)
                Spacer(Modifier.height(10.dp))
                NumField(price, { price = it; vm.updatePrice(parseMoney(it)) }, Modifier.fillMaxWidth(), "د.ع", money = true)
            }
        }
        item {
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBox(Icons.Rounded.NotificationsActive, P.moon, P.moonSoft)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("بیرخستنەوەی ڕۆژانە", fontWeight = FontWeight.Bold)
                        Text("تۆمارنەکردنی شیر، ڤاکسین، زان، دەرمان، کەمبوونی شیر", color = P.muted, fontSize = 13.sp)
                    }
                    Switch(
                        vm.reminderOn,
                        { on ->
                            if (on && Build.VERSION.SDK_INT >= 33) notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
                            else vm.updateReminder(on, vm.reminderHour)
                        },
                        colors = SwitchDefaults.colors(checkedTrackColor = P.teal),
                    )
                }
                if (vm.reminderOn) {
                    Spacer(Modifier.height(10.dp))
                    Stepper(
                        "کاتژمێر ${vm.reminderHour}:00",
                        { vm.updateReminder(true, (vm.reminderHour + 23) % 24) },
                        { vm.updateReminder(true, (vm.reminderHour + 1) % 24) },
                    )
                }
            }
        }
        item { SectionTitle("پاشەکەوت و گواستنەوە") }
        item {
            AppCard {
                Text("هەموو داتاکان (شیر، مانگا، تەندروستی، دارایی، وێنە و دەنگ) لە یەک فایلی ZIP دا.", color = P.muted, fontSize = 14.sp)
                Spacer(Modifier.height(8.dp))
                ActionRow(Icons.Rounded.Backup, "Backup", "پاشەکەوتکردنی هەموو داتاکان", P.teal) { backup.launch("milk_backup_${LocalDate.now()}.zip") }
                HorizontalDivider(Modifier.padding(vertical = 4.dp), color = P.line)
                ActionRow(Icons.Rounded.Restore, "Restore", "گەڕاندنەوەی داتا لە فایلی Backup", P.moon) { restore.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) }
                HorizontalDivider(Modifier.padding(vertical = 4.dp), color = P.line)
                ActionRow(Icons.Rounded.TableChart, "CSV ی شیر", "هەموو تۆمارەکانی شیر وەک خشتە", P.sun) { csv.launch("milk_all_${LocalDate.now()}.csv") }
                HorizontalDivider(Modifier.padding(vertical = 4.dp), color = P.line)
                ActionRow(Icons.Rounded.RequestQuote, "CSV ی دارایی", "هەموو خەرجی و فرۆشتنەکان", P.sunInk) { finCsv.launch("milk_money_all_${LocalDate.now()}.csv") }
            }
        }
        item {
            Text("هەموو داتاکان تەنها لەسەر ئەم مۆبایلە دەمێننەوە و پێویستیان بە ئینتەرنێت نییە. جار جار Backup بکە.", color = P.muted, fontSize = 12.sp, modifier = Modifier.padding(8.dp))
        }
    }

    askRestore?.let { u ->
        AlertDialog(
            onDismissRequest = { askRestore = null },
            icon = { Icon(Icons.Rounded.Warning, null, tint = P.danger) },
            title = { Text("گەڕاندنەوەی Backup") },
            text = { Text("هەموو داتای ئێستا دەسڕدرێتەوە و داتای ناو فایلەکە جێگەی دەگرێتەوە. بەردەوام دەبیت؟") },
            confirmButton = { TextButton({ askRestore = null; vm.restore(u, toast) }) { Text("بەڵێ، بیگەڕێنەوە", color = P.danger) } },
            dismissButton = { TextButton({ askRestore = null }) { Text("نەخێر") } },
        )
    }
}

@Composable
private fun ActionRow(icon: ImageVector, title: String, sub: String, c: Color, onClick: () -> Unit) {
    Surface(onClick = onClick, color = Color.Transparent, shape = RoundedCornerShape(14.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBox(icon, c, c.copy(.14f))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, color = P.ink)
                Text(sub, color = P.muted, fontSize = 13.sp)
            }
        }
    }
}
