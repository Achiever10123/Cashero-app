package org.cashero.ai.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.cashero.ai.ui.CasheroUiState
import org.cashero.ai.ui.components.CodexBadgeTone
import org.cashero.ai.ui.components.CodexGroupedCard
import org.cashero.ai.ui.components.CodexLineRow
import org.cashero.ai.ui.theme.CasheroTheme

enum class SubDestination(val title: String) {
    BUDGET_ALERTS("Budgets & alerts"),
    DEBT_PLANNER("Debt planner"),
    FREELANCER("Freelancer workspace"),
    GOALS("Savings goals"),
    RECURRING("Recurring bills"),
    PAYOUTS("Monthly income"),
    PROFILE("Profile & security"),
    SETTINGS("Settings"),
    IMPORT_HISTORY("Import history & rules"),
    HELP("Help & legal"),
    NOTIFICATIONS("Notifications"),
    ADMIN_PANEL("Admin panel"),
}

private data class SimpleHubItem(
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
    val activeGoals = state.workspace.goals.size
    val activeDebts = state.workspace.debts.count { it.balanceMinor > 0L }
    val activeRecurring = state.workspace.recurring.size
    val limitCount = state.settings.categoryBudgets.size + (if (state.settings.monthlyBudgetMinor != null) 1 else 0)
    val invoiceCount = state.workspace.invoices.size

    val moneyTools = listOf(
        SimpleHubItem(
            destination = SubDestination.PAYOUTS,
            title = "Monthly income",
            subtitle = "Salary and payouts",
            icon = Icons.Rounded.AccountBalance,
            badgeTone = CodexBadgeTone.MINT,
            testTag = "more_payouts",
        ),
        SimpleHubItem(
            destination = SubDestination.BUDGET_ALERTS,
            title = "Budgets & alerts",
            subtitle = "Spending limits",
            icon = Icons.Rounded.NotificationsActive,
            badgeTone = CodexBadgeTone.PEACH,
            trailingText = if (limitCount > 0) "$limitCount set" else null,
            testTag = "more_budget_alerts",
        ),
        SimpleHubItem(
            destination = SubDestination.GOALS,
            title = "Savings goals",
            subtitle = "Track targets",
            icon = Icons.Rounded.Flag,
            badgeTone = CodexBadgeTone.LAVENDER,
            trailingText = if (activeGoals > 0) "$activeGoals" else null,
            testTag = "more_goals",
        ),
        SimpleHubItem(
            destination = SubDestination.RECURRING,
            title = "Recurring bills",
            subtitle = "Rent and subscriptions",
            icon = Icons.Rounded.Autorenew,
            badgeTone = CodexBadgeTone.MINT,
            trailingText = if (activeRecurring > 0) "$activeRecurring" else null,
            testTag = "more_recurring",
        ),
        SimpleHubItem(
            destination = SubDestination.DEBT_PLANNER,
            title = "Debt planner",
            subtitle = "Payoff timeline",
            icon = Icons.AutoMirrored.Rounded.TrendingDown,
            badgeTone = CodexBadgeTone.PEACH,
            trailingText = if (activeDebts > 0) "$activeDebts active" else null,
            testTag = "more_debt_planner",
        ),
        SimpleHubItem(
            destination = SubDestination.FREELANCER,
            title = "Freelancer tools",
            subtitle = "Clients and invoices",
            icon = Icons.Rounded.Work,
            badgeTone = CodexBadgeTone.LAVENDER,
            trailingText = if (invoiceCount > 0) "$invoiceCount" else null,
            testTag = "more_freelancer",
        ),
    )

    val appItems = buildList {
        add(
            SimpleHubItem(
                destination = SubDestination.SETTINGS,
                title = "Settings",
                subtitle = "Currency, theme, backup, updates",
                icon = Icons.Rounded.Settings,
                badgeTone = CodexBadgeTone.MINT,
                testTag = "more_settings",
            )
        )
        add(
            SimpleHubItem(
                destination = SubDestination.IMPORT_HISTORY,
                title = "Import history & rules",
                subtitle = "Undo past imports and edit sender rules",
                icon = Icons.Rounded.History,
                badgeTone = CodexBadgeTone.LAVENDER,
                testTag = "more_import_history",
            )
        )
        add(
            SimpleHubItem(
                destination = SubDestination.HELP,
                title = "Help & feedback",
                subtitle = "FAQs, report a bug, legal",
                icon = Icons.AutoMirrored.Rounded.HelpOutline,
                badgeTone = CodexBadgeTone.PEACH,
                testTag = "more_help",
            )
        )
        if (state.isAdmin) {
            add(
                SimpleHubItem(
                    destination = SubDestination.ADMIN_PANEL,
                    title = "Admin panel",
                    subtitle = "Feedback and analytics",
                    icon = Icons.Rounded.AdminPanelSettings,
                    badgeTone = CodexBadgeTone.LAVENDER,
                    trailingText = "Owner",
                    testTag = "more_admin_panel",
                )
            )
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "more_tools") {
            SimpleHubSection(title = "Money tools", items = moneyTools, onOpen = onOpen)
        }
        item(key = "more_app") {
            SimpleHubSection(title = "App", items = appItems, onOpen = onOpen)
        }
    }
}

@Composable
private fun SimpleHubSection(
    title: String,
    items: List<SimpleHubItem>,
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
