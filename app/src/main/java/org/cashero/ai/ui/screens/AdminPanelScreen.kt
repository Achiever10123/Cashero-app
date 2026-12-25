package org.cashero.ai.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.cashero.ai.data.AnalyticsEventRecord
import org.cashero.ai.data.FeedbackSubmission
import org.cashero.ai.ui.components.CodexBadgeTone
import org.cashero.ai.ui.components.CodexBarChart
import org.cashero.ai.ui.components.CodexBarItem
import org.cashero.ai.ui.components.CodexConfirmDialog
import org.cashero.ai.ui.components.CodexDestructiveTextButton
import org.cashero.ai.ui.components.CodexGroupedCard
import org.cashero.ai.ui.components.CodexHeroCard
import org.cashero.ai.ui.components.CodexHintBox
import org.cashero.ai.ui.components.CodexLineRow
import org.cashero.ai.ui.components.CodexPillChip
import org.cashero.ai.ui.components.CodexPrimaryButton
import org.cashero.ai.ui.components.CodexSegmentedControl
import org.cashero.ai.ui.components.CodexSoftButton
import org.cashero.ai.ui.components.CodexTag
import org.cashero.ai.ui.theme.CasheroTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminPanelScreen(
    isAuthorizedAdmin: Boolean,
    feedbackItems: List<FeedbackSubmission>,
    analyticsEvents: List<AnalyticsEventRecord>,
    isLoading: Boolean,
    errorMessage: String?,
    onUpdateFeedbackStatus: (id: String, status: String, reply: String) -> Unit,
    onDeleteFeedback: (id: String) -> Unit,
    onRefresh: () -> Unit,
) {
    if (!isAuthorizedAdmin) return

    val c = CasheroTheme.colors
    var selectedTab by remember { mutableIntStateOf(0) }
    var statusFilter by remember { mutableStateOf("all") }
    var editingFeedback by remember { mutableStateOf<FeedbackSubmission?>(null) }
    var deleteTarget by remember { mutableStateOf<FeedbackSubmission?>(null) }

    val openCount = remember(feedbackItems) { feedbackItems.count { it.status == "open" } }
    val uniqueUsers = remember(analyticsEvents, feedbackItems) {
        (analyticsEvents.map { it.userId } + feedbackItems.map { it.userId }).filter { it.isNotBlank() }.toSet().size
    }
    val topEvents = remember(analyticsEvents) {
        analyticsEvents.groupingBy { it.eventName.ifBlank { "unknown" } }.eachCount()
            .entries.sortedByDescending { it.value }.take(6)
    }
    val topScreens = remember(analyticsEvents) {
        analyticsEvents.filter { it.screen.isNotBlank() }
            .groupingBy { it.screen }.eachCount()
            .entries.sortedByDescending { it.value }.take(6)
    }
    val filteredFeedback = remember(feedbackItems, statusFilter) {
        if (statusFilter == "all") feedbackItems else feedbackItems.filter { it.status == statusFilter }
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "admin_hero") {
            CodexHeroCard(
                eyebrow = "Open feedback tickets",
                primaryValue = openCount.toString(),
                subtitle = "${feedbackItems.size} total ticket(s)",
                leftLabel = "Active users",
                leftValue = uniqueUsers.toString(),
                rightLabel = "Events",
                rightValue = analyticsEvents.size.toString(),
            )
        }

        item(key = "admin_controls") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CodexSoftButton(
                    text = "Refresh data",
                    icon = Icons.Rounded.Refresh,
                    onClick = onRefresh,
                    modifier = Modifier.testTag("admin_refresh_btn"),
                )
                CodexSegmentedControl(
                    options = listOf("Feedback", "Analytics"),
                    selectedIndex = selectedTab,
                    onSelect = { selectedTab = it },
                    testTagPrefix = "admin_tab",
                )
            }
        }

        if (isLoading) {
            item(key = "admin_loading") {
                Box(modifier = Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = c.accent)
                }
            }
        }

        errorMessage?.let { err ->
            item(key = "admin_error") {
                CodexHintBox(text = err, isWarning = true)
            }
        }

        if (selectedTab == 0) {
            item(key = "admin_filters") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("all" to "All", "open" to "Open", "reviewed" to "Reviewed", "resolved" to "Resolved").forEach { (key, label) ->
                        CodexPillChip(
                            text = label,
                            selected = statusFilter == key,
                            onClick = { statusFilter = key },
                        )
                    }
                }
            }

            if (filteredFeedback.isEmpty() && !isLoading) {
                item(key = "admin_fb_empty") {
                    CodexGroupedCard {
                        Text("No feedback messages yet", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = c.textPrimary)
                        Spacer(Modifier.height(4.dp))
                        Text("Messages submitted in Help & legal appear here.", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                    }
                }
            } else {
                item(key = "admin_fb_list") {
                    CodexGroupedCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                        filteredFeedback.forEachIndexed { idx, item ->
                            val badgeColor = when (item.status) {
                                "resolved" -> c.green
                                "reviewed" -> c.accent
                                else -> c.yellow
                            }
                            CodexLineRow(
                                icon = Icons.Rounded.Forum,
                                title = item.subject.ifBlank { item.category.replaceFirstChar { it.uppercase() } },
                                subtitle = item.message.take(72) + if (item.message.length > 72) "..." else "",
                                badgeTone = CodexBadgeTone.forIndex(idx),
                                showChevron = true,
                                showDividerBelow = idx < filteredFeedback.lastIndex,
                                onClick = { editingFeedback = item },
                                trailingContent = {
                                    CodexTag(
                                        text = item.status.replaceFirstChar { it.uppercase() },
                                        tint = badgeColor,
                                    )
                                },
                            )
                        }
                    }
                }
            }
        } else {
            item(key = "admin_events_chart") {
                CodexGroupedCard {
                    Text("Top interactions", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = c.textPrimary)
                    Spacer(Modifier.height(12.dp))
                    if (topEvents.isEmpty()) {
                        Text("No events recorded yet.", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                    } else {
                        CodexBarChart(
                            items = topEvents.map { (ev, count) ->
                                CodexBarItem(
                                    label = ev.substringBefore("_").take(6).replaceFirstChar { it.uppercase() },
                                    value = count.toFloat(),
                                )
                            },
                        )
                    }
                }
            }

            item(key = "admin_top_screens") {
                CodexGroupedCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
                    Text(
                        "Most visited screens",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = c.textPrimary,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                    if (topScreens.isEmpty()) {
                        Text(
                            "Screen visits will appear as users navigate the app.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                    } else {
                        topScreens.forEachIndexed { idx, (screen, count) ->
                            CodexLineRow(
                                title = screen.replace("_", " ").replaceFirstChar { it.uppercase() },
                                trailingText = "$count views",
                                trailingColor = c.accent,
                                showDividerBelow = idx < topScreens.lastIndex,
                            )
                        }
                    }
                }
            }

            item(key = "admin_recent_events") {
                CodexGroupedCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
                    Text(
                        "Recent activity",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = c.textPrimary,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                    val shown = analyticsEvents.take(25)
                    shown.forEachIndexed { idx, ev ->
                        CodexLineRow(
                            title = ev.eventName.replace("_", " ").replaceFirstChar { it.uppercase() },
                            subtitle = listOf(ev.screen, ev.detail, ev.userEmail).filter { it.isNotBlank() }.joinToString(", "),
                            trailingText = formatAdminTime(ev.createdAtMillis),
                            trailingColor = c.textSecondary,
                            showDividerBelow = idx < shown.lastIndex,
                        )
                    }
                }
            }
        }
    }

    editingFeedback?.let { fb ->
        var replyText by remember(fb.id) { mutableStateOf(fb.adminReply) }
        var pickedStatus by remember(fb.id) { mutableStateOf(fb.status) }
        AlertDialog(
            onDismissRequest = { editingFeedback = null },
            containerColor = c.card,
            shape = RoundedCornerShape(22.dp),
            title = { Text("Review ticket", fontWeight = FontWeight.Bold, color = c.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(fb.message, style = MaterialTheme.typography.bodyMedium, color = c.textPrimary)
                    Text(
                        listOf(fb.userEmail.ifBlank { fb.userName.ifBlank { "User" } }, fb.screen, fb.appVersion, formatAdminTime(fb.createdAtMillis))
                            .filter { it.isNotBlank() }.joinToString(", "),
                        style = MaterialTheme.typography.labelSmall,
                        color = c.textSecondary,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("open", "reviewed", "resolved").forEach { st ->
                            CodexPillChip(
                                text = st.replaceFirstChar { it.uppercase() },
                                selected = pickedStatus == st,
                                onClick = { pickedStatus = st },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = replyText,
                        onValueChange = { replyText = it },
                        label = { Text("Internal admin note") },
                        supportingText = { Text("Stored on this ticket for review only. Not emailed to the user.") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    CodexPrimaryButton(
                        text = "Save status",
                        onClick = {
                            onUpdateFeedbackStatus(fb.id, pickedStatus, replyText)
                            editingFeedback = null
                        },
                    )
                    CodexDestructiveTextButton(
                        text = "Delete ticket",
                        onClick = {
                            deleteTarget = fb
                            editingFeedback = null
                        },
                    )
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { editingFeedback = null }) { Text("Close", color = c.textSecondary) }
            },
        )
    }

    deleteTarget?.let { fb ->
        CodexConfirmDialog(
            title = "Delete feedback ticket?",
            message = "Permanently delete this ${fb.category} ticket from ${fb.userEmail.ifBlank { "user" }}?",
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = {
                onDeleteFeedback(fb.id)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null },
        )
    }
}

private fun formatAdminTime(millis: Long): String {
    if (millis <= 0L) return "now"
    return SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(millis))
}
