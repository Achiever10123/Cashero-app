package org.cashero.ai.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.cashero.ai.data.AnalyticsEventRecord
import org.cashero.ai.data.FeedbackSubmission
import org.cashero.ai.ui.components.CasheroCard
import org.cashero.ai.ui.components.SectionLabel
import org.cashero.ai.ui.theme.CasheroTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
    var selectedTab by remember { mutableIntStateOf(0) }
    var statusFilter by remember { mutableStateOf("all") }
    var editingFeedback by remember { mutableStateOf<FeedbackSubmission?>(null) }

    if (!isAuthorizedAdmin) {
        return
    }

    val openCount = remember(feedbackItems) { feedbackItems.count { it.status == "open" } }
    val uniqueUsers = remember(analyticsEvents, feedbackItems) {
        (analyticsEvents.map { it.userId } + feedbackItems.map { it.userId }).filter { it.isNotBlank() }.toSet().size
    }
    val topEvents = remember(analyticsEvents) {
        analyticsEvents.groupingBy { it.eventName.ifBlank { "unknown" } }.eachCount()
            .entries.sortedByDescending { it.value }.take(8)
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
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            CasheroCard(containerColor = CasheroTheme.colors.accent.copy(alpha = 0.08f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, tint = CasheroTheme.colors.accent, modifier = Modifier.size(28.dp))
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("Admin Panel", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Live feedback inbox and user interactions", style = MaterialTheme.typography.bodySmall, color = CasheroTheme.colors.textSecondary)
                        }
                    }
                    TextButton(onClick = onRefresh, modifier = Modifier.testTag("admin_refresh_btn")) {
                        Text("Refresh")
                    }
                }
            }
        }

        // KPI Summary Row
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AdminKpiTile("Open Tickets", openCount.toString(), Icons.Rounded.Forum, CasheroTheme.colors.yellow, Modifier.weight(1f))
                AdminKpiTile("Active Users", uniqueUsers.toString(), Icons.Rounded.Group, CasheroTheme.colors.teal, Modifier.weight(1f))
                AdminKpiTile("Events", analyticsEvents.size.toString(), Icons.Rounded.TouchApp, CasheroTheme.colors.accent, Modifier.weight(1f))
            }
        }

        item {
            PrimaryTabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Feedback (${feedbackItems.size})") },
                    modifier = Modifier.testTag("admin_tab_feedback"),
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Analytics (${analyticsEvents.size})") },
                    modifier = Modifier.testTag("admin_tab_analytics"),
                )
            }
        }

        if (isLoading) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        }

        errorMessage?.let { err ->
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CasheroTheme.colors.red.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, CasheroTheme.colors.red.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(err, style = MaterialTheme.typography.bodySmall, color = CasheroTheme.colors.red, modifier = Modifier.padding(12.dp))
                }
            }
        }

        if (selectedTab == 0) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("all" to "All", "open" to "Open", "reviewed" to "Reviewed", "resolved" to "Resolved").forEach { (key, label) ->
                        FilterChip(
                            selected = statusFilter == key,
                            onClick = { statusFilter = key },
                            label = { Text(label) },
                        )
                    }
                }
            }

            if (filteredFeedback.isEmpty() && !isLoading) {
                item {
                    CasheroCard {
                        Text("No feedback messages yet.", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Messages submitted in Help & Support will appear here in real time.",
                            style = MaterialTheme.typography.bodySmall,
                            color = CasheroTheme.colors.textMuted,
                        )
                    }
                }
            } else {
                items(filteredFeedback, key = { it.id }) { item ->
                    FeedbackAdminCard(
                        item = item,
                        onReview = { editingFeedback = item },
                        onResolve = { onUpdateFeedbackStatus(item.id, "resolved", item.adminReply) },
                        onDelete = { onDeleteFeedback(item.id) },
                    )
                }
            }
        } else {
            item {
                CasheroCard {
                    SectionLabel("Top User Interactions")
                    Spacer(Modifier.height(10.dp))
                    if (topEvents.isEmpty()) {
                        Text("No interaction events recorded yet.", style = MaterialTheme.typography.bodySmall, color = CasheroTheme.colors.textMuted)
                    } else {
                        val maxCount = (topEvents.maxOfOrNull { it.value } ?: 1).coerceAtLeast(1)
                        topEvents.forEach { (event, count) ->
                            Column(modifier = Modifier.padding(vertical = 5.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(event.replace("_", " ").replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                    Text("$count", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = CasheroTheme.colors.accent)
                                }
                                Spacer(Modifier.height(4.dp))
                                LinearProgressIndicator(
                                    progress = { count.toFloat() / maxCount.toFloat() },
                                    color = CasheroTheme.colors.accent,
                                    trackColor = CasheroTheme.colors.cardAlt,
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                                )
                            }
                        }
                    }
                }
            }

            item {
                CasheroCard {
                    SectionLabel("Most Visited Screens")
                    Spacer(Modifier.height(10.dp))
                    if (topScreens.isEmpty()) {
                        Text("Screen visits will appear as users navigate the app.", style = MaterialTheme.typography.bodySmall, color = CasheroTheme.colors.textMuted)
                    } else {
                        topScreens.forEach { (screen, count) ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(screen.replace("_", " ").replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.bodySmall, color = CasheroTheme.colors.textPrimary)
                                Text("$count views", style = MaterialTheme.typography.labelSmall, color = CasheroTheme.colors.teal, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            item { SectionLabel("Recent Activity Log") }
            items(analyticsEvents.take(40), key = { it.id }) { ev ->
                CasheroCard(contentPadding = PaddingValues(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                ev.eventName.replace("_", " ").replaceFirstChar { it.uppercase() },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = CasheroTheme.colors.textPrimary,
                            )
                            Text(
                                listOf(ev.screen, ev.detail, ev.userEmail).filter { it.isNotBlank() }.joinToString(" | "),
                                style = MaterialTheme.typography.labelSmall,
                                color = CasheroTheme.colors.textMuted,
                            )
                        }
                        Text(
                            formatAdminTime(ev.createdAtMillis),
                            style = MaterialTheme.typography.labelSmall,
                            color = CasheroTheme.colors.textMuted,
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
            shape = RoundedCornerShape(20.dp),
            title = { Text("Update Feedback") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(fb.message, style = MaterialTheme.typography.bodySmall, color = CasheroTheme.colors.textSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("open", "reviewed", "resolved").forEach { st ->
                            FilterChip(
                                selected = pickedStatus == st,
                                onClick = { pickedStatus = st },
                                label = { Text(st.replaceFirstChar { it.uppercase() }) },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = replyText,
                        onValueChange = { replyText = it },
                        label = { Text("Admin note / reply") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onUpdateFeedbackStatus(fb.id, pickedStatus, replyText)
                    editingFeedback = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingFeedback = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun AdminKpiTile(
    label: String,
    value: String,
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    CasheroCard(modifier = modifier, contentPadding = PaddingValues(12.dp)) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        Spacer(Modifier.height(6.dp))
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = CasheroTheme.colors.textPrimary)
        Text(label, style = MaterialTheme.typography.labelSmall, color = CasheroTheme.colors.textMuted)
    }
}

@Composable
private fun FeedbackAdminCard(
    item: FeedbackSubmission,
    onReview: () -> Unit,
    onResolve: () -> Unit,
    onDelete: () -> Unit,
) {
    val badgeColor = when (item.status) {
        "resolved" -> CasheroTheme.colors.green
        "reviewed" -> CasheroTheme.colors.teal
        else -> CasheroTheme.colors.yellow
    }
    CasheroCard(contentPadding = PaddingValues(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = CircleShape, color = badgeColor.copy(alpha = 0.16f)) {
                    Text(
                        item.status.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
                Surface(shape = CircleShape, color = CasheroTheme.colors.accent.copy(alpha = 0.12f)) {
                    Text(
                        item.category.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = CasheroTheme.colors.accent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
            Text(formatAdminTime(item.createdAtMillis), style = MaterialTheme.typography.labelSmall, color = CasheroTheme.colors.textMuted)
        }
        Spacer(Modifier.height(8.dp))
        if (item.subject.isNotBlank()) {
            Text(item.subject, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(2.dp))
        }
        Text(item.message, style = MaterialTheme.typography.bodySmall, color = CasheroTheme.colors.textPrimary)
        Spacer(Modifier.height(6.dp))
        Text(
            listOf(item.userEmail.ifBlank { item.userName.ifBlank { "User" } }, item.screen, item.appVersion)
                .filter { it.isNotBlank() }.joinToString(" | "),
            style = MaterialTheme.typography.labelSmall,
            color = CasheroTheme.colors.textMuted,
        )
        if (item.adminReply.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(CasheroTheme.colors.teal.copy(alpha = 0.08f))
                    .padding(8.dp)
            ) {
                Text("Note: ${item.adminReply}", style = MaterialTheme.typography.labelSmall, color = CasheroTheme.colors.teal)
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(
                onClick = onReview,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Rounded.MarkEmailRead, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Reply / Status")
            }
            if (item.status != "resolved") {
                Button(
                    onClick = onResolve,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Resolve")
                }
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete feedback", tint = CasheroTheme.colors.red)
            }
        }
    }
}

private fun formatAdminTime(millis: Long): String {
    if (millis <= 0L) return "now"
    return SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(millis))
}
