package org.cashero.ai.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import org.cashero.ai.domain.MoneyUtils
import org.cashero.ai.domain.SupportedCurrency
import org.cashero.ai.ui.CasheroUiState
import org.cashero.ai.ui.components.CasheroCard
import org.cashero.ai.ui.components.SectionLabel
import org.cashero.ai.ui.theme.CasheroTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: CasheroUiState,
    onToggleTheme: () -> Unit,
    onSetHighContrast: (Boolean) -> Unit,
    onSetTextScale: (Float) -> Unit,
    onSetCurrency: (String) -> Unit,
    onSetProfile: (String) -> Unit,
    onSetBudget: (String) -> Unit,
    onEnterDemo: () -> Unit,
    onExitDemo: () -> Unit,
    onResetDemo: () -> Unit,
    onSetupPin: (String) -> Unit,
    onDisablePin: () -> Unit,
    onExportBackupJson: () -> Unit,
    onRestoreBackupJson: () -> Unit,
    onExportCsv: () -> Unit,
) {
    val s = state.settings
    val curr = SupportedCurrency.fromCode(s.currency)
    var currencyMenuOpen by remember { mutableStateOf(false) }
    var budgetInput by remember(s.monthlyBudgetMinor, s.currency) {
        mutableStateOf(s.monthlyBudgetMinor?.let { MoneyUtils.minorToPlainInput(it, s.currency) }.orEmpty())
    }
    var showPinSetupDialog by remember { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Currency & Profile
        item {
            CasheroCard {
                SectionLabel("Account & Currency")
                Spacer(Modifier.height(10.dp))
                ExposedDropdownMenuBox(currencyMenuOpen, { currencyMenuOpen = !currencyMenuOpen }) {
                    OutlinedTextField(
                        value = "${curr.flag}  ${curr.code} — ${curr.displayName}",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Currency") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(currencyMenuOpen) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(currencyMenuOpen, { currencyMenuOpen = false }) {
                        SupportedCurrency.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text("${option.flag}  ${option.code} — ${option.displayName}") },
                                onClick = { onSetCurrency(option.code); currencyMenuOpen = false }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("Mode", style = MaterialTheme.typography.labelMedium, color = CasheroTheme.colors.textMuted)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = s.profile == "personal", onClick = { onSetProfile("personal") }, label = { Text("Personal") })
                    FilterChip(selected = s.profile == "freelancer", onClick = { onSetProfile("freelancer") }, label = { Text("Freelancer") })
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = budgetInput,
                        onValueChange = { budgetInput = it },
                        label = { Text("Monthly budget (${curr.code})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = { onSetBudget(budgetInput) }, shape = RoundedCornerShape(10.dp)) {
                        Text("Save")
                    }
                }
            }
        }

        // Appearance & Accessibility
        item {
            CasheroCard {
                SectionLabel("Appearance & Accessibility")
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Dark theme", style = MaterialTheme.typography.bodyLarge)
                    Switch(checked = s.theme == "dark", onCheckedChange = { onToggleTheme() })
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("High contrast mode", style = MaterialTheme.typography.bodyLarge)
                    Switch(checked = s.highContrast, onCheckedChange = onSetHighContrast)
                }
                Spacer(Modifier.height(8.dp))
                Text("Text size", style = MaterialTheme.typography.labelMedium, color = CasheroTheme.colors.textMuted)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1.0f to "100%", 1.15f to "115%", 1.3f to "130%").forEach { (scale, label) ->
                        FilterChip(selected = s.textScale == scale, onClick = { onSetTextScale(scale) }, label = { Text(label) })
                    }
                }
            }
        }

        // Security (PIN)
        item {
            CasheroCard {
                SectionLabel("Security")
                Spacer(Modifier.height(8.dp))
                Text(
                    if (s.pinEnabled) "4-digit PIN lock is active on this device (PBKDF2-SHA256)."
                    else "Protect your local financial records with a 4-digit PIN and recovery phrase.",
                    style = MaterialTheme.typography.bodySmall,
                    color = CasheroTheme.colors.textSecondary
                )
                Spacer(Modifier.height(10.dp))
                if (s.pinEnabled) {
                    OutlinedButton(onClick = onDisablePin, shape = RoundedCornerShape(10.dp)) {
                        Text("Disable PIN")
                    }
                } else {
                    Button(onClick = { showPinSetupDialog = true }, shape = RoundedCornerShape(10.dp)) {
                        Text("Enable 4-Digit PIN")
                    }
                }
            }
        }

        // Demo Mode
        item {
            CasheroCard {
                SectionLabel("Demo Sandbox")
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (s.demoMode) {
                        Button(onClick = onExitDemo, shape = RoundedCornerShape(10.dp)) { Text("Exit Demo") }
                        OutlinedButton(onClick = onResetDemo, shape = RoundedCornerShape(10.dp)) { Text("Reset Sample") }
                    } else {
                        OutlinedButton(onClick = onEnterDemo, shape = RoundedCornerShape(10.dp)) { Text("Explore Demo Mode") }
                    }
                }
            }
        }

        // Data Backup & Export
        item {
            CasheroCard {
                SectionLabel("Data Tools")
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onExportBackupJson, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)) {
                        Text("Backup JSON")
                    }
                    OutlinedButton(onClick = onRestoreBackupJson, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)) {
                        Text("Restore JSON")
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = onExportCsv, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp)) {
                    Text("Export Transactions CSV")
                }
            }
        }

        item { Spacer(Modifier.height(64.dp)) }
    }

    if (showPinSetupDialog) {
        var pin by remember { mutableStateOf("") }
        var confirm by remember { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showPinSetupDialog = false },
            title = { Text("Set 4-Digit PIN") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { if (it.length <= 4 && it.all(Char::isDigit)) pin = it },
                        label = { Text("New PIN") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = confirm,
                        onValueChange = { if (it.length <= 4 && it.all(Char::isDigit)) confirm = it },
                        label = { Text("Confirm PIN") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true
                    )
                    error?.let { Text(it, color = CasheroTheme.colors.red, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                Button(onClick = {
                    when {
                        pin.length != 4 -> error = "PIN must be 4 digits."
                        pin != confirm -> error = "PINs do not match."
                        else -> {
                            onSetupPin(pin)
                            showPinSetupDialog = false
                        }
                    }
                }) { Text("Save PIN") }
            },
            dismissButton = { TextButton(onClick = { showPinSetupDialog = false }) { Text("Cancel") } }
        )
    }
}
