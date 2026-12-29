package org.cashero.ai.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.cashero.ai.R
import org.cashero.ai.domain.LedgerEntry
import org.cashero.ai.domain.MoneyUtils
import org.cashero.ai.ui.theme.CasheroTheme
import org.cashero.ai.ui.theme.CodexArtBgDark
import org.cashero.ai.ui.theme.CodexArtBgLight
import org.cashero.ai.ui.theme.CodexArtShadowDark
import org.cashero.ai.ui.theme.CodexArtShadowLight
import org.cashero.ai.ui.theme.CodexBarMuted
import org.cashero.ai.ui.theme.CodexLavenderBgDark
import org.cashero.ai.ui.theme.CodexLavenderBgLight
import org.cashero.ai.ui.theme.CodexLavenderFgDark
import org.cashero.ai.ui.theme.CodexLavenderFgLight
import org.cashero.ai.ui.theme.CodexPeachBgDark
import org.cashero.ai.ui.theme.CodexPeachBgLight
import org.cashero.ai.ui.theme.CodexPeachFgDark
import org.cashero.ai.ui.theme.CodexPeachFgLight
import org.cashero.ai.ui.theme.CodexProgressGreen
import org.cashero.ai.ui.theme.CodexWarnBgDark
import org.cashero.ai.ui.theme.CodexWarnBgLight
import org.cashero.ai.ui.theme.CodexWarnFgDark
import org.cashero.ai.ui.theme.CodexWarnFgLight
import org.cashero.ai.ui.theme.JetBrainsMonoFontFamily
import org.cashero.ai.ui.theme.LightAccentDark
import org.cashero.ai.ui.theme.LightAccentDeep
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Alternating pastel badge tones from Codex CSS:
 * index % 3 == 0 -> mint (#E5F2E7 / #286640)
 * index % 3 == 1 -> peach (#F9EDDC / #985025)
 * index % 3 == 2 -> lavender (#E9EBFE / #515599)
 */
enum class CodexBadgeTone {
    MINT,
    PEACH,
    LAVENDER,
    RED;

    companion object {
        fun forIndex(index: Int): CodexBadgeTone = when (Math.floorMod(index, 3)) {
            0 -> MINT
            1 -> PEACH
            else -> LAVENDER
        }
    }
}

@Composable
fun codexBadgeColors(tone: CodexBadgeTone): Pair<Color, Color> {
    val c = CasheroTheme.colors
    if (c.isHighContrast) {
        return when (tone) {
            CodexBadgeTone.RED -> c.cardHigh to c.red
            else -> c.cardHigh to c.accent
        }
    }
    return when (tone) {
        CodexBadgeTone.MINT -> c.cardHigh to c.accent
        CodexBadgeTone.PEACH -> if (c.isDark) CodexPeachBgDark to CodexPeachFgDark else CodexPeachBgLight to CodexPeachFgLight
        CodexBadgeTone.LAVENDER -> if (c.isDark) CodexLavenderBgDark to CodexLavenderFgDark else CodexLavenderBgLight to CodexLavenderFgLight
        CodexBadgeTone.RED -> c.red.copy(alpha = 0.14f) to c.red
    }
}

/**
 * Preserves the exact existing Cashero app logo without modifying any brand assets.
 */
@Composable
fun CasheroLogoBadge(
    size: Dp = 44.dp,
    cornerRadius: Dp = 14.dp,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.size(size),
        shape = RoundedCornerShape(cornerRadius),
        border = BorderStroke(1.dp, CasheroTheme.colors.border),
        color = CasheroTheme.colors.card,
    ) {
        Image(
            painter = painterResource(id = R.drawable.ic_cashero_logo_1797949210738),
            contentDescription = "Cashero logo",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/**
 * Codex .art hero banner: 154dp tall, 24dp radius, concentric rings, tilted -12deg rounded badge
 * with solid offset shadow. Set useLogo = true to display the preserved Cashero app logo.
 */
@Composable
fun CodexArtBanner(
    icon: ImageVector? = null,
    useLogo: Boolean = false,
    height: Dp = 154.dp,
    modifier: Modifier = Modifier,
) {
    val c = CasheroTheme.colors
    val bgColor = when {
        c.isHighContrast -> c.card
        c.isDark -> CodexArtBgDark
        else -> CodexArtBgLight
    }
    val ringColor = when {
        c.isHighContrast -> Color(0x44FFFF00)
        c.isDark -> Color(0x2896D5A6)
        else -> Color(0x3B548B57)
    }
    val badgeColor = when {
        c.isHighContrast -> c.cardHigh
        c.isDark -> Color(0xFF286640)
        else -> Color(0xFF286640)
    }
    val shadowColor = when {
        c.isHighContrast -> c.accent
        c.isDark -> CodexArtShadowDark
        else -> CodexArtShadowLight
    }
    val iconTint = if (c.isHighContrast) c.accent else Color(0xFFEDFFF0)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(height),
        shape = RoundedCornerShape(24.dp),
        color = bgColor,
        border = if (c.isHighContrast) BorderStroke(1.dp, c.border) else null,
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val center = Offset(size.width * 0.90f, size.height * 0.08f)
                val maxR = size.width * 0.85f
                val step = 14.dp.toPx()
                var r = step
                while (r <= maxR) {
                    drawCircle(
                        color = ringColor,
                        radius = r,
                        center = center,
                        style = Stroke(width = 1.dp.toPx()),
                    )
                    r += step
                }
            }
            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .offset(x = 10.dp, y = 10.dp)
                        .size(92.dp)
                        .rotate(-12f)
                        .clip(RoundedCornerShape(28.dp))
                        .background(shadowColor),
                )
                Box(
                    modifier = Modifier
                        .size(92.dp)
                        .rotate(-12f)
                        .clip(RoundedCornerShape(28.dp))
                        .background(badgeColor),
                    contentAlignment = Alignment.Center,
                ) {
                    if (useLogo) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_cashero_logo_1797949210738),
                            contentDescription = "Cashero logo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(28.dp)),
                        )
                    } else if (icon != null) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier.size(48.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Codex-styled forest-green radial hero card with inline privacy toggle and split footer.
 */
@Composable
fun CodexHeroCard(
    eyebrow: String,
    primaryValue: String,
    subtitle: String? = null,
    hidden: Boolean = false,
    onTogglePrivacy: (() -> Unit)? = null,
    leftLabel: String? = null,
    leftValue: String? = null,
    rightLabel: String? = null,
    rightValue: String? = null,
    modifier: Modifier = Modifier,
    extraContent: @Composable (ColumnScope.() -> Unit)? = null,
) {
    val isHC = CasheroTheme.colors.isHighContrast
    val bgBrush = when {
        isHC -> Brush.linearGradient(listOf(Color(0xFF000000), Color(0xFF1A1A1A)))
        CasheroTheme.colors.isDark -> Brush.linearGradient(listOf(Color(0xFF1A3A26), Color(0xFF28583B)))
        else -> Brush.linearGradient(listOf(LightAccentDeep, LightAccentDark))
    }
    val fgColor = Color.White
    val mutedColor = if (isHC) Color(0xFFEAEAEA) else Color(0xFFE1F1E4)
    val ringColor = if (isHC) Color(0x44FFFF00) else Color(0x28B5EFB2)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = Color.Transparent,
        border = if (isHC) BorderStroke(1.5.dp, Color.White) else null,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(bgBrush),
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val center = Offset(size.width * 0.92f, size.height * 0.08f)
                val maxR = size.width * 0.65f
                val step = 13.dp.toPx()
                var r = step
                while (r <= maxR) {
                    drawCircle(
                        color = ringColor,
                        radius = r,
                        center = center,
                        style = Stroke(width = 1.dp.toPx()),
                    )
                    r += step
                }
            }
            Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 17.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = eyebrow,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = mutedColor,
                        modifier = Modifier.weight(1f),
                    )
                    if (onTogglePrivacy != null) {
                        IconButton(
                            onClick = onTogglePrivacy,
                            modifier = Modifier.testTag("hero_privacy_toggle"),
                        ) {
                            Icon(
                                imageVector = if (hidden) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                contentDescription = if (hidden) "Show amounts" else "Hide amounts",
                                tint = fgColor,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = primaryValue,
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = 31.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontFeatureSettings = "tnum",
                        letterSpacing = (-1.1).sp,
                    ),
                    color = fgColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = mutedColor,
                    )
                }
                if (extraContent != null) {
                    Spacer(Modifier.height(10.dp))
                    extraContent()
                }
                if (leftLabel != null && leftValue != null && rightLabel != null && rightValue != null) {
                    Spacer(Modifier.height(14.dp))
                    HorizontalDivider(color = Color.White.copy(alpha = 0.21f))
                    Spacer(Modifier.height(12.dp))
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(leftLabel, style = MaterialTheme.typography.bodySmall, color = mutedColor)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                leftValue,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontFeatureSettings = "tnum",
                                ),
                                fontWeight = FontWeight.Bold,
                                color = fgColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(rightLabel, style = MaterialTheme.typography.bodySmall, color = mutedColor)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                rightValue,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontFeatureSettings = "tnum",
                                ),
                                fontWeight = FontWeight.Bold,
                                color = fgColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Codex flat white grouped card (.phone section / .box).
 */
@Composable
fun CodexGroupedCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = CasheroTheme.colors.card,
        border = BorderStroke(
            width = if (CasheroTheme.colors.isHighContrast) 1.5.dp else 1.dp,
            color = CasheroTheme.colors.border,
        ),
        tonalElevation = 0.dp,
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

/**
 * Hairline-separated row (.line) for placement inside a CodexGroupedCard.
 */
@Composable
fun CodexLineRow(
    icon: ImageVector? = null,
    title: String,
    subtitle: String? = null,
    trailingText: String? = null,
    trailingColor: Color = CasheroTheme.colors.textPrimary,
    badgeTone: CodexBadgeTone = CodexBadgeTone.MINT,
    showChevron: Boolean = false,
    showDividerBelow: Boolean = false,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    trailingContent: (@Composable RowScope.() -> Unit)? = null,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 49.dp)
                .then(
                    if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
                )
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                CodexToneIconBadge(icon = icon, tone = badgeTone)
                Spacer(Modifier.width(10.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = CasheroTheme.colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = CasheroTheme.colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (!trailingText.isNullOrBlank()) {
                Spacer(Modifier.width(8.dp))
                Text(
                    text = trailingText,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 13.5.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontFeatureSettings = "tnum",
                        letterSpacing = (-0.3).sp,
                    ),
                    fontWeight = FontWeight.SemiBold,
                    color = trailingColor,
                    maxLines = 1,
                )
            }
            if (trailingContent != null) {
                Spacer(Modifier.width(8.dp))
                trailingContent()
            }
            if (showChevron) {
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = CasheroTheme.colors.textSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        if (showDividerBelow) {
            HorizontalDivider(color = CasheroTheme.colors.border, thickness = 1.dp)
        }
    }
}

@Composable
fun CodexToneIconBadge(
    icon: ImageVector,
    tone: CodexBadgeTone = CodexBadgeTone.MINT,
    size: Dp = 40.dp,
    modifier: Modifier = Modifier,
) {
    val (bg, fg) = codexBadgeColors(tone)
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(14.dp))
            .background(bg),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(size * 0.50f),
        )
    }
}

