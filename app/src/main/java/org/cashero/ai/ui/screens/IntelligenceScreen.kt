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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.SentimentSatisfiedAlt
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import org.cashero.ai.domain.AssistantMessage
import org.cashero.ai.domain.IntelligenceEngine
import org.cashero.ai.ui.CasheroUiState
import org.cashero.ai.ui.components.CasheroCard
import org.cashero.ai.ui.components.SectionLabel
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
    val feedback = org.cashero.ai.ui.components.LocalFeedback.current
    val imeBottom = WindowInsets.ime.getBottom(LocalDensity.current)
    val recommendations = remember(state.workspace, state.settings) {
        IntelligenceEngine.buildContextualRecommendations(state.workspace, state.settings)
    }

    LaunchedEffect(state.workspace.assistantMessages.size, state.aiLoading, imeBottom > 0) {
        val total = listState.layoutInfo.totalItemsCount
        if (total > 0) {
            listState.animateScrollToItem(total - 1)
        }
    }

    val quickPrompts = listOf(
        "Hi" to "Say Hi",
        "How is my budget looking?" to "Budget status",
        "Set food budget to 300" to "Set Food limit",
        "Add expense 25 for lunch today" to "Add expense",
        "Which category is consuming most of my income?" to "Top spending",
        "What is my financial health score?" to "Health score",
    )

    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Contextual recommendations
            if (recommendations.isNotEmpty()) {
                item {
                    CasheroCard(
                        containerColor = CasheroTheme.colors.yellow.copy(alpha = 0.08f),
                        contentPadding = PaddingValues(14.dp),
                    ) {
                        SectionLabel("Heads Up")
                        Spacer(Modifier.height(8.dp))
                        recommendations.forEach { rec ->
                            Row(
                                modifier = Modifier.padding(vertical = 4.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    Icons.Rounded.Lightbulb,
                                    contentDescription = null,
                                    tint = CasheroTheme.colors.yellow,
                                    modifier = Modifier.size(16.dp).padding(top = 2.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(rec.title, style = MaterialTheme.typography.titleSmall, color = CasheroTheme.colors.textPrimary)
                                    Text(rec.detail, style = MaterialTheme.typography.bodySmall, color = CasheroTheme.colors.textSecondary)
                                }
                            }
                        }
                    }
                }
            }

            // Local Financial Analysis & Weekly Check-In Card
            item {
                CasheroCard(contentPadding = PaddingValues(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = CasheroTheme.colors.accent, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("On-Device Breakdown", style = MaterialTheme.typography.titleSmall)
                        }
                        if (state.workspace.assistantMessages.isNotEmpty()) {
                            IconButton(onClick = onClearChat) {
                                Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear history", tint = CasheroTheme.colors.textMuted)
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onRunAnalysis, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)) {
                            Text("Analyze Now")
                        }
                        OutlinedButton(onClick = onRunCheckin, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)) {
                            Text("Weekly Check-In")
                        }
                    }
                    state.lastAnalysisSummary?.let { summary ->
                        Spacer(Modifier.height(10.dp))
                        StructuredAnalysisCard(summary)
                    }
                    state.lastCheckinSummary?.let { summary ->
                        Spacer(Modifier.height(8.dp))
                        StructuredCheckinCard(summary)
                    }
                }
            }

            // Suggested Prompts
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(quickPrompts) { (prompt, label) ->
                        SuggestionChip(
                            onClick = { onSendMessage(prompt) },
                            label = { Text(label) }
                        )
                    }
                }
            }

            // Chat Thread
            if (state.workspace.assistantMessages.isEmpty()) {
                item {
                    CasheroCard {
                        Text(
                            "Ask Cashero Intelligence (Gemini)",
                            style = MaterialTheme.typography.titleMedium,
                            color = CasheroTheme.colors.textPrimary
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Fast everyday chat powered by Gemini Flash-Lite (with Gemini Hydrogen for complex planning and receipt scans). Say \"hi\", ask about spending, or type \"Add expense 18 for coffee today\". Record changes always wait for your approval.",
                            style = MaterialTheme.typography.bodySmall,
                            color = CasheroTheme.colors.textSecondary
                        )
                    }
                }
            } else {
                items(state.workspace.assistantMessages, key = { it.id }) { msg ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (msg.isUser) Arrangement.End else Arrangement.Start
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (msg.isUser) CasheroTheme.colors.accent else CasheroTheme.colors.card,
                            border = if (msg.isUser) null else BorderStroke(1.dp, CasheroTheme.colors.border),
                            modifier = Modifier
                                .fillMaxWidth(0.88f)
                                .combinedClickable(
                                    onClick = {},
                                    onLongClick = {
                                        clipboard.setText(AnnotatedString(msg.text))
                                        feedback.play(org.cashero.ai.data.FeedbackEffect.TAP)
                                        onCopied("Copied message to clipboard")
                                    }
                                )
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = msg.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (msg.isUser) MaterialTheme.colorScheme.onPrimary else CasheroTheme.colors.textPrimary,
                                )
                                if (msg.pendingAction != null) {
                                    Spacer(Modifier.height(10.dp))
                                    when {
                                        msg.actionApplied -> Text(
                                            "✓ Applied to your records",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = CasheroTheme.colors.green,
                                            fontWeight = FontWeight.Bold
                                        )
                                        msg.actionDismissed -> Text(
                                            "Dismissed",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = CasheroTheme.colors.textMuted
                                        )
                                        else -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(
                                                onClick = { onApplyAction(msg) },
                                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                                shape = RoundedCornerShape(10.dp)
                                            ) {
                                                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Approve")
                                            }
                                            TextButton(onClick = { onDismissAction(msg) }) {
                                                Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Dismiss")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (state.aiLoading) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Start
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = CasheroTheme.colors.card,
                            border = BorderStroke(1.dp, CasheroTheme.colors.border),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = CasheroTheme.colors.accent,
                                )
                                Text(
                                    "Cashero Intelligence is thinking…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CasheroTheme.colors.textSecondary,
                                )
                            }
                        }
                    }
                }
            }

            state.aiError?.let { errorMsg ->
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = CasheroTheme.colors.red.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, CasheroTheme.colors.red.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = CasheroTheme.colors.red,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = errorMsg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CasheroTheme.colors.red,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                            ) {
                                if (state.lastFailedPrompt != null) {
                                    TextButton(onClick = onRetryAi) {
                                        Text("Retry")
                                    }
                                }
                                TextButton(onClick = onDismissAiError) {
                                    Text("Dismiss")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Composer Bar
        Surface(
            color = CasheroTheme.colors.card,
            border = BorderStroke(1.dp, CasheroTheme.colors.border),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                    placeholder = { Text("Say hi, ask, or type a command…") },
                    singleLine = true,
                    enabled = !state.aiLoading,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { submit() }),
                    modifier = Modifier.weight(1f).testTag("intelligence_input"),
                )
                IconButton(
                    onClick = submit,
                    enabled = !state.aiLoading,
                    modifier = Modifier.testTag("intelligence_send_btn")
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.Send,
                        contentDescription = "Send message",
                        tint = if (state.aiLoading) CasheroTheme.colors.textMuted else CasheroTheme.colors.accent
                    )
                }
            }
        }
    }
}

