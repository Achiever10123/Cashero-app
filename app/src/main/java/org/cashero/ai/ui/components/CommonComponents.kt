package org.cashero.ai.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.HorizontalDivider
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
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = category.icon,
            contentDescription = category.label,
            tint = fg,
            modifier = Modifier.size((sizeDp * 0.50f).dp),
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
            verticalAlignment = Alignment.CenterVertically,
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
                                CasheroTheme.colors.yellow,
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
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
        if (showDividerBelow) {
            HorizontalDivider(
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
