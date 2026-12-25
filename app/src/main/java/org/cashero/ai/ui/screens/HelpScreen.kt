package org.cashero.ai.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.cashero.ai.BuildConfig
import org.cashero.ai.ui.components.CodexArtBanner
import org.cashero.ai.ui.components.CodexBadgeTone
import org.cashero.ai.ui.components.CodexGroupedCard
import org.cashero.ai.ui.components.CodexHintBox
import org.cashero.ai.ui.components.CodexLineRow
import org.cashero.ai.ui.components.CodexPillChip
import org.cashero.ai.ui.components.CodexPrimaryButton
import org.cashero.ai.ui.theme.CasheroTheme

private data class FaqItem(
    val question: String,
    val answer: String,
)

private val HELP_FAQS = listOf(
    FaqItem(
        "How does Quick Add work?",
        "Tap Quick Add on Home or History. Switch between Manual, Smart entry, and Scan. Smart entry parses a natural note like \"spent \$25 on coffee yesterday #work\" into amount, category, date, and tags."
    ),
    FaqItem(
        "How do budget alerts work?",
        "Open More > Budgets & alerts to set an overall limit, category caps, and a warning threshold. Cashero tracks spending locally and sends system notifications only after you grant Android permission."
    ),
    FaqItem(
        "What else triggers notifications?",
        "Besides budget limits, Cashero can alert you about unusually large expenses, recurring bills due soon, overdue invoices, 50% and 100% savings goal milestones, and weekly check-ins."
    ),
    FaqItem(
        "Where is my data stored?",
        "Your records are saved on this device first. Use Settings > Backups & export for a restorable JSON backup or a CSV spreadsheet export anytime."
    ),
    FaqItem(
        "How does PIN lock recovery work?",
        "Turn on a 4-digit PIN in Settings > Privacy & security. Cashero hashes your PIN locally with PBKDF2-SHA256 and shows a 12-word recovery phrase you should write down offline."
    ),
    FaqItem(
        "What is Demo mode?",
        "Demo mode loads sample data into a separate workspace so you can try charts and tools without touching your real records. Exit anytime from the top bar or Settings."
    ),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HelpScreen(
    isGuest: Boolean = false,
    onRequestSignIn: () -> Unit = {},
    onSubmitFeedback: suspend (category: String, subject: String, message: String) -> Result<String> = { _, _, _ ->
        Result.failure(IllegalStateException("Feedback service unavailable."))
    },
) {
    val c = CasheroTheme.colors
    val scope = rememberCoroutineScope()
    var expandedIndex by remember { mutableStateOf<Int?>(0) }
    var activeLegalDoc by remember { mutableStateOf<String?>(null) }
    var showFeedbackDialog by remember { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "faq_label") {
            Text(
                text = "Frequently asked questions",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = c.textSecondary,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }

        item(key = "faq_card") {
            CodexGroupedCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                HELP_FAQS.forEachIndexed { index, faq ->
                    val expanded = expandedIndex == index
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { expandedIndex = if (expanded) null else index }
                            .padding(vertical = 12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = faq.question,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = c.textPrimary,
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                            )
                            Icon(
                                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = if (expanded) "Collapse" else "Expand",
                                tint = c.textSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        AnimatedVisibility(visible = expanded) {
                            Text(
                                text = faq.answer,
                                style = MaterialTheme.typography.bodySmall,
                                color = c.textSecondary,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                    }
                    if (index < HELP_FAQS.lastIndex) {
                        HorizontalDivider(color = c.border, thickness = 1.dp)
                    }
                }
            }
        }

        item(key = "support_label") {
            Text(
                text = "Support & legal",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = c.textSecondary,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }

        item(key = "support_card") {
            CodexGroupedCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                CodexLineRow(
                    icon = Icons.Rounded.SupportAgent,
                    title = "Support & feedback",
                    subtitle = "Send a bug report or idea inside the app",
                    badgeTone = CodexBadgeTone.MINT,
                    showChevron = true,
                    showDividerBelow = true,
                    onClick = { showFeedbackDialog = true },
                    modifier = Modifier.testTag("link_support_feedback"),
                )
                CodexLineRow(
                    icon = Icons.Rounded.PrivacyTip,
                    title = "Privacy policy",
                    subtitle = "How Cashero handles and protects your data",
                    badgeTone = CodexBadgeTone.PEACH,
                    showChevron = true,
                    showDividerBelow = true,
                    onClick = { activeLegalDoc = "privacy" },
                    modifier = Modifier.testTag("link_privacy_policy"),
                )
                CodexLineRow(
                    icon = Icons.Rounded.Gavel,
                    title = "Terms of service",
                    subtitle = "Usage terms and responsibilities",
                    badgeTone = CodexBadgeTone.LAVENDER,
                    showChevron = true,
                    onClick = { activeLegalDoc = "terms" },
                    modifier = Modifier.testTag("link_terms_of_service"),
                )
            }
        }

        item(key = "version_footer") {
            Text(
                text = "Cashero v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})",
                style = MaterialTheme.typography.labelSmall,
                color = c.textMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            )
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
            containerColor = c.card,
            shape = RoundedCornerShape(22.dp),
            title = {
                Text(
                    if (ticketId != null) "Feedback received" else "Support & feedback",
                    fontWeight = FontWeight.Bold,
                    color = c.textPrimary,
                )
            },
            text = {
                if (ticketId != null) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        CodexArtBanner(icon = Icons.Rounded.MarkEmailRead, height = 128.dp)
                        Text(
                            "Your message was sent to the support inbox.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.textSecondary,
                            textAlign = TextAlign.Center,
                        )
                        CodexHintBox(text = "Ticket reference: #$ticketId")
                    }
                } else if (isGuest) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            "Sign in with Google to send feedback directly to the support team.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary,
                        )
                        CodexPrimaryButton(
                            text = "Continue with Google",
                            onClick = {
                                showFeedbackDialog = false
                                onRequestSignIn()
                            },
                            modifier = Modifier.testTag("feedback_sign_in_btn"),
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        CodexHintBox(
                            text = "Do not include passwords, PINs, recovery words, or bank numbers.",
                            isWarning = true,
                            icon = Icons.Rounded.WarningAmber,
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("bug" to "Bug", "feature" to "Idea", "support" to "Help", "feedback" to "Note").forEach { (key, label) ->
                                CodexPillChip(
                                    text = label,
                                    selected = category == key,
                                    onClick = { category = key },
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
                            label = { Text("How can we help?") },
                            minLines = 3,
                            modifier = Modifier.fillMaxWidth().testTag("feedback_message_input"),
                        )
                        errorMsg?.let { err ->
                            CodexHintBox(text = err, isWarning = true)
                        }
                    }
                }
            },
            confirmButton = {
                if (ticketId != null) {
                    TextButton(onClick = { showFeedbackDialog = false }) {
                        Text("Done", color = c.accent, fontWeight = FontWeight.Bold)
                    }
                } else if (!isGuest) {
                    TextButton(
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
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = c.accent)
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(
                            if (submitting) "Sending..." else "Send",
                            color = if (!submitting && message.isNotBlank()) c.accent else c.textMuted,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            },
            dismissButton = {
                if (ticketId == null && !submitting) {
                    TextButton(onClick = { showFeedbackDialog = false }) {
                        Text("Cancel", color = c.textSecondary)
                    }
                }
            },
        )
    }

    if (activeLegalDoc != null) {
        val isPrivacy = activeLegalDoc == "privacy"
        val title = if (isPrivacy) "Privacy policy" else "Terms of service"
        val body = if (isPrivacy) {
            org.cashero.ai.domain.LegalDocuments.PRIVACY_POLICY_TEXT
        } else {
            org.cashero.ai.domain.LegalDocuments.TERMS_OF_SERVICE_TEXT
        }
        AlertDialog(
            onDismissRequest = { activeLegalDoc = null },
            containerColor = c.card,
            shape = RoundedCornerShape(22.dp),
            title = { Text(title, fontWeight = FontWeight.Bold, color = c.textPrimary) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(body.trim(), style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                }
            },
            confirmButton = {
                TextButton(onClick = { activeLegalDoc = null }) {
                    Text("Close", color = c.accent, fontWeight = FontWeight.Bold)
                }
            },
        )
    }
}

