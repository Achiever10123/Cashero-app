package org.cashero.ai.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.cashero.ai.domain.LegalDocuments
import org.cashero.ai.ui.components.CodexArtBanner
import org.cashero.ai.ui.components.CodexBadgeTone
import org.cashero.ai.ui.components.CodexGroupedCard
import org.cashero.ai.ui.components.CodexHintBox
import org.cashero.ai.ui.components.CodexLineRow
import org.cashero.ai.ui.components.CodexPrimaryButton
import org.cashero.ai.ui.components.CodexSoftButton
import org.cashero.ai.ui.theme.CasheroTheme

enum class LegalDocType {
    TERMS,
    PRIVACY,
}

@Composable
fun LegalDocumentDialog(
    docType: LegalDocType,
    onDismiss: () -> Unit,
) {
    val c = CasheroTheme.colors
    val isPrivacy = docType == LegalDocType.PRIVACY
    val title = if (isPrivacy) "Privacy policy" else "Terms of service"
    val body = if (isPrivacy) {
        LegalDocuments.PRIVACY_POLICY_TEXT
    } else {
        LegalDocuments.TERMS_OF_SERVICE_TEXT
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.card,
        shape = RoundedCornerShape(22.dp),
        title = {
            Text(
                text = title,
                fontWeight = FontWeight.Bold,
                color = c.textPrimary,
            )
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = body.trim(),
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("legal_dialog_close_btn"),
            ) {
                Text(
                    text = "Close",
                    color = c.accent,
                    fontWeight = FontWeight.Bold,
                )
            }
        },
    )
}

@Composable
fun TermsAcceptanceScreen(
    accountLabel: String?,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
) {
    val c = CasheroTheme.colors
    var agreedTerms by remember { mutableStateOf(false) }
    var agreedPrivacy by remember { mutableStateOf(false) }
    var activeDoc by remember { mutableStateOf<LegalDocType?>(null) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = c.bg,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 28.dp),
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
                    height = 148.dp,
                )

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Before you begin",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = c.textPrimary,
                    )
                    Text(
                        text = "Review and accept Cashero's Terms of Service and Privacy Policy to enter your workspace.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.textSecondary,
                    )
                }

                if (!accountLabel.isNullOrBlank()) {
                    CodexHintBox(
                        text = "Continuing as $accountLabel. Effective ${LegalDocuments.EFFECTIVE_DATE}.",
                        icon = Icons.Rounded.VerifiedUser,
                    )
                }

                CodexGroupedCard(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    CodexLineRow(
                        icon = Icons.Rounded.Description,
                        title = "Terms of service",
                        subtitle = "App usage rules, backups, and informational disclaimer",
                        badgeTone = CodexBadgeTone.MINT,
                        showChevron = true,
                        showDividerBelow = true,
                        onClick = { activeDoc = LegalDocType.TERMS },
                        modifier = Modifier.testTag("open_terms_doc_row"),
                    )
                    CodexLineRow(
                        icon = Icons.Rounded.PrivacyTip,
                        title = "Privacy policy",
                        subtitle = "Local-first storage, sign-in data, and your controls",
                        badgeTone = CodexBadgeTone.PEACH,
                        showChevron = true,
                        showDividerBelow = false,
                        onClick = { activeDoc = LegalDocType.PRIVACY },
                        modifier = Modifier.testTag("open_privacy_doc_row"),
                    )
                }

                CodexGroupedCard(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    ConsentCheckRow(
                        checked = agreedTerms,
                        label = "I have read and agree to the Terms of Service.",
                        onToggle = { agreedTerms = !agreedTerms },
                        testTag = "accept_terms_checkbox",
                    )
                    ConsentCheckRow(
                        checked = agreedPrivacy,
                        label = "I have read and agree to the Privacy Policy.",
                        onToggle = { agreedPrivacy = !agreedPrivacy },
                        testTag = "accept_privacy_checkbox",
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CodexPrimaryButton(
                        text = "Accept and continue",
                        enabled = agreedTerms && agreedPrivacy,
                        onClick = onAccept,
                        modifier = Modifier.testTag("accept_legal_continue_btn"),
                    )
                    CodexSoftButton(
                        text = "Decline and go back",
                        onClick = onDecline,
                        modifier = Modifier.testTag("decline_legal_btn"),
                    )
                }

                Text(
                    text = "You can revisit both documents anytime under Help in the app.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    activeDoc?.let { doc ->
        LegalDocumentDialog(
            docType = doc,
            onDismiss = { activeDoc = null },
        )
    }
}

@Composable
private fun ConsentCheckRow(
    checked: Boolean,
    label: String,
    onToggle: () -> Unit,
    testTag: String,
) {
    val c = CasheroTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(onClick = onToggle)
            .padding(horizontal = 4.dp, vertical = 6.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = null,
            colors = CheckboxDefaults.colors(
                checkedColor = c.accent,
                uncheckedColor = c.textSecondary,
                checkmarkColor = if (c.isDark) c.bg else c.card,
            ),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = c.textPrimary,
            modifier = Modifier.weight(1f),
        )
    }
}
