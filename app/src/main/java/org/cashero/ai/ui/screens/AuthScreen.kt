package org.cashero.ai.ui.screens

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.cashero.ai.data.AuthErrorInfo
import org.cashero.ai.data.AuthService
import org.cashero.ai.ui.components.CodexArtBanner
import org.cashero.ai.ui.components.CodexGroupedCard
import org.cashero.ai.ui.components.CodexHintBox
import org.cashero.ai.ui.components.CodexPrimaryButton
import org.cashero.ai.ui.components.CodexSegmentedControl
import org.cashero.ai.ui.components.CodexSoftButton
import org.cashero.ai.ui.theme.CasheroTheme

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

suspend fun signOutOfFirebase(context: Context) {
    AuthService.signOut(context)
}

@Composable
fun AuthScreen(
    onContinueAsGuest: () -> Unit = {},
    allowSilentSignIn: Boolean = true,
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val c = CasheroTheme.colors

    var authMode by remember { mutableIntStateOf(0) } // 0 = Sign in, 1 = Create account
    var displayName by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var confirmPasswordVisible by remember { mutableStateOf(false) }

    var isLoading by remember { mutableStateOf(false) }
    var loadingLabel by remember { mutableStateOf("Signing in...") }
    var errorInfo by remember { mutableStateOf<AuthErrorInfo?>(null) }
    var statusNotice by remember { mutableStateOf<String?>(null) }
    var showDiagnostics by remember { mutableStateOf(false) }
    var copiedFeedback by remember { mutableStateOf(false) }
    var showResetDialog by remember { mutableStateOf(false) }
    var activeLegalDoc by remember { mutableStateOf<LegalDocType?>(null) }

    val isSignUp = authMode == 1

    LaunchedEffect(allowSilentSignIn) {
        if (allowSilentSignIn) {
            context.findActivity()?.let { activity ->
                AuthService.attemptSilentGoogleSignIn(activity)
            }
        }
    }

    fun submitEmailAuth() {
        if (isLoading) return
        focusManager.clearFocus()
        errorInfo = null
        statusNotice = null
        showDiagnostics = false
        copiedFeedback = false
        isLoading = true
        loadingLabel = if (isSignUp) "Creating account..." else "Signing in..."
        scope.launch {
            val result = if (isSignUp) {
                AuthService.signUpWithEmail(
                    displayName = displayName,
                    email = email,
                    password = password,
                    confirmPassword = confirmPassword,
                )
            } else {
                AuthService.signInWithEmail(email = email, password = password)
            }
            if (result == null) {
                // Clear sensitive password inputs immediately after success.
                password = ""
                confirmPassword = ""
            } else {
                errorInfo = result
            }
            isLoading = false
        }
    }

    fun launchGoogleSignIn() {
        if (isLoading) return
        focusManager.clearFocus()
        errorInfo = null
        statusNotice = null
        showDiagnostics = false
        copiedFeedback = false
        isLoading = true
        loadingLabel = "Signing in with Google..."
        scope.launch {
            errorInfo = AuthService.performInteractiveGoogleSignIn(
                context = context,
                activity = context.findActivity(),
            )
            isLoading = false
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = c.accent,
        unfocusedBorderColor = c.border,
        focusedLabelColor = c.accent,
        unfocusedLabelColor = c.textSecondary,
        cursorColor = c.accent,
        focusedTextColor = c.textPrimary,
        unfocusedTextColor = c.textPrimary,
        focusedContainerColor = c.cardAlt,
        unfocusedContainerColor = c.cardAlt,
    )

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = c.bg,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 440.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                CodexArtBanner(
                    useLogo = true,
                    height = 136.dp,
                )

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = if (isSignUp) "Create your account" else "Welcome to Cashero",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = c.textPrimary,
                    )
                    Text(
                        text = if (isSignUp) {
                            "Sign up with email or Google to keep your budgets and records ready everywhere."
                        } else {
                            "Sign in with email or Google to track spending, limits, and income in one calm workspace."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.textSecondary,
                    )
                }

                CodexSegmentedControl(
                    options = listOf("Sign in", "Create account"),
                    selectedIndex = authMode,
                    onSelect = { idx ->
                        if (authMode != idx && !isLoading) {
                            authMode = idx
                            errorInfo = null
                            statusNotice = null
                            showDiagnostics = false
                            confirmPassword = ""
                        }
                    },
                    testTagPrefix = "auth_mode",
                )

                CodexGroupedCard(
                    contentPadding = PaddingValues(16.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (isSignUp) {
                            OutlinedTextField(
                                value = displayName,
                                onValueChange = { displayName = it.take(80) },
                                label = { Text("Name (optional)") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Person, contentDescription = null)
                                },
                                singleLine = true,
                                enabled = !isLoading,
                                shape = RoundedCornerShape(14.dp),
                                colors = fieldColors,
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.Words,
                                    imeAction = ImeAction.Next,
                                ),
                                keyboardActions = KeyboardActions(
                                    onNext = { focusManager.moveFocus(FocusDirection.Down) },
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("auth_name_input"),
                            )
                        }

                        OutlinedTextField(
                            value = email,
                            onValueChange = { email = it.take(254) },
                            label = { Text("Email address") },
                            leadingIcon = {
                                Icon(Icons.Rounded.Email, contentDescription = null)
                            },
                            singleLine = true,
                            enabled = !isLoading,
                            shape = RoundedCornerShape(14.dp),
                            colors = fieldColors,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Email,
                                imeAction = ImeAction.Next,
                            ),
                            keyboardActions = KeyboardActions(
                                onNext = { focusManager.moveFocus(FocusDirection.Down) },
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("auth_email_input"),
                        )

                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it.take(128) },
                            label = { Text("Password") },
                            leadingIcon = {
                                Icon(Icons.Rounded.Lock, contentDescription = null)
                            },
                            trailingIcon = {
                                IconButton(
                                    onClick = { passwordVisible = !passwordVisible },
                                    modifier = Modifier.testTag("auth_password_visibility_btn"),
                                ) {
                                    Icon(
                                        imageVector = if (passwordVisible) {
                                            Icons.Rounded.VisibilityOff
                                        } else {
                                            Icons.Rounded.Visibility
                                        },
                                        contentDescription = if (passwordVisible) "Hide password" else "Show password",
                                    )
                                }
                            },
                            visualTransformation = if (passwordVisible) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            singleLine = true,
                            enabled = !isLoading,
                            shape = RoundedCornerShape(14.dp),
                            colors = fieldColors,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = if (isSignUp) ImeAction.Next else ImeAction.Done,
                            ),
                            keyboardActions = KeyboardActions(
                                onNext = { focusManager.moveFocus(FocusDirection.Down) },
                                onDone = { submitEmailAuth() },
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("auth_password_input"),
                        )

                        if (isSignUp) {
                            OutlinedTextField(
                                value = confirmPassword,
                                onValueChange = { confirmPassword = it.take(128) },
                                label = { Text("Confirm password") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Lock, contentDescription = null)
                                },
                                trailingIcon = {
                                    IconButton(
                                        onClick = { confirmPasswordVisible = !confirmPasswordVisible },
                                        modifier = Modifier.testTag("auth_confirm_visibility_btn"),
                                    ) {
                                        Icon(
                                            imageVector = if (confirmPasswordVisible) {
                                                Icons.Rounded.VisibilityOff
                                            } else {
                                                Icons.Rounded.Visibility
                                            },
                                            contentDescription = if (confirmPasswordVisible) "Hide confirm password" else "Show confirm password",
                                        )
                                    }
                                },
                                visualTransformation = if (confirmPasswordVisible) {
                                    VisualTransformation.None
                                } else {
                                    PasswordVisualTransformation()
                                },
                                singleLine = true,
                                enabled = !isLoading,
                                shape = RoundedCornerShape(14.dp),
                                colors = fieldColors,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Password,
                                    imeAction = ImeAction.Done,
                                ),
                                keyboardActions = KeyboardActions(
                                    onDone = { submitEmailAuth() },
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("auth_confirm_password_input"),
                            )
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                            ) {
                                TextButton(
                                    enabled = !isLoading,
                                    onClick = { showResetDialog = true },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("auth_forgot_password_btn"),
                                ) {
                                    Text(
                                        text = "Forgot password?",
                                        color = c.accent,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }

                        if (!statusNotice.isNullOrBlank()) {
                            CodexHintBox(text = statusNotice.orEmpty())
                        }

                        errorInfo?.let { err ->
                            CodexHintBox(
                                text = "${err.title}: ${err.message}",
                                isWarning = true,
                                icon = Icons.Rounded.ErrorOutline,
                            )
                            if (err.showSupportDetails) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    TextButton(
                                        onClick = { showDiagnostics = !showDiagnostics },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    ) {
                                        Text(
                                            if (showDiagnostics) "Hide details" else "Support details",
                                            color = c.accent,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                    TextButton(
                                        onClick = {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                            cm?.setPrimaryClip(
                                                ClipData.newPlainText("Cashero Sign-In Error", err.diagnosticDetails)
                                            )
                                            copiedFeedback = true
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("copy_auth_error_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ContentCopy,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(if (copiedFeedback) "Copied" else "Copy")
                                    }
                                }
                                if (showDiagnostics) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = c.cardAlt,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(
                                            text = err.diagnosticDetails,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = c.textSecondary,
                                            modifier = Modifier.padding(12.dp),
                                        )
                                    }
                                }
                            }
                        }

                        CodexPrimaryButton(
                            text = when {
                                isLoading -> loadingLabel
                                isSignUp -> "Create account"
                                else -> "Sign in with email"
                            },
                            enabled = !isLoading,
                            onClick = { submitEmailAuth() },
                            modifier = Modifier.testTag("auth_email_submit_btn"),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    HorizontalDivider(modifier = Modifier.weight(1f), color = c.border)
                    Text(
                        text = "or",
                        style = MaterialTheme.typography.labelMedium,
                        color = c.textSecondary,
                    )
                    HorizontalDivider(modifier = Modifier.weight(1f), color = c.border)
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CodexSoftButton(
                        text = "Continue with Google",
                        icon = Icons.Rounded.AccountCircle,
                        enabled = !isLoading,
                        onClick = { launchGoogleSignIn() },
                        modifier = Modifier.testTag("google_sign_in_button"),
                    )
                    TextButton(
                        enabled = !isLoading,
                        onClick = onContinueAsGuest,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("continue_guest_button"),
                    ) {
                        Text(
                            text = "Continue as guest on this device",
                            color = c.textSecondary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = { activeLegalDoc = LegalDocType.TERMS },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("auth_terms_link_btn"),
                    ) {
                        Text(
                            text = "Terms of Service",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.accent,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    Text(
                        text = "and",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                    )
                    TextButton(
                        onClick = { activeLegalDoc = LegalDocType.PRIVACY },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("auth_privacy_link_btn"),
                    ) {
                        Text(
                            text = "Privacy Policy",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.accent,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }

    if (showResetDialog) {
        PasswordResetDialog(
            initialEmail = email,
            onDismiss = { showResetDialog = false },
            onSent = { sentMessage ->
                showResetDialog = false
                errorInfo = null
                statusNotice = sentMessage
            },
        )
    }

    activeLegalDoc?.let { doc ->
        LegalDocumentDialog(
            docType = doc,
            onDismiss = { activeLegalDoc = null },
        )
    }
}

@Composable
private fun PasswordResetDialog(
    initialEmail: String,
    onDismiss: () -> Unit,
    onSent: (String) -> Unit,
) {
    val c = CasheroTheme.colors
    val scope = rememberCoroutineScope()
    var resetEmail by remember { mutableStateOf(initialEmail) }
    var sending by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!sending) onDismiss() },
        containerColor = c.card,
        shape = RoundedCornerShape(22.dp),
        title = {
            Text(
                text = "Reset password",
                fontWeight = FontWeight.Bold,
                color = c.textPrimary,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Enter your email address and we will send a password reset link if an account exists.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                )
                OutlinedTextField(
                    value = resetEmail,
                    onValueChange = {
                        resetEmail = it.take(254)
                        localError = null
                    },
                    label = { Text("Email address") },
                    singleLine = true,
                    enabled = !sending,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        imeAction = ImeAction.Done,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reset_password_email_input"),
                )
                localError?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.red,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !sending,
                onClick = {
                    sending = true
                    localError = null
                    scope.launch {
                        val err = AuthService.sendPasswordReset(resetEmail)
                        sending = false
                        if (err == null) {
                            onSent("If an account exists for that email, a reset link has been sent.")
                        } else {
                            localError = err.message
                        }
                    }
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("reset_password_send_btn"),
            ) {
                Text(
                    text = if (sending) "Sending..." else "Send link",
                    color = c.accent,
                    fontWeight = FontWeight.Bold,
                )
            }
        },
        dismissButton = {
            TextButton(
                enabled = !sending,
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(
                    text = "Cancel",
                    color = c.textSecondary,
                )
            }
        },
    )
}
