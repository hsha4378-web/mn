package com.mn.kurdcast

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.mn.kurdcast.phone.RemoteActivity
import com.mn.kurdcast.tv.TvHomeActivity

/** Opens the TV screen on a TV box and the remote on a phone (the user can switch later). */
class LaunchActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = Prefs(this)
        val role = prefs.role ?: (if (App.isTv(this)) ROLE_TV else ROLE_PHONE).also { prefs.role = it }
        startActivity(Intent(this, if (role == ROLE_TV) TvHomeActivity::class.java else RemoteActivity::class.java).putExtra("launch", true))
        finish()
    }

    companion object {
        const val ROLE_TV = "tv"
        const val ROLE_PHONE = "phone"
    }
}
