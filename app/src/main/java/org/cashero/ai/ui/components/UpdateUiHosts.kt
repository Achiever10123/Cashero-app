package org.cashero.ai.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.cashero.ai.data.AppUpdateManager
import org.cashero.ai.data.UpdateCompatibility
import org.cashero.ai.data.UpdateDownloadState
import org.cashero.ai.ui.CasheroViewModel
import org.cashero.ai.ui.theme.CasheroTheme
import java.io.File

@Composable
fun UpdateDownloadBannerHost(
    viewModel: CasheroViewModel,
    modifier: Modifier = Modifier,
) {
    val availableUpdate by viewModel.availableUpdate.collectAsStateWithLifecycle()
    val isUpdateDialogHidden by viewModel.isUpdateDialogHidden.collectAsStateWithLifecycle()
    val updateDownloadState by viewModel.updateDownloadState.collectAsStateWithLifecycle()

    UpdateDownloadFloatingBanner(
        visible = availableUpdate != null &&
            isUpdateDialogHidden &&
            updateDownloadState is UpdateDownloadState.Downloading,
        tag = availableUpdate?.latestTag.orEmpty(),
        downloadState = updateDownloadState as? UpdateDownloadState.Downloading,
        onExpand = { viewModel.showUpdateDialog() },
        modifier = modifier,
    )
}

