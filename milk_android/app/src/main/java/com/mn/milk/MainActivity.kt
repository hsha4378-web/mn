package com.mn.milk

import android.graphics.Color as AColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mn.milk.data.ThemeMode
import com.mn.milk.ui.*
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: MilkVm = viewModel()
            val dark = when (vm.theme) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            LaunchedEffect(dark) {
                val bars = if (dark) SystemBarStyle.dark(AColor.TRANSPARENT)
                else SystemBarStyle.light(AColor.TRANSPARENT, AColor.TRANSPARENT)
                enableEdgeToEdge(bars, bars)
            }
            MilkTheme(dark) {
                val sys = PaddingValues(
                    top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding(),
                    bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
                )
                CompositionLocalProvider(
                    LocalLayoutDirection provides LayoutDirection.Rtl,
                    LocalSystemInsets provides sys,
                ) { App(vm) }
            }
        }
    }
}

private sealed interface Overlay
private data class EditDay(val date: String) : Overlay
private data class CowPage(val id: Long) : Overlay
private data class StockPage(val id: Long) : Overlay
private data object SettingsPage : Overlay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsHost(vm: MilkVm, close: () -> Unit) {
    androidx.activity.compose.BackHandler(onBack = close)
    Scaffold(
        containerColor = P.bg,
        topBar = {
            TopAppBar(
                title = { Text("ڕێکخستن") },
                navigationIcon = { IconButton(close) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "گەڕانەوە") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = P.bg, titleContentColor = P.ink, navigationIconContentColor = P.ink),
            )
        },
    ) { pad -> SettingsScreen(vm, pad) }
}

@Composable
fun App(vm: MilkVm) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    // overlay saved as text so it survives rotation: "d:2026-12-13" or "c:4"
    var overlayKey by rememberSaveable { mutableStateOf<String?>(null) }
    val overlay: Overlay? = overlayKey?.let {
        when {
            it.startsWith("d:") -> EditDay(it.drop(2))
            it.startsWith("c:") -> it.drop(2).toLongOrNull()?.let(::CowPage)
            it.startsWith("k:") -> it.drop(2).toLongOrNull()?.let(::StockPage)
            it == "s" -> SettingsPage
            else -> null
        }
    }

    AnimatedContent(overlay, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "screen") { ov ->
        when (ov) {
            is EditDay -> EntryScreen(vm, LocalDate.parse(ov.date)) { overlayKey = null }
            is CowPage -> CowDetailScreen(vm, ov.id) { overlayKey = null }
            is StockPage -> StockDetailScreen(vm, ov.id) { overlayKey = null }
            SettingsPage -> SettingsHost(vm) { overlayKey = null }
            null -> Scaffold(
                containerColor = P.bg,
                bottomBar = {
                    NavigationBar(containerColor = P.card) {
                        listOf(
                            Triple("سەرەکی", Icons.Rounded.Home, 0),
                            Triple("ڕاپۆرت", Icons.Rounded.BarChart, 1),
                            Triple("مانگاکان", Icons.Rounded.Pets, 2),
                            Triple("کۆگا", Icons.Rounded.Inventory2, 3),
                            Triple("دارایی", Icons.Rounded.Payments, 4),
                        ).forEach { (label, icon, i) ->
                            NavigationBarItem(
                                selected = tab == i, onClick = { tab = i },
                                icon = { Icon(icon, null) }, label = { Text(label, maxLines = 1) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = P.teal, selectedTextColor = P.teal, indicatorColor = P.tealSoft,
                                    unselectedIconColor = P.muted, unselectedTextColor = P.muted,
                                ),
                            )
                        }
                    }
                },
            ) { pad ->
                val openCow: (Long) -> Unit = { overlayKey = "c:$it" }
                when (tab) {
                    0 -> HomeScreen(vm, pad, { overlayKey = "d:$it" }, openCow, { overlayKey = "s" }) { tab = 3 }
                    1 -> ReportScreen(vm, pad)
                    2 -> CowsScreen(vm, pad, openCow)
                    3 -> StockScreen(vm, pad) { overlayKey = "k:$it" }
                    else -> FinanceScreen(vm, pad)
                }
            }
        }
    }
}
