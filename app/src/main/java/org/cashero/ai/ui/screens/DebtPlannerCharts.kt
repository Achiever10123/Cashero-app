package org.cashero.ai.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.cashero.ai.domain.DebtComparison
import org.cashero.ai.domain.DebtMilestone
import org.cashero.ai.domain.DebtPayoffItem
import org.cashero.ai.domain.DebtPlannerEngine
import org.cashero.ai.domain.DebtStrategy
import org.cashero.ai.domain.DebtTimelinePoint
import org.cashero.ai.domain.MoneyUtils
import org.cashero.ai.ui.components.CodexGroupedCard
import org.cashero.ai.ui.components.CodexTag
import org.cashero.ai.ui.components.LocalPrivacyMode
import org.cashero.ai.ui.theme.CasheroTheme
import org.cashero.ai.ui.theme.CodexBarMuted
import org.cashero.ai.ui.theme.JetBrainsMonoFontFamily

@Composable
fun DebtTimelineChartCard(
    comparison: DebtComparison,
    currencyCode: String,
) {
    val c = CasheroTheme.colors
    val hidden = LocalPrivacyMode.current
    val active = comparison.activePlan
    val alternate = if (active.strategy == DebtStrategy.SNOWBALL) comparison.avalanchePlan else comparison.snowballPlan
    val baseline = comparison.baselineMinOnlyPlan
    val hasExtra = active.extraMonthlyMinor > 0L

    val maxBalance = maxOf(
        active.totalCurrentMinor,
        alternate.totalCurrentMinor,
        baseline.totalCurrentMinor,
        1L,
    ).toFloat()
    val maxMonths = maxOf(
        active.timeline.maxOfOrNull { it.monthIndex } ?: 1,
        alternate.timeline.maxOfOrNull { it.monthIndex } ?: 1,
        if (hasExtra) baseline.timeline.maxOfOrNull { it.monthIndex } ?: 1 else 1,
        1,
    ).toFloat()

    CodexGroupedCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    "Repayment timeline",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = c.textPrimary,
                )
                Text(
                    "Projected remaining balance",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                )
            }
            CodexTag(
                text = DebtPlannerEngine.formatYearMonth(active.debtFreeDate),
                tint = c.accent,
            )
        }

        Spacer(Modifier.height(14.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp),
        ) {
            val accentColor = c.accent
            val altColor = if (c.isHighContrast) c.yellow else CodexBarMuted
            val baseColor = c.textMuted
            val gridColor = c.border
            val dotFill = c.card

            Canvas(modifier = Modifier.fillMaxSize()) {
                val padLeft = 8.dp.toPx()
                val padRight = 8.dp.toPx()
                val padTop = 10.dp.toPx()
                val padBottom = 12.dp.toPx()
                val chartW = (size.width - padLeft - padRight).coerceAtLeast(1f)
                val chartH = (size.height - padTop - padBottom).coerceAtLeast(1f)

                fun pointToOffset(pt: DebtTimelinePoint): Offset {
                    val x = padLeft + (pt.monthIndex / maxMonths).coerceIn(0f, 1f) * chartW
                    val y = padTop + (1f - (pt.totalRemainingMinor.toFloat() / maxBalance).coerceIn(0f, 1f)) * chartH
                    return Offset(x, y)
                }

                listOf(0f, 0.33f, 0.66f, 1f).forEach { frac ->
                    val y = padTop + chartH * frac
                    drawLine(
                        color = gridColor.copy(alpha = if (frac == 1f) 0.9f else 0.55f),
                        start = Offset(padLeft, y),
                        end = Offset(padLeft + chartW, y),
                        strokeWidth = 1.dp.toPx(),
                    )
                }

                if (hasExtra && baseline.timeline.size > 1) {
                    val basePath = buildCurvePath(baseline.timeline, ::pointToOffset)
                    drawPath(
                        path = basePath,
                        color = baseColor.copy(alpha = 0.7f),
                        style = Stroke(
                            width = 2.dp.toPx(),
                            cap = StrokeCap.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f),
                        ),
                    )
                }

                if (alternate.timeline.size > 1) {
                    val altPath = buildCurvePath(alternate.timeline, ::pointToOffset)
                    drawPath(
                        path = altPath,
                        color = altColor,
                        style = Stroke(
                            width = 2.2.dp.toPx(),
                            cap = StrokeCap.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f),
                        ),
                    )
                }

                if (active.timeline.size > 1) {
                    val activePath = buildCurvePath(active.timeline, ::pointToOffset)
                    val firstPt = pointToOffset(active.timeline.first())
                    val lastPt = pointToOffset(active.timeline.last())
                    val fillPath = Path().apply {
                        addPath(activePath)
                        lineTo(lastPt.x, padTop + chartH)
                        lineTo(firstPt.x, padTop + chartH)
                        close()
                    }
                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(accentColor.copy(alpha = 0.22f), Color.Transparent),
                            startY = padTop,
                            endY = padTop + chartH,
                        ),
                    )
                    drawPath(
                        path = activePath,
                        color = accentColor,
                        style = Stroke(
                            width = 3.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        ),
                    )

                    active.milestones.forEach { ms ->
                        val idx = ms.targetMonthIndex ?: return@forEach
                        if (ms.reached) return@forEach
                        val pt = active.timeline.firstOrNull { it.monthIndex == idx } ?: return@forEach
                        val o = pointToOffset(pt)
                        drawCircle(color = accentColor, radius = 5.dp.toPx(), center = o)
                        drawCircle(color = dotFill, radius = 2.5.dp.toPx(), center = o)
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                "Now (${MoneyUtils.shortOrMask(active.totalCurrentMinor, currencyCode, hidden)})",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = c.textSecondary,
            )
            Text(
                "${maxMonths.toInt()} mo",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = c.textSecondary,
            )
        }

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ChartLegendItem(color = c.accent, label = active.strategy.label, dashed = false)
            ChartLegendItem(color = if (c.isHighContrast) c.yellow else CodexBarMuted, label = alternate.strategy.label, dashed = true)
            if (hasExtra) {
                ChartLegendItem(color = c.textMuted, label = "Min only", dashed = true)
            }
        }
    }
}

