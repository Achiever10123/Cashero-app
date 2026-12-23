package org.cashero.ai.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.cashero.ai.BuildConfig
import org.cashero.ai.ui.components.CasheroCard
import org.cashero.ai.ui.components.SectionLabel
import org.cashero.ai.ui.theme.CasheroTheme

private data class FaqItem(
    val question: String,
    val answer: String,
)

private val HELP_FAQS = listOf(
    FaqItem(
        "How does Quick Add & Smart Parse work?",
        "Tap the Quick Add button on Home or History. Type a natural sentence like \"spent \$25 on coffee yesterday #work\" and tap Parse Entry to auto-fill amount, category, date, and tags. Cashero also learns categories from your past notes."
    ),
    FaqItem(
        "How do Budget Limit Alerts & Notifications work?",
        "Open More → Budget Limits & Alerts to set your overall monthly limit, per-category limits, and warning threshold (70%, 80%, 90%, or 100%). When spending crosses a limit or looks unusually large (>3× typical), Cashero records an alert and can send a system notification."
    ),
    FaqItem(
        "What else triggers notifications?",
        "In addition to budget limits, Cashero can alert you about unusual expenses, recurring bills due soon, overdue freelancer invoices, 50% and 100% savings goal milestones, and weekly spending check-ins."
    ),
    FaqItem(
        "Where is my financial data stored?",
        "Your transactions, goals, invoices, and settings are stored privately on your device inside Cashero's local database. Use Settings → Backup JSON or Export CSV anytime to save a copy or transfer to another device."
    ),
    FaqItem(
        "How does PIN Lock & Recovery work?",
        "Turn on 4-digit PIN lock in Settings > Security. Cashero hashes your PIN with PBKDF2-SHA256 and generates a 12-word recovery phrase, so write it down safely in case you forget your PIN."
    ),
    FaqItem(
        "What is Demo Mode?",
        "Demo Mode loads sample expenses, goals, and freelancer invoices into a separate sandbox so you can explore charts and features without affecting your real records. Exit anytime from the top yellow banner."
    ),
)