/**
 * Exact Codex primary button (.btn): full width, 48dp min height, 16dp radius, solid forest green.
 */
@Composable
fun CodexPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    isDestructive: Boolean = false,
) {
    val c = CasheroTheme.colors
    val container = when {
        isDestructive -> c.red
        else -> c.accent
    }
    val content = when {
        c.isHighContrast -> Color.Black
        c.isDark -> Color(0xFF0E2116)
        else -> Color.White
    }
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = container,
            contentColor = content,
            disabledContainerColor = c.border,
            disabledContentColor = c.textMuted,
        ),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(7.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Exact Codex soft button (.btn.soft): mint background with forest green text.
 */
@Composable
fun CodexSoftButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    val c = CasheroTheme.colors
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = c.cardHigh,
            contentColor = c.accent,
            disabledContainerColor = c.cardAlt,
            disabledContentColor = c.textMuted,
        ),
        border = if (c.isHighContrast) BorderStroke(1.dp, c.accent) else null,
        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(7.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun CodexDestructiveTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TextButton(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = CasheroTheme.colors.red,
        )
    }
}

/**
 * Codex .hint / .warn callout box (17dp radius, 14dp padding).
 */
@Composable
fun CodexHintBox(
    text: String,
    isWarning: Boolean = false,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier,
) {
    val c = CasheroTheme.colors
    val bg = when {
        c.isHighContrast -> c.cardHigh
        isWarning && c.isDark -> CodexWarnBgDark
        isWarning -> CodexWarnBgLight
        else -> c.cardHigh
    }
    val fg = when {
        c.isHighContrast && isWarning -> c.red
        c.isHighContrast -> c.accent
        isWarning && c.isDark -> CodexWarnFgDark
        isWarning -> CodexWarnFgLight
        else -> c.accent
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(17.dp),
        color = bg,
        border = if (c.isHighContrast) BorderStroke(1.dp, fg) else null,
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = fg,
                lineHeight = 19.sp,
            )
        }
    }
}

