package org.cashero.ai.ui.screens

import android.net.Uri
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
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import org.cashero.ai.data.AuthErrorInfo
import org.cashero.ai.data.financialRecordCount
import org.cashero.ai.ui.CasheroUiState
import org.cashero.ai.ui.components.BiometricCapability
import org.cashero.ai.ui.components.BiometricHelper
import org.cashero.ai.ui.components.CodexBadgeTone
import org.cashero.ai.ui.components.CodexGroupedCard
import org.cashero.ai.ui.components.CodexHintBox
import org.cashero.ai.ui.components.CodexLineRow
import org.cashero.ai.ui.components.CodexPillChip
import org.cashero.ai.ui.components.CodexPrimaryButton
import org.cashero.ai.ui.components.CodexSoftButton
import org.cashero.ai.ui.components.StretchyCheckmark
import org.cashero.ai.ui.components.UserAvatarCircle
import org.cashero.ai.ui.theme.CasheroTheme

/**
 * Dedicated profile settings screen opened from the Dashboard header profile photo.
 * Holds account-specific controls: avatar, sync, sign in/out, email password change,
 * biometric unlock (fingerprint & face), and mandatory PIN management.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileSettingsScreen(
    state: CasheroUiState,
    onSetupPin: (String) -> Unit,
    onSetBiometricEnabled: (Boolean) -> Unit,
    onSetAutoLockTimeout: (Int) -> Unit,
    onSyncNow: () -> Unit,
    onSignOut: () -> Unit,
    onRequestSignIn: () -> Unit,
    onSaveCustomAvatar: (Uri) -> Unit,
    onRemoveCustomAvatar: () -> Unit,
    onChangePassword: suspend (current: String, next: String, confirm: String) -> AuthErrorInfo?,
    onSendPasswordResetEmail: suspend () -> AuthErrorInfo? = { null },
    pendingSyncCount: Int = 0,
    onExportBackupJson: () -> Unit = {},
    onDeleteAccount: suspend (password: String?) -> AuthErrorInfo? = { null },
) {
    val c = CasheroTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val s = state.settings

    var showPinSetupDialog by remember { mutableStateOf(false) }
    var showChangePasswordDialog by remember { mutableStateOf(false) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }
    var biometricTestStatus by remember { mutableStateOf<String?>(null) }
    val guestRecordCount = remember(state.workspace) { state.workspace.financialRecordCount() }

    val biometricCapability = remember(context) { BiometricHelper.checkCapability(context) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onSaveCustomAvatar(uri)
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "profile_header_card") {
            CodexGroupedCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    UserAvatarCircle(
                        bitmap = state.avatarBitmap,
                        displayName = state.userDisplayName,
                        isGuest = state.isGuest,
                        size = 66.dp,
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
                                "Stored privately on this phone"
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
                            modifier = Modifier.weight(0.75f).testTag("settings_remove_avatar_btn"),
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (state.isGuest) {
                        "Photos are resized, metadata-stripped, and stored privately on your phone."
                    } else {
                        "Photos are resized, metadata-stripped, and synced to your account automatically."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = c.textSecondary,
                )
            }
        }

        item(key = "profile_account_section") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Account & sync",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = c.textSecondary,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                CodexGroupedCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
                    CodexLineRow(
                        icon = Icons.Rounded.CloudSync,
                        title = "Sync status",
                        subtitle = when {
                            state.isGuest && guestRecordCount > 0 ->
                                "$guestRecordCount local item${if (guestRecordCount == 1) "" else "s"} not backed up yet"
                            !state.isGuest && pendingSyncCount > 0 ->
                                "$pendingSyncCount change${if (pendingSyncCount == 1) "" else "s"} queued to retry automatically when online"
                            else -> null
                        },
                        trailingText = state.syncStatus,
                        trailingColor = if (state.syncStatus.startsWith("Sync error") || state.syncStatus.startsWith("Sync failed")) c.red else c.accent,
                        badgeTone = CodexBadgeTone.MINT,
                    )
                }
                if (state.isGuest) {
                    CodexPrimaryButton(
                        text = "Sign in or create account",
                        onClick = onRequestSignIn,
                        modifier = Modifier.testTag("settings_sign_in_btn"),
                    )
                    if (guestRecordCount > 0) {
                        CodexSoftButton(
                            text = "Export backup (JSON)",
                            onClick = onExportBackupJson,
                            modifier = Modifier.testTag("guest_export_backup_btn"),
                        )
                    }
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

        if (state.isEmailPasswordUser && !state.isGuest) {
            item(key = "profile_password_section") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Password",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = c.textSecondary,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                    CodexGroupedCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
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
            }
        }

        item(key = "profile_security_section") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Security & lock",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = c.textSecondary,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )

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
                            StretchyCheckmark(
                                checked = s.biometricEnabled && biometricCapability == BiometricCapability.READY,
                                enabled = biometricCapability == BiometricCapability.READY,
                                onCheckedChange = onSetBiometricEnabled,
                                description = "Fingerprint and face unlock",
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
                        "Required on every app launch and stored with salted PBKDF2-SHA256 hashing.",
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
            }
        }

        if (!state.isGuest) {
            item(key = "profile_danger_zone") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Danger zone",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = c.red,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                    CodexGroupedCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
                        CodexLineRow(
                            icon = Icons.Rounded.DeleteOutline,
                            title = "Delete account & data",
                            subtitle = "Permanently deletes your cloud records, profile, and login",
                            badgeTone = CodexBadgeTone.PEACH,
                            showChevron = true,
                            onClick = { showDeleteAccountDialog = true },
                            modifier = Modifier.testTag("settings_delete_account_btn"),
                        )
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
            onDismissRequest = { if (!isSubmitting) showChangePasswordDialog = false },
            containerColor = c.card,
            shape = RoundedCornerShape(22.dp),
            title = { Text("Change password", fontWeight = FontWeight.Bold, color = c.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Enter your current password to verify your identity, then choose a new password of at least 8 characters.",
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
                    var resetNotice by remember { mutableStateOf<String?>(null) }
                    TextButton(
                        enabled = !isSubmitting,
                        onClick = {
                            isSubmitting = true
                            errorText = null
                            resetNotice = null
                            scope.launch {
                                val err = onSendPasswordResetEmail()
                                isSubmitting = false
                                if (err == null) {
                                    resetNotice = "Recovery email sent to ${state.userEmail}."
                                } else {
                                    errorText = err.message
                                }
                            }
                        },
                        modifier = Modifier.testTag("pw_forgot_send_email_btn"),
                    ) {
                        Text(
                            "Forgot current password? Send reset email",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.accent,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    resetNotice?.let { notice ->
                        CodexHintBox(text = notice)
                    }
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

    if (showDeleteAccountDialog && !state.isGuest) {
        var confirmText by remember { mutableStateOf("") }
        var password by remember { mutableStateOf("") }
        var isDeleting by remember { mutableStateOf(false) }
        var errorText by remember { mutableStateOf<String?>(null) }
        val readyToDelete = confirmText.trim().equals("DELETE", ignoreCase = true) &&
            (!state.isEmailPasswordUser || password.isNotBlank())

        AlertDialog(
            onDismissRequest = { if (!isDeleting) showDeleteAccountDialog = false },
            containerColor = c.card,
            shape = RoundedCornerShape(22.dp),
            title = { Text("Delete account permanently?", fontWeight = FontWeight.Bold, color = c.red) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "This permanently removes all your cloud transactions, budgets, invoices, AI chat history, alerts, profile photo, and your login account. This cannot be undone.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                    )
                    if (state.isEmailPasswordUser) {
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it; errorText = null },
                            label = { Text("Current password") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            modifier = Modifier.fillMaxWidth().testTag("delete_account_password_input"),
                        )
                    }
                    OutlinedTextField(
                        value = confirmText,
                        onValueChange = { confirmText = it; errorText = null },
                        label = { Text("Type DELETE to confirm") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("delete_account_confirm_input"),
                    )
                    errorText?.let { msg ->
                        CodexHintBox(text = msg, isWarning = true)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = readyToDelete && !isDeleting,
                    onClick = {
                        isDeleting = true
                        errorText = null
                        scope.launch {
                            val err = onDeleteAccount(password.takeIf { state.isEmailPasswordUser })
                            isDeleting = false
                            if (err == null) {
                                showDeleteAccountDialog = false
                            } else {
                                errorText = err.message
                            }
                        }
                    },
                    modifier = Modifier.testTag("delete_account_submit_btn"),
                ) {
                    Text(
                        if (isDeleting) "Deleting..." else "Delete permanently",
                        color = if (readyToDelete && !isDeleting) c.red else c.textMuted,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isDeleting,
                    onClick = { showDeleteAccountDialog = false },
                ) {
                    Text("Cancel", color = c.textSecondary)
                }
            },
        )
    }
}
