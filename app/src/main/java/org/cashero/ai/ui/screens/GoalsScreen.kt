package org.cashero.ai.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.cashero.ai.domain.MoneyUtils
import org.cashero.ai.domain.SavingsGoal
import org.cashero.ai.ui.CasheroUiState
import org.cashero.ai.ui.components.CodexArtBanner
import org.cashero.ai.ui.components.CodexConfirmDialog
import org.cashero.ai.ui.components.CodexDatePickerDialog
import org.cashero.ai.ui.components.CodexGroupedCard
import org.cashero.ai.ui.components.CodexHeroCard
import org.cashero.ai.ui.components.CodexHintBox
import org.cashero.ai.ui.components.CodexPrimaryButton
import org.cashero.ai.ui.components.CodexProgressBar
import org.cashero.ai.ui.components.CodexSoftButton
import org.cashero.ai.ui.components.CodexTag
import org.cashero.ai.ui.theme.CasheroTheme
import org.cashero.ai.ui.theme.JetBrainsMonoFontFamily
import kotlin.math.roundToInt

@Composable
fun GoalsScreen(
    state: CasheroUiState,
    onAddGoal: (name: String, target: String, saved: String, deadline: String, streamId: String?) -> Unit,
    onContribute: (goalId: String, amount: String) -> Unit,
    onDeleteGoal: (String) -> Unit,
    onAskIntelPrompt: (String) -> Unit = {},
) {
    val c = CasheroTheme.colors
    val currency = state.settings.currency
    var showCreate by remember { mutableStateOf(false) }
    var contributeTarget by remember { mutableStateOf<SavingsGoal?>(null) }
    var deleteTarget by remember { mutableStateOf<SavingsGoal?>(null) }

    val totalSaved = remember(state.workspace.goals) { state.workspace.goals.sumOf { it.savedMinor } }
    val totalTarget = remember(state.workspace.goals) { state.workspace.goals.sumOf { it.targetMinor } }
    val overallRatio = if (totalTarget > 0L) (totalSaved.toFloat() / totalTarget.toFloat()).coerceIn(0f, 1f) else 0f

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (state.workspace.goals.isEmpty()) {
            item(key = "goals_empty") {
                Column(
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CodexArtBanner(icon = Icons.Rounded.Flag)
                    Text(
                        text = "No savings goals yet",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = c.textPrimary,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = "Set a target for an emergency cushion, trip, or laptop and record progress locally as you save.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.textSecondary,
                        textAlign = TextAlign.Center,
                    )
                    CodexPrimaryButton(
                        text = "Create goal",
                        icon = Icons.Rounded.Add,
                        onClick = { showCreate = true },
                        modifier = Modifier.testTag("btn_new_goal"),
                    )
                }
            }
        } else {
            item(key = "goals_hero") {
                CodexHeroCard(
                    eyebrow = "Total saved across ${state.workspace.goals.size} goal(s)",
                    primaryValue = MoneyUtils.formatMinor(totalSaved, currency),
                    subtitle = "${(overallRatio * 100f).roundToInt()}% of combined target",
                    leftLabel = "Target",
                    leftValue = MoneyUtils.formatMinor(totalTarget, currency),
                    rightLabel = "Remaining",
                    rightValue = MoneyUtils.formatMinor((totalTarget - totalSaved).coerceAtLeast(0L), currency),
                    extraContent = { CodexProgressBar(progress = overallRatio) },
                )
            }

            item(key = "goals_add_btn") {
                CodexSoftButton(
                    text = "New goal",
                    icon = Icons.Rounded.Add,
                    onClick = { showCreate = true },
                    modifier = Modifier.testTag("btn_new_goal"),
                )
            }

            items(state.workspace.goals, key = { it.id }) { goal ->
                val ratio = if (goal.targetMinor > 0L) (goal.savedMinor.toFloat() / goal.targetMinor.toFloat()).coerceIn(0f, 1f) else 0f
                val pct = (ratio * 100f).roundToInt()
                val remainingMinor = (goal.targetMinor - goal.savedMinor).coerceAtLeast(0L)
                val reached = remainingMinor == 0L && goal.targetMinor > 0L

                CodexGroupedCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    goal.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = c.textPrimary,
                                )
                                if (reached) {
                                    CodexTag(text = "Reached", tint = c.green)
                                }
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = if (reached) {
                                    "Target met"
                                } else {
                                    "${MoneyUtils.formatMinor(remainingMinor, currency)} left" +
                                        if (goal.deadline.isNotBlank()) ", by ${goal.deadline}" else ""
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (reached) c.green else c.textSecondary,
                            )
                        }
                        IconButton(onClick = { deleteTarget = goal }) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete goal",
                                tint = c.textSecondary,
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    CodexProgressBar(progress = ratio)
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "${MoneyUtils.formatMinor(goal.savedMinor, currency)} / ${MoneyUtils.formatMinor(goal.targetMinor, currency)}",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontFeatureSettings = "tnum",
                            ),
                            color = c.textSecondary,
                        )
                        Text(
                            "$pct%",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontFeatureSettings = "tnum",
                            ),
                            fontWeight = FontWeight.Bold,
                            color = if (reached) c.green else c.accent,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    CodexSoftButton(
                        text = "Record savings",
                        icon = Icons.Rounded.Add,
                        onClick = { contributeTarget = goal },
                    )
                    Spacer(Modifier.height(8.dp))
                    CodexSoftButton(
                        text = "Help me reach this goal",
                        icon = Icons.Rounded.AutoAwesome,
                        onClick = {
                            val leftText = MoneyUtils.formatMinor(remainingMinor, currency)
                            onAskIntelPrompt(
                                "Help me reach my savings goal \"${goal.name}\" ($leftText remaining" +
                                    (if (goal.deadline.isNotBlank()) ", deadline ${goal.deadline}" else "") +
                                    "). Suggest a realistic weekly or monthly plan based on my budget and spending."
                            )
                        },
                        modifier = Modifier.testTag("goal_ask_intel_btn"),
                    )
                }
            }
        }
    }

    if (showCreate) {
        var name by remember { mutableStateOf("") }
        var target by remember { mutableStateOf("") }
        var saved by remember { mutableStateOf("0") }
        var deadline by remember { mutableStateOf("") }
        var showDatePicker by remember { mutableStateOf(false) }
        val targetValid = (MoneyUtils.toMinorUnits(target, currency) ?: 0L) > 0L

        AlertDialog(
            onDismissRequest = { showCreate = false },
            containerColor = c.card,
            shape = RoundedCornerShape(22.dp),
            title = { Text("New savings goal", fontWeight = FontWeight.Bold, color = c.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Goal name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = target,
                        onValueChange = { target = it },
                        label = { Text("Target ($currency)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = saved,
                        onValueChange = { saved = it },
                        label = { Text("Already saved") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    CodexSoftButton(
                        text = if (deadline.isBlank()) "Pick target date (optional)" else "Target: $deadline",
                        icon = Icons.Rounded.CalendarMonth,
                        onClick = { showDatePicker = true },
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = name.isNotBlank() && targetValid,
                    onClick = {
                        onAddGoal(name.trim(), target, saved, deadline, null)
                        showCreate = false
                    },
                ) {
                    Text(
                        "Save goal",
                        color = if (name.isNotBlank() && targetValid) c.accent else c.textMuted,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreate = false }) { Text("Cancel", color = c.textSecondary) }
            },
        )
        if (showDatePicker) {
            CodexDatePickerDialog(
                initialIsoDate = deadline.ifBlank { MoneyUtils.todayIso() },
                onDateSelected = {
                    deadline = it
                    showDatePicker = false
                },
                onDismiss = { showDatePicker = false },
            )
        }
    }

    contributeTarget?.let { goal ->
        var amount by remember { mutableStateOf("") }
        val amountValid = (MoneyUtils.toMinorUnits(amount, currency) ?: 0L) > 0L
        AlertDialog(
            onDismissRequest = { contributeTarget = null },
            containerColor = c.card,
            shape = RoundedCornerShape(22.dp),
            title = { Text("Add funds", fontWeight = FontWeight.Bold, color = c.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CodexHintBox(
                        text = "Record-only update for \"${goal.name}\". No money leaves your bank account.",
                    )
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = it },
                        label = { Text("Amount ($currency)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = amountValid,
                    onClick = {
                        onContribute(goal.id, amount)
                        contributeTarget = null
                    },
                ) {
                    Text(
                        "Record",
                        color = if (amountValid) c.accent else c.textMuted,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { contributeTarget = null }) { Text("Cancel", color = c.textSecondary) }
            },
        )
    }

    deleteTarget?.let { goal ->
        CodexConfirmDialog(
            title = "Delete savings goal?",
            message = "Remove \"${goal.name}\" and its tracked progress (${MoneyUtils.formatMinor(goal.savedMinor, currency)})?",
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = {
                onDeleteGoal(goal.id)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null },
        )
    }
}