/**
 * Codex .bar progress indicator (9dp height, pill rounded).
 */
@Composable
fun CodexProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    isOverBudget: Boolean = false,
) {
    val c = CasheroTheme.colors
    val clamped = progress.coerceIn(0f, 1f)
    val fill = when {
        isOverBudget -> c.red
        c.isHighContrast -> c.accent
        else -> CodexProgressGreen
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(9.dp)
            .clip(CircleShape)
            .background(c.border),
    ) {
        if (clamped > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(clamped)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(fill),
            )
        }
    }
}

/**
 * Codex .tools pill chip button.
 */
@Composable
fun CodexPillChip(
    text: String,
    selected: Boolean = false,
    icon: ImageVector? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = CasheroTheme.colors
    Surface(
        shape = RoundedCornerShape(13.dp),
        color = if (selected) c.cardHigh else c.card,
        border = BorderStroke(1.dp, if (selected) c.accent else c.border),
        modifier = modifier
            .heightIn(min = 42.dp)
            .clip(RoundedCornerShape(13.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) c.accent else c.textPrimary,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                color = if (selected) c.accent else c.textPrimary,
                maxLines = 1,
            )
        }
    }
}

/**
 * Exact Codex pill segmented control (.segments):
 * white card container with 1dp border + mint (#E5F2E7) active pill!
 */
