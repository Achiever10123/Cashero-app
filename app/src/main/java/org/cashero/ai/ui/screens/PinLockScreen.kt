package org.cashero.ai.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.cashero.ai.data.AuthErrorInfo
import org.cashero.ai.data.FeedbackEffect
import org.cashero.ai.ui.components.BiometricCapability
import org.cashero.ai.ui.components.BiometricHelper
import org.cashero.ai.ui.components.CasheroLogoBadge
import org.cashero.ai.ui.components.CodexGroupedCard
import org.cashero.ai.ui.components.CodexHintBox
import org.cashero.ai.ui.components.CodexPrimaryButton
import org.cashero.ai.ui.components.CodexSoftButton
import org.cashero.ai.ui.components.LocalFeedback
import org.cashero.ai.ui.theme.CasheroTheme
import org.cashero.ai.ui.theme.JetBrainsMonoFontFamily

@Composable
fun PinLockScreen(
    biometricEnabled: Boolean = false,
    userEmail: String = "",
    isGuest: Boolean = false,
    isEmailPasswordUser: Boolean = false,
    onUnlock: suspend (String) -> Boolean,
    onBiometricSuccess: () -> Unit = {},
    onSendPinRecoveryEmail: suspend (enteredEmail: String) -> Result<String>,
    onVerifyRecoveryPassword: suspend (password: String) -> AuthErrorInfo?,
    onVerifyRecoveryGoogle: suspend () -> AuthErrorInfo?,
    onResetPinAfterVerification: () -> Unit,
    onRequestSignIn: () -> Unit = {},
) {
    val c = CasheroTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val feedback = LocalFeedback.current

    var pin by remember { mutableStateOf("") }
    var isVerifying by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var recoveryMode by remember { mutableStateOf(false) }
    var emailInput by remember { mutableStateOf("") }
    var recoveryEmailSent by remember { mutableStateOf(false) }
    var recoveryStatusMsg by remember { mutableStateOf<String?>(null) }
    var recoveryPassword by remember { mutableStateOf("") }
    var showRecoveryPassword by remember { mutableStateOf(false) }
    var recoveryBusy by remember { mutableStateOf(false) }
    var failedAttempts by remember { mutableIntStateOf(0) }
    var lockoutUntilMs by remember { mutableLongStateOf(0L) }
    var lockoutSecondsLeft by remember { mutableIntStateOf(0) }
    val shakeOffset = remember { Animatable(0f) }
    // Always-stable fixed order keypad with no shuffle option.
    val digits = remember { listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0") }

    LaunchedEffect(lockoutUntilMs) {
        while (lockoutUntilMs > System.currentTimeMillis()) {
            lockoutSecondsLeft = (((lockoutUntilMs - System.currentTimeMillis()) + 999L) / 1000L).toInt()
            delay(250L)
        }
        lockoutSecondsLeft = 0
        if (lockoutUntilMs > 0L) {
            error = null
            lockoutUntilMs = 0L
        }
    }

    val canUseBiometric = remember(context, biometricEnabled) {
        biometricEnabled && BiometricHelper.checkCapability(context) == BiometricCapability.READY
    }

    val launchBiometric: () -> Unit = {
        if (canUseBiometric) {
            BiometricHelper.showPrompt(
                context = context,
                title = "Unlock Cashero",
                subtitle = "Use your fingerprint or face to access your finances",
                negativeButtonText = "Use PIN",
                onSuccess = onBiometricSuccess,
                onError = { msg -> error = msg },
            )
        }
    }

    LaunchedEffect(canUseBiometric) {
        if (canUseBiometric) launchBiometric()
    }

    fun appendDigit(d: String) {
        if (pin.length >= 4 || isVerifying || lockoutSecondsLeft > 0) return
        feedback.play(FeedbackEffect.TAP)
        error = null
        val next = pin + d
        pin = next
        if (next.length == 4) {
            isVerifying = true
            scope.launch {
                val ok = onUnlock(next)
                isVerifying = false
                if (!ok) {
                    failedAttempts += 1
                    feedback.play(FeedbackEffect.ERROR)
                    if (failedAttempts >= 5) {
                        lockoutUntilMs = System.currentTimeMillis() + 15_000L
                        failedAttempts = 0
                        error = "Too many attempts. Wait 15s."
                    } else {
                        error = "Incorrect PIN. Try again."
                    }
                    pin = ""
                    shakeOffset.snapTo(0f)
                    for (target in listOf(18f, -18f, 12f, -12f, 6f, -6f, 0f)) {
                        shakeOffset.animateTo(target, animationSpec = tween(durationMillis = 36))
                    }
                } else {
                    failedAttempts = 0
                    feedback.play(FeedbackEffect.SUCCESS)
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg)
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .widthIn(max = 390.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
        ) {
            CasheroLogoBadge(size = 64.dp, cornerRadius = 20.dp)
            Spacer(Modifier.height(14.dp))
            Text(
                text = if (recoveryMode) "Recover your PIN" else "Unlock Cashero",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = c.textPrimary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = when {
                    !recoveryMode -> "Enter your 4-digit PIN"
                    isGuest || userEmail.isBlank() -> "No email is linked to this guest workspace"
                    recoveryEmailSent -> "Check your email to confirm and reset your PIN"
                    else -> "Enter your account email to receive a recovery email"
                },
                style = MaterialTheme.typography.bodySmall,
                color = c.textSecondary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(22.dp))

            if (!recoveryMode) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.graphicsLayer { translationX = shakeOffset.value },
                ) {
                    repeat(4) { idx ->
                        val filled = idx < pin.length
                        val dotColor by animateColorAsState(
                            targetValue = if (filled) c.accent else c.card,
                            animationSpec = tween(durationMillis = 65),
                            label = "pin_dot_color_$idx",
                        )
                        val dotScale by animateFloatAsState(
                            targetValue = if (filled) 1.18f else 1.0f,
                            animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessHigh),
                            label = "pin_dot_scale_$idx",
                        )
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .graphicsLayer {
                                    scaleX = dotScale
                                    scaleY = dotScale
                                }
                                .clip(CircleShape)
                                .background(dotColor)
                                .border(
                                    1.5.dp,
                                    if (error != null) c.red else c.accent,
                                    CircleShape,
                                ),
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Box(modifier = Modifier.height(20.dp), contentAlignment = Alignment.Center) {
                    val statusMsg = if (lockoutSecondsLeft > 0) {
                        "Locked for ${lockoutSecondsLeft}s. Try again shortly."
                    } else error
                    statusMsg?.let {
                        Text(it, color = c.red, style = MaterialTheme.typography.bodySmall)
                    }
                }
                Spacer(Modifier.height(10.dp))

                SecureNumericKeypad(
                    digits = digits,
                    showBiometric = canUseBiometric,
                    onDigit = { appendDigit(it) },
                    onBackspace = {
                        if (pin.isNotEmpty()) {
                            feedback.play(FeedbackEffect.TAP)
                            pin = pin.dropLast(1)
                            error = null
                        }
                    },
                    onBiometric = launchBiometric,
                )

                Spacer(Modifier.height(12.dp))
                TextButton(
                    onClick = {
                        recoveryMode = true
                        recoveryEmailSent = false
                        recoveryStatusMsg = null
                        recoveryPassword = ""
                        error = null
                    },
                    modifier = Modifier.testTag("pin_forgot_btn"),
                ) {
                    Text("Forgot PIN?", color = c.accent, fontWeight = FontWeight.SemiBold)
                }
            } else {
                CodexGroupedCard(contentPadding = PaddingValues(18.dp)) {
                    if (isGuest || userEmail.isBlank()) {
                        CodexHintBox(
                            text = "Guest workspaces are stored only on this phone with no email address attached, so email PIN recovery is unavailable.",
                            isWarning = true,
                        )
                        Spacer(Modifier.height(14.dp))
                        CodexPrimaryButton(
                            text = "Sign in with email or Google",
                            onClick = onRequestSignIn,
                            modifier = Modifier.testTag("pin_recovery_signin_btn"),
                        )
                        Spacer(Modifier.height(8.dp))
                        CodexSoftButton(
                            text = "Back to keypad",
                            onClick = { recoveryMode = false; error = null },
                        )
                    } else if (!recoveryEmailSent) {
                        OutlinedTextField(
                            value = emailInput,
                            onValueChange = {
                                emailInput = it.take(254)
                                error = null
                                recoveryStatusMsg = null
                            },
                            label = { Text("Account email") },
                            singleLine = true,
                            enabled = !recoveryBusy,
                            shape = RoundedCornerShape(13.dp),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Email,
                                imeAction = ImeAction.Done,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pin_recovery_email_input"),
                        )
                        error?.let {
                            Spacer(Modifier.height(8.dp))
                            CodexHintBox(text = it, isWarning = true)
                        }
                        Spacer(Modifier.height(14.dp))
                        CodexPrimaryButton(
                            text = if (recoveryBusy) "Checking..." else if (isEmailPasswordUser) "Send recovery email" else "Verify email",
                            enabled = !recoveryBusy,
                            icon = Icons.Rounded.Email,
                            onClick = {
                                recoveryBusy = true
                                error = null
                                scope.launch {
                                    val result = onSendPinRecoveryEmail(emailInput)
                                    recoveryBusy = false
                                    result.onSuccess { msg ->
                                        recoveryStatusMsg = msg
                                        recoveryEmailSent = true
                                    }.onFailure { err ->
                                        error = err.message ?: "Could not send recovery email."
                                    }
                                }
                            },
                            modifier = Modifier.testTag("pin_recovery_send_btn"),
                        )
                        Spacer(Modifier.height(8.dp))
                        CodexSoftButton(
                            text = "Back to keypad",
                            enabled = !recoveryBusy,
                            onClick = { recoveryMode = false; error = null },
                        )
                    } else {
                        recoveryStatusMsg?.let { msg ->
                            CodexHintBox(text = msg)
                            Spacer(Modifier.height(12.dp))
                        }

                        if (isEmailPasswordUser) {
                            Text(
                                text = "After opening the recovery link in your email (or if you remember your password), enter your account password to confirm your identity and set a new PIN.",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.textSecondary,
                            )
                            Spacer(Modifier.height(10.dp))
                            OutlinedTextField(
                                value = recoveryPassword,
                                onValueChange = {
                                    recoveryPassword = it
                                    error = null
                                },
                                label = { Text("Account password") },
                                singleLine = true,
                                enabled = !recoveryBusy,
                                shape = RoundedCornerShape(13.dp),
                                visualTransformation = if (showRecoveryPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Password,
                                    imeAction = ImeAction.Done,
                                ),
                                trailingIcon = {
                                    IconButton(onClick = { showRecoveryPassword = !showRecoveryPassword }) {
                                        Icon(
                                            if (showRecoveryPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                            contentDescription = if (showRecoveryPassword) "Hide password" else "Show password",
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("pin_recovery_password_input"),
                            )
                            error?.let {
                                Spacer(Modifier.height(8.dp))
                                CodexHintBox(text = it, isWarning = true)
                            }
                            Spacer(Modifier.height(14.dp))
                            CodexPrimaryButton(
                                text = if (recoveryBusy) "Verifying..." else "Verify & reset PIN",
                                enabled = !recoveryBusy,
                                onClick = {
                                    recoveryBusy = true
                                    error = null
                                    scope.launch {
                                        val err = onVerifyRecoveryPassword(recoveryPassword)
                                        recoveryBusy = false
                                        if (err == null) {
                                            recoveryPassword = ""
                                            onResetPinAfterVerification()
                                        } else {
                                            error = err.message
                                        }
                                    }
                                },
                                modifier = Modifier.testTag("pin_recovery_confirm_btn"),
                            )
                            Spacer(Modifier.height(8.dp))
                            CodexSoftButton(
                                text = "Resend recovery email",
                                enabled = !recoveryBusy,
                                onClick = {
                                    recoveryBusy = true
                                    error = null
                                    scope.launch {
                                        val res = onSendPinRecoveryEmail(emailInput)
                                        recoveryBusy = false
                                        res.onSuccess { msg -> recoveryStatusMsg = msg }
                                            .onFailure { err -> error = err.message }
                                    }
                                },
                            )
                        } else {
                            Text(
                                text = "Your email matches this signed-in Google account. Confirm ownership with Google to set a new 4-digit PIN.",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.textSecondary,
                            )
                            error?.let {
                                Spacer(Modifier.height(8.dp))
                                CodexHintBox(text = it, isWarning = true)
                            }
                            Spacer(Modifier.height(14.dp))
                            CodexPrimaryButton(
                                text = if (recoveryBusy) "Verifying..." else "Verify with Google & reset PIN",
                                enabled = !recoveryBusy,
                                onClick = {
                                    recoveryBusy = true
                                    error = null
                                    scope.launch {
                                        val err = onVerifyRecoveryGoogle()
                                        recoveryBusy = false
                                        if (err == null) {
                                            onResetPinAfterVerification()
                                        } else {
                                            error = err.message
                                        }
                                    }
                                },
                                modifier = Modifier.testTag("pin_recovery_google_verify_btn"),
                            )
                        }

                        Spacer(Modifier.height(8.dp))
                        CodexSoftButton(
                            text = "Back to keypad",
                            enabled = !recoveryBusy,
                            onClick = {
                                recoveryMode = false
                                recoveryEmailSent = false
                                recoveryPassword = ""
                                error = null
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SecureNumericKeypad(
    digits: List<String> = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"),
    showBiometric: Boolean = false,
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    onBiometric: () -> Unit = {},
) {
    val c = CasheroTheme.colors
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth(),
    ) {
        for (row in 0 until 3) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                for (col in 0 until 3) {
                    val d = digits[row * 3 + col]
                    KeypadDigitButton(digit = d, onClick = { onDigit(d) })
                }
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showBiometric) {
                Surface(
                    shape = CircleShape,
                    color = c.cardHigh,
                    border = if (c.isHighContrast) BorderStroke(1.dp, c.accent) else null,
                    modifier = Modifier
                        .size(68.dp)
                        .clip(CircleShape)
                        .clickable { onBiometric() }
                        .testTag("pin_biometric_btn"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.Fingerprint,
                            contentDescription = "Unlock with biometrics",
                            tint = c.accent,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                }
            } else {
                Spacer(Modifier.size(68.dp))
            }

            KeypadDigitButton(digit = digits[9], onClick = { onDigit(digits[9]) })

            Surface(
                shape = CircleShape,
                color = c.cardAlt,
                border = BorderStroke(1.dp, c.border),
                modifier = Modifier
                    .size(68.dp)
                    .clip(CircleShape)
                    .clickable { onBackspace() }
                    .testTag("pin_backspace_btn"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.AutoMirrored.Rounded.Backspace,
                        contentDescription = "Backspace",
                        tint = c.textPrimary,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun KeypadDigitButton(
    digit: String,
    onClick: () -> Unit,
) {
    val c = CasheroTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1.0f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessHigh),
        label = "keypad_scale_$digit",
    )
    Surface(
        shape = CircleShape,
        color = if (pressed) c.cardHigh else c.card,
        border = BorderStroke(1.dp, if (pressed) c.accent else c.border),
        modifier = Modifier
            .size(68.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .testTag("pin_key_$digit"),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = digit,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontFeatureSettings = "tnum",
                ),
                fontWeight = FontWeight.SemiBold,
                color = if (pressed) c.accent else c.textPrimary,
            )
        }
    }
}
