package org.cashero.ai.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Merge
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import org.cashero.ai.data.MergePreferenceChoice
import org.cashero.ai.data.PendingGuestMergePreview
import org.cashero.ai.domain.MoneyUtils
import org.cashero.ai.ui.theme.CasheroTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GuestMergePreviewDialog(
    preview: PendingGuestMergePreview,
    onMerge: (currencyChoice: MergePreferenceChoice, budgetChoice: MergePreferenceChoice) -> Unit,
    onSkipForNow: () -> Unit,
    onDiscardGuestData: () -> Unit,
) {
    val c = CasheroTheme.colors
    var currencyChoice by remember(preview) { mutableStateOf(MergePreferenceChoice.PREFER_ACCOUNT) }
    var budgetChoice by remember(preview) { mutableStateOf(MergePreferenceChoice.PREFER_ACCOUNT) }
    var confirmDiscard by remember { mutableStateOf(false) }

    if (confirmDiscard) {
        CodexConfirmDialog(
            title = "Discard guest data?",
            message = "This permanently removes your local guest entries on this phone and keeps only your cloud account data.",
            confirmLabel = "Discard",
            isDestructive = true,
            onConfirm = {
                confirmDiscard = false
                onDiscardGuestData()
            },
            onDismiss = { confirmDiscard = false },
        )
        return
    }

    AlertDialog(
        onDismissRequest = onSkipForNow,
        containerColor = c.card,
        shape = RoundedCornerShape(24.dp),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Merge,
                    contentDescription = null,
                    tint = c.accent,
                )
                Text(
                    text = "Merge guest data?",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = c.textPrimary,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = buildString {
                        append("Found ")
                        append(preview.guestFinancialCount)
                        append(if (preview.guestFinancialCount == 1) " new item" else " new items")
                        if (preview.guestExtraCount > 0) {
                            append(" and ")
                            append(preview.guestExtraCount)
                            append(" chat/alert ")
                            append(if (preview.guestExtraCount == 1) "entry" else "entries")
                        }
                        append(" saved in guest mode on this device.")
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.textPrimary,
                )

                if (preview.duplicateSkippedCount > 0) {
                    CodexHintBox(
                        text = "${preview.duplicateSkippedCount} matching duplicate${if (preview.duplicateSkippedCount == 1) "" else "s"} will be skipped automatically.",
                    )
                }

                if (preview.hasGuestAvatar) {
                    CodexHintBox(
                        text = "Your guest profile photo will be copied to your account since it doesn't have one yet.",
                    )
                }

                if (preview.hasCurrencyConflict) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Which currency should we keep?",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = c.textSecondary,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CodexPillChip(
                            text = "Account (${preview.remoteCurrency})",
                            selected = currencyChoice == MergePreferenceChoice.PREFER_ACCOUNT,
                            onClick = { currencyChoice = MergePreferenceChoice.PREFER_ACCOUNT },
                        )
                        CodexPillChip(
                            text = "Guest (${preview.guestCurrency})",
                            selected = currencyChoice == MergePreferenceChoice.PREFER_GUEST,
                            onClick = { currencyChoice = MergePreferenceChoice.PREFER_GUEST },
                        )
                    }
                }

                if (preview.hasBudgetConflict) {
                    val activeCurrency = if (currencyChoice == MergePreferenceChoice.PREFER_GUEST) {
                        preview.guestCurrency
                    } else {
                        preview.remoteCurrency
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Which monthly budget should we keep?",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = c.textSecondary,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        preview.remoteBudgetMinor?.let { remoteB ->
                            CodexPillChip(
                                text = "Account (${MoneyUtils.formatMinor(remoteB, activeCurrency)})",
                                selected = budgetChoice == MergePreferenceChoice.PREFER_ACCOUNT,
                                onClick = { budgetChoice = MergePreferenceChoice.PREFER_ACCOUNT },
                            )
                        }
                        preview.guestBudgetMinor?.let { guestB ->
                            CodexPillChip(
                                text = "Guest (${MoneyUtils.formatMinor(guestB, activeCurrency)})",
                                selected = budgetChoice == MergePreferenceChoice.PREFER_GUEST,
                                onClick = { budgetChoice = MergePreferenceChoice.PREFER_GUEST },
                            )
                        }
                    }
                }

                TextButton(
                    onClick = { confirmDiscard = true },
                    modifier = Modifier.testTag("guest_merge_discard_btn"),
                ) {
                    Text(
                        text = "Discard guest data instead",
                        color = c.red,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onSkipForNow,
                modifier = Modifier.testTag("guest_merge_later_btn"),
            ) {
                Text("Later", color = c.textSecondary)
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onMerge(currencyChoice, budgetChoice) },
                modifier = Modifier.testTag("guest_merge_confirm_btn"),
            ) {
                Text("Merge into account", color = c.accent, fontWeight = FontWeight.Bold)
            }
        },
    )
}