@Composable
fun CodexSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    testTagPrefix: String? = null,
) {
    val c = CasheroTheme.colors
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = c.card,
        border = BorderStroke(1.dp, c.border),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            options.forEachIndexed { index, label ->
                val selected = index == selectedIndex
                val slug = label.lowercase().replace(" ", "_")
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) c.cardHigh else Color.Transparent,
                    border = if (selected && c.isHighContrast) BorderStroke(1.dp, c.accent) else null,
                    tonalElevation = 0.dp,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelect(index) }
                        .testTag(if (testTagPrefix != null) "${testTagPrefix}_$slug" else "segment_$slug"),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                            color = if (selected) c.accent else c.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Codex right-aligned mint chat bubble (.chat).
 */
@Composable
fun CodexChatBubble(
    text: String,
    isUser: Boolean,
    modifier: Modifier = Modifier,
) {
    val c = CasheroTheme.colors
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
    ) {
        Surface(
            modifier = Modifier.padding(
                start = if (isUser) 36.dp else 0.dp,
                end = if (isUser) 0.dp else 20.dp,
            ),
            shape = if (isUser) {
                RoundedCornerShape(topStart = 17.dp, topEnd = 17.dp, bottomEnd = 3.dp, bottomStart = 17.dp)
            } else {
                RoundedCornerShape(topStart = 17.dp, topEnd = 17.dp, bottomEnd = 17.dp, bottomStart = 3.dp)
            },
            color = if (isUser) c.cardHigh else c.card,
            border = BorderStroke(1.dp, if (isUser && !c.isHighContrast) Color.Transparent else c.border),
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = if (isUser && !c.isHighContrast) c.textPrimary else c.textPrimary,
                lineHeight = 20.sp,
                modifier = Modifier.padding(horizontal = 15.dp, vertical = 12.dp),
            )
        }
    }
}

