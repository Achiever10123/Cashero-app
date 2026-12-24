package org.cashero.ai.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.cashero.ai.ui.CasheroUiState
import org.cashero.ai.ui.components.CasheroCard
import org.cashero.ai.ui.components.SectionLabel
import org.cashero.ai.ui.theme.CasheroTheme

enum class SubDestination(val title: String) {
    BUDGET_ALERTS("Budget Limits & Alerts"),
    DEBT_PLANNER("Debt Payoff Planner"),
    FREELANCER("Freelancer Workspace"),
    GOALS("Savings Goals"),
    RECURRING("Recurring Expenses"),
    PAYOUTS("Monthly Payouts"),
    SETTINGS("Settings"),
    HELP("Help & Legal"),
    ADMIN_PANEL("Admin Panel"),
}

private data class HubItem(
    val destination: SubDestination,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val color: Color,
    val badge: String? = null,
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

    val colors = CasheroTheme.colors
    val planningItems = remember(activeDebts, limitCount, activeGoals, activeRecurring, colors) {
        listOf(
            HubItem(
                destination = SubDestination.DEBT_PLANNER,
                title = "Debt Payoff Planner",
                subtitle = "Snowball & avalanche timelines with progress milestones",
                icon = Icons.AutoMirrored.Rounded.TrendingDown,
                color = colors.accent,
                badge = if (activeDebts > 0) "$activeDebts active" else "New",
                testTag = "more_debt_planner",
            ),
            HubItem(
                destination = SubDestination.BUDGET_ALERTS,
                title = "Budget Limits & Alerts",
                subtitle = "Set spending caps & get notified before you overspend",
                icon = Icons.Rounded.NotificationsActive,
                color = colors.red,
                badge = if (limitCount > 0) "$limitCount set" else "Setup",
                testTag = "more_budget_alerts",
            ),
            HubItem(
                destination = SubDestination.GOALS,
                title = "Savings Goals",
                subtitle = "Save toward targets and celebrate milestones",
                icon = Icons.Rounded.Flag,
                color = colors.green,
                badge = if (activeGoals > 0) "$activeGoals" else null,
                testTag = "more_goals",
            ),
            HubItem(
                destination = SubDestination.RECURRING,
                title = "Recurring Bills",
                subtitle = "Manage subscriptions & fixed monthly expenses",
                icon = Icons.Rounded.Autorenew,
                color = colors.teal,
                badge = if (activeRecurring > 0) "$activeRecurring" else null,
                testTag = "more_recurring",
            ),
        )
    }

    val incomeItems = remember(invoiceCount, colors) {
        listOf(
            HubItem(
                destination = SubDestination.PAYOUTS,
                title = "Monthly Payouts",
                subtitle = "Log your salary or regular monthly income",
                icon = Icons.Rounded.AccountBalance,
                color = colors.yellow,
                testTag = "more_payouts",
            ),
            HubItem(
                destination = SubDestination.FREELANCER,
                title = "Freelancer Workspace",
                subtitle = "Clients, invoices, tax reserves & emergency fund",
                icon = Icons.Rounded.Work,
                color = colors.accent,
                badge = if (invoiceCount > 0) "$invoiceCount inv" else null,
                testTag = "more_freelancer",
            ),
        )
    }

    val appItems = remember(state.isAdmin, colors) {
        buildList {
            add(
                HubItem(
                    destination = SubDestination.SETTINGS,
                    title = "Settings & Backups",
                    subtitle = "Currency, dark mode, text size, PIN lock & exports",
                    icon = Icons.Rounded.Settings,
                    color = colors.textSecondary,
                    testTag = "more_settings",
                )
            )
            add(
                HubItem(
                    destination = SubDestination.HELP,
                    title = "Help, Privacy & Terms",
                    subtitle = "FAQs, in-app support, Privacy Policy & Terms",
                    icon = Icons.Rounded.HelpOutline,
                    color = colors.accent,
                    testTag = "more_help",
                )
            )
            if (state.isAdmin) {
                add(
                    HubItem(
                        destination = SubDestination.ADMIN_PANEL,
                        title = "Admin Panel",
                        subtitle = "User feedback inbox, interactions & analytics",
                        icon = Icons.Rounded.AdminPanelSettings,
                        color = colors.teal,
                        badge = "Owner",
                        testTag = "more_admin_panel",
                    )
                )
            }
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Quick summary header
        item(key = "hub_header") {
            CasheroCard(
                containerColor = colors.accent.copy(alpha = 0.08f),
                contentPadding = PaddingValues(16.dp)
            ) {
                Text(
                    text = if (state.settings.profile == "freelancer") "Freelancer Workspace" else "Personal Workspace",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Everything is organized below. Tap any row to open it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
        }

        // Section 1: Planning & Alerts
        item(key = "hub_planning") {
            HubSectionGroup(
                label = "PLANNING & ALERTS",
                items = planningItems,
                onOpen = onOpen,
            )
        }

        // Section 2: Income & Work
        item(key = "hub_income") {
            HubSectionGroup(
                label = "INCOME & WORK",
                items = incomeItems,
                onOpen = onOpen,
            )
        }

        // Section 3: App & Help
        item(key = "hub_app") {
            HubSectionGroup(
                label = "APP & SUPPORT",
                items = appItems,
                onOpen = onOpen,
            )
        }
    }
}

@Composable
private fun HubSectionGroup(
    label: String,
    items: List<HubItem>,
    onOpen: (SubDestination) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel(label)
        CasheroCard(contentPadding = PaddingValues(0.dp)) {
            items.forEachIndexed { idx, item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 68.dp)
                        .clickable(role = Role.Button) { onOpen(item.destination) }
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .testTag(item.testTag),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(item.color.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            item.icon,
                            contentDescription = null,
                            tint = item.color,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            item.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = CasheroTheme.colors.textPrimary
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            item.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = CasheroTheme.colors.textMuted
                        )
                    }
                    if (item.badge != null) {
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            shape = CircleShape,
                            color = item.color.copy(alpha = 0.14f)
                        ) {
                            Text(
                                item.badge,
                                style = MaterialTheme.typography.labelSmall,
                                color = item.color,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        Icons.Rounded.ChevronRight,
                        contentDescription = "Open ${item.title}",
                        tint = CasheroTheme.colors.textMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
                if (idx < items.lastIndex) {
                    HorizontalDivider(
                        color = CasheroTheme.colors.border,
                        modifier = Modifier.padding(start = 74.dp)
                    )
                }
            }
        }
    }
}
