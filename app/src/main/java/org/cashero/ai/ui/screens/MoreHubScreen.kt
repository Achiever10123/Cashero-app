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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.cashero.ai.ui.components.CasheroCard
import org.cashero.ai.ui.theme.CasheroTheme

enum class SubDestination(val title: String) {
    FREELANCER("Freelancer Workspace"),
    GOALS("Savings Goals"),
    RECURRING("Recurring Expenses"),
    PAYOUTS("Monthly Payouts"),
    SETTINGS("Settings"),
}

private data class HubItem(
    val destination: SubDestination,
    val subtitle: String,
    val icon: ImageVector,
    val color: Color,
)

@Composable
fun MoreHubScreen(
    onOpen: (SubDestination) -> Unit,
) {
    val items = listOf(
        HubItem(SubDestination.FREELANCER, "Clients, invoices, projects, tax reserve & emergency fund", Icons.Rounded.Work, CasheroTheme.colors.accent),
        HubItem(SubDestination.GOALS, "Track savings targets & contributions", Icons.Rounded.Flag, CasheroTheme.colors.green),
        HubItem(SubDestination.RECURRING, "Subscriptions & fixed monthly expenses", Icons.Rounded.Autorenew, CasheroTheme.colors.teal),
        HubItem(SubDestination.PAYOUTS, "Log monthly income & salary history", Icons.Rounded.AccountBalance, CasheroTheme.colors.yellow),
        HubItem(SubDestination.SETTINGS, "Currency, theme, PIN lock, demo mode & backups", Icons.Rounded.Settings, CasheroTheme.colors.textSecondary),
    )

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(items) { item ->
            CasheroCard(
                modifier = Modifier.clip(RoundedCornerShape(18.dp)).clickable { onOpen(item.destination) },
                contentPadding = PaddingValues(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(item.color.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(item.icon, contentDescription = null, tint = item.color, modifier = Modifier.size(22.dp))
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.destination.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(item.subtitle, style = MaterialTheme.typography.bodySmall, color = CasheroTheme.colors.textMuted)
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = CasheroTheme.colors.textMuted)
                }
            }
        }
    }
}
