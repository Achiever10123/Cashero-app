package org.cashero.ai.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.cashero.ai.BuildConfig
import org.cashero.ai.data.AuthErrorInfo
import org.cashero.ai.domain.MoneyUtils
import org.cashero.ai.domain.SupportedCurrency
import org.cashero.ai.ui.CasheroUiState
import org.cashero.ai.ui.components.BiometricCapability
import org.cashero.ai.ui.components.BiometricHelper
import org.cashero.ai.ui.components.CodexBadgeTone
import org.cashero.ai.ui.components.CodexGroupedCard
import org.cashero.ai.ui.components.CodexHintBox
import org.cashero.ai.ui.components.CodexLineRow
import org.cashero.ai.ui.components.CodexPillChip
import org.cashero.ai.ui.components.CodexPrimaryButton
import org.cashero.ai.ui.components.CodexSegmentedControl
import org.cashero.ai.ui.components.CodexSoftButton
import org.cashero.ai.ui.components.UserAvatarCircle
import org.cashero.ai.ui.theme.CasheroTheme

private enum class SettingsSection(val title: String) {
    ACCOUNT("Account & sync"),
    CURRENCY("Currency & mode"),
    APPEARANCE("Appearance & feedback"),
    SECURITY("Privacy & security"),
    BACKUPS("Backups & export"),
    INVOICE("Invoice identity"),
    UPDATES("App updates"),
    DEMO("Demo workspace"),
}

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
    onSetupPin: (String) -> Unit,
    onSetBiometricEnabled: (Boolean) -> Unit = {},
    onSetHideBalances: (Boolean) -> Unit = {},
    onSetHapticFeedback: (Boolean) -> Unit = {},
    onTestHaptic: () -> Unit = {},
    onSetAutoLockTimeout: (Int) -> Unit = {},
    onSaveBusinessDetails: (name: String, email: String, address: String, payment: String) -> Unit = { _, _, _, _ -> },
    onExportBackupJson: () -> Unit,
    onRestoreBackupJson: () -> Unit,
    onExportCsv: () -> Unit,
    onSyncNow: () -> Unit = {},
    onSignOut: () -> Unit = {},
    onRequestSignIn: () -> Unit = {},
    onSaveCustomAvatar: (Uri) -> Unit = {},
    onRemoveCustomAvatar: () -> Unit = {},
    onChangePassword: suspend (current: String, next: String, confirm: String) -> AuthErrorInfo? = { _, _, _ -> null },
    isCheckingUpdates: Boolean = false,
    updateStatusMessage: String? = null,
    onSetAutoUpdateEnabled: (Boolean) -> Unit = {},
    onCheckForUpdates: () -> Unit = {},
) {
    val c = CasheroTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val s = state.settings
    val curr = SupportedCurrency.fromCode(s.currency)

    var activeSection by remember { mutableStateOf<SettingsSection?>(null) }
    var showPinSetupDialog by remember { mutableStateOf(false) }
    var showChangePasswordDialog by remember { mutableStateOf(false) }
    var biometricTestStatus by remember { mutableStateOf<String?>(null) }

    val biometricCapability = remember(context) { BiometricHelper.checkCapability(context) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onSaveCustomAvatar(uri)
        }
    }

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
            item(key = "settings_workspace_label") {
                SettingsGroupHeader("Workspace")
            }
            item(key = "settings_workspace_group") {
                CodexGroupedCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                    CodexLineRow(
                        icon = Icons.Rounded.CloudSync,
                        title = "Account & sync",
                        subtitle = if (state.isGuest) "Guest (on this phone only)" else state.userEmail.ifBlank { "Signed-in account" },
                        badgeTone = CodexBadgeTone.MINT,
                        showChevron = true,
                        showDividerBelow = true,
                        onClick = { activeSection = SettingsSection.ACCOUNT },
                    )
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
                        onClick = { activeSection = SettingsSection.APPEARANCE },
                    )
                }
            }

            item(key = "settings_security_label") {
                SettingsGroupHeader("Security & data")
            }
            item(key = "settings_security_group") {
                CodexGroupedCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                    CodexLineRow(
                        icon = Icons.Rounded.Lock,
                        title = "Privacy & security",
                        subtitle = if (s.biometricEnabled && biometricCapability == BiometricCapability.READY) {
                            "PIN + fingerprint/face unlock"
                        } else {
                            "Mandatory 4-digit PIN active"
                        },
                        badgeTone = CodexBadgeTone.MINT,
                        showChevron = true,
                        showDividerBelow = true,
                        onClick = { activeSection = SettingsSection.SECURITY },
                    )
                    CodexLineRow(
                        icon = Icons.Rounded.Backup,
                        title = "Backups & export",
                        subtitle = "Restorable JSON and CSV spreadsheet",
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
                        subtitle = if (s.demoMode) "Demo mode active" else "Explore safely with sample data",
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
                SettingsSection.ACCOUNT -> {
                    item(key = "sub_account") {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            CodexGroupedCard {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    UserAvatarCircle(
                                        bitmap = state.avatarBitmap,
                                        displayName = state.userDisplayName,
                                        isGuest = state.isGuest,
                                        size = 62.dp,
                                        showBorder = true,
                                        contentDescription = "Your profile picture",
                                    )
                                    Spacer(Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (state.isGuest) {
                                                "Guest (local)"
                                            } else {
                                                state.userDisplayName.ifBlank { "Cashero account" }
                                            },
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = c.textPrimary,
                                        )
                                        Text(
                                            text = if (!state.isGuest && state.userEmail.isNotBlank()) {
                                                state.userEmail
                                            } else {
                                                "Stored privately on this device"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = c.textSecondary,
                                        )
                                    }
                                }
                                Spacer(Modifier.height(14.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    CodexSoftButton(
                                        text = if (state.avatarBitmap != null) "Change photo" else "Add photo",
                                        icon = Icons.Rounded.PhotoLibrary,
                                        onClick = {
                                            photoPickerLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                        modifier = Modifier.weight(1f).testTag("settings_pick_avatar_btn"),
                                    )
                                    if (state.avatarBitmap != null) {
                                        CodexSoftButton(
                                            text = "Remove",
                                            icon = Icons.Rounded.DeleteOutline,
                                            onClick = onRemoveCustomAvatar,
                                            modifier = Modifier.weight(0.7f).testTag("settings_remove_avatar_btn"),
                                        )
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Photos are resized, metadata-stripped, and stored privately on your phone with no storage permission needed.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.textSecondary,
                                )
                            }

                            CodexHintBox(
                                text = "Your records are always saved on this phone first. Cloud sync is active when signed in.",
                            )

                            CodexGroupedCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
                                CodexLineRow(
                                    icon = Icons.Rounded.CloudSync,
                                    title = "Sync status",
                                    trailingText = state.syncStatus,
                                    trailingColor = if (state.syncStatus.startsWith("Sync error") || state.syncStatus.startsWith("Sync failed")) c.red else c.accent,
                                    badgeTone = CodexBadgeTone.MINT,
                                )
                            }

                            if (state.isEmailPasswordUser && !state.isGuest) {
                                CodexGroupedCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
                                    CodexLineRow(
                                        icon = Icons.Rounded.Password,
                                        title = "Change password",
                                        subtitle = "Email and password accounts only",
                                        badgeTone = CodexBadgeTone.LAVENDER,
                                        showChevron = true,
                                        onClick = { showChangePasswordDialog = true },
                                        modifier = Modifier.testTag("settings_change_password_btn"),
                                    )
                                }
                            }

                            if (state.isGuest) {
                                CodexPrimaryButton(
                                    text = "Sign in or create account",
                                    onClick = onRequestSignIn,
                                    modifier = Modifier.testTag("settings_sign_in_btn"),
                                )
                            } else {
                                CodexPrimaryButton(
                                    text = if (state.isSyncing) "Syncing..." else "Sync now",
                                    enabled = !state.isSyncing,
                                    onClick = onSyncNow,
                                    modifier = Modifier.testTag("sync_now_btn"),
                                )
                                CodexSoftButton(
                                    text = "Sign out",
                                    icon = Icons.AutoMirrored.Rounded.Logout,
                                    onClick = onSignOut,
                                    modifier = Modifier.testTag("sign_out_btn"),
                                )
                            }
                        }
                    }
                }

                SettingsSection.CURRENCY -> {
                    item(key = "sub_currency") {
                        var currencyMenuOpen by remember { mutableStateOf(false) }
                        var budgetInput by remember(s.monthlyBudgetMinor, s.currency) {
                            mutableStateOf(s.monthlyBudgetMinor?.let { MoneyUtils.minorToPlainInput(it, s.currency) }.orEmpty())
                        }
                        CodexGroupedCard {
                            ExposedDropdownMenuBox(currencyMenuOpen, { currencyMenuOpen = !currencyMenuOpen }) {
                                OutlinedTextField(
                                    value = "${curr.code} - ${curr.displayName} (${curr.symbol})",
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text("Currency") },
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(currencyMenuOpen) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .menuAnchor(MenuAnchorType.PrimaryNotEditable),
                                )
                                ExposedDropdownMenu(currencyMenuOpen, { currencyMenuOpen = false }) {
                                    SupportedCurrency.entries.forEach { option ->
                                        DropdownMenuItem(
                                            text = { Text("${option.code} - ${option.displayName} (${option.symbol})") },
                                            onClick = { onSetCurrency(option.code); currencyMenuOpen = false },
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(14.dp))
                            Text("Mode", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = c.textSecondary)
                            Spacer(Modifier.height(8.dp))
                            CodexSegmentedControl(
                                options = listOf("Personal", "Freelancer"),
                                selectedIndex = if (s.profile == "freelancer") 1 else 0,
                                onSelect = { onSetProfile(if (it == 1) "freelancer" else "personal") },
                            )
                            Spacer(Modifier.height(14.dp))
                            OutlinedTextField(
                                value = budgetInput,
                                onValueChange = { budgetInput = it },
                                label = { Text("Monthly budget (${curr.code})") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(Modifier.height(10.dp))
                            CodexPrimaryButton(
                                text = "Save monthly budget",
                                onClick = { onSetBudget(budgetInput) },
                            )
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
                                    text = "100% is the enlarged standard reading size. Pick smaller or bigger anytime.",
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
                                        Switch(
                                            checked = s.hapticFeedbackEnabled,
                                            onCheckedChange = onSetHapticFeedback,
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

                SettingsSection.SECURITY -> {
                    item(key = "sub_security") {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            CodexGroupedCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                                CodexLineRow(
                                    icon = Icons.Rounded.VisibilityOff,
                                    title = "Hide balances",
                                    subtitle = "Masks amounts on screens and widget",
                                    badgeTone = CodexBadgeTone.MINT,
                                    trailingContent = {
                                        Switch(checked = s.hideBalances, onCheckedChange = onSetHideBalances)
                                    },
                                )
                            }

                            CodexGroupedCard {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Rounded.Fingerprint,
                                        contentDescription = null,
                                        tint = c.accent,
                                        modifier = Modifier.size(22.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        "Biometric unlock",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = c.textPrimary,
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = BiometricHelper.statusMessage(biometricCapability),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.textSecondary,
                                )
                                Spacer(Modifier.height(10.dp))
                                CodexLineRow(
                                    title = "Fingerprint & face unlock",
                                    subtitle = if (biometricCapability == BiometricCapability.READY) {
                                        "Unlock Cashero with your fingerprint or face"
                                    } else {
                                        "Requires enrolled device biometrics"
                                    },
                                    trailingContent = {
                                        Switch(
                                            checked = s.biometricEnabled && biometricCapability == BiometricCapability.READY,
                                            enabled = biometricCapability == BiometricCapability.READY,
                                            onCheckedChange = onSetBiometricEnabled,
                                            modifier = Modifier.testTag("switch_biometric_unlock"),
                                        )
                                    },
                                )
                                if (biometricCapability == BiometricCapability.READY) {
                                    Spacer(Modifier.height(10.dp))
                                    CodexSoftButton(
                                        text = "Test biometric unlock",
                                        icon = Icons.Rounded.Fingerprint,
                                        onClick = {
                                            BiometricHelper.showPrompt(
                                                context = context,
                                                title = "Verify biometrics",
                                                subtitle = "Confirm fingerprint or face unlock works",
                                                negativeButtonText = "Cancel",
                                                onSuccess = {
                                                    biometricTestStatus = "Fingerprint or face verified successfully."
                                                },
                                                onError = { msg ->
                                                    biometricTestStatus = msg
                                                },
                                            )
                                        },
                                        modifier = Modifier.testTag("btn_test_biometric"),
                                    )
                                }
                                biometricTestStatus?.let { status ->
                                    Spacer(Modifier.height(8.dp))
                                    CodexHintBox(text = status)
                                }
                            }

                            CodexGroupedCard {
                                Text("Mandatory 4-digit PIN", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = c.textPrimary)
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "Your PIN is required to protect your money data on every launch and is stored with salted PBKDF2-SHA256 hashing.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.textSecondary,
                                )
                                Spacer(Modifier.height(12.dp))
                                Text("Auto-lock after leaving app", style = MaterialTheme.typography.labelLarge, color = c.textSecondary)
                                Spacer(Modifier.height(8.dp))
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(0 to "Now", 60 to "1 min", 300 to "5 min", -1 to "Off").forEach { (sec, label) ->
                                        CodexPillChip(
                                            text = label,
                                            selected = s.autoLockTimeoutSeconds == sec,
                                            onClick = { onSetAutoLockTimeout(sec) },
                                        )
                                    }
                                }
                                Spacer(Modifier.height(14.dp))
                                CodexSoftButton(
                                    text = "Change 4-digit PIN",
                                    icon = Icons.Rounded.Lock,
                                    onClick = { showPinSetupDialog = true },
                                    modifier = Modifier.testTag("btn_change_pin"),
                                )
                            }

                            if (state.isEmailPasswordUser && !state.isGuest) {
                                CodexGroupedCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
                                    CodexLineRow(
                                        icon = Icons.Rounded.Password,
                                        title = "Change account password",
                                        subtitle = "Requires your current password",
                                        badgeTone = CodexBadgeTone.LAVENDER,
                                        showChevron = true,
                                        onClick = { showChangePasswordDialog = true },
                                        modifier = Modifier.testTag("security_change_password_btn"),
                                    )
                                }
                            }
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
                                    "Formula-safe expense rows for Excel or Sheets. Use JSON above if you need a full restore.",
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
                                        Switch(
                                            checked = s.autoUpdateEnabled,
                                            onCheckedChange = onSetAutoUpdateEnabled,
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

    if (showPinSetupDialog) {
        var pin by remember { mutableStateOf("") }
        var confirm by remember { mutableStateOf("") }
        var step by remember { mutableStateOf(0) }
        var error by remember { mutableStateOf<String?>(null) }
        val activeValue = if (step == 0) pin else confirm
        AlertDialog(
            onDismissRequest = { showPinSetupDialog = false },
            containerColor = c.card,
            shape = RoundedCornerShape(22.dp),
            title = { Text(if (step == 0) "New 4-digit PIN" else "Confirm 4-digit PIN", fontWeight = FontWeight.Bold, color = c.textPrimary) },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        "• ".repeat(activeValue.length) + "○ ".repeat((4 - activeValue.length).coerceAtLeast(0)),
                        style = MaterialTheme.typography.headlineMedium,
                        color = c.accent,
                    )
                    error?.let { Text(it, color = c.red, style = MaterialTheme.typography.bodySmall) }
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
                TextButton(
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
                    },
                ) {
                    Text(
                        "Save PIN",
                        color = if (step == 1 && confirm.length == 4) c.accent else c.textMuted,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            dismissButton = { TextButton(onClick = { showPinSetupDialog = false }) { Text("Cancel", color = c.textSecondary) } },
        )
    }

    if (showChangePasswordDialog && state.isEmailPasswordUser && !state.isGuest) {
        var currentPw by remember { mutableStateOf("") }
        var newPw by remember { mutableStateOf("") }
        var confirmPw by remember { mutableStateOf("") }
        var showPw by remember { mutableStateOf(false) }
        var isSubmitting by remember { mutableStateOf(false) }
        var errorText by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = {
                if (!isSubmitting) showChangePasswordDialog = false
            },
            containerColor = c.card,
            shape = RoundedCornerShape(22.dp),
            title = { Text("Change password", fontWeight = FontWeight.Bold, color = c.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Re-enter your current password to verify your identity, then choose a new password of at least 8 characters.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                    )
                    OutlinedTextField(
                        value = currentPw,
                        onValueChange = { currentPw = it; errorText = null },
                        label = { Text("Current password") },
                        singleLine = true,
                        visualTransformation = if (showPw) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = {
                            IconButton(onClick = { showPw = !showPw }) {
                                Icon(
                                    if (showPw) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (showPw) "Hide passwords" else "Show passwords",
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("pw_current_input"),
                    )
                    OutlinedTextField(
                        value = newPw,
                        onValueChange = { newPw = it; errorText = null },
                        label = { Text("New password") },
                        singleLine = true,
                        visualTransformation = if (showPw) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth().testTag("pw_new_input"),
                    )
                    OutlinedTextField(
                        value = confirmPw,
                        onValueChange = { confirmPw = it; errorText = null },
                        label = { Text("Confirm new password") },
                        singleLine = true,
                        visualTransformation = if (showPw) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth().testTag("pw_confirm_input"),
                    )
                    errorText?.let { msg ->
                        CodexHintBox(text = msg, isWarning = true)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !isSubmitting,
                    onClick = {
                        isSubmitting = true
                        errorText = null
                        scope.launch {
                            val err = onChangePassword(currentPw, newPw, confirmPw)
                            isSubmitting = false
                            if (err == null) {
                                currentPw = ""
                                newPw = ""
                                confirmPw = ""
                                showChangePasswordDialog = false
                            } else {
                                errorText = err.message
                            }
                        }
                    },
                    modifier = Modifier.testTag("pw_submit_btn"),
                ) {
                    Text(
                        if (isSubmitting) "Updating..." else "Update password",
                        color = c.accent,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isSubmitting,
                    onClick = { showChangePasswordDialog = false },
                ) {
                    Text("Cancel", color = c.textSecondary)
                }
            },
        )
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
