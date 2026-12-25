package org.cashero.ai.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.cashero.ai.data.FeedbackEffect
import org.cashero.ai.domain.PinSecurity
import org.cashero.ai.ui.components.BiometricCapability
import org.cashero.ai.ui.components.BiometricHelper
import org.cashero.ai.ui.components.CasheroLogoBadge
import org.cashero.ai.ui.components.CodexHintBox
import org.cashero.ai.ui.components.LocalFeedback
import org.cashero.ai.ui.theme.CasheroTheme

/**
 * Mandatory post-auth, post-terms PIN creation screen using the exact Codex style
 * and fixed stable numeric keypad (1..9, 0) with optional fingerprint & face unlock.
 */
@Composable
fun PinSetupScreen(
    isResetFlow: Boolean = false,
    onPinCreated: suspend (hash: String, salt: String, recoveryPhrase: List<String>, recoveryHash: String, enableBiometrics: Boolean) -> Unit,
) {
    val c = CasheroTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val feedback = LocalFeedback.current
    val biometricCapability = remember(context) { BiometricHelper.checkCapability(context) }

    var firstPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var confirming by remember { mutableStateOf(false) }
    var enableBiometrics by remember { mutableStateOf(biometricCapability == BiometricCapability.READY) }
    var error by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }
    val digits = remember { listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0") }

    val activePin = if (confirming) confirmPin else firstPin

    fun onDigit(d: String) {
        if (isSaving || activePin.length >= 4) return
        feedback.play(FeedbackEffect.TAP)
        error = null
        if (!confirming) {
            val next = firstPin + d
            firstPin = next
            if (next.length == 4) {
                confirming = true
            }
        } else {
            val next = confirmPin + d
            confirmPin = next
            if (next.length == 4) {
                if (next != firstPin) {
                    feedback.play(FeedbackEffect.ERROR)
                    error = "PINs did not match. Start over and enter the same 4 digits."
                    firstPin = ""
                    confirmPin = ""
                    confirming = false
                } else {
                    isSaving = true
                    scope.launch {
                        val (hash, salt, phrase, phraseHash) = withContext(Dispatchers.Default) {
                            val generatedSalt = PinSecurity.generateSaltHex()
                            val hashedPin = PinSecurity.hashPin(next, generatedSalt)
                            val generatedPhrase = PinSecurity.generateRecoveryPhrase()
                            val hashedPhrase = PinSecurity.hashRecoveryPhrase(generatedPhrase.joinToString(" "))
                            PinBundle(hashedPin, generatedSalt, generatedPhrase, hashedPhrase)
                        }
                        feedback.play(FeedbackEffect.SUCCESS)
                        onPinCreated(
                            hash,
                            salt,
                            phrase,
                            phraseHash,
                            enableBiometrics && biometricCapability == BiometricCapability.READY,
                        )
                        isSaving = false
                    }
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
                .widthIn(max = 400.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
        ) {
            CasheroLogoBadge(size = 64.dp, cornerRadius = 20.dp)
            Spacer(Modifier.height(14.dp))
            Text(
                text = when {
                    confirming -> "Confirm your PIN"
                    isResetFlow -> "Create a new PIN"
                    else -> "Create your Cashero PIN"
                },
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = c.textPrimary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (confirming) {
                    "Re-enter the 4 digits to confirm."
                } else {
                    "Required to protect your money data each time you open Cashero."
                },
                style = MaterialTheme.typography.bodySmall,
                color = c.textSecondary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(22.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                repeat(4) { idx ->
                    val filled = idx < activePin.length
                    val dotColor by animateColorAsState(
                        targetValue = if (filled) c.accent else c.card,
                        animationSpec = tween(durationMillis = 65),
                        label = "setup_pin_dot_color_$idx",
                    )
                    val dotScale by animateFloatAsState(
                        targetValue = if (filled) 1.18f else 1.0f,
                        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessHigh),
                        label = "setup_pin_dot_scale_$idx",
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

            Spacer(Modifier.height(12.dp))
            Box(modifier = Modifier.height(24.dp), contentAlignment = Alignment.Center) {
                if (isSaving) {
                    CircularProgressIndicator(
                        color = c.accent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp),
                    )
                } else if (error != null) {
                    Text(
                        text = error.orEmpty(),
                        color = c.red,
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))

            SecureNumericKeypad(
                digits = digits,
                showBiometric = false,
                onDigit = ::onDigit,
                onBackspace = {
                    if (isSaving) return@SecureNumericKeypad
                    feedback.play(FeedbackEffect.TAP)
                    error = null
                    if (confirming) {
                        if (confirmPin.isNotEmpty()) {
                            confirmPin = confirmPin.dropLast(1)
                        } else {
                            confirming = false
                            firstPin = firstPin.dropLast(1)
                        }
                    } else if (firstPin.isNotEmpty()) {
                        firstPin = firstPin.dropLast(1)
                    }
                },
            )

            Spacer(Modifier.height(18.dp))

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = c.card,
                border = BorderStroke(1.dp, c.border),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(c.cardHigh),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Fingerprint,
                            contentDescription = "Fingerprint and face unlock",
                            tint = c.accent,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Fingerprint & face unlock",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = c.textPrimary,
                        )
                        Text(
                            text = BiometricHelper.statusMessage(biometricCapability),
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary,
                        )
                    }
                    Switch(
                        checked = enableBiometrics && biometricCapability == BiometricCapability.READY,
                        enabled = biometricCapability == BiometricCapability.READY && !isSaving,
                        onCheckedChange = { enableBiometrics = it },
                        modifier = Modifier.testTag("pin_setup_biometric_switch"),
                    )
                }
            }

            if (confirming) {
                Spacer(Modifier.height(8.dp))
                TextButton(
                    onClick = {
                        firstPin = ""
                        confirmPin = ""
                        confirming = false
                        error = null
                    },
                ) {
                    Text("Start over", color = c.accent, fontWeight = FontWeight.SemiBold)
                }
            }

            Spacer(Modifier.height(8.dp))
            CodexHintBox(
                text = "Next you will save a 12-word recovery phrase in case you ever forget your PIN.",
            )
        }
    }
}

private data class PinBundle(
    val hash: String,
    val salt: String,
    val phrase: List<String>,
    val phraseHash: String,
)
