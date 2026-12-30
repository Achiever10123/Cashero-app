package org.cashero.ai.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.cashero.ai.domain.ImportEtaEstimator
import org.cashero.ai.domain.LastImportBatch
import org.cashero.ai.domain.PendingLockedPdfPrompt
import org.cashero.ai.domain.StatementFileFormat
import org.cashero.ai.domain.StatementImportJob
import org.cashero.ai.domain.StatementReviewQueueItem
import org.cashero.ai.ui.theme.CasheroTheme
import org.cashero.ai.ui.theme.JetBrainsMonoFontFamily
import kotlin.math.roundToInt

private fun formatIcon(format: StatementFileFormat): ImageVector = when (format) {
    StatementFileFormat.IMAGES -> Icons.Rounded.Image
    StatementFileFormat.CSV,
    StatementFileFormat.TSV,
    StatementFileFormat.XLSX -> Icons.Rounded.TableChart
    else -> Icons.Rounded.Description
}

@Composable
fun StatementImportProgressDialog(
    job: StatementImportJob,
    onHide: () -> Unit,
    onStopAndReview: () -> Unit,
    onCancel: () -> Unit,
) {
    val c = CasheroTheme.colors
    val hasDeterminate = job.totalChunks > 0 || job.totalPages > 0
    val animatedFraction by animateFloatAsState(
        targetValue = job.progressFraction,
        animationSpec = tween(durationMillis = 320),
        label = "import_progress_fraction",
    )
    val etaLabel = ImportEtaEstimator.formatEtaLabel(
        etaSeconds = job.etaSecondsRemaining,
        completedChunks = job.completedChunks + job.failedChunks,
        totalChunks = job.totalChunks,
        isActive = job.isActive,
    )
    val pct = (animatedFraction * 100f).roundToInt().coerceIn(0, 100)

    AlertDialog(
        onDismissRequest = onHide,
        containerColor = c.card,
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.widthIn(max = 460.dp),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = c.accent.copy(alpha = 0.14f),
                    modifier = Modifier.size(38.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = formatIcon(job.format),
                            contentDescription = null,
                            tint = c.accent,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Importing statement",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = c.textPrimary,
                    )
                    Text(
                        text = "${job.format.label} · ${job.fileName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (hasDeterminate) {
                    LinearProgressIndicator(
                        progress = { animatedFraction },
                        color = c.accent,
                        trackColor = c.cardAlt,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(4.dp)),
                    )
                } else {
                    LinearProgressIndicator(
                        color = c.accent,
                        trackColor = c.cardAlt,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(4.dp)),
                    )
                }

                // Estimated parsing time directly beneath the progress bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = c.textSecondary,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = etaLabel.ifBlank { "Estimating time..." },
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontFeatureSettings = "tnum",
                            ),
                            fontWeight = FontWeight.Medium,
                            color = c.textSecondary,
                            modifier = Modifier.testTag("statement_import_eta"),
                        )
                    }
                    if (hasDeterminate) {
                        Text(
                            text = "$pct%",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontFeatureSettings = "tnum",
                            ),
                            fontWeight = FontWeight.Bold,
                            color = c.accent,
                        )
                    }
                }

                if (job.totalChunks > 0) {
                    val doneChunks = job.completedChunks + job.failedChunks
                    val workersLabel = if (job.format.usesAi && job.totalChunks > 1) {
                        " · ${job.parallelism} parallel"
                    } else ""
                    Text(
                        text = "Chunk $doneChunks of ${job.totalChunks} · ${job.foundTotal} found$workersLabel",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFeatureSettings = "tnum",
                        ),
                        fontWeight = FontWeight.SemiBold,
                        color = c.accent,
                    )
                }

                if (job.parseSummary.isNotBlank()) {
                    Text(
                        text = job.parseSummary,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = c.textPrimary.copy(alpha = 0.85f),
                        modifier = Modifier.testTag("statement_import_mode_summary"),
                    )
                }

                Text(
                    text = job.statusMessage.ifBlank { "Preparing file..." },
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                )

                Text(
                    text = "You can hide this window or close the app. This keeps running in the background and notifies you when ready.",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.textSecondary.copy(alpha = 0.85f),
                )

                if (job.foundTotal > 0) {
                    TextButton(
                        onClick = onStopAndReview,
                        modifier = Modifier
                            .align(Alignment.Start)
                            .heightIn(min = 48.dp)
                            .testTag("pdf_import_review_partial_btn"),
                    ) {
                        Text(
                            text = "Stop & review (${job.foundTotal})",
                            color = c.accent,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onCancel,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("pdf_import_cancel_btn"),
            ) {
                Text("Cancel", color = c.textSecondary)
            }
        },
        confirmButton = {
            Button(
                onClick = onHide,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = c.accent,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("statement_import_hide_btn"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.VisibilityOff,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text("Hide", fontWeight = FontWeight.Bold)
            }
        },
    )
}

