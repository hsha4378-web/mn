package com.mn.p2paim.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.*
import androidx.core.content.edit
import com.mn.p2paim.device.*

sealed interface Screen {
    data object Home : Screen
    /** [shared] is text that another app sent us. */
    data class Edit(
        val site: Site?, val shared: String? = null,
        /** The place becomes the first end of a new link, or the second end of [second]. */
        val newLink: Boolean = false, val second: SavedLink? = null,
    ) : Screen
    /** [from] is null for the phone's own position. Neither place has to be a saved one. */
    data class Target(val to: Site, val from: Site? = null, val tab: Int = 0) : Screen
    /** Choosing two places, the first of them [first] once it is known. */
    data class Between(val first: Site? = null, val firstIsHere: Boolean = false) : Screen
}

class AppState(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    val store = Store(context)
    val terrain = Terrain(context)
    val buildings = BuildingMap(context)
    val barometer = Barometer(context)
    val location = LocationTracker(context)
    val orientation = OrientationTracker(context)
    var screen by mutableStateOf<Screen>(Screen.Home)

    /** Antenna height where the phone is now. */
    var hereHeight by mutableDoubleStateOf(prefs.getFloat("hereHeight", 6f).toDouble())
        private set

    fun changeHereHeight(v: Double) {
        hereHeight = v
        prefs.edit { putFloat("hereHeight", v.toFloat()) }
    }
}

@Composable
fun App(app: AppState, askPermissions: () -> Unit) = AppTheme {
    BackHandler(app.screen != Screen.Home) { app.screen = Screen.Home }
    when (val s = app.screen) {
        Screen.Home -> HomeScreen(app, askPermissions)
        is Screen.Edit -> key(s) { EditScreen(app, s, askPermissions) }
        is Screen.Between -> key(s) { BetweenScreen(app, s) }
        is Screen.Target -> TargetScreen(app, s, askPermissions)
    }
}
