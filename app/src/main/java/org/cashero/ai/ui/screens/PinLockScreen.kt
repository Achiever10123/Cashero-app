package org.cashero.ai.ui.screens

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.cashero.ai.ui.components.CasheroLogoBadge
import org.cashero.ai.ui.components.CodexGroupedCard
import org.cashero.ai.ui.components.CodexHintBox
import org.cashero.ai.ui.components.CodexPrimaryButton
import org.cashero.ai.ui.components.CodexSoftButton
import org.cashero.ai.ui.theme.CasheroTheme
import org.cashero.ai.ui.theme.JetBrainsMonoFontFamily

@Composable
fun PinLockScreen(
    biometricEnabled: Boolean = true,
    onUnlock: suspend (String) -> Boolean,
    onBiometricSuccess: () -> Unit = {},
    onRecoverWithPhrase: (String) -> Boolean,
) {
    val c = CasheroTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val feedback = org.cashero.ai.ui.components.LocalFeedback.current
    var pin by remember { mutableStateOf("") }
    var isVerifying by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var recoveryMode by remember { mutableStateOf(false) }
    var phraseInput by remember { mutableStateOf("") }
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
        if (!biometricEnabled) false
        else {
            val bm = BiometricManager.from(context)
            bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
                BiometricManager.BIOMETRIC_SUCCESS
        }
    }

    val launchBiometric: () -> Unit = {
        val activity = context.findActivity() as? FragmentActivity
        if (activity != null && canUseBiometric) {
            val executor = ContextCompat.getMainExecutor(activity)
            val prompt = BiometricPrompt(
                activity,
                executor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        onBiometricSuccess()
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        if (errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                            errorCode != BiometricPrompt.ERROR_USER_CANCELED
                        ) {
                            error = errString.toString()
                        }
                    }
                },
            )
            val info = BiometricPrompt.PromptInfo.Builder()
                .setTitle("Unlock Cashero")
                .setSubtitle("Use your fingerprint or face to access your finances")
                .setNegativeButtonText("Use PIN")
                .build()
            prompt.authenticate(info)
        }
    }

    LaunchedEffect(canUseBiometric) {
        if (canUseBiometric) launchBiometric()
    }

    fun appendDigit(d: String) {
        if (pin.length >= 4 || isVerifying || lockoutSecondsLeft > 0) return
        feedback.play(org.cashero.ai.data.FeedbackEffect.TAP)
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
                    feedback.play(org.cashero.ai.data.FeedbackEffect.ERROR)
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
                    feedback.play(org.cashero.ai.data.FeedbackEffect.SUCCESS)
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
                .widthIn(max = 380.dp)
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
        ) {
            CasheroLogoBadge(size = 64.dp, cornerRadius = 20.dp)
            Spacer(Modifier.height(14.dp))
            Text(
                text = "Unlock Cashero",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = c.textPrimary,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (recoveryMode) "Enter your 12-word recovery phrase" else "Enter your 4-digit PIN",
                style = MaterialTheme.typography.bodySmall,
                color = c.textSecondary,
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
                            feedback.play(org.cashero.ai.data.FeedbackEffect.TAP)
                            pin = pin.dropLast(1)
                            error = null
                        }
                    },
                    onBiometric = launchBiometric,
                )

                Spacer(Modifier.height(12.dp))
                TextButton(onClick = { recoveryMode = true; error = null }) {
                    Text("Forgot PIN?", color = c.accent, fontWeight = FontWeight.SemiBold)
                }
            } else {
                CodexGroupedCard(contentPadding = PaddingValues(18.dp)) {
                    OutlinedTextField(
                        value = phraseInput,
                        onValueChange = { phraseInput = it; error = null },
                        label = { Text("12-word recovery phrase") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    error?.let {
                        Spacer(Modifier.height(8.dp))
                        CodexHintBox(text = it, isWarning = true)
                    }
                    Spacer(Modifier.height(14.dp))
                    CodexPrimaryButton(
                        text = "Verify & reset PIN",
                        onClick = {
                            if (!onRecoverWithPhrase(phraseInput)) {
                                error = "Recovery phrase did not match."
                            }
                        },
                    )
                    Spacer(Modifier.height(8.dp))
                    CodexSoftButton(
                        text = "Back to keypad",
                        onClick = { recoveryMode = false; error = null },
                    )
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

@Composable
fun RecoveryPhraseOverlay(
    words: List<String>,
    onConfirmed: () -> Unit,
) {
    val c = CasheroTheme.colors
    var saved by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg)
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            CodexGroupedCard(contentPadding = PaddingValues(20.dp)) {
                Text(
                    "Save your recovery phrase",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = c.textPrimary,
                )
                Spacer(Modifier.height(10.dp))
                CodexHintBox(
                    text = "This is the only way to reset your PIN on this phone. Write these 12 words down offline.",
                    isWarning = true,
                    icon = Icons.Rounded.WarningAmber,
                )
                Spacer(Modifier.height(14.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    words.chunked(2).forEachIndexed { rowIdx, pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            pair.forEachIndexed { colIdx, word ->
                                val num = rowIdx * 2 + colIdx + 1
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = c.cardAlt,
                                    border = BorderStroke(1.dp, c.border),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(
                                        "$num. $word",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = c.textPrimary,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                CodexSoftButton(
                    text = "Copy phrase",
                    icon = Icons.Rounded.ContentCopy,
                    onClick = { clipboard.setText(AnnotatedString(words.joinToString(" "))) },
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { saved = !saved },
                ) {
                    Checkbox(checked = saved, onCheckedChange = { saved = it })
                    Text(
                        "I saved my recovery phrase safely",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textPrimary,
                    )
                }
                Spacer(Modifier.height(12.dp))
                CodexPrimaryButton(
                    text = "Continue",
                    enabled = saved,
                    onClick = onConfirmed,
                )
            }
        }
    }
}
