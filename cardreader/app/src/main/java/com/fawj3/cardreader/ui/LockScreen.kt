package com.fawj3.cardreader.ui

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.fawj3.cardreader.R
import com.fawj3.cardreader.data.Settings

@Composable
fun LockScreen(settings: Settings, activity: androidx.activity.ComponentActivity, onUnlock: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    val title = stringResource(R.string.unlock)
    val canBio = remember { BiometricManager.from(activity).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS && activity is FragmentActivity }
    Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(Icons.Default.Lock, null, tint = C.accent, modifier = Modifier.size(56.dp))
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(pin, { pin = it.filter { c -> c.isDigit() }.take(8); wrong = false }, label = { Text(stringResource(R.string.enter_pin)) },
            singleLine = true, visualTransformation = PasswordVisualTransformation(), isError = wrong,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
        if (wrong) Text(stringResource(R.string.wrong_pin), color = C.err)
        Spacer(Modifier.height(12.dp))
        Button(onClick = { if (settings.checkPin(pin)) onUnlock() else wrong = true }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.unlock)) }
        if (canBio) {
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = {
                val fa = activity as FragmentActivity
                BiometricPrompt(fa, ContextCompat.getMainExecutor(fa), object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onUnlock()
                }).authenticate(BiometricPrompt.PromptInfo.Builder().setTitle(title).setNegativeButtonText("PIN")
                    .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK).build())
            }, Modifier.fillMaxWidth()) { Icon(Icons.Default.Fingerprint, null); Text(stringResource(R.string.use_biometric)) }
        }
    }
}
