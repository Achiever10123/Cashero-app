package org.cashero.ai.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.cashero.ai.ui.CasheroUiState
import org.cashero.ai.ui.components.CodexBadgeTone
import org.cashero.ai.ui.components.CodexGroupedCard
import org.cashero.ai.ui.components.CodexLineRow
import org.cashero.ai.ui.components.CodexTag
import org.cashero.ai.ui.theme.CasheroTheme

enum class SubDestination(val title: String) {
    BUDGET_ALERTS("Budgets & alerts"),
    DEBT_PLANNER("Debt planner"),
    FREELANCER("Freelancer workspace"),
    GOALS("Savings goals"),
    RECURRING("Recurring bills"),
    PAYOUTS("Monthly income"),
    SETTINGS("Settings"),
    HELP("Help & legal"),
    ADMIN_PANEL("Admin panel"),
}

private data class HubItem(
    val destination: SubDestination,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val badgeTone: CodexBadgeTone,
    val trailingText: String? = null,
    val testTag: String,
)

@Composable
fun MoreHubScreen(
    state: CasheroUiState,
    onOpen: (SubDestination) -> Unit,
) {
    val c = CasheroTheme.colors
    val activeGoals = state.workspace.goals.size
    val activeDebts = state.workspace.debts.count { it.balanceMinor > 0L }
    val activeRecurring = state.workspace.recurring.size
    val limitCount = state.settings.categoryBudgets.size + (if (state.settings.monthlyBudgetMinor != null) 1 else 0)
    val invoiceCount = state.workspace.invoices.size

    val planningItems = remember(activeDebts, limitCount, activeGoals, activeRecurring) {
        listOf(
            HubItem(
                destination = SubDestination.DEBT_PLANNER,
                title = "Debt planner",
                subtitle = "Payoff order, rates, and timeline",
                icon = Icons.AutoMirrored.Rounded.TrendingDown,
                badgeTone = CodexBadgeTone.PEACH,
                trailingText = if (activeDebts > 0) "$activeDebts active" else null,
                testTag = "more_debt_planner",
            ),
            HubItem(
                destination = SubDestination.BUDGET_ALERTS,
                title = "Budgets & alerts",
                subtitle = "Spending caps and notification preferences",
                icon = Icons.Rounded.NotificationsActive,
                badgeTone = CodexBadgeTone.MINT,
                trailingText = if (limitCount > 0) "$limitCount set" else null,
                testTag = "more_budget_alerts",
            ),
            HubItem(
                destination = SubDestination.GOALS,
                title = "Savings goals",
                subtitle = "Targets and recorded contributions",
                icon = Icons.Rounded.Flag,
                badgeTone = CodexBadgeTone.LAVENDER,
                trailingText = if (activeGoals > 0) "$activeGoals" else null,
                testTag = "more_goals",
            ),
            HubItem(
                destination = SubDestination.RECURRING,
                title = "Recurring bills",
                subtitle = "Fixed expenses and subscriptions",
                icon = Icons.Rounded.Autorenew,
                badgeTone = CodexBadgeTone.MINT,
                trailingText = if (activeRecurring > 0) "$activeRecurring" else null,
                testTag = "more_recurring",
            ),
        )
    }

    val incomeItems = remember(invoiceCount) {
        listOf(
            HubItem(
                destination = SubDestination.PAYOUTS,
                title = "Monthly income",
                subtitle = "Salary and regular monthly payouts",
                icon = Icons.Rounded.AccountBalance,
                badgeTone = CodexBadgeTone.MINT,
                testTag = "more_payouts",
            ),
            HubItem(
                destination = SubDestination.FREELANCER,
                title = "Freelancer workspace",
                subtitle = "Invoices, clients, and tax reserves",
                icon = Icons.Rounded.Work,
                badgeTone = CodexBadgeTone.PEACH,
                trailingText = if (invoiceCount > 0) "$invoiceCount" else null,
                testTag = "more_freelancer",
            ),
        )
    }

    val appItems = remember {
        listOf(
            HubItem(
                destination = SubDestination.SETTINGS,
                title = "Settings",
                subtitle = "Account, currency, security, and backups",
                icon = Icons.Rounded.Settings,
                badgeTone = CodexBadgeTone.LAVENDER,
                testTag = "more_settings",
            ),
            HubItem(
                destination = SubDestination.HELP,
                title = "Help & legal",
                subtitle = "FAQs, support, privacy policy, and terms",
                icon = Icons.Rounded.HelpOutline,
                badgeTone = CodexBadgeTone.MINT,
                testTag = "more_help",
            ),
        )
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "hub_mode_header") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 4.dp),
            ) {
                CodexTag(
                    text = if (state.settings.profile == "freelancer") "Freelancer mode" else "Personal mode",
                    tint = c.accent,
                )
                Text(
                    text = state.settings.currency,
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        item(key = "hub_planning") {
            CodexHubSection(
                title = "Plan your money",
                items = planningItems,
                onOpen = onOpen,
            )
        }

        item(key = "hub_income") {
            CodexHubSection(
                title = "Income & work",
                items = incomeItems,
                onOpen = onOpen,
            )
        }

        item(key = "hub_app") {
            CodexHubSection(
                title = "App & support",
                items = appItems,
                onOpen = onOpen,
            )
        }

        if (state.isAdmin) {
            item(key = "hub_admin") {
                CodexHubSection(
                    title = "Administration",
                    items = listOf(
                        HubItem(
                            destination = SubDestination.ADMIN_PANEL,
                            title = "Admin panel",
                            subtitle = "Feedback inbox and usage summary",
                            icon = Icons.Rounded.AdminPanelSettings,
                            badgeTone = CodexBadgeTone.PEACH,
                            trailingText = "Owner",
                            testTag = "more_admin_panel",
                        )
                    ),
                    onOpen = onOpen,
                )
            }
        }
    }
}

@Composable
private fun CodexHubSection(
    title: String,
    items: List<HubItem>,
    onOpen: (SubDestination) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = CasheroTheme.colors.textSecondary,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        CodexGroupedCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
            items.forEachIndexed { idx, item ->
                CodexLineRow(
                    icon = item.icon,
                    title = item.title,
                    subtitle = item.subtitle,
                    trailingText = item.trailingText,
                    trailingColor = CasheroTheme.colors.textSecondary,
                    badgeTone = item.badgeTone,
                    showChevron = true,
                    showDividerBelow = idx < items.lastIndex,
                    onClick = { onOpen(item.destination) },
                    modifier = Modifier.testTag(item.testTag),
                )
            }
        }
    }
}
