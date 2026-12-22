package org.cashero.ai.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.cashero.ai.data.NotificationHelper
import org.cashero.ai.domain.ExpenseCategory
import org.cashero.ai.domain.FinanceEngine
import org.cashero.ai.domain.MoneyUtils
import org.cashero.ai.domain.SupportedCurrency
import org.cashero.ai.ui.CasheroUiState
import org.cashero.ai.ui.components.CasheroCard
import org.cashero.ai.ui.components.SectionLabel
import org.cashero.ai.ui.theme.CasheroTheme
import org.cashero.ai.ui.theme.JetBrainsMonoFontFamily
import kotlin.math.roundToInt

@Composable
fun BudgetAlertsScreen(
    state: CasheroUiState,
    onSetMonthlyBudget: (String) -> Unit,
    onSetCategoryBudget: (String, String) -> Unit,
    onUpdateNotificationSettings: (
        enabled: Boolean?,
        thresholdPct: Int?,
        budgetLimits: Boolean?,
        unusualSpending: Boolean?,
        recurringDue: Boolean?,
        goalsAndPayouts: Boolean?,
        weeklyCheckin: Boolean?,
        dailyReminder: Boolean?,
    ) -> Unit,
    onSendTestNotification: () -> Unit,
) {
    val context = LocalContext.current
    val s = state.settings
    val curr = SupportedCurrency.fromCode(s.currency)
    var hasPermission by remember {
        mutableStateOf(NotificationHelper.hasNotificationPermission(context))
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        if (granted) {
            onUpdateNotificationSettings(true, null, null, null, null, null, null, null)
        }
    }

    val monthKey = MoneyUtils.currentMonthKey()
    val monthExps = remember(state.workspace, monthKey) {
        FinanceEngine.monthExpenses(state.workspace, monthKey)
    }
    var monthlyInput by remember(s.monthlyBudgetMinor, s.currency) {
        mutableStateOf(s.monthlyBudgetMinor?.let { MoneyUtils.minorToPlainInput(it, s.currency) }.orEmpty())
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Notification master card + runtime permission prompt
        item {
            CasheroCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            if (s.notificationsEnabled && hasPermission) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff,
                            contentDescription = null,
                            tint = if (s.notificationsEnabled && hasPermission) CasheroTheme.colors.accent else CasheroTheme.colors.textMuted,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("Smart Alerts", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                if (hasPermission) "System notifications permitted" else "Permission needed for banner alerts",
                                style = MaterialTheme.typography.bodySmall,
                                color = CasheroTheme.colors.textMuted
                            )
                        }
                    }
                    Switch(
                        checked = s.notificationsEnabled,
                        onCheckedChange = { enable ->
                            if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasPermission) {
                                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                onUpdateNotificationSettings(enable, null, null, null, null, null, null, null)
                            }
                        },
                        modifier = Modifier.testTag("switch_notifications_master")
                    )
                }

                if (!hasPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Allow Notifications")
                    }
                }

                Spacer(Modifier.height(12.dp))
                Text("Warning threshold", style = MaterialTheme.typography.labelMedium, color = CasheroTheme.colors.textMuted)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(70, 80, 90, 100).forEach { pct ->
                        FilterChip(
                            selected = s.budgetAlertThresholdPct == pct,
                            onClick = { onUpdateNotificationSettings(null, pct, null, null, null, null, null, null) },
                            label = { Text("$pct%") }
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                AlertToggleRow("Budget & category limits", "Warn at threshold and alert when exceeded", s.notifyBudgetLimits) {
                    onUpdateNotificationSettings(null, null, it, null, null, null, null, null)
                }
                AlertToggleRow("Unusual spending", "Flag expenses >3× your typical amount", s.notifyUnusualSpending) {
                    onUpdateNotificationSettings(null, null, null, it, null, null, null, null)
                }
                AlertToggleRow("Recurring bills & invoices", "Remind when bills or invoices are due/overdue", s.notifyRecurringDue) {
                    onUpdateNotificationSettings(null, null, null, null, it, null, null, null)
                }
                AlertToggleRow("Savings goal milestones", "Celebrate 50% and 100% goal progress", s.notifyGoalsAndPayouts) {
                    onUpdateNotificationSettings(null, null, null, null, null, it, null, null)
                }
                AlertToggleRow("Weekly check-in alerts", "Periodic spending health reminders", s.notifyWeeklyCheckin) {
                    onUpdateNotificationSettings(null, null, null, null, null, null, it, null)
                }
                AlertToggleRow("Daily logging streak reminder", "Evening nudge if you haven't logged an expense today", s.notifyDailyReminder) {
                    onUpdateNotificationSettings(null, null, null, null, null, null, null, it)
                }

                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasPermission) {
                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            onSendTestNotification()
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("btn_test_notification"),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Send Test Notification")
                }
            }
        }

        // Overall monthly budget
        item {
            CasheroCard {
                SectionLabel("Overall Monthly Budget")
                Spacer(Modifier.height(8.dp))
                val totalSpent = monthExps.sumOf { it.amountMinor }
                val limit = s.monthlyBudgetMinor ?: 0L
                if (limit > 0L) {
                    val pct = ((totalSpent.toDouble() / limit.toDouble()) * 100.0).roundToInt()
                    val ratio = (totalSpent.toFloat() / limit.toFloat()).coerceIn(0f, 1f)
                    val color = when {
                        pct >= 100 -> CasheroTheme.colors.red
                        pct >= s.budgetAlertThresholdPct -> CasheroTheme.colors.yellow
                        else -> CasheroTheme.colors.accent
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${MoneyUtils.formatMinor(totalSpent, s.currency)} spent", style = MaterialTheme.typography.bodySmall)
                        Text("$pct% of ${MoneyUtils.formatMinor(limit, s.currency)}", style = MaterialTheme.typography.labelMedium, color = color, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { ratio },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                        color = color,
                        trackColor = CasheroTheme.colors.cardAlt,
                        strokeCap = StrokeCap.Round,
                    )
                    Spacer(Modifier.height(12.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = monthlyInput,
                        onValueChange = { monthlyInput = it },
                        label = { Text("Limit (${curr.code})") },
                        prefix = { Text("${curr.symbol} ") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = { onSetMonthlyBudget(monthlyInput) }, shape = RoundedCornerShape(10.dp)) {
                        Text("Save")
                    }
                }
            }
        }

        // Category Budget Limits Header
        item {
            SectionLabel("Category Spending Limits (${MoneyUtils.monthLabel(monthKey)})")
        }

        items(ExpenseCategory.entries, key = { it.label }) { cat ->
            val currentLimit = s.categoryBudgets[cat.label]
            val catSpent = monthExps.filter { it.category == cat.label }.sumOf { it.amountMinor }
            var draft by remember(currentLimit, s.currency) {
                mutableStateOf(currentLimit?.let { MoneyUtils.minorToPlainInput(it, s.currency) }.orEmpty())
            }
            val pct = if (currentLimit != null && currentLimit > 0L) {
                ((catSpent.toDouble() / currentLimit.toDouble()) * 100.0).roundToInt()
            } else 0
            val barColor = when {
                currentLimit == null || currentLimit <= 0L -> cat.color
                pct >= 100 -> CasheroTheme.colors.red
                pct >= s.budgetAlertThresholdPct -> CasheroTheme.colors.yellow
                else -> CasheroTheme.colors.green
            }

            CasheroCard(contentPadding = PaddingValues(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(cat.icon, contentDescription = cat.label, tint = cat.color, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(cat.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            "${MoneyUtils.formatMinor(catSpent, s.currency)} spent this month",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = CasheroTheme.colors.textMuted
                        )
                    }
                    if (currentLimit != null && currentLimit > 0L) {
                        Surface(
                            shape = CircleShape,
                            color = barColor.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = "$pct%",
                                style = MaterialTheme.typography.labelSmall,
                                color = barColor,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
                if (currentLimit != null && currentLimit > 0L) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { (catSpent.toFloat() / currentLimit.toFloat()).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(7.dp).clip(CircleShape),
                        color = barColor,
                        trackColor = CasheroTheme.colors.cardAlt,
                        strokeCap = StrokeCap.Round,
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        label = { Text("Monthly limit") },
                        prefix = { Text("${curr.symbol} ") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { onSetCategoryBudget(cat.label, draft) },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Set")
                    }
                    if (currentLimit != null && currentLimit > 0L) {
                        TextButton(onClick = {
                            draft = ""
                            onSetCategoryBudget(cat.label, "")
                        }) {
                            Text("Clear", color = CasheroTheme.colors.textMuted)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AlertToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = CasheroTheme.colors.textPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = CasheroTheme.colors.textMuted)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
