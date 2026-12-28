package com.mn.ipcamviewer

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.mn.ipcamviewer.data.Camera
import com.mn.ipcamviewer.data.CameraStore
import com.mn.ipcamviewer.ui.MainActivity
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The app is started on a simulated Android (no native video library): Java crashes at start show here. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StartupTest {
    @org.junit.Before
    @Suppress("DEPRECATION", "removal")
    fun catchExit() {
        // an exit of the JVM would hide the reason: show who asked for it
        System.setSecurityManager(object : SecurityManager() {
            override fun checkPermission(perm: java.security.Permission?) {}
            override fun checkExit(status: Int) {
                System.err.println("EXIT CALLED $status")
                Thread.currentThread().stackTrace.take(40).forEach { System.err.println("EXITSTACK $it") }
                throw SecurityException("exit $status")
            }
        })
    }

    @Test fun startsWithoutCameras() {
        Robolectric.buildActivity(MainActivity::class.java).setup().pause().stop().destroy()
    }

    @Test fun startsWithCameras() {
        val c = ApplicationProvider.getApplicationContext<Context>()
        val store = CameraStore.get(c)
        store.upsert(Camera().apply { name = "Gate"; host = "192.168.1.64"; port = 554; username = "admin"; password = "x"; url = "rtsp://192.168.1.64:554/Streaming/Channels/101" })
        store.upsert(Camera().apply { name = "Yard"; host = "192.168.1.65"; brand = "xmeye"; url = "rtsp://192.168.1.65:554/user=admin&password=x&channel=1&stream=0.sdp?" })
        Robolectric.buildActivity(MainActivity::class.java).setup().pause().stop().destroy()
    }

    @Test fun opensCameraFullScreen() {
        val c = ApplicationProvider.getApplicationContext<Context>()
        val cam = Camera().apply { name = "Gate"; host = "192.168.1.64"; port = 554; username = "admin"; password = "x"; url = "rtsp://192.168.1.64:554/Streaming/Channels/101"; subUrl = "rtsp://192.168.1.64:554/Streaming/Channels/102" }
        CameraStore.get(c).upsert(cam)
        val i = android.content.Intent(c, com.mn.ipcamviewer.ui.PlayerActivity::class.java).putExtra(com.mn.ipcamviewer.ui.PlayerActivity.EXTRA_ID, cam.id)
        Robolectric.buildActivity(com.mn.ipcamviewer.ui.PlayerActivity::class.java, i).setup().pause().stop().destroy()
    }

    @Test fun opensEditScreens() {
        Robolectric.buildActivity(com.mn.ipcamviewer.ui.EditCameraActivity::class.java).setup().pause().stop().destroy()
        Robolectric.buildActivity(com.mn.ipcamviewer.ui.AutoSetupActivity::class.java).setup().pause().stop().destroy()
    }
}
