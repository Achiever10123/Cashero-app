package org.cashero.ai.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.cashero.ai.data.FeedbackController
import org.cashero.ai.data.NoOpFeedbackController
import org.cashero.ai.domain.Expense
import org.cashero.ai.domain.ExpenseCategory
import org.cashero.ai.domain.MoneyUtils
import org.cashero.ai.ui.theme.CasheroTheme
import org.cashero.ai.ui.theme.JetBrainsMonoFontFamily

val LocalPrivacyMode = compositionLocalOf { false }
val LocalFeedback = compositionLocalOf<FeedbackController> { NoOpFeedbackController }

@Composable
fun CasheroCard(
    modifier: Modifier = Modifier,
    containerColor: Color = CasheroTheme.colors.card,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = containerColor,
        border = BorderStroke(
            width = if (CasheroTheme.colors.isHighContrast) 1.5.dp else 1.dp,
            color = CasheroTheme.colors.border
        ),
        tonalElevation = 0.dp,
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

@Composable
fun SectionLabel(
    text: String,
    modifier: Modifier = Modifier,
    trailing: @Composable (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = text.uppercase(),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = CasheroTheme.colors.textSecondary,
        )
        trailing?.invoke()
    }
}

@Composable
fun StatTile(
    label: String,
    value: String,
    subtitle: String? = null,
    accentColor: Color = CasheroTheme.colors.accent,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier,
) {
    CasheroCard(
        modifier = modifier,
        contentPadding = PaddingValues(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = CasheroTheme.colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (icon != null) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (CasheroTheme.colors.isHighContrast) CasheroTheme.colors.cardHigh else CasheroTheme.colors.cardHigh),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontFeatureSettings = "tnum",
            ),
            fontWeight = FontWeight.Bold,
            color = CasheroTheme.colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = CasheroTheme.colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun CategoryIconBadge(
    categoryLabel: String,
    sizeDp: Int = 40,
    badgeIndex: Int? = null,
) {
    val category = ExpenseCategory.fromLabel(categoryLabel)
    val tone = if (badgeIndex != null) {
        CodexBadgeTone.forIndex(badgeIndex)
    } else {
        CodexBadgeTone.forIndex(category.ordinal)
    }
    val (bg, fg) = codexBadgeColors(tone)
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = category.icon,
            contentDescription = category.label,
            tint = fg,
            modifier = Modifier.size((sizeDp * 0.50f).dp)
        )
    }
}

@Composable
fun ExpenseRow(
    expense: Expense,
    currency: String,
    onClick: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    badgeIndex: Int? = null,
    showDividerBelow: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val category = ExpenseCategory.fromLabel(expense.category)
    val hidden = LocalPrivacyMode.current
    val walletText = expense.wallet.ifBlank { "Cash" }
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CategoryIconBadge(expense.category, sizeDp = 40, badgeIndex = badgeIndex)
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = expense.note.ifBlank { expense.category },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = CasheroTheme.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${category.label} · $walletText · ${expense.date}",
                    style = MaterialTheme.typography.bodySmall,
                    color = CasheroTheme.colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (expense.tags.isNotEmpty() || expense.recurringId != null || expense.splitOwedMinor > 0L) {
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (expense.splitOwedMinor > 0L && !expense.splitSettled) {
                            StatusPill(
                                "Owed ${MoneyUtils.shortOrMask(expense.splitOwedMinor, currency, hidden)}",
                                CasheroTheme.colors.yellow
                            )
                        } else if (expense.splitOwedMinor > 0L) {
                            StatusPill("Settled", CasheroTheme.colors.green)
                        }
                        if (expense.recurringId != null) {
                            StatusPill("Recurring", CasheroTheme.colors.accent)
                        }
                        expense.tags.take(2).forEach { tag ->
                            StatusPill("#$tag", CasheroTheme.colors.accent)
                        }
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = "-${MoneyUtils.formatOrMask(expense.amountMinor, currency, hidden)}",
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontFeatureSettings = "tnum",
                ),
                fontWeight = FontWeight.SemiBold,
                color = CasheroTheme.colors.textPrimary,
                maxLines = 1,
            )
            if (onDelete != null) {
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete transaction",
                        tint = CasheroTheme.colors.textMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
        if (showDividerBelow) {
            androidx.compose.material3.HorizontalDivider(
                color = CasheroTheme.colors.border,
                thickness = 1.dp,
            )
        }
    }
}

@Composable
fun StatusPill(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = color.copy(alpha = 0.14f),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            maxLines = 1,
        )
    }
}

@Composable
fun MonthPillRow(
    months: List<String>,
    selectedMonthKey: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 2.dp),
    ) {
        items(months) { mk ->
            val selected = mk == selectedMonthKey
            Surface(
                shape = CircleShape,
                color = if (selected) CasheroTheme.colors.accent else CasheroTheme.colors.cardAlt,
                border = if (selected) null else BorderStroke(1.dp, CasheroTheme.colors.border),
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable { onSelect(mk) }
            ) {
                Text(
                    text = MoneyUtils.monthLabel(mk),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) MaterialTheme.colorScheme.onPrimary else CasheroTheme.colors.textSecondary,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                )
            }
        }
    }
}

@Composable
fun EmptyStateView(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 32.dp, horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(CasheroTheme.colors.accent.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = CasheroTheme.colors.accent,
                modifier = Modifier.size(28.dp)
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = CasheroTheme.colors.textPrimary,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = CasheroTheme.colors.textSecondary,
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(16.dp))
            androidx.compose.material3.Button(onClick = onAction) {
                Text(actionLabel)
            }
        }
    }
}
