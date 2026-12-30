package org.cashero.ai.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import org.cashero.ai.BuildConfig
import org.cashero.ai.domain.MoneyUtils
import org.cashero.ai.domain.SupportedCurrency
import org.cashero.ai.ui.CasheroUiState
import org.cashero.ai.ui.components.CodexBadgeTone
import org.cashero.ai.ui.components.CodexGroupedCard
import org.cashero.ai.ui.components.CodexHintBox
import org.cashero.ai.ui.components.CodexLineRow
import org.cashero.ai.ui.components.CodexPillChip
import org.cashero.ai.ui.components.CodexPrimaryButton
import org.cashero.ai.ui.components.CodexSegmentedControl
import org.cashero.ai.ui.components.CodexSoftButton
import org.cashero.ai.ui.components.StretchyCheckmark
import org.cashero.ai.ui.theme.CasheroTheme

private enum class SettingsSection(val title: String) {
    CURRENCY("Currency & mode"),
    APPEARANCE("Appearance & feedback"),
    BACKUPS("Backups & export"),
    INVOICE("Invoice identity"),
    UPDATES("App updates"),
    DEMO("Demo workspace"),
}

/**
 * App-level settings accessed from the More tab.
 * Profile, avatar, sync, sign-in/out, password, biometric, and PIN live in ProfileSettingsScreen.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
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
    onSetHideBalances: (Boolean) -> Unit = {},
    onSetHapticFeedback: (Boolean) -> Unit = {},
    onTestHaptic: () -> Unit = {},
    onSaveBusinessDetails: (name: String, email: String, address: String, payment: String) -> Unit = { _, _, _, _ -> },
    onExportBackupJson: () -> Unit,
    onRestoreBackupJson: () -> Unit,
    onExportCsv: () -> Unit,
    isCheckingUpdates: Boolean = false,
    updateStatusMessage: String? = null,
    onSetAutoUpdateEnabled: (Boolean) -> Unit = {},
    onCheckForUpdates: () -> Unit = {},
) {
    val c = CasheroTheme.colors
    val s = state.settings
    val curr = SupportedCurrency.fromCode(s.currency)

    var activeSection by remember { mutableStateOf<SettingsSection?>(null) }

    BackHandler(enabled = activeSection != null) {
        activeSection = null
    }

    val appearanceLabel = when {
        s.highContrast -> "High contrast"
        s.theme == "dark" -> "Dark"
        else -> "Light"
    }

    val textScaleChoices = remember {
        listOf(
            0.85f to "85%",
            1.0f to "100%",
            1.15f to "115%",
            1.30f to "130%",
            1.45f to "145%",
        )
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        val section = activeSection
        if (section == null) {
            item(key = "settings_prefs_label") {
                SettingsGroupHeader("Preferences")
            }
            item(key = "settings_prefs_group") {
                CodexGroupedCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                    CodexLineRow(
                        icon = Icons.Rounded.AccountBalanceWallet,
                        title = "Currency & mode",
                        subtitle = "${curr.code}, ${s.profile.replaceFirstChar { it.uppercase() }}",
                        badgeTone = CodexBadgeTone.PEACH,
                        showChevron = true,
                        showDividerBelow = true,
                        onClick = { activeSection = SettingsSection.CURRENCY },
                    )
                    CodexLineRow(
                        icon = Icons.Rounded.Palette,
                        title = "Appearance & feedback",
                        subtitle = "$appearanceLabel, ${(s.textScale * 100).toInt()}% text",
                        badgeTone = CodexBadgeTone.LAVENDER,
                        showChevron = true,
                        showDividerBelow = true,
                        onClick = { activeSection = SettingsSection.APPEARANCE },
                    )
                    CodexLineRow(
                        icon = Icons.Rounded.VisibilityOff,
                        title = "Hide balances",
                        subtitle = "Mask amounts on screens and widget",
                        badgeTone = CodexBadgeTone.MINT,
                        trailingContent = {
                            StretchyCheckmark(
                                checked = s.hideBalances,
                                onCheckedChange = onSetHideBalances,
                                description = "Hide balances",
                            )
                        },
                    )
                }
            }

            item(key = "settings_data_label") {
                SettingsGroupHeader("Data & invoices")
            }
            item(key = "settings_data_group") {
                CodexGroupedCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                    CodexLineRow(
                        icon = Icons.Rounded.Backup,
                        title = "Backups & export",
                        subtitle = "JSON backup and CSV spreadsheet",
                        badgeTone = CodexBadgeTone.PEACH,
                        showChevron = true,
                        showDividerBelow = true,
                        onClick = { activeSection = SettingsSection.BACKUPS },
                    )
                    CodexLineRow(
                        icon = Icons.Rounded.Description,
                        title = "Invoice identity",
                        subtitle = s.businessName.ifBlank { "Business details for PDF invoices" },
                        badgeTone = CodexBadgeTone.LAVENDER,
                        showChevron = true,
                        onClick = { activeSection = SettingsSection.INVOICE },
                    )
                }
            }

            item(key = "settings_app_label") {
                SettingsGroupHeader("App")
            }
            item(key = "settings_app_group") {
                CodexGroupedCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                    CodexLineRow(
                        icon = Icons.Rounded.SystemUpdate,
                        title = "App updates",
                        subtitle = "v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})",
                        badgeTone = CodexBadgeTone.MINT,
                        showChevron = true,
                        showDividerBelow = true,
                        onClick = { activeSection = SettingsSection.UPDATES },
                    )
                    CodexLineRow(
                        icon = Icons.Rounded.Science,
                        title = "Demo workspace",
                        subtitle = if (s.demoMode) "Demo mode active" else "Try sample data safely",
                        badgeTone = CodexBadgeTone.PEACH,
                        showChevron = true,
                        onClick = { activeSection = SettingsSection.DEMO },
                    )
                }
            }
        } else {
            item(key = "settings_sub_header") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    IconButton(onClick = { activeSection = null }) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to Settings",
                            tint = c.textPrimary,
                        )
                    }
                    Text(
                        text = section.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = c.textPrimary,
                    )
                }
            }

            when (section) {
                SettingsSection.CURRENCY -> {
                    item(key = "sub_currency") {
                        var currencyMenuOpen by remember { mutableStateOf(false) }
                        var draftCurrency by remember(s.currency) { mutableStateOf(s.currency) }
                        var draftProfile by remember(s.profile) { mutableStateOf(s.profile) }
                        var budgetInput by remember(s.monthlyBudgetMinor, s.currency) {
                            mutableStateOf(s.monthlyBudgetMinor?.let { MoneyUtils.minorToPlainInput(it, s.currency) }.orEmpty())
                        }
                        val selectedCurr = SupportedCurrency.fromCode(draftCurrency)
                        CodexGroupedCard {
                            ExposedDropdownMenuBox(currencyMenuOpen, { currencyMenuOpen = !currencyMenuOpen }) {
                                OutlinedTextField(
                                    value = "${selectedCurr.code} - ${selectedCurr.displayName} (${selectedCurr.symbol})",
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text("Currency") },
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(currencyMenuOpen) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
                                )
                                ExposedDropdownMenu(currencyMenuOpen, { currencyMenuOpen = false }) {
                                    SupportedCurrency.entries.forEach { option ->
                                        DropdownMenuItem(
                                            text = { Text("${option.code} - ${option.displayName} (${option.symbol})") },
                                            onClick = {
                                                draftCurrency = option.code
                                                currencyMenuOpen = false
                                            },
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(14.dp))
                            Text("Mode", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = c.textSecondary)
                            Spacer(Modifier.height(8.dp))
                            CodexSegmentedControl(
                                options = listOf("Personal", "Freelancer"),
                                selectedIndex = if (draftProfile == "freelancer") 1 else 0,
                                onSelect = { draftProfile = if (it == 1) "freelancer" else "personal" },
                            )
                            Spacer(Modifier.height(14.dp))
                            OutlinedTextField(
                                value = budgetInput,
                                onValueChange = { budgetInput = it },
                                label = { Text("Monthly budget (${selectedCurr.code})") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(Modifier.height(14.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                CodexSoftButton(
                                    text = "Cancel",
                                    onClick = { activeSection = null },
                                    modifier = Modifier.weight(0.8f),
                                )
                                CodexPrimaryButton(
                                    text = "Save changes",
                                    onClick = {
                                        if (draftCurrency != s.currency) onSetCurrency(draftCurrency)
                                        if (draftProfile != s.profile) onSetProfile(draftProfile)
                                        onSetBudget(budgetInput)
                                        activeSection = null
                                    },
                                    modifier = Modifier.weight(1.2f).testTag("settings_currency_save_btn"),
                                )
                            }
                        }
                    }
                }

                SettingsSection.APPEARANCE -> {
                    item(key = "sub_appearance") {
                        val selectedAppearanceIdx = when {
                            s.highContrast -> 2
                            s.theme == "dark" -> 1
                            else -> 0
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            CodexGroupedCard {
                                Text("Theme", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = c.textPrimary)
                                Spacer(Modifier.height(10.dp))
                                CodexSegmentedControl(
                                    options = listOf("Light", "Dark", "Contrast"),
                                    selectedIndex = selectedAppearanceIdx,
                                    onSelect = { idx ->
                                        when (idx) {
                                            0 -> {
                                                if (s.highContrast) onSetHighContrast(false)
                                                if (s.theme == "dark") onToggleTheme()
                                            }
                                            1 -> {
                                                if (s.highContrast) onSetHighContrast(false)
                                                if (s.theme != "dark") onToggleTheme()
                                            }
                                            2 -> onSetHighContrast(true)
                                        }
                                    },
                                    testTagPrefix = "appearance_mode",
                                )
                                Spacer(Modifier.height(14.dp))
                                Text("Text size", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = c.textPrimary)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "100% is the standard reading size. Pick smaller or bigger anytime.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.textSecondary,
                                )
                                Spacer(Modifier.height(8.dp))
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    textScaleChoices.forEach { (scale, label) ->
                                        CodexPillChip(
                                            text = label,
                                            selected = kotlin.math.abs(s.textScale - scale) < 0.01f,
                                            onClick = { onSetTextScale(scale) },
                                        )
                                    }
                                }
                            }

                            CodexGroupedCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                                CodexLineRow(
                                    icon = Icons.Rounded.Vibration,
                                    title = "Haptic feedback",
                                    subtitle = "Tactile pulse on taps and confirmations",
                                    badgeTone = CodexBadgeTone.LAVENDER,
                                    trailingContent = {
                                        StretchyCheckmark(
                                            checked = s.hapticFeedbackEnabled,
                                            onCheckedChange = onSetHapticFeedback,
                                            description = "Haptic feedback",
                                            modifier = Modifier.testTag("switch_haptic_feedback"),
                                        )
                                    },
                                )
                            }

                            CodexSoftButton(
                                text = "Test haptic pulse",
                                icon = Icons.Rounded.Vibration,
                                onClick = onTestHaptic,
                                modifier = Modifier.testTag("btn_test_haptic"),
                            )
                        }
                    }
                }

                SettingsSection.BACKUPS -> {
                    item(key = "sub_backups") {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            CodexGroupedCard {
                                Text("Full backup (JSON)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = c.textPrimary)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "Restorable copy of all expenses, income, budgets, goals, debts, and invoices.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.textSecondary,
                                )
                                Spacer(Modifier.height(12.dp))
                                CodexPrimaryButton(text = "Create JSON backup", onClick = onExportBackupJson)
                                Spacer(Modifier.height(8.dp))
                                CodexSoftButton(text = "Restore from JSON", onClick = onRestoreBackupJson)
                            }
                            CodexGroupedCard {
                                Text("Spreadsheet export (CSV)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = c.textPrimary)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "Formula-safe expense rows for Excel or Sheets. Use JSON above for a full restore.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.textSecondary,
                                )
                                Spacer(Modifier.height(12.dp))
                                CodexSoftButton(text = "Export expenses CSV", onClick = onExportCsv)
                            }
                        }
                    }
                }

                SettingsSection.INVOICE -> {
                    item(key = "sub_invoice") {
                        var bizName by remember(s.businessName) { mutableStateOf(s.businessName) }
                        var bizEmail by remember(s.businessEmail) { mutableStateOf(s.businessEmail) }
                        var bizAddress by remember(s.businessAddress) { mutableStateOf(s.businessAddress) }
                        var payDetails by remember(s.paymentDetails) { mutableStateOf(s.paymentDetails) }
                        CodexGroupedCard {
                            Text("PDF invoice details", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = c.textPrimary)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Shown as your sender header on exported freelancer PDF invoices.",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.textSecondary,
                            )
                            Spacer(Modifier.height(12.dp))
                            OutlinedTextField(bizName, { bizName = it }, label = { Text("Business or your name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(bizEmail, { bizEmail = it }, label = { Text("Contact email") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(bizAddress, { bizAddress = it }, label = { Text("Address or location") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(payDetails, { payDetails = it }, label = { Text("Payment details (IBAN, bank, PayPal)") }, minLines = 2, maxLines = 3, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(12.dp))
                            CodexPrimaryButton(
                                text = "Save invoice details",
                                onClick = { onSaveBusinessDetails(bizName, bizEmail, bizAddress, payDetails) },
                            )
                        }
                    }
                }

                SettingsSection.UPDATES -> {
                    item(key = "sub_updates") {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            CodexGroupedCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
                                CodexLineRow(
                                    icon = Icons.Rounded.SystemUpdate,
                                    title = "Auto-check for updates",
                                    subtitle = "Checks GitHub Releases on launch",
                                    badgeTone = CodexBadgeTone.MINT,
                                    showDividerBelow = true,
                                    trailingContent = {
                                        StretchyCheckmark(
                                            checked = s.autoUpdateEnabled,
                                            onCheckedChange = onSetAutoUpdateEnabled,
                                            description = "Auto-check for updates",
                                            modifier = Modifier.testTag("switch_auto_update"),
                                        )
                                    },
                                )
                                CodexLineRow(
                                    title = "Installed version",
                                    trailingText = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                                )
                            }
                            if (!updateStatusMessage.isNullOrBlank()) {
                                CodexHintBox(text = updateStatusMessage)
                            }
                            CodexSoftButton(
                                text = if (isCheckingUpdates) "Checking..." else "Check for updates",
                                enabled = !isCheckingUpdates,
                                icon = if (isCheckingUpdates) null else Icons.Rounded.SystemUpdate,
                                onClick = onCheckForUpdates,
                                modifier = Modifier.testTag("btn_check_updates"),
                            )
                            if (isCheckingUpdates) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = c.accent)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Contacting release server...", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                                }
                            }
                        }
                    }
                }

                SettingsSection.DEMO -> {
                    item(key = "sub_demo") {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            CodexHintBox(
                                text = "Demo mode uses a separate sandbox with sample records. Your real finances are never changed.",
                            )
                            if (s.demoMode) {
                                CodexPrimaryButton(text = "Exit demo mode", onClick = onExitDemo)
                                CodexSoftButton(text = "Reset sample data", onClick = onResetDemo)
                            } else {
                                CodexPrimaryButton(text = "Explore demo workspace", onClick = onEnterDemo)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsGroupHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = CasheroTheme.colors.textSecondary,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
}
