package org.cashero.ai.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import org.cashero.ai.ui.components.CasheroCard
import org.cashero.ai.ui.theme.CasheroTheme
import org.cashero.ai.ui.theme.JetBrainsMonoFontFamily

@Composable
fun PinLockScreen(
    onUnlock: (String) -> Boolean,
    onRecoverWithPhrase: (String) -> Boolean,
) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var recoveryMode by remember { mutableStateOf(false) }
    var phraseInput by remember { mutableStateOf("") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CasheroTheme.colors.bg)
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center
    ) {
        CasheroCard(
            modifier = Modifier.widthIn(max = 400.dp).padding(horizontal = 24.dp),
            contentPadding = PaddingValues(24.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier.size(56.dp).clip(CircleShape).background(CasheroTheme.colors.accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = CasheroTheme.colors.accent, modifier = Modifier.size(28.dp))
                }
                Spacer(Modifier.height(14.dp))
                Text("Cashero Secure", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(
                    if (recoveryMode) "Enter your 12-word recovery phrase" else "Enter your 4-digit PIN",
                    style = MaterialTheme.typography.bodyMedium,
                    color = CasheroTheme.colors.textSecondary
                )
                Spacer(Modifier.height(20.dp))

                if (!recoveryMode) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        repeat(4) { idx ->
                            val filled = idx < pin.length
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(if (filled) CasheroTheme.colors.accent else CasheroTheme.colors.cardAlt)
                                    .border(1.5.dp, CasheroTheme.colors.accent, CircleShape)
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { if (it.length <= 4 && it.all(Char::isDigit)) { pin = it; error = null } },
                        label = { Text("4-digit PIN") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    error?.let {
                        Spacer(Modifier.height(6.dp))
                        Text(it, color = CasheroTheme.colors.red, style = MaterialTheme.typography.bodySmall)
                    }
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = {
                            if (!onUnlock(pin)) {
                                error = "Incorrect PIN. Try again."
                                pin = ""
                            }
                        },
                        enabled = pin.length == 4,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("Unlock") }
                    TextButton(onClick = { recoveryMode = true; error = null }) {
                        Text("Forgot PIN?")
                    }
                } else {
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
                    TextButton(onClick = { recoveryMode = false; error = null }) {
                        Text("Back to PIN")
                    }
                }
            }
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
