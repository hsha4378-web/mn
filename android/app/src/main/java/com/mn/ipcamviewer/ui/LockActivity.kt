package com.mn.ipcamviewer.ui

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.addCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.mn.ipcamviewer.R
import com.mn.ipcamviewer.security.AppLock
import com.mn.ipcamviewer.security.PinRules

/** Asks for the app's PIN (or a fingerprint) before the cameras are shown. */
class LockActivity : AppCompatActivity() {
    private lateinit var pin: EditText
    private lateinit var message: TextView
    private val main = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppLock.lockShowing = true
        val d = resources.displayMetrics.density
        val pad = (24 * d).toInt()
        val title = TextView(this).apply {
            setText(R.string.lock_title)
            textSize = 22f
            gravity = Gravity.CENTER
        }
        pin = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            filters = arrayOf(InputFilter.LengthFilter(PinRules.MAX))
            gravity = Gravity.CENTER
            textSize = 28f
            imeOptions = EditorInfo.IME_ACTION_DONE
            setOnEditorActionListener { _, _, _ -> tryPin(); true }
        }
        message = TextView(this).apply { gravity = Gravity.CENTER; setPadding(0, pad / 2, 0, pad / 2) }
        val unlock = MaterialButton(this).apply { setText(R.string.unlock); setOnClickListener { tryPin() } }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(pad * 2, pad, pad * 2, pad)
            addView(title)
            addView(pin, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = pad })
            addView(message)
            addView(unlock, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        if (canUseFingerprint()) {
            box.addView(MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                setText(R.string.use_fingerprint)
                setOnClickListener { askFingerprint() }
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        setContentView(box)
        // Back leaves the app without unlocking it
        onBackPressedDispatcher.addCallback(this) { moveTaskToBack(true) }
        showWait()
        if (savedInstanceState == null && canUseFingerprint()) askFingerprint()
    }

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        AppLock.lockShowing = false
        super.onDestroy()
    }

    private fun canUseFingerprint() = AppLock.useFingerprint(this) &&
        BiometricManager.from(this).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS

    private fun askFingerprint() {
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = done()
        })
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle(getString(R.string.lock_title))
                .setNegativeButtonText(getString(R.string.use_pin))
                .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
                .build(),
        )
    }

    private fun tryPin() {
        if (AppLock.waitLeft(this) > 0) { showWait(); return }
        if (AppLock.check(this, pin.text.toString())) done()
        else {
            pin.setText("")
            message.setText(R.string.wrong_pin)
            showWait()
        }
    }

    /** after many wrong tries: count down until the next try */
    private fun showWait() {
        val left = AppLock.waitLeft(this)
        if (left <= 0) return
        message.text = getString(R.string.pin_wait, left)
        pin.isEnabled = false
        main.removeCallbacksAndMessages(null)
        main.postDelayed({
            if (AppLock.waitLeft(this) > 0) showWait() else { pin.isEnabled = true; message.text = "" }
        }, 1000)
    }

    private fun done() {
        AppLock.unlocked = true
        finish()
        overridePendingTransition(0, 0)
    }
}