@Composable
private fun StructuredAnalysisCard(summary: IntelligenceEngine.LocalAnalysisSummary) {
    val scoreColor = when {
        summary.score >= 75 -> CasheroTheme.colors.green
        summary.score >= 50 -> CasheroTheme.colors.yellow
        else -> CasheroTheme.colors.red
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = CasheroTheme.colors.cardAlt,
        border = BorderStroke(1.dp, CasheroTheme.colors.border),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        summary.headline,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = CasheroTheme.colors.textPrimary,
                    )
                    Text(
                        summary.healthLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = scoreColor,
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = scoreColor.copy(alpha = 0.16f),
                ) {
                    Text(
                        "${summary.score}/100",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = scoreColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = CasheroTheme.colors.accent.copy(alpha = 0.08f),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        Icons.Rounded.SentimentSatisfiedAlt,
                        contentDescription = null,
                        tint = CasheroTheme.colors.accent,
                        modifier = Modifier.size(16.dp).padding(top = 1.dp),
                    )
                    Text(
                        summary.joke,
                        style = MaterialTheme.typography.bodySmall,
                        fontStyle = FontStyle.Italic,
                        color = CasheroTheme.colors.textPrimary,
                    )
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MiniMetricBox("Spent", summary.spentText, Modifier.weight(1f))
                MiniMetricBox("Income", summary.incomeText, Modifier.weight(1f))
                MiniMetricBox("Net", summary.netText, Modifier.weight(1f))
            }
            if (summary.topCategory != null || summary.savingsRateText != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    summary.topCategory?.let { cat ->
                        Text(
                            "Top: $cat (${summary.topCategoryDetail.orEmpty()})",
                            style = MaterialTheme.typography.bodySmall,
                            color = CasheroTheme.colors.textSecondary,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    summary.savingsRateText?.let { rate ->
                        Text(
                            rate,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = CasheroTheme.colors.teal,
                        )
                    }
                }
            }
            summary.alertText?.let { alert ->
                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(
                        Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = CasheroTheme.colors.yellow,
                        modifier = Modifier.size(15.dp).padding(top = 1.dp),
                    )
                    Text(alert, style = MaterialTheme.typography.bodySmall, color = CasheroTheme.colors.textPrimary)
                }
            }
            summary.planText?.let { plan ->
                Text(
                    "Next move: $plan",
                    style = MaterialTheme.typography.bodySmall,
                    color = CasheroTheme.colors.textSecondary,
                )
            }
        }
    }
}

@Composable
private fun StructuredCheckinCard(summary: IntelligenceEngine.WeeklyCheckinSummary) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = CasheroTheme.colors.teal.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, CasheroTheme.colors.teal.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    summary.headline,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = CasheroTheme.colors.textPrimary,
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = CasheroTheme.colors.teal.copy(alpha = 0.16f),
                ) {
                    Text(
                        "${summary.transactionCount} entries",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = CasheroTheme.colors.teal,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
            Text(
                summary.joke,
                style = MaterialTheme.typography.bodySmall,
                fontStyle = FontStyle.Italic,
                color = CasheroTheme.colors.textPrimary,
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MiniMetricBox("Last 7 Days", summary.last7DaysText, Modifier.weight(1f))
                Box(modifier = Modifier.weight(1.4f)) {
                    Text(
                        summary.monthRemainingText,
                        style = MaterialTheme.typography.bodySmall,
                        color = CasheroTheme.colors.textSecondary,
                    )
                }
            }
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(
                    Icons.Rounded.Lightbulb,
                    contentDescription = null,
                    tint = CasheroTheme.colors.yellow,
                    modifier = Modifier.size(15.dp).padding(top = 1.dp),
                )
                Text(summary.tipText, style = MaterialTheme.typography.bodySmall, color = CasheroTheme.colors.textPrimary)
            }
        }
    }
}

@Composable
private fun MiniMetricBox(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = CasheroTheme.colors.card,
        border = BorderStroke(1.dp, CasheroTheme.colors.border),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = CasheroTheme.colors.textMuted)
            Text(
                value,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = CasheroTheme.colors.textPrimary,
                maxLines = 1,
            )
        }
    }
}

