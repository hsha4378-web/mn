package com.mn.kurdcast.tv

import android.content.ContentProvider
import android.content.ContentValues
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import com.mn.kurdcast.common.Diag
import org.json.JSONObject

/**
 * The accessibility service lives in its own small process (":acc"), away from the players and the
 * browser: when those crash or the box kills the heavy main process, Android would otherwise turn
 * the service off. The main process reaches it through this provider's call().
 */
class AccProvider : ContentProvider() {
    override fun onCreate() = true
    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val s = KcAccessibilityService.instance
        val ok = try {
            when (method) {
                "ping" -> s != null
                "global" -> s?.global(extras?.getInt("a") ?: 0) == true
                "key" -> s?.key(arg.orEmpty()) == true
                "text" -> s?.typeText(arg.orEmpty(), extras?.getBoolean("enter") == true) == true
                "mouse" -> s?.mouse(JSONObject(arg ?: "{}")) == true
                else -> false
            }
        } catch (e: Exception) { false }
        return Bundle().apply { putBoolean("ok", ok) }
    }
    override fun query(u: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? = null
    override fun getType(u: Uri): String? = null
    override fun insert(u: Uri, v: ContentValues?): Uri? = null
    override fun delete(u: Uri, s: String?, a: Array<out String>?) = 0
    override fun update(u: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = 0
}

/** The main process's handle on the service: null when it is off. */
class AccBridge private constructor(private val ctx: Context) {
    private fun call(m: String, arg: String? = null, extras: Bundle? = null): Boolean = try {
        ctx.contentResolver.call(uri(ctx), m, arg, extras)?.getBoolean("ok") == true
    } catch (e: Exception) { false }

    fun global(action: Int) = call("global", null, Bundle().apply { putInt("a", action) })
    fun key(k: String) = call("key", k)
    fun typeText(t: String, enter: Boolean) = call("text", t, Bundle().apply { putBoolean("enter", enter) })
    fun mouse(cmd: JSONObject) = call("mouse", cmd.toString())

    companion object {
        private fun uri(ctx: Context) = Uri.parse("content://" + ctx.packageName + ".acc")

        /** The service, if it is on and connected. */
        fun get(ctx: Context): AccBridge? {
            if (!enabledInSettings(ctx)) return null
            val b = AccBridge(ctx.applicationContext)
            return if (b.call("ping")) b else null
        }

        fun component(ctx: Context) = ComponentName(ctx, KcAccessibilityService::class.java)

        fun enabledInSettings(ctx: Context): Boolean {
            val list = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
            val me = component(ctx)
            return list.split(':').any { ComponentName.unflattenFromString(it.trim()) == me }
        }

        /** Granted once from a computer: adb shell pm grant <package> android.permission.WRITE_SECURE_SETTINGS */
        fun canRepair(ctx: Context) =
            ctx.checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS") == PackageManager.PERMISSION_GRANTED

        /** Turn the service back on (only with WRITE_SECURE_SETTINGS). */
        fun repair(ctx: Context): Boolean {
            if (!canRepair(ctx) || enabledInSettings(ctx)) return false
            return try {
                val cr = ctx.contentResolver
                val cur = Settings.Secure.getString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
                val me = component(ctx).flattenToString()
                val list = cur.split(':').filter { it.isNotBlank() } + me
                Settings.Secure.putString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, TextUtils.join(":", list))
                Settings.Secure.putInt(cr, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
                Diag.log("acc", "turned back on")
                true
            } catch (e: Exception) { Diag.log("acc", "repair failed: $e"); false }
        }
    }
}