@Composable
fun HelpScreen(
    isGuest: Boolean = false,
    onRequestSignIn: () -> Unit = {},
    onSubmitFeedback: suspend (category: String, subject: String, message: String) -> Result<String> = { _, _, _ ->
        Result.failure(IllegalStateException("Feedback service unavailable."))
    },
) {
    val scope = rememberCoroutineScope()
    var expandedIndex by remember { mutableStateOf<Int?>(0) }
    var activeLegalDoc by remember { mutableStateOf<String?>(null) }
    var showFeedbackDialog by remember { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Intro card
        item {
            CasheroCard(containerColor = CasheroTheme.colors.accent.copy(alpha = 0.08f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.HelpOutline,
                        contentDescription = null,
                        tint = CasheroTheme.colors.accent,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            "Help & Support",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = CasheroTheme.colors.textPrimary
                        )
                        Text(
                            "Quick answers, privacy details, and terms for Cashero AI.",
                            style = MaterialTheme.typography.bodySmall,
                            color = CasheroTheme.colors.textSecondary
                        )
                    }
                }
            }
        }

        // Legal & Policies (Privacy Policy & Terms of Service)
        item {
            CasheroCard {
                SectionLabel("Legal & Policies")
                Spacer(Modifier.height(8.dp))
                LegalLinkRow(
                    icon = Icons.Rounded.PrivacyTip,
                    title = "Privacy Policy",
                    subtitle = "How Cashero handles and protects your data",
                    testTag = "link_privacy_policy",
                    onClick = { activeLegalDoc = "privacy" }
                )
                HorizontalDivider(color = CasheroTheme.colors.border)
                LegalLinkRow(
                    icon = Icons.Rounded.Gavel,
                    title = "Terms of Service",
                    subtitle = "Usage terms, disclaimers, and responsibilities",
                    testTag = "link_terms_of_service",
                    onClick = { activeLegalDoc = "terms" }
                )
                HorizontalDivider(color = CasheroTheme.colors.border)
                LegalLinkRow(
                    icon = Icons.Rounded.SupportAgent,
                    title = "Support & Feedback",
                    subtitle = "Send a bug report, feature idea, or message right inside the app",
                    trailingExternal = false,
                    testTag = "link_support_feedback",
                    onClick = { showFeedbackDialog = true }
                )
            }
        }

        // FAQs
        item {
            SectionLabel("Frequently Asked Questions")
        }

        items(HELP_FAQS.size) { index ->
            val faq = HELP_FAQS[index]
            val expanded = expandedIndex == index
            CasheroCard(
                modifier = Modifier.clickable { expandedIndex = if (expanded) null else index },
                contentPadding = PaddingValues(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        faq.question,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = CasheroTheme.colors.textPrimary,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    )
                    Icon(
                        if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (expanded) "Collapse" else "Expand",
                        tint = CasheroTheme.colors.textMuted
                    )
                }
                AnimatedVisibility(visible = expanded) {
                    Text(
                        faq.answer,
                        style = MaterialTheme.typography.bodySmall,
                        color = CasheroTheme.colors.textSecondary,
                        modifier = Modifier.padding(top = 10.dp)
                    )
                }
            }
        }

        // App info footer
        item {
            CasheroCard(contentPadding = PaddingValues(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Description, contentDescription = null, tint = CasheroTheme.colors.textMuted, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Cashero AI · Version ${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})",
                        style = MaterialTheme.typography.bodySmall,
                        color = CasheroTheme.colors.textMuted
                    )
                }
            }
        }
    }

    if (showFeedbackDialog) {
        var category by remember { mutableStateOf("feedback") }
        var subject by remember { mutableStateOf("") }
        var message by remember { mutableStateOf("") }
        var submitting by remember { mutableStateOf(false) }
        var errorMsg by remember { mutableStateOf<String?>(null) }
        var ticketId by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { if (!submitting) showFeedbackDialog = false },
            shape = RoundedCornerShape(20.dp),
            title = { Text(if (ticketId != null) "Feedback Sent" else "Support & Feedback", fontWeight = FontWeight.Bold) },
            text = {
                if (ticketId != null) {
                    Text(
                        "Thank you! Your message was sent directly to the Cashero AI support team (Ref #$ticketId).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = CasheroTheme.colors.textSecondary,
                    )
                } else if (isGuest) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "Sign in with Google to send feedback directly to the Cashero AI support team.",
                            style = MaterialTheme.typography.bodySmall,
                            color = CasheroTheme.colors.textSecondary,
                        )
                        Button(
                            onClick = {
                                showFeedbackDialog = false
                                onRequestSignIn()
                            },
                            modifier = Modifier.fillMaxWidth().testTag("feedback_sign_in_btn"),
                        ) { Text("Sign in with Google") }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("bug" to "Bug", "feature" to "Idea", "support" to "Help", "feedback" to "Note").forEach { (key, label) ->
                                FilterChip(
                                    selected = category == key,
                                    onClick = { category = key },
                                    label = { Text(label) },
                                )
                            }
                        }
                        OutlinedTextField(
                            value = subject,
                            onValueChange = { subject = it },
                            label = { Text("Subject (optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("feedback_subject_input"),
                        )
                        OutlinedTextField(
                            value = message,
                            onValueChange = { message = it; errorMsg = null },
                            label = { Text("How can we help or improve?") },
                            minLines = 3,
                            modifier = Modifier.fillMaxWidth().testTag("feedback_message_input"),
                        )
                        errorMsg?.let { err ->
                            Surface(shape = RoundedCornerShape(10.dp), color = CasheroTheme.colors.red.copy(alpha = 0.12f)) {
                                Text(err, style = MaterialTheme.typography.bodySmall, color = CasheroTheme.colors.red, modifier = Modifier.padding(10.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (ticketId != null) {
                    Button(onClick = { showFeedbackDialog = false }) { Text("Done") }
                } else if (!isGuest) {
                    Button(
                        enabled = !submitting && message.isNotBlank(),
                        onClick = {
                            submitting = true
                            errorMsg = null
                            scope.launch {
                                val res = onSubmitFeedback(category, subject, message)
                                submitting = false
                                res.onSuccess { ref -> ticketId = ref }
                                    .onFailure { errorMsg = it.message ?: "Failed to send feedback." }
                            }
                        },
                        modifier = Modifier.testTag("feedback_submit_btn"),
                    ) {
                        if (submitting) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(if (submitting) "Sending..." else "Send")
                    }
                }
            },
            dismissButton = {
                if (ticketId == null && !submitting) {
                    TextButton(onClick = { showFeedbackDialog = false }) { Text("Cancel") }
                }
            },
        )
    }

    if (activeLegalDoc != null) {
        val isPrivacy = activeLegalDoc == "privacy"
        val title = if (isPrivacy) "Privacy Policy" else "Terms of Service"
        val body = if (isPrivacy) PRIVACY_POLICY_TEXT else TERMS_OF_SERVICE_TEXT
        AlertDialog(
            onDismissRequest = { activeLegalDoc = null },
            shape = RoundedCornerShape(20.dp),
            title = { Text(title, fontWeight = FontWeight.Bold) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        body,
                        style = MaterialTheme.typography.bodySmall,
                        color = CasheroTheme.colors.textSecondary
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { activeLegalDoc = null }) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
private fun LegalLinkRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    trailingExternal: Boolean = false,
    testTag: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = CasheroTheme.colors.accent, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = CasheroTheme.colors.textPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = CasheroTheme.colors.textMuted)
        }
        Icon(
            Icons.AutoMirrored.Rounded.OpenInNew,
            contentDescription = if (trailingExternal) "Open external link" else "Read document",
            tint = CasheroTheme.colors.textMuted,
            modifier = Modifier.size(18.dp)
        )
    }
}

private const val PRIVACY_POLICY_TEXT = """
Effective Date: December 2026

1. Local-First Storage
Cashero AI stores your financial records (expenses, income, payouts, budgets, savings goals, recurring rules, and freelancer invoices) locally on your device. We do not sell, rent, or trade your personal financial data.

2. Optional Quotes Network Request
When the Dashboard loads, Cashero AI may request a random inspirational quote from ZenQuotes (zenquotes.io). No personal or financial data is sent with this request.

3. Notifications
If you grant notification permission, alerts for budget limits, unusual spending, recurring bills, and goal milestones are generated locally on your device. You can turn them off anytime in Budget Limits & Alerts or Android system settings.

4. Security
PIN lock uses salted PBKDF2-SHA256 hashing on your device. Always keep your 12-word recovery phrase and exported JSON/CSV backups in a secure place.

5. Optional Cloud Features
If cloud sign-in, sync, or AI assistant services are enabled in a future version, only the data required for those features will be transmitted over encrypted connections under your explicit consent.

6. Your Control
You can export or delete your records at any time from Settings. Uninstalling the app removes local data stored inside the app.
"""

private const val TERMS_OF_SERVICE_TEXT = """
Effective Date: December 2026

1. Acceptance of Terms
By using Cashero AI, you agree to these Terms of Service. If you do not agree, please discontinue use of the application.

2. Not Financial or Tax Advice
Cashero AI is a personal finance tracking, budgeting, and invoicing tool. All insights, tax reserve estimates, health scores, and automated suggestions are for informational purposes only and do not constitute professional financial, legal, or tax advice.

3. Accuracy & Backups
You are responsible for verifying recorded amounts, exchange rates, invoice totals, and tax calculations. Because data is stored locally, we recommend creating periodic JSON or CSV backups.

4. Acceptable Use
You agree to use Cashero AI only for lawful personal or business recordkeeping purposes.

5. No Warranty & Limitation of Liability
Cashero AI is provided "as is" without warranties of any kind. To the maximum extent permitted by law, the developers are not liable for any financial loss, missed payment, or data loss arising from use of the app.

6. Updates to Terms
We may update these Terms from time to time. Continued use after updates constitutes acceptance of the revised Terms.
"""
