package org.cashero.ai.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.cashero.ai.domain.AppNotification
import org.cashero.ai.ui.CasheroUiState
import org.cashero.ai.ui.components.CodexArtBanner
import org.cashero.ai.ui.components.CodexBadgeTone
import org.cashero.ai.ui.components.CodexGroupedCard
import org.cashero.ai.ui.components.CodexLineRow
import org.cashero.ai.ui.components.CodexPillChip
import org.cashero.ai.ui.components.CodexSoftButton
import org.cashero.ai.ui.theme.CasheroTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class NotificationFilter(val label: String) {
    ALL("All"),
    BUDGET("Budgets"),
    GOALS("Goals"),
    RECURRING("Bills"),
}

@Composable
fun NotificationsScreen(
    state: CasheroUiState,
    onOpenAlertSettings: () -> Unit,
    onOpenDestination: (SubDestination) -> Unit,
    onClearAll: () -> Unit,
) {
    val c = CasheroTheme.colors
    var activeFilter by remember { mutableStateOf(NotificationFilter.ALL) }
    val allItems = state.workspace.notifications

    val filtered = remember(allItems, activeFilter) {
        when (activeFilter) {
            NotificationFilter.ALL -> allItems
            NotificationFilter.BUDGET -> allItems.filter { it.type == "budget" || it.type == "suspicious" }
            NotificationFilter.GOALS -> allItems.filter { it.type == "goal" }
            NotificationFilter.RECURRING -> allItems.filter { it.type == "recurring" }
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "notif_actions") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CodexSoftButton(
                    text = "Alert settings",
                    icon = Icons.Rounded.NotificationsActive,
                    onClick = onOpenAlertSettings,
                    modifier = Modifier.weight(1f).testTag("notif_settings_btn"),
                )
                if (allItems.isNotEmpty()) {
                    CodexSoftButton(
                        text = "Clear all",
                        icon = Icons.Rounded.DeleteSweep,
                        onClick = onClearAll,
                        modifier = Modifier.weight(0.9f).testTag("notif_clear_all_btn"),
                    )
                }
            }
        }

        if (allItems.isNotEmpty()) {
            item(key = "notif_filters") {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    NotificationFilter.entries.forEach { filter ->
                        CodexPillChip(
                            text = filter.label,
                            selected = activeFilter == filter,
                            onClick = { activeFilter = filter },
                        )
                    }
                }
            }
        }

        if (allItems.isEmpty()) {
            item(key = "notif_empty") {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    CodexArtBanner(
                        icon = Icons.Rounded.NotificationsNone,
                        height = 148.dp,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "You are all caught up",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = c.textPrimary,
                        )
                        Text(
                            text = "Budget warnings, unusual spending alerts, recurring bills, and savings milestones will appear here.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.textSecondary,
                        )
                    }
                    CodexSoftButton(
                        text = "Manage alert rules",
                        icon = Icons.Rounded.NotificationsActive,
                        onClick = onOpenAlertSettings,
                    )
                }
            }
        } else if (filtered.isEmpty()) {
            item(key = "notif_filter_empty") {
                CodexGroupedCard(contentPadding = PaddingValues(18.dp)) {
                    Text(
                        text = "No ${activeFilter.label.lowercase()} alerts",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = c.textPrimary,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Switch to All to see your other recent notifications.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                    )
                }
            }
        } else {
            item(key = "notif_count_label") {
                Text(
                    text = if (filtered.size == 1) "1 notification" else "${filtered.size} notifications",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = c.textSecondary,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
            item(key = "notif_list") {
                CodexGroupedCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                    filtered.forEachIndexed { idx, item ->
                        val targetDest = destinationFor(item.type)
                        CodexLineRow(
                            icon = iconFor(item.type),
                            title = item.message,
                            subtitle = buildSubtitle(item),
                            badgeTone = when (item.type) {
                                "budget" -> CodexBadgeTone.RED
                                "suspicious" -> CodexBadgeTone.PEACH
                                "goal" -> CodexBadgeTone.LAVENDER
                                "recurring" -> CodexBadgeTone.MINT
                                else -> CodexBadgeTone.forIndex(idx)
                            },
                            showChevron = targetDest != null,
                            showDividerBelow = idx < filtered.lastIndex,
                            onClick = targetDest?.let { dest -> { onOpenDestination(dest) } },
                            modifier = Modifier.testTag("notif_item_$idx"),
                        )
                    }
                }
            }
        }
    }
}

private fun destinationFor(type: String): SubDestination? = when (type) {
    "budget", "suspicious" -> SubDestination.BUDGET_ALERTS
    "goal" -> SubDestination.GOALS
    "recurring" -> SubDestination.RECURRING
    else -> null
}

private fun iconFor(type: String) = when (type) {
    "budget", "suspicious" -> Icons.Rounded.WarningAmber
    "goal" -> Icons.Rounded.Flag
    "recurring" -> Icons.Rounded.Autorenew
    else -> Icons.Rounded.Notifications
}

private fun buildSubtitle(item: AppNotification): String {
    val action = when (item.type) {
        "budget" -> "Tap to review limits"
        "suspicious" -> "Tap to inspect spending"
        "goal" -> "Tap to view goal"
        "recurring" -> "Tap to review bill"
        else -> "In-app alert"
    }
    if (item.timestamp <= 0L) return action
    val formatted = runCatching {
        SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(item.timestamp))
    }.getOrNull()
    return if (formatted.isNullOrBlank()) action else "$formatted | $action"
}
