package com.pdfallrounder.app.presentation.ui.auth

import android.app.Activity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.pdfallrounder.app.R
import com.pdfallrounder.app.presentation.security.AuthManager
import com.pdfallrounder.app.presentation.security.EncryptedPinManager

/** Represents the current mode of the lock screen. */
enum class LockScreenMode {
    AUTHENTICATE,   // Verifying user identity (app unlock)
    SETUP_NEW,      // Setting up PIN for the first time
    SETUP_CONFIRM,  // Confirming PIN during setup
    CHANGE_PIN       // Changing existing PIN (verify old → enter new)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LockScreen(
    onUnlocked: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity

    var mode by remember {
        mutableStateOf(
            if (EncryptedPinManager.isPinSet(context)) LockScreenMode.AUTHENTICATE
            else LockScreenMode.SETUP_NEW
        )
    }
    var pinInput by rememberSaveable { mutableStateOf("") }
    var confirmInput by rememberSaveable { mutableStateOf("") }
    var tempPin by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var attempts by rememberSaveable { mutableIntStateOf(0) }

    val focusRequester = remember { FocusRequester() }
    val shakeOffset = remember { Animatable(0f) }

    // Shake animation on error
    LaunchedEffect(error) {
        if (error != null) {
            shakeOffset.animateTo(
                targetValue = 0f,
                animationSpec = keyframes {
                    durationMillis = 500
                    0f at 0
                    (-12f) at 50
                    (12f) at 100
                    (-10f) at 150
                    (10f) at 200
                    (-6f) at 250
                    (6f) at 300
                    (-3f) at 350
                    (3f) at 400
                    0f at 500
                }
            )
            // Auto-clear error after animation
            error = null
        }
    }

    // Auto-focus PIN input
    LaunchedEffect(mode) {
        pinInput = ""
        confirmInput = ""
        focusRequester.requestFocus()
    }

    val biometricAvailable = remember {
        val manager = BiometricManager.from(context)
        manager.canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        ) == BiometricManager.BIOMETRIC_SUCCESS
    }

    // Attempt biometric auth on first display if available
    LaunchedEffect(Unit) {
        if (mode == LockScreenMode.AUTHENTICATE && biometricAvailable && activity != null) {
            showBiometricPrompt(activity) {
                AuthManager.unlock()
                onUnlocked()
            }
        }
    }

    Scaffold { innerPadding ->
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // App icon
            Icon(
                Icons.Default.Description,
                contentDescription = null,
                modifier = Modifier.size(72.dp),
                tint = MaterialTheme.colorScheme.primary
            )

            Spacer(Modifier.height(16.dp))

            // Title
            Text(
                text = when (mode) {
                    LockScreenMode.AUTHENTICATE -> stringResource(R.string.lock_title)
                    LockScreenMode.SETUP_NEW, LockScreenMode.SETUP_CONFIRM ->
                        stringResource(R.string.lock_setup_pin)
                    LockScreenMode.CHANGE_PIN -> stringResource(R.string.lock_change_pin)
                },
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            // Subtitle
            Text(
                text = when (mode) {
                    LockScreenMode.AUTHENTICATE -> stringResource(R.string.lock_subtitle)
                    LockScreenMode.SETUP_NEW -> stringResource(R.string.lock_setup_subtitle)
                    LockScreenMode.SETUP_CONFIRM -> stringResource(R.string.lock_confirm_subtitle)
                    LockScreenMode.CHANGE_PIN -> stringResource(R.string.lock_verify_old_pin)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp)
            )

            Spacer(Modifier.height(32.dp))

            // PIN entry dots
            val displayPin = when (mode) {
                LockScreenMode.SETUP_CONFIRM -> confirmInput
                else -> pinInput
            }

            PinDots(
                count = 6,
                filledCount = displayPin.length,
                modifier = Modifier.offset(x = shakeOffset.value.dp)
            )

            Spacer(Modifier.height(16.dp))

            // Error message
            if (error != null) {
                Text(
                    text = error!!,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(8.dp))
            }

            // Numeric keypad
            NumericKeypad(
                onDigit = { digit ->
                    val target = when (mode) {
                        LockScreenMode.SETUP_CONFIRM -> confirmInput
                        else -> pinInput
                    }
                    if (target.length < 6) {
                        val updated = target + digit
                        when (mode) {
                            LockScreenMode.SETUP_CONFIRM -> confirmInput = updated
                            else -> pinInput = updated
                        }

                        // Auto-submit when 6 digits entered
                        if (updated.length == 6) {
                            when (mode) {
                                LockScreenMode.AUTHENTICATE -> {
                                    if (EncryptedPinManager.verifyPin(context, updated)) {
                                        AuthManager.unlock()
                                        onUnlocked()
                                    } else {
                                        attempts++
                                        error = context.getString(R.string.lock_wrong_pin)
                                        pinInput = ""
                                    }
                                }
                                LockScreenMode.SETUP_NEW -> {
                                    tempPin = updated
                                    mode = LockScreenMode.SETUP_CONFIRM
                                }
                                LockScreenMode.SETUP_CONFIRM -> {
                                    if (updated == tempPin) {
                                        EncryptedPinManager.setPin(context, updated)
                                        AuthManager.unlock()
                                        onUnlocked()
                                    } else {
                                        error = context.getString(R.string.lock_pins_dont_match)
                                        mode = LockScreenMode.SETUP_NEW
                                    }
                                }
                                LockScreenMode.CHANGE_PIN -> {
                                    // After verifying old PIN, prompt for new
                                    // This is handled by the backspace/cancel flow
                                }
                            }
                        }
                    }
                },
                onDelete = {
                    when (mode) {
                        LockScreenMode.SETUP_CONFIRM -> {
                            if (confirmInput.isNotEmpty()) confirmInput = confirmInput.dropLast(1)
                        }
                        else -> {
                            if (pinInput.isNotEmpty()) pinInput = pinInput.dropLast(1)
                        }
                    }
                },
                onBiometric = {
                    if (biometricAvailable && activity != null) {
                        showBiometricPrompt(activity) {
                            AuthManager.unlock()
                            onUnlocked()
                        }
                    }
                },
                showBiometric = biometricAvailable && mode == LockScreenMode.AUTHENTICATE,
                modifier = Modifier.padding(top = 8.dp)
            )

            // Skip biometric option (use PIN)
            if (biometricAvailable && mode == LockScreenMode.AUTHENTICATE && EncryptedPinManager.isPinSet(context)) {
                Spacer(Modifier.height(16.dp))
                TextButton(onClick = {
                    focusRequester.requestFocus()
                }) {
                    Text(stringResource(R.string.lock_use_pin))
                }
            }
        }
    }
}