/**
 * Codex .donut ring chart (132dp diameter, 18dp stroke, centered label).
 */
data class CodexDonutSlice(val value: Float, val color: Color)

@Composable
fun CodexDonutChart(
    slices: List<CodexDonutSlice>,
    centerValue: String,
    centerLabel: String = "Total",
    size: Dp = 132.dp,
    modifier: Modifier = Modifier,
) {
    val c = CasheroTheme.colors
    val total = slices.sumOf { it.value.toDouble() }.toFloat().coerceAtLeast(0.001f)
    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 18.dp.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
            val topLeft = Offset(inset, inset)
            if (slices.isEmpty() || slices.all { it.value <= 0f }) {
                drawArc(
                    color = c.border,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx),
                )
            } else {
                var startAngle = -90f
                slices.filter { it.value > 0f }.forEach { slice ->
                    val sweep = (slice.value / total) * 360f
                    drawArc(
                        color = slice.color,
                        startAngle = startAngle,
                        sweepAngle = sweep.coerceAtLeast(1f),
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Butt),
                    )
                    startAngle += sweep
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = centerValue,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontFeatureSettings = "tnum",
                ),
                fontWeight = FontWeight.Bold,
                color = c.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = centerLabel,
                style = MaterialTheme.typography.labelSmall,
                color = c.textSecondary,
            )
        }
    }
}

/**
 * Codex .chart column bar chart: rounded-top 7dp bars, muted sage for past periods, forest green for last bar.
 */
data class CodexBarItem(
    val label: String,
    val value: Float,
    val valueLabel: String = "",
)

@Composable
fun CodexBarChart(
    items: List<CodexBarItem>,
    height: Dp = 148.dp,
    highlightLast: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val c = CasheroTheme.colors
    val maxVal = (items.maxOfOrNull { it.value } ?: 0f).coerceAtLeast(1f)
    val mutedColor = if (c.isHighContrast) c.border else CodexBarMuted
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(height),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        items.forEachIndexed { idx, item ->
            val fraction = (item.value / maxVal).coerceIn(0f, 1f)
            val isLast = highlightLast && idx == items.lastIndex
            val barColor = if (isLast) c.accent else mutedColor
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.76f)
                            .fillMaxHeight(fraction.coerceAtLeast(if (item.value > 0f) 0.05f else 0.02f))
                            .clip(RoundedCornerShape(topStart = 7.dp, topEnd = 7.dp))
                            .background(barColor),
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = item.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isLast) c.textPrimary else c.textSecondary,
                    fontWeight = if (isLast) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                if (item.valueLabel.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = item.valueLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontFeatureSettings = "tnum",
                        ),
                        color = if (isLast) c.accent else c.textSecondary,
                        fontWeight = if (isLast) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
fun CodexSkeletonBar(
    widthFraction: Float = 1f,
    height: Dp = 14.dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth(widthFraction)
            .height(height)
            .clip(CircleShape)
            .background(CasheroTheme.colors.border.copy(alpha = 0.7f)),
    )
}

@Composable
fun CodexTag(
    text: String,
    tint: Color = CasheroTheme.colors.accent,
    modifier: Modifier = Modifier,
) {
    val c = CasheroTheme.colors
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = if (c.isHighContrast) c.cardHigh else if (tint == c.accent) c.cardHigh else tint.copy(alpha = 0.14f),
        border = if (c.isHighContrast) BorderStroke(1.dp, tint) else null,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = tint,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun CodexIconBadge(
    icon: ImageVector,
    tint: Color = CasheroTheme.colors.accent,
    size: Dp = 40.dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (CasheroTheme.colors.isHighContrast) CasheroTheme.colors.cardHigh
                else if (tint == CasheroTheme.colors.accent) CasheroTheme.colors.cardHigh
                else tint.copy(alpha = 0.14f),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size * 0.50f),
        )
    }
}

@Composable
fun CodexActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    trailingText: String? = null,
    iconTint: Color = CasheroTheme.colors.accent,
    badgeTone: CodexBadgeTone = CodexBadgeTone.MINT,
    showDividerBelow: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    CodexLineRow(
        icon = icon,
        title = title,
        subtitle = subtitle,
        trailingText = trailingText,
        badgeTone = if (iconTint == CasheroTheme.colors.red) CodexBadgeTone.RED else badgeTone,
        showChevron = true,
        showDividerBelow = showDividerBelow,
        onClick = onClick,
        modifier = modifier,
    )
}

