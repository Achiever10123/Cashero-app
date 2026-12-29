package org.cashero.ai.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import org.cashero.ai.data.FeedbackEffect
import org.cashero.ai.domain.AssistantMessage
import org.cashero.ai.domain.IntelligenceEngine
import org.cashero.ai.domain.MoneyUtils
import org.cashero.ai.ui.CasheroUiState
import org.cashero.ai.ui.components.CodexBadgeTone
import org.cashero.ai.ui.components.CodexChatBubble
import org.cashero.ai.ui.components.CodexGroupedCard
import org.cashero.ai.ui.components.CodexHintBox
import org.cashero.ai.ui.components.CodexLineRow
import org.cashero.ai.ui.components.CodexPrimaryButton
import org.cashero.ai.ui.components.CodexSoftButton
import org.cashero.ai.ui.components.CodexTag
import org.cashero.ai.ui.components.LocalFeedback
import org.cashero.ai.ui.theme.CasheroTheme

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun IntelligenceScreen(
    state: CasheroUiState,
    onSendMessage: (String) -> Unit,
    onApplyAction: (AssistantMessage) -> Unit,
    onDismissAction: (AssistantMessage) -> Unit,
    onRunAnalysis: () -> Unit,
    onRunCheckin: () -> Unit,
    onClearChat: () -> Unit,
    onRetryAi: () -> Unit = {},
    onDismissAiError: () -> Unit = {},
    onCopied: (String) -> Unit = {},
) {
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val clipboard = LocalClipboardManager.current
    val feedback = LocalFeedback.current
    val imeBottom = WindowInsets.ime.getBottom(LocalDensity.current)

    LaunchedEffect(state.workspace.assistantMessages.size, state.aiLoading, imeBottom > 0) {
        val total = listState.layoutInfo.totalItemsCount
        if (total > 0) {
            listState.animateScrollToItem(total - 1)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(13.dp),
        ) {
            // Codex entry suggestions card
            item(key = "intel_suggestions") {
                CodexGroupedCard(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp, bottom = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "What would you like to check?",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = CasheroTheme.colors.textPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        if (state.workspace.assistantMessages.isNotEmpty()) {
                            IconButton(onClick = onClearChat) {
                                Icon(
                                    Icons.Rounded.DeleteSweep,
                                    contentDescription = "Clear conversation",
                                    tint = CasheroTheme.colors.textSecondary,
                                )
                            }
                        }
                    }
                    CodexLineRow(
                        icon = Icons.Rounded.PieChart,
                        title = "Where did my money go?",
                        subtitle = "Run an on-device summary",
                        badgeTone = CodexBadgeTone.MINT,
                        showChevron = true,
                        showDividerBelow = true,
                        onClick = onRunAnalysis,
                    )
                    CodexLineRow(
                        icon = Icons.Rounded.CalendarMonth,
                        title = "How was my week?",
                        subtitle = "Check the last 7 days",
                        badgeTone = CodexBadgeTone.PEACH,
                        showChevron = true,
                        showDividerBelow = true,
                        onClick = onRunCheckin,
                    )
                    CodexLineRow(
                        icon = Icons.Rounded.Tune,
                        title = "Set a food limit",
                        subtitle = "Preview a budget change before saving",
                        badgeTone = CodexBadgeTone.LAVENDER,
                        showChevron = true,
                        onClick = { onSendMessage("Set food budget to 300") },
                    )
                }
            }

            state.lastAnalysisSummary?.let { summary ->
                item(key = "local_analysis") {
                    LocalAnalysisCard(summary)
                }
            }

            state.lastCheckinSummary?.let { summary ->
                item(key = "local_checkin") {
                    LocalCheckinCard(summary)
                }
            }

            // Chat thread with Codex mint user bubbles and clear action review cards
            items(state.workspace.assistantMessages, key = { it.id }) { msg ->
                if (msg.isUser) {
                    CodexChatBubble(
                        text = msg.text,
                        isUser = true,
                        modifier = Modifier.combinedClickable(
                            onClick = {},
                            onLongClick = {
                                clipboard.setText(AnnotatedString(msg.text))
                                feedback.play(FeedbackEffect.TAP)
                                onCopied("Copied message")
                            },
                        ),
                    )
                } else {
                    CodexGroupedCard(
                        modifier = Modifier.combinedClickable(
                            onClick = {},
                            onLongClick = {
                                clipboard.setText(AnnotatedString(msg.text))
                                feedback.play(FeedbackEffect.TAP)
                                onCopied("Copied reply")
                            },
                        ),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = CasheroTheme.colors.accent,
                                modifier = Modifier.size(16.dp),
                            )
                            CodexTag(text = "Gemini AI")
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = msg.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = CasheroTheme.colors.textPrimary,
                        )
                        val action = msg.pendingAction
                        if (action != null) {
                            Spacer(Modifier.height(10.dp))
                            when {
                                msg.actionApplied -> CodexHintBox(text = "Change applied to your records.")
                                msg.actionDismissed -> Text(
                                    "Proposal dismissed.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CasheroTheme.colors.textSecondary,
                                )
                                else -> {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = CasheroTheme.colors.cardAlt,
                                        border = BorderStroke(1.dp, CasheroTheme.colors.border),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(5.dp),
                                        ) {
                                            Text(
                                                text = "Review before applying",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = CasheroTheme.colors.accent,
                                            )
                                            if (action.sourceQuestion.isNotBlank()) {
                                                Text(
                                                    text = "Request: ${action.sourceQuestion}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = CasheroTheme.colors.textSecondary,
                                                )
                                            }
                                            Text(
                                                text = "Action: ${action.type.replace("-", " ").replaceFirstChar { it.uppercase() }}",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = CasheroTheme.colors.textPrimary,
                                            )
                                            if (action.category.isNotBlank()) {
                                                Text(
                                                    text = "Category: ${action.category}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = CasheroTheme.colors.textPrimary,
                                                )
                                            }
                                            if (action.periodLabel.isNotBlank() || action.date.isNotBlank()) {
                                                val periodText = action.periodLabel.ifBlank { action.date }
                                                Text(
                                                    text = "Period: $periodText",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = CasheroTheme.colors.textPrimary,
                                                )
                                            }
                                            if (action.amountMinor > 0L) {
                                                Text(
                                                    text = "Amount: ${MoneyUtils.formatMinor(action.amountMinor, state.settings.currency)}",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = CasheroTheme.colors.textPrimary,
                                                )
                                            }
                                            val detail = action.goalName.ifBlank { action.description }
                                            if (detail.isNotBlank()) {
                                                Text(
                                                    text = "Details: $detail",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = CasheroTheme.colors.textSecondary,
                                                )
                                            }
                                            if (action.reason.isNotBlank()) {
                                                Text(
                                                    text = "Why: ${action.reason}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = CasheroTheme.colors.textSecondary,
                                                )
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                        CodexPrimaryButton(
                                            text = "Confirm",
                                            onClick = { onApplyAction(msg) },
                                            modifier = Modifier.weight(1f),
                                        )
                                        CodexSoftButton(
                                            text = "Dismiss",
                                            onClick = { onDismissAction(msg) },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (state.aiLoading) {
                item(key = "intel_loading") {
                    CodexGroupedCard {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = CasheroTheme.colors.accent,
                            )
                            Text(
                                "Still waiting for a reply...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = CasheroTheme.colors.textPrimary,
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        CodexSoftButton(
                            text = "Use on-device summary",
                            onClick = onRunAnalysis,
                        )
                    }
                }
            }

            state.aiError?.let { errorMsg ->
                item(key = "intel_error") {
                    CodexGroupedCard {
                        CodexHintBox(text = errorMsg, isWarning = true)
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            if (state.lastFailedPrompt != null) {
                                CodexPrimaryButton(
                                    text = "Retry",
                                    onClick = onRetryAi,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            CodexSoftButton(
                                text = "On-device summary",
                                onClick = {
                                    onDismissAiError()
                                    onRunAnalysis()
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }

        // Composer
        Surface(
            color = CasheroTheme.colors.card,
            border = BorderStroke(1.dp, CasheroTheme.colors.border),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val submit = {
                    if (input.isNotBlank() && !state.aiLoading) {
                        onSendMessage(input)
                        input = ""
                    }
                }
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text("Ask about spending or set a limit") },
                    shape = RoundedCornerShape(14.dp),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { submit() }),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("intelligence_input"),
                )
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (!state.aiLoading && input.isNotBlank()) CasheroTheme.colors.accent else CasheroTheme.colors.cardAlt,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("intelligence_send_btn"),
                ) {
                    IconButton(onClick = submit, enabled = !state.aiLoading && input.isNotBlank()) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Send message",
                            tint = if (!state.aiLoading && input.isNotBlank()) {
                                if (CasheroTheme.colors.isDark) CasheroTheme.colors.bg else androidx.compose.ui.graphics.Color.White
                            } else CasheroTheme.colors.textMuted,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LocalAnalysisCard(summary: IntelligenceEngine.LocalAnalysisSummary) {
    val scoreVal = summary.score
    CodexGroupedCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CodexTag(text = "On this device")
            CodexTag(
                text = scoreVal?.let { "$it/100" } ?: "Needs income",
                tint = if (scoreVal == null) CasheroTheme.colors.textSecondary else CasheroTheme.colors.accent,
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            summary.headline,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = CasheroTheme.colors.textPrimary,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "Spent ${summary.spentText} · Income ${summary.incomeText} · Net ${summary.netText}",
            style = MaterialTheme.typography.bodySmall,
            color = CasheroTheme.colors.textSecondary,
        )
        summary.topCategory?.let { cat ->
            Spacer(Modifier.height(4.dp))
            Text(
                "Top category: $cat (${summary.topCategoryDetail.orEmpty()})",
                style = MaterialTheme.typography.bodySmall,
                color = CasheroTheme.colors.textPrimary,
            )
        }
        summary.alertText?.let { alert ->
            Spacer(Modifier.height(8.dp))
            CodexHintBox(text = alert, isWarning = true)
        }
        summary.planText?.let { plan ->
            Spacer(Modifier.height(6.dp))
            Text(plan, style = MaterialTheme.typography.bodySmall, color = CasheroTheme.colors.textSecondary)
        }
    }
}

@Composable
private fun LocalCheckinCard(summary: IntelligenceEngine.WeeklyCheckinSummary) {
    CodexGroupedCard {
        CodexTag(text = "Weekly check-in")
        Spacer(Modifier.height(8.dp))
        Text(
            summary.headline,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = CasheroTheme.colors.textPrimary,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "Last 7 days: ${summary.last7DaysText} · ${summary.transactionCount} entries",
            style = MaterialTheme.typography.bodySmall,
            color = CasheroTheme.colors.textSecondary,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            summary.monthRemainingText,
            style = MaterialTheme.typography.bodySmall,
            color = CasheroTheme.colors.textPrimary,
        )
        Spacer(Modifier.height(8.dp))
        CodexHintBox(text = summary.tipText)
    }
}
