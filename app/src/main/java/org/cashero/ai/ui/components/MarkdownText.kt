package org.cashero.ai.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.cashero.ai.ui.theme.CasheroTheme
import org.cashero.ai.ui.theme.JetBrainsMonoFontFamily

internal sealed interface MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class Bullet(val text: String) : MarkdownBlock
    data class Numbered(val number: String, val text: String) : MarkdownBlock
    data class Paragraph(val text: String) : MarkdownBlock
}

internal fun parseMarkdownBlocks(raw: String): List<MarkdownBlock> {
    val blocks = mutableListOf<MarkdownBlock>()
    val lines = raw.replace("\r\n", "\n").replace("\r", "\n").replace("\u2014", "-").lines()
    val headingRegex = Regex("^(#{1,4})\\s+(.*)$")
    val bulletRegex = Regex("^[-*+]\\s+(.*)$")
    val numberedRegex = Regex("^(\\d+)\\.\\s+(.*)$")

    for (rawLine in lines) {
        val line = rawLine.trim()
        if (line.isEmpty()) continue
        headingRegex.matchEntire(line)?.let { m ->
            blocks += MarkdownBlock.Heading(m.groupValues[1].length, m.groupValues[2].trim())
            continue
        }
        bulletRegex.matchEntire(line)?.let { m ->
            blocks += MarkdownBlock.Bullet(m.groupValues[1].trim())
            continue
        }
        numberedRegex.matchEntire(line)?.let { m ->
            blocks += MarkdownBlock.Numbered(m.groupValues[1], m.groupValues[2].trim())
            continue
        }
        blocks += MarkdownBlock.Paragraph(line)
    }
    return blocks
}

internal fun buildInlineMarkdown(
    text: String,
    accentColor: Color,
    codeBgColor: Color,
    codeTextColor: Color,
): AnnotatedString = buildAnnotatedString {
    var i = 0
    val len = text.length
    while (i < len) {
        when {
            // Bold: **text**
            text.startsWith("**", i) -> {
                val end = text.indexOf("**", i + 2)
                if (end > i + 2) {
                    val startIdx = length
                    append(text.substring(i + 2, end))
                    addStyle(SpanStyle(fontWeight = FontWeight.Bold), startIdx, length)
                    i = end + 2
                } else {
                    append(text[i])
                    i++
                }
            }
            // Inline code: `code`
            text[i] == '`' -> {
                val end = text.indexOf('`', i + 1)
                if (end > i + 1) {
                    val startIdx = length
                    append(" ${text.substring(i + 1, end)} ")
                    addStyle(
                        SpanStyle(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.5.sp,
                            background = codeBgColor,
                            color = codeTextColor,
                        ),
                        startIdx,
                        length,
                    )
                    i = end + 1
                } else {
                    append(text[i])
                    i++
                }
            }
            // Markdown link: [label](url)
            text[i] == '[' -> {
                val closeBracket = text.indexOf(']', i + 1)
                val openParen = if (closeBracket > i) closeBracket + 1 else -1
                if (openParen < len && openParen > 0 && text[openParen] == '(') {
                    val closeParen = text.indexOf(')', openParen + 1)
                    if (closeParen > openParen) {
                        val label = text.substring(i + 1, closeBracket)
                        val startIdx = length
                        append(label)
                        addStyle(
                            SpanStyle(
                                color = accentColor,
                                textDecoration = TextDecoration.Underline,
                                fontWeight = FontWeight.Medium,
                            ),
                            startIdx,
                            length,
                        )
                        i = closeParen + 1
                    } else {
                        append(text[i])
                        i++
                    }
                } else {
                    append(text[i])
                    i++
                }
            }
            // Italic: *text*
            text[i] == '*' && (i + 1 < len && text[i + 1] != ' ' && text[i + 1] != '*') -> {
                val end = text.indexOf('*', i + 1)
                if (end > i + 1) {
                    val startIdx = length
                    append(text.substring(i + 1, end))
                    addStyle(SpanStyle(fontStyle = FontStyle.Italic), startIdx, length)
                    i = end + 1
                } else {
                    append(text[i])
                    i++
                }
            }
            else -> {
                append(text[i])
                i++
            }
        }
    }
}

/**
 * Lightweight, zero-dependency Markdown renderer for GitHub release notes and help content.
 */
@Composable
fun MarkdownText(
    markdown: String,
    modifier: Modifier = Modifier,
) {
    val colors = CasheroTheme.colors
    val blocks = remember(markdown) { parseMarkdownBlocks(markdown) }
    val codeBg = colors.accent.copy(alpha = if (colors.isDark) 0.16f else 0.10f)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Heading -> {
                    Spacer(Modifier.height(2.dp))
                    val textStyle = when (block.level) {
                        1 -> MaterialTheme.typography.titleMedium
                        2 -> MaterialTheme.typography.titleSmall
                        else -> MaterialTheme.typography.labelLarge
                    }
                    Text(
                        text = buildInlineMarkdown(block.text, colors.accent, codeBg, colors.accent),
                        style = textStyle,
                        fontWeight = FontWeight.Bold,
                        color = if (block.level >= 3) colors.accent else colors.textPrimary,
                    )
                }
                is MarkdownBlock.Bullet -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(
                            text = "•",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = colors.accent,
                            modifier = Modifier.padding(top = 1.dp).width(14.dp),
                        )
                        Text(
                            text = buildInlineMarkdown(block.text, colors.accent, codeBg, colors.textPrimary),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                            modifier = Modifier.weight(1f),
                            overflow = TextOverflow.Clip,
                        )
                    }
                }
                is MarkdownBlock.Numbered -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(
                            text = "${block.number}.",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = colors.accent,
                            modifier = Modifier.padding(top = 1.dp).width(18.dp),
                        )
                        Text(
                            text = buildInlineMarkdown(block.text, colors.accent, codeBg, colors.textPrimary),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                is MarkdownBlock.Paragraph -> {
                    Text(
                        text = buildInlineMarkdown(block.text, colors.accent, codeBg, colors.textPrimary),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                }
            }
        }
    }
}
