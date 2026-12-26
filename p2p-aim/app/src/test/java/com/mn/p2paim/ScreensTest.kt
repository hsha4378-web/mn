package com.mn.p2paim

import android.Manifest
import android.app.Application
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import com.mn.p2paim.core.*
import com.mn.p2paim.device.OrientationTracker
import com.mn.p2paim.device.SavedLink
import com.mn.p2paim.device.Site
import com.mn.p2paim.device.Store
import com.mn.p2paim.ui.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.cos
import kotlin.math.sin

/** Set P2P_SHOTS to a folder to keep a picture of each screen. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class ScreensTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private lateinit var app: AppState
    private val here = LatLon(35.5613, 45.4304)
    private val there = Site(name = "تاوەری گۆیژە", pos = LatLon(35.6000, 45.4800), height = 10.0)

    @Before fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(context).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        val sensors = shadowOf(context.getSystemService(android.hardware.SensorManager::class.java))
        for (t in listOf(android.hardware.Sensor.TYPE_ROTATION_VECTOR, android.hardware.Sensor.TYPE_GAME_ROTATION_VECTOR))
            sensors.addSensor(org.robolectric.shadows.ShadowSensor.newInstance(t))
        app = AppState(context)
        app.store.save(there)
        app.store.save(Site(name = "مالی کاوە", pos = LatLon(35.5700, 45.4100)))
        app.location.start()
        app.location.fix = Averager.Fix(here, 4.0, 850.0, 40)
    }

    /** Upright phone whose camera looks at [az], level. */
    private fun upright(az: Double): Pose {
        val a = Math.toRadians(az)
        return Pose(floatArrayOf(cos(a).toFloat(), 0f, -sin(a).toFloat(), -sin(a).toFloat(), 0f, -cos(a).toFloat(), 0f, 1f, 0f), 0.0)
    }

    private fun show() = rule.setContent { App(app) {} }

    private fun shot(name: String) {
        val dir = System.getenv("P2P_SHOTS") ?: return
        rule.waitForIdle()
        val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog()?.takeIf { it.isShowing }
        val v = (dialog?.window ?: rule.activity.window).decorView
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { v.draw(android.graphics.Canvas(b)) }
        File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun home() {
        show()
        rule.onNodeWithText("تاوەری گۆیژە").assertIsDisplayed()
        shot("home")
    }

    @Test fun emptyHome() {
        app.store.sites.toList().forEach { app.store.delete(it.id) }
        show()
        rule.onNodeWithText("چۆن کار دەکات؟").assertIsDisplayed()
        shot("empty")
    }

    @Test fun sharedLinkFillsTheForm() {
        app.screen = Screen.Edit(null, "تاوەری نوێ\nhttps://maps.google.com/?q=35.600000,45.480000")
        show()
        rule.onNodeWithText("تاوەری نوێ").assertIsDisplayed()
        shot("edit")
        rule.onNodeWithText("هەڵگرتن").performClick()
        rule.waitForIdle()
        val saved = app.store.sites.first()
        assert(saved.name == "تاوەری نوێ" && saved.pos == LatLon(35.6, 45.48)) { saved }
    }

    @Test fun aim() {
        app.screen = Screen.Target(there)
        val az = Geo.look(here, 0.0, there.pos, 0.0).azimuth
        app.orientation.pose = upright(az - 60)
        show()
        rule.onNodeWithText("بۆ ڕاست").assertIsDisplayed()
        shot("aim_away")
        app.orientation.pose = upright(az + 8)
        rule.waitForIdle()
        rule.onNodeWithText("بۆ چەپ").assertIsDisplayed()
        shot("aim_near")
        app.orientation.pose = upright(az)
        app.orientation.calibration = OrientationTracker.Calibration("خۆر", 0.0, android.os.SystemClock.elapsedRealtime())
        rule.waitForIdle()
        rule.onAllNodesWithText("ڕێکە").onFirst().assertIsDisplayed()
        shot("aim_hit")
        app.orientation.pose = upright(az - 7)
        rule.onNodeWithText("لەسەر ئەنتێنا").performClick()
        shot("dish")
        rule.onNodeWithText("ڕاستکردنەوە").performClick()
        rule.onNodeWithText("ڕاستکردنەوەی ئاراستە").assertIsDisplayed()
        shot("calibrate")
    }

    /** Needs the internet, so it only runs when pictures are asked for. */
    @Test fun mapAndProfile() {
        org.junit.Assume.assumeTrue(System.getenv("P2P_SHOTS") != null)
        org.osmdroid.config.Configuration.getInstance().apply {
            userAgentValue = "com.mn.p2paim"
            osmdroidBasePath = File(rule.activity.filesDir, "map"); osmdroidTileCache = File(rule.activity.filesDir, "map/tiles")
        }
        app.screen = Screen.Target(there)
        show()
        rule.onNodeWithText("بەربەست").performClick()
        rule.waitUntil(40_000) { rule.onAllNodesWithText("GHz", substring = true).fetchSemanticsNodes().isNotEmpty() }
        shot("profile")
        rule.onNodeWithText("نەخشە").performClick()
        // Here the map is only drawn, and its pictures only asked for, when a picture of it is taken.
        repeat(3) { shot("map"); Thread.sleep(2500) }
        shot("map")
        rule.onNodeWithText("کامێرا").performClick()
        rule.onNodeWithText("بەرەو سەرەوە", substring = true).assertIsDisplayed() // the target is 400 m higher
    }

    @Test fun choosingTwoPlaces() {
        show()
        rule.onNodeWithText("لە نێوان دوو پۆینت").performClick()
        rule.onNodeWithText("پۆینتی یەکەم").assertIsDisplayed()
        shot("between")
        rule.onNodeWithText("مالی کاوە").performClick()
        rule.onNodeWithText("تاوەری گۆیژە").performClick()
        rule.waitForIdle()
        val t = app.screen as Screen.Target
        assert(t.from?.name == "مالی کاوە" && t.to.id == there.id && t.tab == 2) { t }
    }

    /** Needs the internet: a line through the city, with a tall building entered by hand. */
    @Test fun cityWithBuildings() {
        org.junit.Assume.assumeTrue(System.getenv("P2P_SHOTS") != null)
        val a = Site(name = "پۆینتی یەکەم", pos = LatLon(35.5613, 45.4004), height = 15.0)
        val b = Site(name = "پۆینتی دووەم", pos = LatLon(35.5613, 45.4404), height = 15.0)
        app.screen = Screen.Target(b, a, 2)
        show()
        rule.waitUntil(40_000) { rule.onAllNodesWithText("GHz", substring = true).fetchSemanticsNodes().isNotEmpty() }
        rule.waitUntil(40_000) { rule.onAllNodesWithText("دەپشکنرێن", substring = true).fetchSemanticsNodes().isEmpty() }
        rule.onAllNodesWithText("نەپشکنران", substring = true).assertCountEquals(0)
        rule.onNodeWithText("بەرزی لە ئاستی دەریاوە").assertExists()
        shot("city")
        app.store.setBuilding(null, LatLon(35.5613, 45.4250), 60.0)
        rule.waitForIdle()
        rule.onNodeWithText("✕ باڵەخانەیەک لە نێوانیاندایە").assertExists()
        shot("city_tower")
        rule.onNodeWithText("نەخشە").performClick()
        repeat(3) { shot("city_map"); Thread.sleep(2500) }
    }

    /** One person: first end, walk to the second, and come back to the first months later. */
    @Test fun aloneFromEndToEnd() {
        show()
        rule.onNodeWithText("+ لینکێکی نوێ").performClick()
        rule.waitForIdle()
        app.location.fix = Averager.Fix(here, 4.0, 835.0, 70)
        rule.onNodeWithText("هەڵگرتن").performClick()
        rule.waitForIdle()
        shot("link_pending")
        // The app is closed on the way.
        val context = ApplicationProvider.getApplicationContext<Application>()
        assert(Store(context).links.single().b == null)

        rule.onNodeWithText("پۆینتی دووەم، لێرە دابگرە", substring = true).performClick()
        rule.waitForIdle()
        rule.onNodeWithText("هەڵگرتن").assertIsNotEnabled() // still at the first end
        val far = LatLon(35.5900, 45.4500)
        app.location.fix = Averager.Fix(far, 4.0, 900.0, 70)
        rule.waitForIdle()
        shot("link_second")
        rule.onNodeWithText("هەڵگرتن").performClick()
        rule.waitForIdle()
        val t = app.screen as Screen.Target
        assert(t.to.pos == here && t.from?.pos == far) { t }

        val later = Store(context)
        val link = later.links.single()
        val a = later.site(link.a)!!
        val b = later.site(link.b!!)!!
        assert(a.pos == here && b.pos == far)
        assert(endNear(LatLon(35.5614, 45.4305), a, b) == a)
        assert(endNear(LatLon(35.5901, 45.4501), a, b) == b)
        assert(endNear(LatLon(35.5750, 45.4400), a, b) == null)

        app.screen = Screen.Home
        app.location.fix = Averager.Fix(here, 5.0, 835.0, 10)
        rule.waitForIdle()
        shot("link_home")
        rule.onNodeWithText("تۆ لای «پۆینتی یەکەم»یت", substring = true).performClick()
        rule.waitForIdle()
        val back = app.screen as Screen.Target
        assert(back.to.pos == far && back.from?.pos == here) { back }
    }

    @Test fun backupFile() {
        app.store.saveLink(SavedLink(a = there.id, b = app.store.sites.first { it.id != there.id }.id, note = "کەناڵ 149"))
        app.store.setBuilding(null, here, 30.0)
        val file = app.store.export()
        val before = Triple(app.store.sites.toSet(), app.store.links.toList(), app.store.buildings.toList())
        app.store.import(file)
        assert(app.store.sites.size == 2 && app.store.links.size == 1) { "nothing doubled" }
        app.store.sites.toList().forEach { app.store.delete(it.id) }
        assert(app.store.links.isEmpty())
        assert(runCatching { app.store.import("{}") }.isFailure)
        assert(app.store.import(file) == 2)
        assert(before == Triple(app.store.sites.toSet(), app.store.links.toList(), app.store.buildings.toList()))
    }
}
