package org.cashero.ai.ui.screens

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.cashero.ai.domain.MoneyUtils
import org.cashero.ai.domain.SavingsGoal
import org.cashero.ai.ui.CasheroUiState
import org.cashero.ai.ui.components.CasheroCard
import org.cashero.ai.ui.components.EmptyStateView
import org.cashero.ai.ui.theme.CasheroTheme
import org.cashero.ai.ui.theme.JetBrainsMonoFontFamily
import kotlin.math.roundToInt

@Composable
fun GoalsScreen(
    state: CasheroUiState,
    onAddGoal: (name: String, target: String, saved: String, deadline: String, streamId: String?) -> Unit,
    onContribute: (goalId: String, amount: String) -> Unit,
    onDeleteGoal: (String) -> Unit,
) {
    val currency = state.settings.currency
    var showCreate by remember { mutableStateOf(false) }
    var contributeTarget by remember { mutableStateOf<SavingsGoal?>(null) }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Savings Goals", style = MaterialTheme.typography.titleLarge)
                Button(onClick = { showCreate = true }, shape = RoundedCornerShape(12.dp)) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("New Goal")
                }
            }
        }

        if (state.workspace.goals.isEmpty()) {
            item {
                CasheroCard {
                    EmptyStateView(
                        icon = Icons.Rounded.Flag,
                        title = "No savings goals yet",
                        subtitle = "Create a goal for an emergency fund, laptop, or trip and track every contribution.",
                        actionLabel = "Create Goal",
                        onAction = { showCreate = true }
                    )
                }
            }
        } else {
            items(state.workspace.goals, key = { it.id }) { goal ->
                val ratio = if (goal.targetMinor > 0L) (goal.savedMinor.toFloat() / goal.targetMinor.toFloat()).coerceIn(0f, 1f) else 0f
                val pct = (ratio * 100f).roundToInt()
                CasheroCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(goal.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            if (goal.deadline.isNotBlank()) {
                                Text("Target date: ${goal.deadline}", style = MaterialTheme.typography.bodySmall, color = CasheroTheme.colors.textMuted)
                            }
                        }
                        IconButton(onClick = { onDeleteGoal(goal.id) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete goal", tint = CasheroTheme.colors.textMuted)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { ratio },
                        modifier = Modifier.fillMaxWidth().height(10.dp).clip(CircleShape),
                        color = if (pct >= 100) CasheroTheme.colors.green else CasheroTheme.colors.accent,
                        trackColor = CasheroTheme.colors.cardAlt,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${MoneyUtils.formatMinor(goal.savedMinor, currency)} / ${MoneyUtils.formatMinor(goal.targetMinor, currency)} ($pct%)",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = CasheroTheme.colors.textSecondary
                        )
                        OutlinedButton(
                            onClick = { contributeTarget = goal },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("+ Add")
                        }
                    }
                }
            }
        }
    }

    if (showCreate) {
        var name by remember { mutableStateOf("") }
        var target by remember { mutableStateOf("") }
        var saved by remember { mutableStateOf("0") }
        var deadline by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text("New Savings Goal") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Goal name") }, singleLine = true)
                    OutlinedTextField(target, { target = it }, label = { Text("Target ($currency)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                    OutlinedTextField(saved, { saved = it }, label = { Text("Already saved") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                    OutlinedTextField(deadline, { deadline = it }, label = { Text("Deadline (YYYY-MM-DD)") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    onAddGoal(name, target, saved, deadline, null)
                    showCreate = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showCreate = false }) { Text("Cancel") } }
        )
    }

    contributeTarget?.let { goal ->
        var amount by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { contributeTarget = null },
            title = { Text("Add to ${goal.name}") },
            text = {
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it },
                    label = { Text("Contribution ($currency)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    onContribute(goal.id, amount)
                    contributeTarget = null
                }) { Text("Add Funds") }
            },
            dismissButton = { TextButton(onClick = { contributeTarget = null }) { Text("Cancel") } }
        )
    }
}