@Composable
private fun PinDots(
    count: Int,
    filledCount: Int,
    modifier: Modifier = Modifier
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
    ) {
        repeat(count) { index ->
            val isFilled = index < filledCount
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(
                        if (isFilled) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceVariant
                    )
                    .border(
                        width = 1.5.dp,
                        color = if (isFilled) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outline,
                        shape = CircleShape
                    )
            )
        }
    }
}

@Composable
private fun NumericKeypad(
    onDigit: (String) -> Unit,
    onDelete: () -> Unit,
    onBiometric: () -> Unit,
    showBiometric: Boolean,
    modifier: Modifier = Modifier
) {
    val keys = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
        listOf("", "0", "DEL")
    )

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.widthIn(max = 280.dp)
    ) {
        keys.forEach { row ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                row.forEach { key ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1.5f)
                            .clip(RoundedCornerShape(12.dp))
                            .then(
                                when (key) {
                                    "DEL" -> Modifier.background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.3f))
                                    "" -> Modifier
                                    else -> Modifier.background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                }
                            )
                            .clickable(enabled = key.isNotEmpty()) {
                                when (key) {
                                    "DEL" -> onDelete()
                                    else -> onDigit(key)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        when (key) {
                            "DEL" ->                            Icon(
                                Icons.AutoMirrored.Filled.Backspace,
                                contentDescription = stringResource(R.string.lock_delete),
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(24.dp)
                            )
                            "" -> {
                                if (showBiometric) {
                                    Icon(
                                        Icons.Default.Fingerprint,
                                        contentDescription = stringResource(R.string.lock_biometric),
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clickable { onBiometric() }
                                    )
                                }
                            }
                            else -> Text(
                                text = key,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun showBiometricPrompt(
    activity: FragmentActivity,
    onSuccess: () -> Unit
) {
    val executor = ContextCompat.getMainExecutor(activity)
    val prompt = BiometricPrompt(
        activity,
        executor,
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                onSuccess()
            }
            // We don't handle error/failed here — the user can fall back to PIN
        }
    )

    val info = BiometricPrompt.PromptInfo.Builder()
        .setTitle(activity.getString(R.string.lock_title))
        .setSubtitle(activity.getString(R.string.lock_biometric_subtitle))
        .setAllowedAuthenticators(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        )
        .build()

    prompt.authenticate(info)
}
