package org.cashero.ai.ui.screens

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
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
import org.cashero.ai.ui.components.CodexBadgeTone
import org.cashero.ai.ui.components.CodexGroupedCard
import org.cashero.ai.ui.components.CodexHintBox
import org.cashero.ai.ui.components.CodexLineRow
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

private enum class AuthStep {
    WELCOME,
    EMAIL_FORM,
    ERROR,
}

@Composable
fun AuthScreen(
    onContinueAsGuest: () -> Unit = {},
    allowSilentSignIn: Boolean = false,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val c = CasheroTheme.colors

    var step by remember { mutableStateOf(AuthStep.WELCOME) }
    var authMode by remember { mutableIntStateOf(0) } // 0 = Sign in, 1 = Create account
    var isLoading by remember { mutableStateOf(false) }
    var errorInfo by remember { mutableStateOf<AuthErrorInfo?>(null) }
    var activeLegalDoc by remember { mutableStateOf<LegalDocType?>(null) }
    var showResetDialog by remember { mutableStateOf(false) }
    var emailForReset by remember { mutableStateOf("") }
    var statusNotice by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(allowSilentSignIn) {
        if (allowSilentSignIn) {
            context.findActivity()?.let { activity ->
                AuthService.attemptSilentGoogleSignIn(activity)
            }
        }
    }

    fun launchGoogleSignIn() {
        if (isLoading) return
        errorInfo = null
        statusNotice = null
        isLoading = true
        scope.launch {
            val err = AuthService.performInteractiveGoogleSignIn(
                context = context,
                activity = context.findActivity(),
            )
            if (err != null) {
                errorInfo = err
                step = AuthStep.ERROR
            }
            isLoading = false
        }
    }

    activeLegalDoc?.let { doc ->
        LegalReaderScreen(
            docType = doc,
            returnLabel = "Back to welcome",
            onBack = { activeLegalDoc = null },
        )
        return
    }

    when (step) {
        AuthStep.WELCOME -> {
            Surface(modifier = Modifier.fillMaxSize(), color = c.bg) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .safeDrawingPadding()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 420.dp)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(13.dp),
                    ) {
                        CodexArtBanner(
                            useLogo = true,
                            height = 154.dp,
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Welcome to Cashero",
                                style = MaterialTheme.typography.headlineLarge,
                                color = c.textPrimary,
                            )
                            Text(
                                text = "Track everyday spending, plan ahead and keep client work in one place.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = c.textSecondary,
                            )
                        }

                        CodexGroupedCard(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        ) {
                            CodexLineRow(
                                icon = Icons.Rounded.Lock,
                                title = "On this phone",
                                subtitle = "Guest data stays on this device.",
                                badgeTone = CodexBadgeTone.MINT,
                                showDividerBelow = true,
                            )
                            CodexLineRow(
                                icon = Icons.Rounded.Person,
                                title = "With an account",
                                subtitle = "Sync across devices and send feedback with Google or email.",
                                badgeTone = CodexBadgeTone.PEACH,
                                showDividerBelow = false,
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            CodexPrimaryButton(
                                text = "Continue as guest",
                                enabled = !isLoading,
                                onClick = onContinueAsGuest,
                                modifier = Modifier.testTag("continue_guest_button"),
                            )
                            CodexSoftButton(
                                text = if (isLoading) "Connecting to Google..." else "Continue with Google",
                                enabled = !isLoading,
                                onClick = { launchGoogleSignIn() },
                                modifier = Modifier.testTag("google_sign_in_button"),
                            )
                            TextButton(
                                enabled = !isLoading,
                                onClick = {
                                    errorInfo = null
                                    statusNotice = null
                                    step = AuthStep.EMAIL_FORM
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("open_email_auth_btn"),
                            ) {
                                Text(
                                    text = "Sign in or create account with email",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = c.accent,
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
                                    text = "Terms of service",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.textSecondary,
                                )
                            }
                            Text(
                                text = "·",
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
                                    text = "Privacy policy",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.textSecondary,
                                )
                            }
                        }
                    }
                }
            }
        }

        AuthStep.EMAIL_FORM -> {
            BackHandler {
                if (!isLoading) {
                    errorInfo = null
                    step = AuthStep.WELCOME
                }
            }
            EmailAuthView(
                authMode = authMode,
                isLoading = isLoading,
                errorInfo = errorInfo,
                statusNotice = statusNotice,
                onModeChange = { idx ->
                    if (!isLoading) {
                        authMode = idx
                        errorInfo = null
                        statusNotice = null
                    }
                },
                onBack = {
                    if (!isLoading) {
                        errorInfo = null
                        step = AuthStep.WELCOME
                    }
                },
                onSubmit = { name, email, password, confirmPassword ->
                    if (isLoading) return@EmailAuthView
                    errorInfo = null
                    statusNotice = null
                    isLoading = true
                    scope.launch {
                        val err = if (authMode == 1) {
                            AuthService.signUpWithEmail(name, email, password, confirmPassword)
                        } else {
                            AuthService.signInWithEmail(email, password)
                        }
                        if (err != null) {
                            errorInfo = err
                        }
                        isLoading = false
                    }
                },
                onForgotPassword = { currentEmail ->
                    emailForReset = currentEmail
                    showResetDialog = true
                },
                onContinueWithGoogle = { launchGoogleSignIn() },
                onOpenLegal = { activeLegalDoc = it },
            )
        }

        AuthStep.ERROR -> {
            BackHandler {
                errorInfo = null
                step = AuthStep.WELCOME
            }
            val err = errorInfo ?: AuthErrorInfo(
                title = "Couldn't connect to Google",
                message = "Your local entries are still here. Check your connection or continue on this phone.",
                diagnosticDetails = "Unknown error",
                showSupportDetails = true,
            )
            SignInErrorView(
                error = err,
                isLoading = isLoading,
                onRetry = {
                    errorInfo = null
                    step = AuthStep.WELCOME
                    launchGoogleSignIn()
                },
                onContinueAsGuest = onContinueAsGuest,
                onUseEmail = {
                    errorInfo = null
                    step = AuthStep.EMAIL_FORM
                },
            )
        }
    }

    if (showResetDialog) {
        PasswordResetDialog(
            initialEmail = emailForReset,
            onDismiss = { showResetDialog = false },
            onSent = { msg ->
                showResetDialog = false
                errorInfo = null
                statusNotice = msg
            },
        )
    }
}