@Composable
fun StatementImportFloatingPill(
    job: StatementImportJob?,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = job != null && job.isActive && job.isHidden,
        enter = slideInVertically { -it } + fadeIn(),
        exit = slideOutVertically { -it } + fadeOut(),
        modifier = modifier,
    ) {
        if (job == null) return@AnimatedVisibility
        val c = CasheroTheme.colors
        val animatedFraction by animateFloatAsState(
            targetValue = job.progressFraction,
            animationSpec = tween(durationMillis = 300),
            label = "pill_progress_fraction",
        )
        val pct = (animatedFraction * 100f).roundToInt().coerceIn(0, 100)
        val compactEta = ImportEtaEstimator.formatCompactEta(
            etaSeconds = job.etaSecondsRemaining,
            completedChunks = job.completedChunks + job.failedChunks,
        )
        val doneChunks = job.completedChunks + job.failedChunks

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = c.card,
            border = BorderStroke(1.dp, c.accent.copy(alpha = 0.4f)),
            shadowElevation = 4.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp)
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(16.dp))
                .clickable(onClick = onExpand)
                .testTag("statement_import_pill"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = formatIcon(job.format),
                        contentDescription = null,
                        tint = c.accent,
                        modifier = Modifier.size(18.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Importing ${job.format.label} · ${job.foundTotal} found",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = c.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val chunkMeta = if (job.totalChunks > 0) "Chunk $doneChunks/${job.totalChunks} · " else ""
                        Text(
                            text = "$chunkMeta$compactEta",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontFeatureSettings = "tnum",
                            ),
                            color = c.textSecondary,
                            maxLines = 1,
                        )
                    }
                    Text(
                        text = "$pct%",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontFeatureSettings = "tnum",
                        ),
                        fontWeight = FontWeight.Bold,
                        color = c.accent,
                    )
                    Icon(
                        imageVector = Icons.Rounded.OpenInFull,
                        contentDescription = "Show import progress",
                        tint = c.textSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                }
                LinearProgressIndicator(
                    progress = { animatedFraction },
                    color = c.accent,
                    trackColor = c.cardAlt,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(3.dp)),
                )
            }
        }
    }
}

@Composable
fun StatementReviewReadyBanner(
    item: StatementReviewQueueItem?,
    onReview: (String) -> Unit,
    onDismiss: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = item != null,
        enter = slideInVertically { -it } + fadeIn(),
        exit = slideOutVertically { -it } + fadeOut(),
        modifier = modifier,
    ) {
        if (item == null) return@AnimatedVisibility
        val c = CasheroTheme.colors
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = c.cardHigh,
            border = BorderStroke(1.dp, c.green.copy(alpha = 0.45f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp)
                .testTag("statement_review_banner"),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = c.green,
                    modifier = Modifier.size(22.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${item.totalTransactions} statement item(s) ready",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = c.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${item.sourceLabel} · ${item.fileName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                TextButton(
                    onClick = { onReview(item.jobId) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("statement_review_banner_open_btn"),
                ) {
                    Text("Review", fontWeight = FontWeight.Bold, color = c.accent)
                }
                IconButton(
                    onClick = { onDismiss(item.jobId) },
                    modifier = Modifier.testTag("statement_review_banner_dismiss_btn"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Dismiss review banner",
                        tint = c.textSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun StatementUndoImportBanner(
    batch: LastImportBatch?,
    onUndo: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = batch != null && batch.totalCount > 0,
        enter = slideInVertically { -it } + fadeIn(),
        exit = slideOutVertically { -it } + fadeOut(),
        modifier = modifier,
    ) {
        if (batch == null) return@AnimatedVisibility
        val c = CasheroTheme.colors
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = c.card,
            border = BorderStroke(1.dp, c.borderStrong),
            shadowElevation = 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp)
                .testTag("statement_undo_import_banner"),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Undo,
                    contentDescription = null,
                    tint = c.accent,
                    modifier = Modifier.size(20.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Saved ${batch.totalCount} transaction${if (batch.totalCount == 1) "" else "s"}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = c.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Changed your mind? Undo removes only this batch.",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                TextButton(
                    onClick = onUndo,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("statement_undo_import_btn"),
                ) {
                    Text("Undo", fontWeight = FontWeight.Bold, color = c.accent)
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("statement_undo_import_dismiss_btn"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Dismiss undo banner",
                        tint = c.textSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun LockedPdfPasswordDialog(
    prompt: PendingLockedPdfPrompt,
    onUnlock: (String) -> Unit,
    onCancel: () -> Unit,
) {
    val c = CasheroTheme.colors
    var password by remember(prompt.jobId) { mutableStateOf("") }
    var showPassword by remember(prompt.jobId) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!prompt.isUnlocking) onCancel() },
        containerColor = c.card,
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.widthIn(max = 460.dp),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = c.accent.copy(alpha = 0.14f),
                    modifier = Modifier.size(38.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = c.accent,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Locked PDF",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = c.textPrimary,
                    )
                    Text(
                        text = prompt.fileName,
                        style = MaterialTheme.typography.labelSmall,
                        color = c.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Enter the password to read this statement. Your password is used only in memory and never saved.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("PDF password") },
                    singleLine = true,
                    enabled = !prompt.isUnlocking,
                    isError = prompt.errorMessage.isNotBlank(),
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (password.isNotEmpty() && !prompt.isUnlocking) {
                                onUnlock(password)
                            }
                        }
                    ),
                    trailingIcon = {
                        IconButton(
                            onClick = { showPassword = !showPassword },
                            modifier = Modifier.testTag("locked_pdf_toggle_visibility_btn"),
                        ) {
                            Icon(
                                imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (showPassword) "Hide password" else "Show password",
                                tint = c.textSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("locked_pdf_password_input"),
                )
                if (prompt.errorMessage.isNotBlank()) {
                    Text(
                        text = prompt.errorMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = c.red,
                        modifier = Modifier.testTag("locked_pdf_error_text"),
                    )
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onCancel,
                enabled = !prompt.isUnlocking,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("locked_pdf_cancel_btn"),
            ) {
                Text("Cancel", color = c.textSecondary)
            }
        },
        confirmButton = {
            Button(
                onClick = { onUnlock(password) },
                enabled = password.isNotEmpty() && !prompt.isUnlocking,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = c.accent,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("locked_pdf_unlock_btn"),
            ) {
                if (prompt.isUnlocking) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Unlocking", fontWeight = FontWeight.Bold)
                } else {
                    Text("Unlock & import", fontWeight = FontWeight.Bold)
                }
            }
        },
    )
}