@Composable
fun IncomeLedgerRow(
    entry: LedgerEntry.IncomeItem,
    currency: String,
    showDividerBelow: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val hidden = LocalPrivacyMode.current
    CodexLineRow(
        icon = Icons.Rounded.ArrowDownward,
        title = entry.title,
        subtitle = entry.subtitle,
        trailingText = "+${MoneyUtils.formatOrMask(entry.amountMinor, currency, hidden)}",
        trailingColor = CasheroTheme.colors.green,
        badgeTone = CodexBadgeTone.MINT,
        showDividerBelow = showDividerBelow,
        modifier = modifier,
    )
}

@Composable
fun CodexConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    dismissLabel: String = "Cancel",
    isDestructive: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    extraContent: @Composable (() -> Unit)? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CasheroTheme.colors.card,
        shape = RoundedCornerShape(22.dp),
        title = { Text(title, fontWeight = FontWeight.Bold, color = CasheroTheme.colors.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(message, style = MaterialTheme.typography.bodyMedium, color = CasheroTheme.colors.textSecondary)
                extraContent?.invoke()
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shape = RoundedCornerShape(14.dp),
                colors = if (isDestructive) {
                    ButtonDefaults.buttonColors(containerColor = CasheroTheme.colors.red, contentColor = Color.White)
                } else {
                    ButtonDefaults.buttonColors(
                        containerColor = CasheroTheme.colors.accent,
                        contentColor = if (CasheroTheme.colors.isDark) Color(0xFF0E2116) else Color.White,
                    )
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("confirm_dialog_primary_btn"),
            ) {
                Text(confirmLabel, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(dismissLabel)
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CodexDatePickerDialog(
    initialIsoDate: String,
    onDateSelected: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val initialMillis = remember(initialIsoDate) {
        val local = runCatching { LocalDate.parse(initialIsoDate) }.getOrElse { LocalDate.now() }
        local.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    }
    val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                val millis = pickerState.selectedDateMillis
                if (millis != null) {
                    val picked = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                    onDateSelected(picked.toString())
                }
                onDismiss()
            }) { Text("Select") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    ) {
        DatePicker(state = pickerState)
    }
}

@Composable
fun CodexMonthYearPickerDialog(
    selectedMonthKey: String,
    onSelectMonthKey: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val (initialYear, _) = remember(selectedMonthKey) { MoneyUtils.parseMonthKey(selectedMonthKey) }
    var year by remember { mutableIntStateOf(initialYear) }
    val currentKey = remember { MoneyUtils.currentMonthKey() }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CasheroTheme.colors.card,
        shape = RoundedCornerShape(22.dp),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Choose month", fontWeight = FontWeight.Bold, color = CasheroTheme.colors.textPrimary)
                TextButton(onClick = {
                    onSelectMonthKey(currentKey)
                    onDismiss()
                }) { Text("This month", color = CasheroTheme.colors.accent) }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = { year-- },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text("-") }
                    Text(
                        text = year.toString(),
                        style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                        fontWeight = FontWeight.Bold,
                        color = CasheroTheme.colors.textPrimary,
                    )
                    OutlinedButton(
                        onClick = { year++ },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text("+") }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (row in 0 until 4) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            for (col in 0 until 3) {
                                val m = row * 3 + col
                                val key = MoneyUtils.formatMonthKey(year, m)
                                val selected = key == selectedMonthKey
                                Surface(
                                    shape = RoundedCornerShape(13.dp),
                                    color = if (selected) CasheroTheme.colors.cardHigh else CasheroTheme.colors.cardAlt,
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) CasheroTheme.colors.accent else CasheroTheme.colors.border,
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(13.dp))
                                        .clickable {
                                            onSelectMonthKey(key)
                                            onDismiss()
                                        },
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = MoneyUtils.monthShortName(m),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) CasheroTheme.colors.accent else CasheroTheme.colors.textPrimary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = CasheroTheme.colors.accent) }
        },
    )
}
