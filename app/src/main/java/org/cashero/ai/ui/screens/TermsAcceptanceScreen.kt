package org.cashero.ai.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.cashero.ai.domain.LegalDocuments
import org.cashero.ai.domain.LegalSection
import org.cashero.ai.ui.components.CodexArtBanner
import org.cashero.ai.ui.components.CodexGroupedCard
import org.cashero.ai.ui.components.CodexHintBox
import org.cashero.ai.ui.components.CodexPrimaryButton
import org.cashero.ai.ui.components.CodexSoftButton
import org.cashero.ai.ui.theme.CasheroTheme

enum class LegalDocType {
    TERMS,
    PRIVACY,
}

/**
 * Full-height Codex legal document reader displaying the complete list of sections.
 */
@Composable
fun LegalReaderScreen(
    docType: LegalDocType,
    returnLabel: String = "Back",
    onBack: () -> Unit,
) {
    val c = CasheroTheme.colors
    val isPrivacy = docType == LegalDocType.PRIVACY
    val title = if (isPrivacy) "Privacy policy" else "Terms of service"
    val sections = if (isPrivacy) LegalDocuments.PRIVACY_SECTIONS else LegalDocuments.TERMS_SECTIONS

    BackHandler(onBack = onBack)

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = c.bg,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .widthIn(max = 480.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(13.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("legal_reader_back_btn"),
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
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = c.textPrimary,
                    modifier = Modifier.weight(1f),
                )
            }

            CodexHintBox(
                text = "Effective ${LegalDocuments.EFFECTIVE_DATE}.",
            )

            LegalListCard(sections = sections)

            CodexSoftButton(
                text = returnLabel,
                onClick = onBack,
                modifier = Modifier.testTag("legal_reader_return_btn"),
            )
            Spacer(Modifier.heightIn(min = 12.dp))
        }
    }
}

/**
 * Post-auth Terms & Privacy acceptance screen showing the complete list of Terms of Service
 * and Privacy Policy sections with no top tabs or accordions.
 */
@Composable
fun TermsAcceptanceScreen(
    accountLabel: String?,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
) {
    val c = CasheroTheme.colors
    var agreedTerms by remember { mutableStateOf(false) }
    var agreedPrivacy by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = c.bg,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 480.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                CodexArtBanner(
                    useLogo = true,
                    height = 132.dp,
                )

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Terms & privacy",
                        style = MaterialTheme.typography.headlineLarge,
                        color = c.textPrimary,
                    )
                    Text(
                        text = "Review the complete Terms of Service and Privacy Policy below before opening Cashero.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = c.textSecondary,
                    )
                }

                if (!accountLabel.isNullOrBlank()) {
                    CodexHintBox(
                        text = "Continuing as $accountLabel. Effective ${LegalDocuments.EFFECTIVE_DATE}.",
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Terms of Service",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = c.textPrimary,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                    LegalListCard(sections = LegalDocuments.TERMS_SECTIONS)
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Privacy Policy",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = c.textPrimary,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                    LegalListCard(sections = LegalDocuments.PRIVACY_SECTIONS)
                }

                CodexGroupedCard(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                ) {
                    ConsentCheckRow(
                        checked = agreedTerms,
                        label = "I agree to the Terms of Service.",
                        onToggle = { agreedTerms = !agreedTerms },
                        testTag = "accept_terms_checkbox",
                    )
                    HorizontalDivider(color = c.border, thickness = 1.dp)
                    ConsentCheckRow(
                        checked = agreedPrivacy,
                        label = "I agree to the Privacy Policy.",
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
                    text = "You can revisit both policies anytime from Help & legal.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                )
            }
        }
    }
}

@Composable
private fun LegalListCard(
    sections: List<LegalSection>,
) {
    val c = CasheroTheme.colors
    CodexGroupedCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
        sections.forEachIndexed { index, section ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp)
                    .testTag("legal_section_${section.id}"),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = section.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = c.textPrimary,
                )
                Text(
                    text = section.body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.textSecondary,
                )
            }
            if (index < sections.lastIndex) {
                HorizontalDivider(color = c.border, thickness = 1.dp)
            }
        }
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
            fontWeight = FontWeight.Medium,
            color = c.textPrimary,
            modifier = Modifier.weight(1f),
        )
    }
}