@Composable
fun UpdateDialogHost(viewModel: CasheroViewModel) {
    val availableUpdate by viewModel.availableUpdate.collectAsStateWithLifecycle()
    val update = availableUpdate ?: return
    val updateDownloadState by viewModel.updateDownloadState.collectAsStateWithLifecycle()
    val isUpdateDialogHidden by viewModel.isUpdateDialogHidden.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var awaitingInstallPermission by remember(update.latestTag) { mutableStateOf(false) }

    fun launchApkInstaller(apkPath: String) {
        val file = File(apkPath)
        if (!file.exists()) {
            viewModel.notifyUser("Downloaded APK not found. Please retry.")
            viewModel.cancelUpdateDownload()
            return
        }
        if (!AppUpdateManager.canInstallPackages(context)) {
            awaitingInstallPermission = true
            runCatching {
                context.startActivity(AppUpdateManager.buildInstallUnknownAppsIntent(context))
            }.onFailure {
                viewModel.notifyUser("Enable 'Install unknown apps' for Cashero AI in Settings.")
            }
            return
        }
        awaitingInstallPermission = false
        runCatching {
            context.startActivity(AppUpdateManager.buildInstallApkIntent(context, file))
        }.onFailure {
            viewModel.notifyUser("Unable to launch Android installer.")
        }
    }

    // Automatically trigger the installer only when compatible and permitted.
    LaunchedEffect(updateDownloadState) {
        val ready = updateDownloadState as? UpdateDownloadState.ReadyToInstall ?: return@LaunchedEffect
        if (ready.compatibility !is UpdateCompatibility.Compatible) return@LaunchedEffect
        if (AppUpdateManager.canInstallPackages(context)) {
            launchApkInstaller(ready.apkPath)
        } else {
            awaitingInstallPermission = true
        }
    }

    val isDownloading = updateDownloadState is UpdateDownloadState.Downloading
    val readyCompat = (updateDownloadState as? UpdateDownloadState.ReadyToInstall)?.compatibility
    if (!isUpdateDialogHidden || !isDownloading) {
        AlertDialog(
            onDismissRequest = {
                if (isDownloading) viewModel.hideUpdateDialog() else viewModel.dismissUpdateDialog()
            },
            shape = RoundedCornerShape(22.dp),
            containerColor = CasheroTheme.colors.card,
            title = {
                Column {
                    Text(
                        text = when (updateDownloadState) {
                            is UpdateDownloadState.Downloading -> "Downloading Update"
                            is UpdateDownloadState.ReadyToInstall -> when (readyCompat) {
                                is UpdateCompatibility.SignatureMismatch -> "Package Signature Conflict"
                                is UpdateCompatibility.VersionDowngrade -> "Older Build Detected"
                                is UpdateCompatibility.InvalidPackage -> "Invalid Update Package"
                                else -> "Ready to Install"
                            }
                            is UpdateDownloadState.Error -> "Update Failed"
                            UpdateDownloadState.Idle -> "Update Available"
                        },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    val sizeLabel = AppUpdateManager.formatBytes(update.apkSizeBytes)
                    Text(
                        text = if (sizeLabel.isNotBlank()) "${update.latestTag} ($sizeLabel)" else update.latestTag,
                        style = MaterialTheme.typography.labelMedium,
                        color = CasheroTheme.colors.accent,
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    when (val dl = updateDownloadState) {
                        is UpdateDownloadState.Idle -> {
                            Text(
                                text = update.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = CasheroTheme.colors.textPrimary,
                            )
                            if (update.releaseNotes.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = CasheroTheme.colors.cardAlt,
                                    border = BorderStroke(1.dp, CasheroTheme.colors.border),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .heightIn(max = 260.dp)
                                            .verticalScroll(rememberScrollState())
                                            .padding(12.dp),
                                    ) {
                                        MarkdownText(markdown = update.releaseNotes)
                                    }
                                }
                            }
                            Text(
                                text = "Downloads and installs the verified update directly in the app.",
                                style = MaterialTheme.typography.labelSmall,
                                color = CasheroTheme.colors.textMuted,
                            )
                        }
                        is UpdateDownloadState.Downloading -> {
                            if (dl.verifying) {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                Text(
                                    text = "Verifying update integrity...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CasheroTheme.colors.textSecondary,
                                )
                            } else {
                                if (dl.totalBytes > 0L) {
                                    LinearProgressIndicator(
                                        progress = { dl.progress },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    val pct = (dl.progress * 100f).toInt().coerceIn(0, 100)
                                    Text(
                                        text = "$pct%  (${AppUpdateManager.formatBytes(dl.downloadedBytes)} / ${AppUpdateManager.formatBytes(dl.totalBytes)})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = CasheroTheme.colors.textSecondary,
                                    )
                                } else {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                    Text(
                                        text = "Downloaded ${AppUpdateManager.formatBytes(dl.downloadedBytes)}...",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = CasheroTheme.colors.textSecondary,
                                    )
                                }
                            }
                            Text(
                                text = "You can hide this window and keep using the app while it downloads.",
                                style = MaterialTheme.typography.labelSmall,
                                color = CasheroTheme.colors.textSecondary.copy(alpha = 0.85f),
                            )
                        }
                        is UpdateDownloadState.ReadyToInstall -> {
                            when (val compat = dl.compatibility) {
                                is UpdateCompatibility.SignatureMismatch -> {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = CasheroTheme.colors.yellow.copy(alpha = 0.14f),
                                        border = BorderStroke(1.dp, CasheroTheme.colors.yellow.copy(alpha = 0.40f)),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Text(
                                                text = "Android blocks this update with \"App not installed as package conflicts with an existing package\" because it was signed with a different key than the version currently installed.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = CasheroTheme.colors.textPrimary,
                                            )
                                            Text(
                                                text = "How to fix:\n1. Back up or sync your data first (Settings > Export Backup or Cloud Sync).\n2. Tap Open App Info below and uninstall the current app.\n3. Re-download from GitHub Releases in your browser and install.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = CasheroTheme.colors.textSecondary,
                                            )
                                            if (!compat.installedSha1.isNullOrBlank() && !compat.downloadedSha1.isNullOrBlank()) {
                                                Text(
                                                    text = "Installed key: ${compat.installedSha1.take(17)}...\nUpdate key: ${compat.downloadedSha1.take(17)}...",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = CasheroTheme.colors.textMuted,
                                                )
                                            }
                                        }
                                    }
                                }
                                is UpdateCompatibility.VersionDowngrade -> {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = CasheroTheme.colors.red.copy(alpha = 0.12f),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(
                                            text = "The downloaded APK (build ${compat.downloadedVersionCode}) is older than your installed version (build ${compat.installedVersionCode}). Android will not install an older build over a newer one.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = CasheroTheme.colors.red,
                                            modifier = Modifier.padding(12.dp),
                                        )
                                    }
                                }
                                is UpdateCompatibility.InvalidPackage -> {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = CasheroTheme.colors.red.copy(alpha = 0.12f),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(
                                            text = compat.reason,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = CasheroTheme.colors.red,
                                            modifier = Modifier.padding(12.dp),
                                        )
                                    }
                                }
                                UpdateCompatibility.Compatible -> {
                                    Text(
                                        text = if (awaitingInstallPermission && !AppUpdateManager.canInstallPackages(context)) {
                                            "Allow 'Install unknown apps' for Cashero AI, then return and tap Install Now."
                                        } else {
                                            "Update downloaded and verified. Tap Install Now if the Android installer did not open automatically. The temporary APK file will be deleted automatically after updating."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = CasheroTheme.colors.textSecondary,
                                    )
                                }
                            }
                        }
                        is UpdateDownloadState.Error -> {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = CasheroTheme.colors.red.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, CasheroTheme.colors.red.copy(alpha = 0.30f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = dl.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CasheroTheme.colors.red,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                when (val dl = updateDownloadState) {
                    is UpdateDownloadState.Idle -> {
                        Button(
                            onClick = {
                                if (update.apkDownloadUrl != null) {
                                    viewModel.startInAppUpdate(update)
                                } else {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(update.releasePageUrl)))
                                    }.onFailure {
                                        viewModel.notifyUser("Could not open release page.")
                                    }
                                    viewModel.dismissUpdateDialog()
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("update_download_btn"),
                        ) {
                            Text(if (update.apkDownloadUrl != null) "Download & Install" else "Open Release")
                        }
                    }
                    is UpdateDownloadState.Downloading -> {
                        Button(
                            onClick = { viewModel.hideUpdateDialog() },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("update_hide_btn"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VisibilityOff,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Hide", fontWeight = FontWeight.Bold)
                        }
                    }
                    is UpdateDownloadState.ReadyToInstall -> {
                        when (dl.compatibility) {
                            is UpdateCompatibility.SignatureMismatch -> {
                                Button(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(AppUpdateManager.buildAppInfoIntent(context))
                                        }.onFailure {
                                            viewModel.notifyUser("Could not open App Info. Uninstall Cashero AI from Android Settings.")
                                        }
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.testTag("update_open_app_info_btn"),
                                ) {
                                    Text("Open App Info")
                                }
                            }
                            is UpdateCompatibility.VersionDowngrade,
                            is UpdateCompatibility.InvalidPackage -> {
                                Button(
                                    onClick = { viewModel.deleteCachedUpdateApkAndDismiss() },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.testTag("update_delete_close_btn"),
                                ) {
                                    Text("Delete APK")
                                }
                            }
                            UpdateCompatibility.Compatible -> {
                                Button(
                                    onClick = { launchApkInstaller(dl.apkPath) },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.testTag("update_install_now_btn"),
                                ) {
                                    Text(
                                        if (awaitingInstallPermission && !AppUpdateManager.canInstallPackages(context))
                                            "Allow & Install"
                                        else
                                            "Install Now"
                                    )
                                }
                            }
                        }
                    }
                    is UpdateDownloadState.Error -> {
                        Button(
                            onClick = { viewModel.startInAppUpdate(update) },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("update_retry_btn"),
                        ) {
                            Text("Retry")
                        }
                    }
                }
            },
            dismissButton = {
                when (val dl = updateDownloadState) {
                    is UpdateDownloadState.Downloading -> {
                        TextButton(
                            onClick = { viewModel.cancelUpdateDownload() },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("update_cancel_btn"),
                        ) {
                            Text("Cancel")
                        }
                    }
                    is UpdateDownloadState.ReadyToInstall -> {
                        if (dl.compatibility !is UpdateCompatibility.Compatible) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(update.releasePageUrl)))
                                        }
                                    },
                                ) { Text("Browser") }
                                TextButton(onClick = { viewModel.deleteCachedUpdateApkAndDismiss() }) { Text("Close") }
                            }
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(
                                    onClick = { viewModel.keepCurrentVersion(update.latestTag) },
                                    modifier = Modifier.testTag("update_keep_old_btn"),
                                ) {
                                    Text("Keep Old")
                                }
                                TextButton(onClick = { viewModel.dismissUpdateDialog() }) {
                                    Text("Later")
                                }
                            }
                        }
                    }
                    is UpdateDownloadState.Error -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(update.releasePageUrl)))
                                    }
                                },
                            ) { Text("Browser") }
                            TextButton(onClick = { viewModel.dismissUpdateDialog() }) { Text("Close") }
                        }
                    }
                    else -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(
                                onClick = { viewModel.keepCurrentVersion(update.latestTag) },
                                modifier = Modifier.testTag("update_keep_old_btn"),
                            ) {
                                Text("Keep Old")
                            }
                            TextButton(onClick = { viewModel.dismissUpdateDialog() }) {
                                Text("Later")
                            }
                        }
                    }
                }
            },
        )
    }
}

