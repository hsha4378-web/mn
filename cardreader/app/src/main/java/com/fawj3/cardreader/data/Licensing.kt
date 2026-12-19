package com.fawj3.cardreader.data

import android.annotation.SuppressLint
import android.content.Context
import android.provider.Settings.Secure
import com.fawj3.cardreader.R
import com.fawj3.cardreader.core.License
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Activation state on this device (v3). Only verification: no private key anywhere in the app. */
class Licensing(private val ctx: Context, private val settings: Settings) {
    @SuppressLint("HardwareIds")
    val deviceCode: String = License.deviceCode(Secure.getString(ctx.contentResolver, Secure.ANDROID_ID) ?: "")

    private val _status = MutableStateFlow(compute())
    val status: StateFlow<License.Status> = _status

    private fun compute(): License.Status {
        val now = System.currentTimeMillis()
        val st = License.status(settings.licenseEnd, now, settings.lastSeen)
        settings.touchClock(now)   // after the check: a rolled-back clock never lowers lastSeen (max)
        return st
    }

    /** Call on start/resume, hourly, and before any new work. */
    fun refresh(): License.Status = compute().also { _status.value = it }

    /** New PDF/photo/camera scan, re-OCR and Gemini calls are allowed only while active. */
    fun canWork(): Boolean = refresh().canWork

    /** Returns null on success, else the Kurdish error message. */
    fun activate(text: String): String? {
        val now = System.currentTimeMillis()
        val (code, err) = License.check(text, deviceCode, now, settings.lastSeen, settings.usedCodes)
        if (err != null || code == null) return message(err ?: License.Error.INVALID)
        settings.usedCodes = settings.usedCodes + code.hash
        settings.licenseEnd = License.combine(settings.licenseEnd, code)
        refresh()
        return null
    }

    fun message(e: License.Error): String = ctx.getString(when (e) {
        License.Error.INVALID -> R.string.lic_err_invalid
        License.Error.OTHER_DEVICE -> R.string.lic_err_device
        License.Error.EXPIRED -> R.string.lic_err_expired
        License.Error.NOT_YET -> R.string.lic_err_not_yet
        License.Error.USED -> R.string.lic_err_used
        License.Error.CLOCK -> R.string.lic_clock
    })
}

/** Thrown when new work is attempted without an active code. */
class LicenseExpired : IllegalStateException("license")
