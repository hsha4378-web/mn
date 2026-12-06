package com.mn.notes.ui

import android.os.Bundle
import android.os.CountDownTimer
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import com.mn.notes.App
import com.mn.notes.R
import com.mn.notes.data.Prefs
import com.mn.notes.databinding.ActivityLockBinding

/**
 * MODE_UNLOCK: the app lock shown when the app is opened.
 * MODE_VERIFY: asks for the PIN before something private (result OK on success).
 * MODE_SET: choose a new PIN (result OK when saved).
 */
class LockActivity : AppCompatActivity() {
    companion object {
        const val EXTRA_MODE = "mode"
        const val MODE_UNLOCK = 0
        const val MODE_VERIFY = 1
        const val MODE_SET = 2
        private var failures = 0
        private var blockedUntil = 0L
    }

    private lateinit var b: ActivityLockBinding
    private var mode = MODE_UNLOCK
    private var firstPin: String? = null
    private var timer: CountDownTimer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityLockBinding.inflate(layoutInflater)
        setContentView(b.root)
        edgeToEdge(b.root)
        mode = intent.getIntExtra(EXTRA_MODE, MODE_UNLOCK)

        if (mode == MODE_SET) {
            b.prompt.setText(R.string.new_pin)
            b.warning.visibility = View.VISIBLE
        }
        b.ok.setOnClickListener { submit() }
        b.pin.setOnEditorActionListener { _, a, _ -> if (a == EditorInfo.IME_ACTION_DONE) { submit(); true } else false }

        val canBio = mode != MODE_SET && Prefs.biometric && BiometricManager.from(this)
            .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS
        if (canBio) {
            b.bio.visibility = View.VISIBLE
            b.bio.setOnClickListener { biometric() }
            if (savedInstanceState == null) b.root.post { biometric() }
        }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (mode == MODE_UNLOCK) finishAffinity() else { setResult(RESULT_CANCELED); finish() }
            }
        })
        b.pin.requestFocus()
    }

    override fun onResume() {
        super.onResume()
        // another lock screen already unlocked the app
        if (mode == MODE_UNLOCK && (!App.instance.locked || !Prefs.hasPin)) finish()
        updateBlocked()
    }

    override fun onDestroy() {
        timer?.cancel()
        super.onDestroy()
    }

    private fun submit() {
        val pin = b.pin.text.toString()
        if (mode == MODE_SET) {
            if (pin.length < 4) { b.error.setText(R.string.pin_short); return }
            val first = firstPin
            if (first == null) {
                firstPin = pin; b.pin.setText(""); b.error.text = ""
                b.prompt.setText(R.string.confirm_pin)
            } else if (first == pin) {
                Prefs.setPin(pin)
                App.instance.locked = false
                toast(R.string.pin_set_done)
                setResult(RESULT_OK); finish()
            } else {
                firstPin = null; b.pin.setText("")
                b.prompt.setText(R.string.new_pin)
                b.error.setText(R.string.pin_mismatch)
            }
            return
        }
        if (System.currentTimeMillis() < blockedUntil) return
        if (Prefs.checkPin(pin)) success()
        else {
            failures++
            b.pin.setText("")
            b.error.setText(R.string.wrong_pin)
            if (failures >= 5) {
                failures = 0
                blockedUntil = System.currentTimeMillis() + 30_000
                updateBlocked()
            }
        }
    }

    private fun updateBlocked() {
        val left = blockedUntil - System.currentTimeMillis()
        if (left <= 0) { b.ok.isEnabled = true; b.pin.isEnabled = true; return }
        b.ok.isEnabled = false; b.pin.isEnabled = false
        timer?.cancel()
        timer = object : CountDownTimer(left, 1000) {
            override fun onTick(ms: Long) { b.error.text = getString(R.string.too_many, (ms / 1000 + 1).toInt()) }
            override fun onFinish() { b.error.text = ""; b.ok.isEnabled = true; b.pin.isEnabled = true }
        }.start()
    }

    private fun success() {
        failures = 0
        if (mode == MODE_UNLOCK) App.instance.locked = false
        setResult(RESULT_OK)
        finish()
    }

    private fun biometric() {
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { success() }
            })
        prompt.authenticate(BiometricPrompt.PromptInfo.Builder()
            .setTitle(getString(R.string.biometric_title))
            .setNegativeButtonText(getString(R.string.use_pin))
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
            .build())
    }
}