@Composable
private fun UpdateDownloadFloatingBanner(
    visible: Boolean,
    tag: String,
    downloadState: UpdateDownloadState.Downloading?,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible && downloadState != null,
        enter = slideInVertically { -it } + fadeIn(),
        exit = slideOutVertically { -it } + fadeOut(),
        modifier = modifier,
    ) {
        if (downloadState == null) return@AnimatedVisibility
        val c = CasheroTheme.colors
        val pct = (downloadState.progress * 100f).toInt().coerceIn(0, 100)
        val hasTotal = downloadState.totalBytes > 0L
        val detail = when {
            downloadState.verifying -> "Verifying update integrity..."
            hasTotal -> "${AppUpdateManager.formatBytes(downloadState.downloadedBytes)} / ${AppUpdateManager.formatBytes(downloadState.totalBytes)}"
            else -> "Downloaded ${AppUpdateManager.formatBytes(downloadState.downloadedBytes)}..."
        }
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
                .testTag("update_download_pill"),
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
                        imageVector = Icons.Rounded.Download,
                        contentDescription = null,
                        tint = c.accent,
                        modifier = Modifier.size(18.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (downloadState.verifying) "Verifying update $tag" else "Downloading update $tag",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = c.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = detail,
                            style = MaterialTheme.typography.labelSmall,
                            color = c.textSecondary,
                            maxLines = 1,
                        )
                    }
                    if (hasTotal && !downloadState.verifying) {
                        Text(
                            text = "$pct%",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = c.accent,
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.OpenInFull,
                        contentDescription = "Show update progress",
                        tint = c.textSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                }
                if (hasTotal && !downloadState.verifying) {
                    LinearProgressIndicator(
                        progress = { downloadState.progress },
                        color = c.accent,
                        trackColor = c.cardAlt,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(3.dp)),
                    )
                } else {
                    LinearProgressIndicator(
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
}