@Composable
private fun EmailAuthView(
    authMode: Int,
    isLoading: Boolean,
    errorInfo: AuthErrorInfo?,
    statusNotice: String?,
    onModeChange: (Int) -> Unit,
    onBack: () -> Unit,
    onSubmit: (name: String, email: String, password: String, confirm: String) -> Unit,
    onForgotPassword: (String) -> Unit,
    onContinueWithGoogle: () -> Unit,
    onOpenLegal: (LegalDocType) -> Unit,
) {
    val c = CasheroTheme.colors
    val focusManager = LocalFocusManager.current
    val isSignUp = authMode == 1

    var displayName by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var confirmVisible by remember { mutableStateOf(false) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = c.accent,
        unfocusedBorderColor = c.border,
        cursorColor = c.accent,
        focusedTextColor = c.textPrimary,
        unfocusedTextColor = c.textPrimary,
        focusedContainerColor = c.card,
        unfocusedContainerColor = c.card,
    )

    fun triggerSubmit() {
        focusManager.clearFocus()
        onSubmit(displayName, email, password, confirmPassword)
    }

    Surface(modifier = Modifier.fillMaxSize(), color = c.bg) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .imePadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(13.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("email_auth_back_btn"),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = c.card,
                            modifier = Modifier.size(40.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Back",
                                    tint = c.textPrimary,
                                )
                            }
                        }
                    }
                    Text(
                        text = if (isSignUp) "Create account" else "Sign in",
                        style = MaterialTheme.typography.headlineSmall,
                        color = c.textPrimary,
                        modifier = Modifier.weight(1f),
                    )
                }

                Text(
                    text = if (isSignUp) {
                        "Use your email to create a private Cashero account."
                    } else {
                        "Enter your email and password to open your synced workspace."
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = c.textSecondary,
                )

                CodexSegmentedControl(
                    options = listOf("Sign in", "Create account"),
                    selectedIndex = authMode,
                    onSelect = { idx ->
                        confirmPassword = ""
                        onModeChange(idx)
                    },
                    testTagPrefix = "auth_mode",
                )

                CodexGroupedCard(contentPadding = PaddingValues(16.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
                        if (isSignUp) {
                            CodexLabeledField(label = "Name (optional)") {
                                OutlinedTextField(
                                    value = displayName,
                                    onValueChange = { displayName = it.take(80) },
                                    singleLine = true,
                                    enabled = !isLoading,
                                    shape = RoundedCornerShape(13.dp),
                                    colors = fieldColors,
                                    placeholder = { Text("Your name", color = c.textMuted) },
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
                        }

                        CodexLabeledField(label = "Email address") {
                            OutlinedTextField(
                                value = email,
                                onValueChange = { email = it.take(254) },
                                singleLine = true,
                                enabled = !isLoading,
                                shape = RoundedCornerShape(13.dp),
                                colors = fieldColors,
                                placeholder = { Text("you@example.com", color = c.textMuted) },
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
                        }

                        CodexLabeledField(label = "Password") {
                            OutlinedTextField(
                                value = password,
                                onValueChange = { password = it.take(128) },
                                singleLine = true,
                                enabled = !isLoading,
                                shape = RoundedCornerShape(13.dp),
                                colors = fieldColors,
                                placeholder = {
                                    Text(
                                        if (isSignUp) "At least 8 characters" else "Enter password",
                                        color = c.textMuted,
                                    )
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
                                            tint = c.textSecondary,
                                        )
                                    }
                                },
                                visualTransformation = if (passwordVisible) {
                                    VisualTransformation.None
                                } else {
                                    PasswordVisualTransformation()
                                },
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Password,
                                    imeAction = if (isSignUp) ImeAction.Next else ImeAction.Done,
                                ),
                                keyboardActions = KeyboardActions(
                                    onNext = { focusManager.moveFocus(FocusDirection.Down) },
                                    onDone = { triggerSubmit() },
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("auth_password_input"),
                            )
                        }

                        if (isSignUp) {
                            CodexLabeledField(label = "Confirm password") {
                                OutlinedTextField(
                                    value = confirmPassword,
                                    onValueChange = { confirmPassword = it.take(128) },
                                    singleLine = true,
                                    enabled = !isLoading,
                                    shape = RoundedCornerShape(13.dp),
                                    colors = fieldColors,
                                    placeholder = { Text("Repeat password", color = c.textMuted) },
                                    trailingIcon = {
                                        IconButton(
                                            onClick = { confirmVisible = !confirmVisible },
                                            modifier = Modifier.testTag("auth_confirm_visibility_btn"),
                                        ) {
                                            Icon(
                                                imageVector = if (confirmVisible) {
                                                    Icons.Rounded.VisibilityOff
                                                } else {
                                                    Icons.Rounded.Visibility
                                                },
                                                contentDescription = if (confirmVisible) "Hide confirm password" else "Show confirm password",
                                                tint = c.textSecondary,
                                            )
                                        }
                                    },
                                    visualTransformation = if (confirmVisible) {
                                        VisualTransformation.None
                                    } else {
                                        PasswordVisualTransformation()
                                    },
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Password,
                                        imeAction = ImeAction.Done,
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onDone = { triggerSubmit() },
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("auth_confirm_password_input"),
                                )
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                            ) {
                                TextButton(
                                    enabled = !isLoading,
                                    onClick = { onForgotPassword(email) },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("auth_forgot_password_btn"),
                                ) {
                                    Text(
                                        text = "Forgot password?",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = c.accent,
                                    )
                                }
                            }
                        }
                    }
                }

                if (!statusNotice.isNullOrBlank()) {
                    CodexHintBox(text = statusNotice)
                }

                errorInfo?.let { err ->
                    CodexHintBox(
                        text = "${err.title}: ${err.message}",
                        isWarning = true,
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CodexPrimaryButton(
                        text = when {
                            isLoading -> if (isSignUp) "Creating account..." else "Signing in..."
                            isSignUp -> "Create account"
                            else -> "Sign in"
                        },
                        enabled = !isLoading,
                        onClick = { triggerSubmit() },
                        modifier = Modifier.testTag("auth_email_submit_btn"),
                    )
                    CodexSoftButton(
                        text = "Continue with Google",
                        enabled = !isLoading,
                        onClick = onContinueWithGoogle,
                    )
                }

                Text(
                    text = "Next, you will review and accept our Terms of Service and Privacy Policy.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    TextButton(
                        onClick = { onOpenLegal(LegalDocType.TERMS) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("Terms of service", style = MaterialTheme.typography.bodySmall, color = c.accent)
                    }
                    TextButton(
                        onClick = { onOpenLegal(LegalDocType.PRIVACY) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("Privacy policy", style = MaterialTheme.typography.bodySmall, color = c.accent)
                    }
                }
            }
        }
    }
}

