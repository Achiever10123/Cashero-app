package org.cashero.ai.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.cashero.ai.domain.AiPersonalization
import org.cashero.ai.domain.AiTone
import org.cashero.ai.domain.UserSettings
import org.cashero.ai.ui.components.CodexPrimaryButton
import org.cashero.ai.ui.components.CodexSoftButton
import org.cashero.ai.ui.theme.CasheroTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiPersonalizationSheet(
    settings: UserSettings,
    onSave: (tone: String, personalNote: String, shareIncome: Boolean, shareDebts: Boolean, shareInvoices: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = CasheroTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTone by remember(settings.aiTone) { mutableStateOf(AiTone.fromId(settings.aiTone).id) }
    var personalNote by remember(settings.aiPersonalNote) { mutableStateOf(settings.aiPersonalNote) }
    var shareIncome by remember(settings.aiShareIncome) { mutableStateOf(settings.aiShareIncome) }
    var shareDebts by remember(settings.aiShareDebts) { mutableStateOf(settings.aiShareDebts) }
    var shareInvoices by remember(settings.aiShareInvoices) { mutableStateOf(settings.aiShareInvoices) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = c.bg,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = c.accent,
                        modifier = Modifier.size(20.dp),
                    )
                    Column {
                        Text(
                            text = "Personalize Ask AI",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = c.textPrimary,
                        )
                        Text(
                            text = "Shape replies, memory, and shared data.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary,
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close Ask AI settings",
                        tint = c.textSecondary,
                    )
                }
            }

            Text(
                text = "Reply style",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = c.textPrimary,
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AiTone.entries.forEach { tone ->
                    val active = selectedTone == tone.id
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (active) c.cardHigh else c.card,
                        border = BorderStroke(
                            width = if (active) 1.5.dp else 1.dp,
                            color = if (active) c.accent else c.border,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { selectedTone = tone.id }
                            .testTag("ai_tone_option_${tone.id}"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tone.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (active) c.accent else c.textPrimary,
                                )
                                Text(
                                    text = tone.description,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.textSecondary,
                                )
                            }
                            if (active) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Selected",
                                    tint = c.accent,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(2.dp))
            Text(
                text = "About your money",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = c.textPrimary,
            )
            OutlinedTextField(
                value = personalNote,
                onValueChange = { if (it.length <= AiPersonalization.MAX_PERSONAL_NOTE_LENGTH) personalNote = it },
                placeholder = {
                    Text("e.g. Saving for a car by June. Payday is the 25th. Trying to cut takeout.")
                },
                minLines = 2,
                maxLines = 4,
                supportingText = {
                    Text("${personalNote.length}/${AiPersonalization.MAX_PERSONAL_NOTE_LENGTH}")
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_personal_note_input"),
            )

            Text(
                text = "Context privacy",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = c.textPrimary,
            )
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = c.card,
                border = BorderStroke(1.dp, c.border),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                    PrivacyToggleRow(
                        title = "Share income & tax details",
                        subtitle = "Monthly payouts and tax reserve estimate",
                        checked = shareIncome,
                        onCheckedChange = { shareIncome = it },
                        testTag = "ai_privacy_income_toggle",
                    )
                    HorizontalDivider(color = c.border)
                    PrivacyToggleRow(
                        title = "Share debts & APR",
                        subtitle = "Balances and payoff strategy",
                        checked = shareDebts,
                        onCheckedChange = { shareDebts = it },
                        testTag = "ai_privacy_debts_toggle",
                    )
                    HorizontalDivider(color = c.border)
                    PrivacyToggleRow(
                        title = "Share unpaid invoices",
                        subtitle = "Client names, due dates, and balances",
                        checked = shareInvoices,
                        onCheckedChange = { shareInvoices = it },
                        testTag = "ai_privacy_invoices_toggle",
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CodexSoftButton(
                    text = "Cancel",
                    onClick = onDismiss,
                    modifier = Modifier.weight(0.8f),
                )
                CodexPrimaryButton(
                    text = "Save",
                    onClick = {
                        onSave(selectedTone, personalNote, shareIncome, shareDebts, shareInvoices)
                        onDismiss()
                    },
                    modifier = Modifier
                        .weight(1.2f)
                        .testTag("ai_personalization_save_btn"),
                )
            }
        }
    }
}

@Composable
private fun PrivacyToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    val c = CasheroTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = c.textPrimary,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = c.textSecondary,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
        )
    }
}
