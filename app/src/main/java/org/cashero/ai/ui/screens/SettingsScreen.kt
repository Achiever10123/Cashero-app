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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.AlertDialog
import org.cashero.ai.BuildConfig
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size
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
    onSetBiometricEnabled: (Boolean) -> Unit = {},
    onSetHideBalances: (Boolean) -> Unit = {},
    onSetSoundEffects: (Boolean) -> Unit = {},
    onSetHapticFeedback: (Boolean) -> Unit = {},
    onTestSound: () -> Unit = {},
    onTestHaptic: () -> Unit = {},
    onTestChime: () -> Unit = {},
    onSetAutoLockTimeout: (Int) -> Unit = {},
    onSaveBusinessDetails: (name: String, email: String, address: String, payment: String) -> Unit = { _, _, _, _ -> },
    onExportBackupJson: () -> Unit,
    onRestoreBackupJson: () -> Unit,
    onExportCsv: () -> Unit,
    onSyncNow: () -> Unit = {},
    onSignOut: () -> Unit = {},
    onRequestSignIn: () -> Unit = {},
    isCheckingUpdates: Boolean = false,
    updateStatusMessage: String? = null,
    onSetAutoUpdateEnabled: (Boolean) -> Unit = {},
    onCheckForUpdates: () -> Unit = {},
) {
    val s = state.settings
    val curr = SupportedCurrency.fromCode(s.currency)
    var currencyMenuOpen by remember { mutableStateOf(false) }
    var budgetInput by remember(s.monthlyBudgetMinor, s.currency) {
        mutableStateOf(s.monthlyBudgetMinor?.let { MoneyUtils.minorToPlainInput(it, s.currency) }.orEmpty())
    }
    var showPinSetupDialog by remember { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Google Account & Cloud Sync
        item {
            CasheroCard {
                SectionLabel("Google Account & Cloud Sync")
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        Icons.Rounded.CloudSync,
                        contentDescription = null,
                        tint = CasheroTheme.colors.accent,
                        modifier = Modifier.size(28.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = state.userDisplayName.ifBlank { "Google Account" },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = CasheroTheme.colors.textPrimary,
                        )
                        if (state.userEmail.isNotBlank()) {
                            Text(
                                text = state.userEmail,
                                style = MaterialTheme.typography.bodySmall,
                                color = CasheroTheme.colors.textSecondary,
                            )
                        }
                        Text(
                            text = state.syncStatus,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (state.syncStatus.startsWith("Sync error") || state.syncStatus.startsWith("Sync failed")) {
                                CasheroTheme.colors.red
                            } else {
                                CasheroTheme.colors.teal
                            },
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                if (state.isGuest) {
                    Button(
                        onClick = onRequestSignIn,
                        modifier = Modifier.fillMaxWidth().testTag("settings_sign_in_btn"),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Text("Sign in with Google to Sync & Send Feedback")
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onSyncNow,
                            enabled = !state.isSyncing,
                            modifier = Modifier.weight(1f).testTag("sync_now_btn"),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            if (state.isSyncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                                Spacer(Modifier.width(6.dp))
                            }
                            Text(if (state.isSyncing) "Syncing..." else "Sync Now")
                        }
                        OutlinedButton(
                            onClick = onSignOut,
                            modifier = Modifier.weight(1f).testTag("sign_out_btn"),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Sign Out")
                        }
                    }
                }
            }
        }

        // Currency & Profile
        item {
            CasheroCard {
                SectionLabel("Currency & Mode")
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
                    Text("Hide balances (privacy mode)", style = MaterialTheme.typography.bodyLarge)
                    Switch(checked = s.hideBalances, onCheckedChange = onSetHideBalances)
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

        // Sound & Haptics
        item {
            CasheroCard {
                SectionLabel("Sound & Haptics")
                Spacer(Modifier.height(8.dp))
                Text(
                    "Synthesized oscillator tones (zero audio files) and subtle vibration cues for taps, saves, and milestones.",
                    style = MaterialTheme.typography.bodySmall,
                    color = CasheroTheme.colors.textMuted,
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            if (s.soundEffectsEnabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                            contentDescription = null,
                            tint = if (s.soundEffectsEnabled) CasheroTheme.colors.accent else CasheroTheme.colors.textMuted,
                            modifier = Modifier.size(22.dp),
                        )
                        Column {
                            Text("UI audio effects", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "Soft synthesized clicks and chimes",
                                style = MaterialTheme.typography.bodySmall,
                                color = CasheroTheme.colors.textMuted,
                            )
                        }
                    }
                    Switch(
                        checked = s.soundEffectsEnabled,
                        onCheckedChange = onSetSoundEffects,
                        modifier = Modifier.testTag("switch_sound_effects"),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            Icons.Rounded.Vibration,
                            contentDescription = null,
                            tint = if (s.hapticFeedbackEnabled) CasheroTheme.colors.accent else CasheroTheme.colors.textMuted,
                            modifier = Modifier.size(22.dp),
                        )
                        Column {
                            Text("Haptic feedback", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "Tactile pulse on taps and confirmations",
                                style = MaterialTheme.typography.bodySmall,
                                color = CasheroTheme.colors.textMuted,
                            )
                        }
                    }
                    Switch(
                        checked = s.hapticFeedbackEnabled,
                        onCheckedChange = onSetHapticFeedback,
                        modifier = Modifier.testTag("switch_haptic_feedback"),
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onTestSound,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f).testTag("btn_test_sound"),
                    ) {
                        Icon(Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Sound", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onTestHaptic,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f).testTag("btn_test_haptic"),
                    ) {
                        Icon(Icons.Rounded.Vibration, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Haptic", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onTestChime,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f).testTag("btn_test_chime"),
                    ) {
                        Text("Chime", maxLines = 1)
                    }
                }
            }
        }

        // Security (PIN + Biometric + Auto-lock)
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
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Fingerprint / Face unlock", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = s.biometricEnabled, onCheckedChange = onSetBiometricEnabled)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Auto-lock after leaving app", style = MaterialTheme.typography.labelMedium, color = CasheroTheme.colors.textMuted)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0 to "Now", 60 to "1m", 300 to "5m", -1 to "Off").forEach { (sec, label) ->
                            FilterChip(
                                selected = s.autoLockTimeoutSeconds == sec,
                                onClick = { onSetAutoLockTimeout(sec) },
                                label = { Text(label) }
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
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

        // Custom Invoice Business Details
        item {
            var bizName by remember(s.businessName) { mutableStateOf(s.businessName) }
            var bizEmail by remember(s.businessEmail) { mutableStateOf(s.businessEmail) }
            var bizAddress by remember(s.businessAddress) { mutableStateOf(s.businessAddress) }
            var payDetails by remember(s.paymentDetails) { mutableStateOf(s.paymentDetails) }
            CasheroCard {
                SectionLabel("PDF Invoice Business Details")
                Spacer(Modifier.height(8.dp))
                Text(
                    "Printed on exported freelancer PDF invoices.",
                    style = MaterialTheme.typography.bodySmall,
                    color = CasheroTheme.colors.textMuted,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = bizName,
                    onValueChange = { bizName = it },
                    label = { Text("Business / Your Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = bizEmail,
                    onValueChange = { bizEmail = it },
                    label = { Text("Contact Email") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = bizAddress,
                    onValueChange = { bizAddress = it },
                    label = { Text("Address / Location") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = payDetails,
                    onValueChange = { payDetails = it },
                    label = { Text("Payment Details (Bank / IBAN / PayPal)") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { onSaveBusinessDetails(bizName, bizEmail, bizAddress, payDetails) },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Save Invoice Details")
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

        // App Updates (GitHub Releases)
        item {
            CasheroCard {
                SectionLabel("App Updates")
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            Icons.Rounded.SystemUpdate,
                            contentDescription = null,
                            tint = if (s.autoUpdateEnabled) CasheroTheme.colors.accent else CasheroTheme.colors.textMuted,
                            modifier = Modifier.size(22.dp),
                        )
                        Column {
                            Text("Auto-check for updates", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "Checks GitHub Releases (Cashero-app) on launch",
                                style = MaterialTheme.typography.bodySmall,
                                color = CasheroTheme.colors.textMuted,
                            )
                        }
                    }
                    Switch(
                        checked = s.autoUpdateEnabled,
                        onCheckedChange = onSetAutoUpdateEnabled,
                        modifier = Modifier.testTag("switch_auto_update"),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = buildString {
                        append("Installed: v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})")
                        if (!updateStatusMessage.isNullOrBlank()) {
                            append("  |  $updateStatusMessage")
                        }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = CasheroTheme.colors.textSecondary,
                )
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onCheckForUpdates,
                    enabled = !isCheckingUpdates,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().testTag("btn_check_updates"),
                ) {
                    if (isCheckingUpdates) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = CasheroTheme.colors.accent,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Checking...")
                    } else {
                        Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Check for Updates")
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

        item { Spacer(Modifier.height(104.dp)) }
    }

    if (showPinSetupDialog) {
        var pin by remember { mutableStateOf("") }
        var confirm by remember { mutableStateOf("") }
        var step by remember { mutableStateOf(0) } // 0 = enter, 1 = confirm
        var error by remember { mutableStateOf<String?>(null) }
        val activeValue = if (step == 0) pin else confirm
        AlertDialog(
            onDismissRequest = { showPinSetupDialog = false },
            title = { Text(if (step == 0) "Set 4-Digit PIN" else "Confirm 4-Digit PIN") },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        "• ".repeat(activeValue.length) + "○ ".repeat((4 - activeValue.length).coerceAtLeast(0)),
                        style = MaterialTheme.typography.headlineMedium,
                        color = CasheroTheme.colors.accent,
                    )
                    error?.let { Text(it, color = CasheroTheme.colors.red, style = MaterialTheme.typography.bodySmall) }
                    SecureNumericKeypad(
                        onDigit = { d ->
                            error = null
                            if (step == 0 && pin.length < 4) {
                                pin += d
                                if (pin.length == 4) step = 1
                            } else if (step == 1 && confirm.length < 4) {
                                confirm += d
                            }
                        },
                        onBackspace = {
                            if (step == 0 && pin.isNotEmpty()) pin = pin.dropLast(1)
                            else if (step == 1 && confirm.isNotEmpty()) confirm = confirm.dropLast(1)
                            else if (step == 1) step = 0
                        },
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = step == 1 && confirm.length == 4,
                    onClick = {
                        if (pin != confirm) {
                            error = "PINs did not match. Try again."
                            pin = ""
                            confirm = ""
                            step = 0
                        } else {
                            onSetupPin(pin)
                            showPinSetupDialog = false
                        }
                    }
                ) { Text("Save PIN") }
            },
            dismissButton = { TextButton(onClick = { showPinSetupDialog = false }) { Text("Cancel") } }
        )
    }
}