private fun buildCurvePath(
    points: List<DebtTimelinePoint>,
    mapper: (DebtTimelinePoint) -> Offset,
): Path {
    val path = Path()
    val step = maxOf(1, points.size / 60)
    points.forEachIndexed { i, pt ->
        val o = mapper(pt)
        if (i == 0) {
            path.moveTo(o.x, o.y)
        } else if (i % step == 0 || i == points.lastIndex) {
            path.lineTo(o.x, o.y)
        }
    }
    return path
}

@Composable
private fun ChartLegendItem(color: Color, label: String, dashed: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(modifier = Modifier.size(width = 16.dp, height = 6.dp)) {
            drawLine(
                color = color,
                start = Offset(0f, size.height / 2f),
                end = Offset(size.width, size.height / 2f),
                strokeWidth = 2.5.dp.toPx(),
                cap = StrokeCap.Round,
                pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(6f, 5f), 0f) else null,
            )
        }
        Text(label, style = MaterialTheme.typography.labelSmall, color = CasheroTheme.colors.textSecondary)
    }
}

@Composable
fun DebtMilestonesCard(
    milestones: List<DebtMilestone>,
    progressPercent: Int,
) {
    val c = CasheroTheme.colors
    val firstPendingIndex = milestones.indexOfFirst { !it.reached }

    CodexGroupedCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    "Milestones",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = c.textPrimary,
                )
                Text(
                    "$progressPercent% of original balance cleared",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                )
            }
            Icon(
                Icons.Rounded.Flag,
                contentDescription = null,
                tint = c.accent,
                modifier = Modifier.size(20.dp),
            )
        }

        Spacer(Modifier.height(14.dp))

        milestones.forEachIndexed { idx, milestone ->
            val isNext = idx == firstPendingIndex
            val isLast = idx == milestones.lastIndex
            val nodeColor = when {
                milestone.reached -> c.green
                isNext -> c.accent
                else -> c.border
            }
            val icon = when {
                milestone.reached -> Icons.Rounded.CheckCircle
                isNext -> Icons.Rounded.RadioButtonChecked
                else -> Icons.Rounded.Schedule
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.width(24.dp),
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = if (milestone.reached) "Reached" else "Upcoming",
                        tint = if (milestone.reached || isNext) nodeColor else c.textMuted,
                        modifier = Modifier.size(20.dp),
                    )
                    if (!isLast) {
                        Box(
                            modifier = Modifier
                                .width(2.dp)
                                .fillMaxHeight()
                                .padding(vertical = 2.dp)
                                .background(
                                    if (milestone.reached) c.green.copy(alpha = 0.65f) else c.border,
                                ),
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(bottom = if (isLast) 0.dp else 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "${milestone.percentThreshold}%, ${milestone.title}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (milestone.reached || isNext) FontWeight.Bold else FontWeight.Medium,
                            color = if (milestone.reached || isNext) c.textPrimary else c.textSecondary,
                        )
                        Text(
                            milestone.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    CodexTag(
                        text = if (milestone.reached) "Done" else DebtPlannerEngine.formatYearMonth(milestone.projectedYearMonth),
                        tint = when {
                            milestone.reached -> c.green
                            isNext -> c.accent
                            else -> c.textSecondary
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun DebtPayoffGanttBar(
    item: DebtPayoffItem,
    totalMonths: Int,
    barColor: Color,
    modifier: Modifier = Modifier,
) {
    val trackColor = CasheroTheme.colors.border
    val fraction = if (totalMonths > 0) {
        (item.payoffMonthIndex.toFloat() / totalMonths.toFloat()).coerceIn(0.06f, 1f)
    } else 1f

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(9.dp)
            .clip(CircleShape),
    ) {
        drawRoundRect(
            color = trackColor,
            size = size,
            cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
        )
        drawRoundRect(
            brush = Brush.horizontalGradient(
                colors = listOf(barColor.copy(alpha = 0.65f), barColor),
            ),
            size = Size(width = size.width * fraction, height = size.height),
            cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
        )
    }
}
