package org.cashero.ai.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
    NOTIFICATIONS("Notifications"),
    ADMIN_PANEL("Admin panel"),
}

private data class HubItem(
    val destination: SubDestination,
    val title: String,
    val subtitle: String,
    val keywords: String,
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

    var query by remember { mutableStateOf("") }
    val trimmedQuery = query.trim().lowercase()

    val planningItems = remember(activeDebts, limitCount, activeGoals, activeRecurring) {
        listOf(
            HubItem(
                destination = SubDestination.BUDGET_ALERTS,
                title = "Budgets & alerts",
                subtitle = "Monthly caps and spending reminders",
                keywords = "budget alert cap limit notify spending",
                icon = Icons.Rounded.NotificationsActive,
                badgeTone = CodexBadgeTone.MINT,
                trailingText = if (limitCount > 0) "$limitCount set" else null,
                testTag = "more_budget_alerts",
            ),
            HubItem(
                destination = SubDestination.GOALS,
                title = "Savings goals",
                subtitle = "Track targets and add progress",
                keywords = "save goal target emergency fund",
                icon = Icons.Rounded.Flag,
                badgeTone = CodexBadgeTone.LAVENDER,
                trailingText = if (activeGoals > 0) "$activeGoals" else null,
                testTag = "more_goals",
            ),
            HubItem(
                destination = SubDestination.RECURRING,
                title = "Recurring bills",
                subtitle = "Rent, utilities, and subscriptions",
                keywords = "recurring bill rent subscription fixed auto",
                icon = Icons.Rounded.Autorenew,
                badgeTone = CodexBadgeTone.MINT,
                trailingText = if (activeRecurring > 0) "$activeRecurring" else null,
                testTag = "more_recurring",
            ),
            HubItem(
                destination = SubDestination.DEBT_PLANNER,
                title = "Debt planner",
                subtitle = "Snowball or avalanche payoff plan",
                keywords = "debt loan card payoff interest snowball avalanche",
                icon = Icons.AutoMirrored.Rounded.TrendingDown,
                badgeTone = CodexBadgeTone.PEACH,
                trailingText = if (activeDebts > 0) "$activeDebts active" else null,
                testTag = "more_debt_planner",
            ),
        )
    }

    val incomeItems = remember(invoiceCount) {
        listOf(
            HubItem(
                destination = SubDestination.PAYOUTS,
                title = "Monthly income",
                subtitle = "Salary and regular payouts",
                keywords = "income salary payout paycheck earnings",
                icon = Icons.Rounded.AccountBalance,
                badgeTone = CodexBadgeTone.MINT,
                testTag = "more_payouts",
            ),
            HubItem(
                destination = SubDestination.FREELANCER,
                title = "Freelancer workspace",
                subtitle = "Clients, invoices, and tax reserve",
                keywords = "freelancer client invoice tax pdf business",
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
                subtitle = "Profile, PIN, biometrics, backup, text size",
                keywords = "settings account pin biometric face fingerprint theme backup export password",
                icon = Icons.Rounded.Settings,
                badgeTone = CodexBadgeTone.LAVENDER,
                testTag = "more_settings",
            ),
            HubItem(
                destination = SubDestination.HELP,
                title = "Help & legal",
                subtitle = "FAQ, feedback, privacy, and terms",
                keywords = "help faq support legal privacy terms feedback",
                icon = Icons.Rounded.HelpOutline,
                badgeTone = CodexBadgeTone.MINT,
                testTag = "more_help",
            ),
        )
    }

    val adminItems = remember(state.isAdmin) {
        if (!state.isAdmin) emptyList() else listOf(
            HubItem(
                destination = SubDestination.ADMIN_PANEL,
                title = "Admin panel",
                subtitle = "Feedback inbox and usage summary",
                keywords = "admin owner feedback analytics",
                icon = Icons.Rounded.AdminPanelSettings,
                badgeTone = CodexBadgeTone.PEACH,
                trailingText = "Owner",
                testTag = "more_admin_panel",
            )
        )
    }

    fun matches(item: HubItem): Boolean {
        if (trimmedQuery.isEmpty()) return true
        return item.title.lowercase().contains(trimmedQuery) ||
            item.subtitle.lowercase().contains(trimmedQuery) ||
            item.keywords.contains(trimmedQuery)
    }

    val filteredPlanning = planningItems.filter(::matches)
    val filteredIncome = incomeItems.filter(::matches)
    val filteredApp = appItems.filter(::matches)
    val filteredAdmin = adminItems.filter(::matches)

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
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

        item(key = "hub_search") {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search tools, budgets, settings...") },
                leadingIcon = {
                    Icon(
                        Icons.Rounded.Search,
                        contentDescription = "Search tools",
                        tint = c.textSecondary,
                    )
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Clear search",
                                tint = c.textSecondary,
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = c.card,
                    unfocusedContainerColor = c.card,
                    focusedBorderColor = c.accent,
                    unfocusedBorderColor = c.border,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("more_search_input"),
            )
        }

        if (trimmedQuery.isEmpty()) {
            item(key = "hub_quick_access") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Quick access",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = c.textSecondary,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        QuickAccessTile(
                            title = "Monthly income",
                            icon = Icons.Rounded.AccountBalance,
                            tone = CodexBadgeTone.MINT,
                            onClick = { onOpen(SubDestination.PAYOUTS) },
                            modifier = Modifier.weight(1f).testTag("more_quick_payouts"),
                        )
                        QuickAccessTile(
                            title = "Budgets",
                            icon = Icons.Rounded.NotificationsActive,
                            tone = CodexBadgeTone.PEACH,
                            onClick = { onOpen(SubDestination.BUDGET_ALERTS) },
                            modifier = Modifier.weight(1f).testTag("more_quick_budgets"),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        QuickAccessTile(
                            title = "Savings goals",
                            icon = Icons.Rounded.Flag,
                            tone = CodexBadgeTone.LAVENDER,
                            onClick = { onOpen(SubDestination.GOALS) },
                            modifier = Modifier.weight(1f).testTag("more_quick_goals"),
                        )
                        QuickAccessTile(
                            title = "Settings",
                            icon = Icons.Rounded.Settings,
                            tone = CodexBadgeTone.MINT,
                            onClick = { onOpen(SubDestination.SETTINGS) },
                            modifier = Modifier.weight(1f).testTag("more_quick_settings"),
                        )
                    }
                }
            }
        }

        if (filteredPlanning.isNotEmpty()) {
            item(key = "hub_planning") {
                CodexHubSection(
                    title = "Plan your money",
                    items = filteredPlanning,
                    onOpen = onOpen,
                )
            }
        }

        if (filteredIncome.isNotEmpty()) {
            item(key = "hub_income") {
                CodexHubSection(
                    title = "Income & work",
                    items = filteredIncome,
                    onOpen = onOpen,
                )
            }
        }

        if (filteredApp.isNotEmpty()) {
            item(key = "hub_app") {
                CodexHubSection(
                    title = "App & support",
                    items = filteredApp,
                    onOpen = onOpen,
                )
            }
        }

        if (filteredAdmin.isNotEmpty()) {
            item(key = "hub_admin") {
                CodexHubSection(
                    title = "Administration",
                    items = filteredAdmin,
                    onOpen = onOpen,
                )
            }
        }

        if (filteredPlanning.isEmpty() && filteredIncome.isEmpty() && filteredApp.isEmpty() && filteredAdmin.isEmpty()) {
            item(key = "hub_empty_search") {
                CodexGroupedCard(contentPadding = PaddingValues(18.dp)) {
                    Text(
                        text = "No matching tools",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = c.textPrimary,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Try searching for budgets, goals, bills, income, PIN, or backup.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickAccessTile(
    title: String,
    icon: ImageVector,
    tone: CodexBadgeTone,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = CasheroTheme.colors
    val tint = when (tone) {
        CodexBadgeTone.MINT -> c.accent
        CodexBadgeTone.PEACH -> c.orange
        CodexBadgeTone.LAVENDER -> c.teal
        CodexBadgeTone.RED -> c.red
    }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = c.card,
        border = BorderStroke(1.dp, c.border),
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(c.cardHigh),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(18.dp),
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = c.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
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