@Composable
private fun SignInErrorView(
    error: AuthErrorInfo,
    isLoading: Boolean,
    onRetry: () -> Unit,
    onContinueAsGuest: () -> Unit,
    onUseEmail: () -> Unit,
) {
    val context = LocalContext.current
    val c = CasheroTheme.colors
    var showDiagnostics by remember { mutableStateOf(false) }
    var copiedFeedback by remember { mutableStateOf(false) }

    Surface(modifier = Modifier.fillMaxSize(), color = c.bg) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(13.dp),
            ) {
                CodexArtBanner(
                    icon = Icons.Rounded.WifiOff,
                    height = 154.dp,
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = error.title,
                        style = MaterialTheme.typography.headlineLarge,
                        color = c.textPrimary,
                    )
                    Text(
                        text = error.message,
                        style = MaterialTheme.typography.bodyLarge,
                        color = c.textSecondary,
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CodexPrimaryButton(
                        text = "Try again",
                        enabled = !isLoading,
                        onClick = onRetry,
                        modifier = Modifier.testTag("google_sign_in_button"),
                    )
                    CodexSoftButton(
                        text = "Continue as guest",
                        enabled = !isLoading,
                        onClick = onContinueAsGuest,
                        modifier = Modifier.testTag("continue_guest_button"),
                    )
                    TextButton(
                        onClick = onUseEmail,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                    ) {
                        Text(
                            text = "Sign in with email instead",
                            color = c.accent,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }

                CodexGroupedCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { showDiagnostics = !showDiagnostics },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Support details",
                            style = MaterialTheme.typography.labelLarge,
                            color = c.textPrimary,
                        )
                        Icon(
                            imageVector = if (showDiagnostics) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (showDiagnostics) "Collapse" else "Expand",
                            tint = c.textSecondary,
                        )
                    }
                    AnimatedVisibility(visible = showDiagnostics) {
                        Column(
                            modifier = Modifier.padding(bottom = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = error.diagnosticDetails,
                                style = MaterialTheme.typography.bodySmall,
                                color = c.textSecondary,
                            )
                            TextButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(
                                        ClipData.newPlainText("Cashero Sign-In Error", error.diagnosticDetails)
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
                                Text(if (copiedFeedback) "Copied" else "Copy details")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CodexLabeledField(
    label: String,
    content: @Composable () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = CasheroTheme.colors.textPrimary,
        )
        Spacer(Modifier.height(5.dp))
        content()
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
                style = MaterialTheme.typography.titleLarge,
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
                    shape = RoundedCornerShape(13.dp),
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
