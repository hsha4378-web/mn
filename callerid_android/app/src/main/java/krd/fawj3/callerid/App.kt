package krd.fawj3.callerid

import android.app.Application
import android.content.Context
import android.content.SharedPreferences

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Thread { ContactRepo.ensureLoaded(this) }.start()
    }
}

class Prefs(ctx: Context) {
    private val p: SharedPreferences = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)
    var incoming: Boolean
        get() = p.getBoolean("incoming", true); set(v) = p.edit().putBoolean("incoming", v).apply()
    var outgoing: Boolean
        get() = p.getBoolean("outgoing", true); set(v) = p.edit().putBoolean("outgoing", v).apply()
    /** 0 = stay until the call ends / closed by hand */
    var autoCloseSec: Int
        get() = p.getInt("autoClose", 20); set(v) = p.edit().putInt("autoClose", v).apply()
    /** 0 top, 1 centre, 2 bottom */
    var position: Int
        get() = p.getInt("position", 0); set(v) = p.edit().putInt("position", v).apply()
    /** «بمێنێتەوە لە کاتی قسەکردن»: keep the banner after an incoming call is answered */
    var stayWhileTalking: Boolean
        get() = p.getBoolean("stayTalking", false); set(v) = p.edit().putBoolean("stayTalking", v).apply()
    var firstRunDone: Boolean
        get() = p.getBoolean("firstRun", false); set(v) = p.edit().putBoolean("firstRun", v).apply()
    var dataVersion: Int
        get() = p.getInt("dataVersion", 1); set(v) = p.edit().putInt("dataVersion", v).apply()
    fun getStr(k: String) = p.getString(k, "") ?: ""
    fun putStr(k: String, v: String) = p.edit().putString(k, v).apply()
    var lastCallState: String
        get() = p.getString("lastState", "IDLE")!!; set(v) = p.edit().putString("lastState", v).commit().let { }
}
