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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import kotlinx.coroutines.delay
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.launch
import org.cashero.ai.ui.components.CasheroCard
import org.cashero.ai.ui.theme.CasheroTheme
import org.cashero.ai.ui.theme.JetBrainsMonoFontFamily

@Composable
fun PinLockScreen(
    biometricEnabled: Boolean = true,
    onUnlock: suspend (String) -> Boolean,
    onBiometricSuccess: () -> Unit = {},
    onRecoverWithPhrase: (String) -> Boolean,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val feedback = org.cashero.ai.ui.components.LocalFeedback.current
    var pin by remember { mutableStateOf("") }
    var isVerifying by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var recoveryMode by remember { mutableStateOf(false) }
    var phraseInput by remember { mutableStateOf("") }
    var shuffled by remember { mutableStateOf(false) }
    var failedAttempts by remember { mutableIntStateOf(0) }
    var lockoutUntilMs by remember { mutableLongStateOf(0L) }
    var lockoutSecondsLeft by remember { mutableIntStateOf(0) }
    val shakeOffset = remember { Animatable(0f) }
    val digits = remember(shuffled) {
        if (shuffled) (0..9).map { it.toString() }.shuffled()
        else listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
    }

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
                }
            )
            val info = BiometricPrompt.PromptInfo.Builder()
                .setTitle("Unlock Cashero AI")
                .setSubtitle("Use your fingerprint or face to access your finances")
                .setNegativeButtonText("Use PIN")
                .build()
            prompt.authenticate(info)
        }
    }

    LaunchedEffect(canUseBiometric) {
        if (canUseBiometric) {
            launchBiometric()
        }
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
            .background(CasheroTheme.colors.bg)
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .widthIn(max = 380.dp)
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(62.dp)
                    .clip(CircleShape)
                    .background(CasheroTheme.colors.accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = CasheroTheme.colors.accent, modifier = Modifier.size(30.dp))
            }
            Spacer(Modifier.height(14.dp))
            Text("Cashero Secure", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(
                if (recoveryMode) "Enter your 12-word recovery phrase" else "Secure built-in keypad · Enter 4-digit PIN",
                style = MaterialTheme.typography.bodySmall,
                color = CasheroTheme.colors.textSecondary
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
                            targetValue = if (filled) CasheroTheme.colors.accent else CasheroTheme.colors.cardAlt,
                            animationSpec = tween(durationMillis = 65),
                            label = "pin_dot_color_$idx"
                        )
                        val dotScale by animateFloatAsState(
                            targetValue = if (filled) 1.18f else 1.0f,
                            animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessHigh),
                            label = "pin_dot_scale_$idx"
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
                                    if (error != null) CasheroTheme.colors.red else CasheroTheme.colors.accent,
                                    CircleShape
                                )
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Box(modifier = Modifier.height(20.dp), contentAlignment = Alignment.Center) {
                    val statusMsg = if (lockoutSecondsLeft > 0) {
                        "Locked for ${lockoutSecondsLeft}s. Try again shortly."
                    } else error
                    statusMsg?.let {
                        Text(it, color = CasheroTheme.colors.red, style = MaterialTheme.typography.bodySmall)
                    }
                }
                Spacer(Modifier.height(10.dp))

                // Custom Secure Numeric Keypad (never triggers system keyboard)
                SecureNumericKeypad(
                    digits = digits,
                    showBiometric = canUseBiometric,
                    shuffled = shuffled,
                    onDigit = { appendDigit(it) },
                    onBackspace = {
                        if (pin.isNotEmpty()) {
                            feedback.play(org.cashero.ai.data.FeedbackEffect.TAP)
                            pin = pin.dropLast(1)
                            error = null
                        }
                    },
                    onBiometric = launchBiometric,
                    onToggleShuffle = { shuffled = !shuffled },
                )

                Spacer(Modifier.height(12.dp))
                TextButton(onClick = { recoveryMode = true; error = null }) {
                    Text("Forgot PIN?")
                }
            } else {
                CasheroCard(contentPadding = PaddingValues(18.dp)) {
                    OutlinedTextField(
                        value = phraseInput,
                        onValueChange = { phraseInput = it; error = null },
                        label = { Text("12-word recovery phrase") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    error?.let {
                        Spacer(Modifier.height(6.dp))
                        Text(it, color = CasheroTheme.colors.red, style = MaterialTheme.typography.bodySmall)
                    }
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = {
                            if (!onRecoverWithPhrase(phraseInput)) {
                                error = "Recovery phrase did not match."
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("Verify & Reset PIN") }
                    TextButton(
                        onClick = { recoveryMode = false; error = null },
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Text("Back to Keypad")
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
    shuffled: Boolean = false,
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    onBiometric: () -> Unit = {},
    onToggleShuffle: (() -> Unit)? = null,
) {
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
                    color = CasheroTheme.colors.accent.copy(alpha = 0.14f),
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
                            tint = CasheroTheme.colors.accent,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                }
            } else if (onToggleShuffle != null) {
                Surface(
                    shape = CircleShape,
                    color = if (shuffled) CasheroTheme.colors.accent.copy(alpha = 0.16f) else CasheroTheme.colors.cardAlt,
                    modifier = Modifier
                        .size(68.dp)
                        .clip(CircleShape)
                        .clickable { onToggleShuffle() }
                        .testTag("pin_shuffle_btn"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.Shuffle,
                            contentDescription = "Scramble keypad",
                            tint = if (shuffled) CasheroTheme.colors.accent else CasheroTheme.colors.textSecondary,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            } else {
                Spacer(Modifier.size(68.dp))
            }

            KeypadDigitButton(digit = digits[9], onClick = { onDigit(digits[9]) })

            Surface(
                shape = CircleShape,
                color = CasheroTheme.colors.cardAlt,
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
                        tint = CasheroTheme.colors.textPrimary,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
        if (showBiometric && onToggleShuffle != null) {
            TextButton(onClick = onToggleShuffle) {
                Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (shuffled) "Standard order" else "Scramble keypad")
            }
        }
    }
}

@Composable
private fun KeypadDigitButton(
    digit: String,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1.0f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessHigh),
        label = "keypad_scale_$digit"
    )
    Surface(
        shape = CircleShape,
        color = if (pressed) CasheroTheme.colors.accent.copy(alpha = 0.16f) else CasheroTheme.colors.card,
        border = BorderStroke(1.dp, if (pressed) CasheroTheme.colors.accent else CasheroTheme.colors.border),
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
                onClick = onClick
            )
            .testTag("pin_key_$digit"),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = digit,
                style = MaterialTheme.typography.headlineSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                fontWeight = FontWeight.SemiBold,
                color = CasheroTheme.colors.textPrimary,
            )
        }
    }
}

@Composable
fun RecoveryPhraseOverlay(
    words: List<String>,
    onConfirmed: () -> Unit,
) {
    var saved by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CasheroTheme.colors.bg)
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center
    ) {
        CasheroCard(
            modifier = Modifier.widthIn(max = 460.dp).padding(20.dp),
            contentPadding = PaddingValues(20.dp)
        ) {
            Text("Save Your Recovery Phrase", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(
                "This is the ONLY way to recover access if you forget your PIN. Write these 12 words down offline.",
                style = MaterialTheme.typography.bodySmall,
                color = CasheroTheme.colors.textSecondary
            )
            Spacer(Modifier.height(16.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                words.chunked(2).forEachIndexed { rowIdx, pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEachIndexed { colIdx, word ->
                            val num = rowIdx * 2 + colIdx + 1
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = CasheroTheme.colors.cardAlt,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    "$num. $word",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            OutlinedButton(
                onClick = { clipboard.setText(AnnotatedString(words.joinToString(" "))) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text("Copy Phrase")
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = saved, onCheckedChange = { saved = it })
                Text("I have saved my recovery phrase safely", style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = onConfirmed,
                enabled = saved,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(12.dp)
            ) { Text("Continue") }
        }
    }
}
