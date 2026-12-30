package org.cashero.ai.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import org.cashero.ai.ui.components.CodexBadgeTone
import org.cashero.ai.ui.components.CodexConfirmDialog
import org.cashero.ai.ui.components.CodexDestructiveTextButton
import org.cashero.ai.ui.components.CodexGroupedCard
import org.cashero.ai.ui.components.CodexHeroCard
import org.cashero.ai.ui.components.CodexHintBox
import org.cashero.ai.ui.components.CodexLineRow
import org.cashero.ai.ui.components.CodexPillChip
import org.cashero.ai.ui.components.CodexPrimaryButton
import org.cashero.ai.ui.components.CodexProgressBar
import org.cashero.ai.ui.components.CodexSegmentedControl
import org.cashero.ai.ui.components.CodexSoftButton
import org.cashero.ai.ui.components.StretchyCheckmark
import org.cashero.ai.ui.theme.CasheroTheme
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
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
    onAskIntelPrompt: (String) -> Unit = {},
) {
    val c = CasheroTheme.colors
    val context = LocalContext.current
    val s = state.settings
    val curr = SupportedCurrency.fromCode(s.currency)

    var selectedTab by remember { mutableIntStateOf(0) }
    var hasPermission by remember {
        mutableStateOf(NotificationHelper.hasNotificationPermission(context))
    }
    var editingCategory by remember { mutableStateOf<ExpenseCategory?>(null) }
    var clearCategoryTarget by remember { mutableStateOf<String?>(null) }
    var showOverallEditor by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        if (granted) {
            onUpdateNotificationSettings(true, null, null, null, null, null, null, null)
        }
    }

    val monthKey = remember { MoneyUtils.currentMonthKey() }
    val monthExps = remember(state.workspace, monthKey) {
        FinanceEngine.monthExpenses(state.workspace, monthKey)
    }
    val totalSpent = remember(monthExps) { monthExps.sumOf { it.amountMinor } }
    val monthlyLimit = s.monthlyBudgetMinor ?: 0L

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "budget_tabs") {
            CodexSegmentedControl(
                options = listOf("Limits", "Alerts"),
                selectedIndex = selectedTab,
                onSelect = { selectedTab = it },
                testTagPrefix = "budget_tab",
            )
        }

        if (selectedTab == 0) {
            item(key = "overall_budget_card") {
                val ratio = if (monthlyLimit > 0L) (totalSpent.toFloat() / monthlyLimit.toFloat()).coerceIn(0f, 1f) else 0f
                val pct = if (monthlyLimit > 0L) ((totalSpent.toDouble() / monthlyLimit.toDouble()) * 100.0).roundToInt() else 0
                val left = (monthlyLimit - totalSpent).coerceAtLeast(0L)
                if (monthlyLimit > 0L) {
                    CodexHeroCard(
                        eyebrow = "Monthly budget for ${MoneyUtils.monthLabel(monthKey)}",
                        primaryValue = MoneyUtils.formatMinor(monthlyLimit, s.currency),
                        subtitle = if (totalSpent > monthlyLimit) {
                            "Over limit by ${MoneyUtils.formatMinor(totalSpent - monthlyLimit, s.currency)}"
                        } else {
                            "$pct% used this month"
                        },
                        leftLabel = "Spent",
                        leftValue = MoneyUtils.formatMinor(totalSpent, s.currency),
                        rightLabel = "Remaining",
                        rightValue = MoneyUtils.formatMinor(left, s.currency),
                        extraContent = {
                            CodexProgressBar(
                                progress = ratio,
                                isOverBudget = totalSpent > monthlyLimit,
                            )
                        },
                    )
                } else {
                    CodexGroupedCard {
                        Text(
                            text = "No overall limit set",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = c.textPrimary,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "You have spent ${MoneyUtils.formatMinor(totalSpent, s.currency)} in ${MoneyUtils.monthLabel(monthKey)}. Set a monthly limit to track your pace.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary,
                        )
                    }
                }
            }

            item(key = "overall_budget_action") {
                CodexSoftButton(
                    text = if (monthlyLimit > 0L) "Edit monthly limit" else "Set monthly limit",
                    onClick = { showOverallEditor = true },
                    modifier = Modifier.testTag("btn_edit_overall_budget"),
                )
            }

            item(key = "cat_limits_label") {
                Text(
                    text = "Category limits",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = c.textSecondary,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }

            item(key = "cat_limits_group") {
                CodexGroupedCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                    ExpenseCategory.entries.forEachIndexed { idx, cat ->
                        val currentLimit = s.categoryBudgets[cat.label]
                        val catSpent = monthExps.filter { it.category == cat.label }.sumOf { it.amountMinor }
                        val hasLimit = currentLimit != null && currentLimit > 0L
                        val pct = if (hasLimit) ((catSpent.toDouble() / currentLimit!!.toDouble()) * 100.0).roundToInt() else 0
                        val isOver = hasLimit && catSpent > currentLimit!!

                        Column {
                            CodexLineRow(
                                icon = cat.icon,
                                title = cat.label,
                                subtitle = if (hasLimit) {
                                    "${MoneyUtils.formatMinor(catSpent, s.currency)} of ${MoneyUtils.formatMinor(currentLimit!!, s.currency)} ($pct%)"
                                } else {
                                    "${MoneyUtils.formatMinor(catSpent, s.currency)} spent, no cap"
                                },
                                trailingText = if (hasLimit) MoneyUtils.formatMinor(currentLimit!!, s.currency) else "Set",
                                trailingColor = when {
                                    isOver -> c.red
                                    hasLimit -> c.textPrimary
                                    else -> c.accent
                                },
                                badgeTone = if (isOver) CodexBadgeTone.RED else CodexBadgeTone.forIndex(idx),
                                showChevron = true,
                                showDividerBelow = false,
                                onClick = { editingCategory = cat },
                            )
                            if (hasLimit) {
                                CodexProgressBar(
                                    progress = (catSpent.toFloat() / currentLimit!!.toFloat()).coerceIn(0f, 1f),
                                    isOverBudget = isOver,
                                    modifier = Modifier.padding(bottom = 12.dp),
                                )
                            }
                            if (idx < ExpenseCategory.entries.lastIndex) {
                                HorizontalDivider(color = c.border, thickness = 1.dp)
                            }
                        }
                    }
                }
            }

            item(key = "budget_ask_intel") {
                CodexSoftButton(
                    text = "Help me create a realistic budget",
                    icon = Icons.Rounded.AutoAwesome,
                    onClick = {
                        onAskIntelPrompt(
                            "Help me create a realistic monthly budget and category caps based on my income and spending history."
                        )
                    },
                    modifier = Modifier.testTag("budget_ask_intel_btn"),
                )
            }
        } else {
            item(key = "perm_status") {
                if (!hasPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        CodexHintBox(
                            text = "Android notifications are currently blocked. Allow system permission to receive banner alerts even when the app is closed.",
                            isWarning = true,
                            icon = Icons.Rounded.WarningAmber,
                        )
                        CodexPrimaryButton(
                            text = "Allow system notifications",
                            onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                        )
                    }
                } else {
                    CodexHintBox(
                        text = "Android notification permission is enabled. Choose which in-app alerts you want below.",
                        icon = Icons.Rounded.NotificationsActive,
                    )
                }
            }

            item(key = "master_toggle_card") {
                CodexGroupedCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                    CodexLineRow(
                        icon = if (s.notificationsEnabled) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff,
                        title = "All smart alerts",
                        subtitle = if (s.notificationsEnabled) "In-app and scheduled checks active" else "Paused across all categories",
                        badgeTone = if (s.notificationsEnabled) CodexBadgeTone.MINT else CodexBadgeTone.PEACH,
                        trailingContent = {
                            StretchyCheckmark(
                                checked = s.notificationsEnabled,
                                onCheckedChange = { enable ->
                                    if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasPermission) {
                                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        onUpdateNotificationSettings(enable, null, null, null, null, null, null, null)
                                    }
                                },
                                description = "All smart alerts",
                                modifier = Modifier.testTag("switch_notifications_master"),
                            )
                        },
                    )
                }
            }

            item(key = "threshold_card") {
                CodexGroupedCard {
                    Text(
                        text = "Warning threshold",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = c.textPrimary,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Alert me once spending crosses this share of any limit.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                    )
                    Spacer(Modifier.height(10.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(70, 80, 90, 100).forEach { pct ->
                            CodexPillChip(
                                text = "$pct%",
                                selected = s.budgetAlertThresholdPct == pct,
                                onClick = { onUpdateNotificationSettings(null, pct, null, null, null, null, null, null) },
                            )
                        }
                    }
                }
            }

            item(key = "alert_toggles_group") {
                CodexGroupedCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                    AlertSwitchLine("Budget limits", "Warn at threshold and when exceeded", s.notifyBudgetLimits, true) {
                        onUpdateNotificationSettings(null, null, it, null, null, null, null, null)
                    }
                    AlertSwitchLine("Unusual spending", "Flag expenses over 3x your typical size", s.notifyUnusualSpending, true) {
                        onUpdateNotificationSettings(null, null, null, it, null, null, null, null)
                    }
                    AlertSwitchLine("Recurring bills", "Remind when bills or invoices are due", s.notifyRecurringDue, true) {
                        onUpdateNotificationSettings(null, null, null, null, it, null, null, null)
                    }
                    AlertSwitchLine("Goal milestones", "Celebrate 50% and 100% progress", s.notifyGoalsAndPayouts, true) {
                        onUpdateNotificationSettings(null, null, null, null, null, it, null, null)
                    }
                    AlertSwitchLine("Weekly check-in", "Short weekly spending summary", s.notifyWeeklyCheckin, true) {
                        onUpdateNotificationSettings(null, null, null, null, null, null, it, null)
                    }
                    AlertSwitchLine("Daily reminder", "Evening nudge if nothing was logged", s.notifyDailyReminder, false) {
                        onUpdateNotificationSettings(null, null, null, null, null, null, null, it)
                    }
                }
            }

            item(key = "test_notification_btn") {
                CodexSoftButton(
                    text = "Send test notification",
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasPermission) {
                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            onSendTestNotification()
                        }
                    },
                    modifier = Modifier.testTag("btn_test_notification"),
                )
            }
        }
    }

    if (showOverallEditor) {
        var draft by remember(s.monthlyBudgetMinor, s.currency) {
            mutableStateOf(s.monthlyBudgetMinor?.let { MoneyUtils.minorToPlainInput(it, s.currency) }.orEmpty())
        }
        AlertDialog(
            onDismissRequest = { showOverallEditor = false },
            containerColor = c.card,
            shape = RoundedCornerShape(22.dp),
            title = { Text("Monthly spending limit", fontWeight = FontWeight.Bold, color = c.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        label = { Text("Limit (${curr.code})") },
                        prefix = { Text("${curr.symbol} ") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (monthlyLimit > 0L) {
                        CodexDestructiveTextButton(
                            text = "Clear overall limit",
                            onClick = {
                                onSetMonthlyBudget("")
                                showOverallEditor = false
                            },
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onSetMonthlyBudget(draft)
                    showOverallEditor = false
                }) { Text("Save", color = c.accent, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showOverallEditor = false }) { Text("Cancel", color = c.textSecondary) }
            },
        )
    }

    editingCategory?.let { cat ->
        val currentLimit = s.categoryBudgets[cat.label]
        var draft by remember(cat.label, currentLimit, s.currency) {
            mutableStateOf(currentLimit?.let { MoneyUtils.minorToPlainInput(it, s.currency) }.orEmpty())
        }
        AlertDialog(
            onDismissRequest = { editingCategory = null },
            containerColor = c.card,
            shape = RoundedCornerShape(22.dp),
            title = { Text(cat.label, fontWeight = FontWeight.Bold, color = c.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Monthly cap for ${cat.label}. Existing expenses stay untouched.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                    )
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        label = { Text("Limit (${curr.code})") },
                        prefix = { Text("${curr.symbol} ") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (currentLimit != null && currentLimit > 0L) {
                        CodexDestructiveTextButton(
                            text = "Clear ${cat.label} limit",
                            onClick = {
                                clearCategoryTarget = cat.label
                                editingCategory = null
                            },
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onSetCategoryBudget(cat.label, draft)
                    editingCategory = null
                }) { Text("Save limit", color = c.accent, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { editingCategory = null }) { Text("Cancel", color = c.textSecondary) }
            },
        )
    }

    clearCategoryTarget?.let { catLabel ->
        CodexConfirmDialog(
            title = "Clear $catLabel limit?",
            message = "Remove the monthly cap for $catLabel? Existing expenses in this category stay untouched.",
            confirmLabel = "Clear limit",
            isDestructive = true,
            onConfirm = {
                onSetCategoryBudget(catLabel, "")
                clearCategoryTarget = null
            },
            onDismiss = { clearCategoryTarget = null },
        )
    }
}

@Composable
private fun AlertSwitchLine(
    title: String,
    subtitle: String,
    checked: Boolean,
    showDividerBelow: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    CodexLineRow(
        title = title,
        subtitle = subtitle,
        showDividerBelow = showDividerBelow,
        trailingContent = {
            StretchyCheckmark(checked = checked, onCheckedChange = onCheckedChange, description = title)
        },
    )
}
