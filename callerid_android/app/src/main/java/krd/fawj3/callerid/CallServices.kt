package krd.fawj3.callerid

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.telecom.Call
import android.telecom.CallRedirectionService
import android.telecom.CallScreeningService
import android.telecom.PhoneAccountHandle
import android.telephony.TelephonyManager
import android.annotation.TargetApi

/** Holds ROLE_CALL_SCREENING: gets the caller's number reliably. Never blocks anything. */
class ScreeningService : CallScreeningService() {
    override fun onScreenCall(details: Call.Details) {
        val number = details.handle?.schemeSpecificPart
        val outgoing = Build.VERSION.SDK_INT >= 29 && details.callDirection == Call.Details.DIRECTION_OUTGOING
        try {
            respondToCall(details, CallResponse.Builder().build()) // allow the call, unchanged
        } catch (_: Exception) { }
        CallEvents.onCall(this, number, if (outgoing) Ui.DIR_OUT else Ui.DIR_IN)
    }
}

/** Holds ROLE_CALL_REDIRECTION: gets the dialed number, always places the call unchanged. */
@TargetApi(29)
class RedirectionService : CallRedirectionService() {
    override fun onPlaceCall(handle: Uri, initialPhoneAccount: PhoneAccountHandle, allowInteractiveResponse: Boolean) {
        placeCallUnmodified()
        CallEvents.onCall(this, handle.schemeSpecificPart, Ui.DIR_OUT)
    }
}

/** Fallback for both directions, and closes the card when the call ends. */
class PhoneStateReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val prefs = Prefs(ctx)
        @Suppress("DEPRECATION")
        when (intent.action) {
            Intent.ACTION_NEW_OUTGOING_CALL ->
                CallEvents.onCall(ctx, intent.getStringExtra(Intent.EXTRA_PHONE_NUMBER), Ui.DIR_OUT)

            TelephonyManager.ACTION_PHONE_STATE_CHANGED -> {
                val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
                val number = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER) // needs READ_CALL_LOG
                val last = prefs.lastCallState
                when (state) {
                    TelephonyManager.EXTRA_STATE_RINGING -> {
                        prefs.lastCallState = "RINGING"
                        if (!number.isNullOrBlank()) CallEvents.onCall(ctx, number, Ui.DIR_IN)
                    }
                    TelephonyManager.EXTRA_STATE_OFFHOOK -> {
                        prefs.lastCallState = "OFFHOOK"
                        // IDLE -> OFFHOOK without ringing = we are dialing
                        if (last == "IDLE" && !number.isNullOrBlank()) CallEvents.onCall(ctx, number, Ui.DIR_OUT)
                        // RINGING -> OFFHOOK = the incoming call was answered: slide the banner away
                        if (last == "RINGING" && !prefs.stayWhileTalking) CallEvents.onCallAnswered(ctx)
                    }
                    TelephonyManager.EXTRA_STATE_IDLE -> {
                        prefs.lastCallState = "IDLE"
                        CallEvents.onCallEnded(ctx)
                    }
                }
            }
        }
    }
}
