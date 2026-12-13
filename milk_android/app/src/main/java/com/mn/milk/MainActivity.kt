package com.mn.milk

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mn.milk.ui.*
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MilkTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { App() }
            }
        }
    }
}

@Composable
fun App(vm: MilkVm = viewModel()) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }

    AnimatedContent(editing, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "screen") { ed ->
        if (ed != null) {
            EntryScreen(vm, LocalDate.parse(ed)) { editing = null }
        } else {
            Scaffold(
                containerColor = Bg,
                bottomBar = {
                    NavigationBar(containerColor = Color.White) {
                        listOf(
                            Triple("سەرەکی", Icons.Rounded.Home, 0),
                            Triple("ڕاپۆرت", Icons.Rounded.BarChart, 1),
                            Triple("مانگاکان", Icons.Rounded.Pets, 2),
                        ).forEach { (label, icon, i) ->
                            NavigationBarItem(
                                selected = tab == i, onClick = { tab = i },
                                icon = { Icon(icon, null) }, label = { Text(label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = Teal, selectedTextColor = Teal, indicatorColor = TealSoft,
                                ),
                            )
                        }
                    }
                },
            ) { pad ->
                when (tab) {
                    0 -> HomeScreen(vm, pad) { editing = it.toString() }
                    1 -> ReportScreen(vm, pad)
                    else -> CowsScreen(vm, pad)
                }
            }
        }
    }
}
