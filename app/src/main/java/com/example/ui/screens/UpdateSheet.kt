package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import com.example.data.remote.GitHubReleaseInfo
import com.example.data.remote.GitHubUpdateRepository
import com.example.data.remote.UpdateCheckResult
import com.example.ui.components.EInkCard
import com.example.ui.components.formatFileSize
import com.example.ui.theme.LocalInkwellColors
import com.example.ui.viewmodel.ApkDownloadState
import com.example.ui.viewmodel.UpdateUiState
import java.io.File
import kotlin.math.roundToInt

fun openExternalGitHubUrl(context: Context, rawUrl: String) {
    val safeUrl = GitHubUpdateRepository.sanitizeGitHubUrl(rawUrl) ?: GitHubUpdateRepository.RELEASES_WEB_URL
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}

/**
 * Dismissible E-Ink notification banner displayed in Library when a newer GitHub Release exists.
 */
@Composable
fun UpdateAvailableBanner(
    currentVersion: String,
    release: GitHubReleaseInfo,
    downloadState: ApkDownloadState = ApkDownloadState.Idle,
    onInspectUpdate: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val inkColors = LocalInkwellColors.current
    val subtitle = when (downloadState) {
        is ApkDownloadState.Downloading -> {
            val pct = (downloadState.progress * 100).roundToInt().coerceIn(0, 100)
            "Downloading ${release.apkAssetName ?: "APK"}… $pct%"
        }
        is ApkDownloadState.ReadyToInstall -> "APK downloaded and ready to install. Tap to install."
        is ApkDownloadState.Error -> "Download failed — tap to retry or view GitHub release."
        ApkDownloadState.Idle -> "Inkwell v$currentVersion → ${release.releaseName}. Tap to download update."
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .border(1.5.dp, inkColors.accentRibbon, RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(6.dp))
            .clickable(onClick = onInspectUpdate)
            .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp)
            .testTag("update_available_banner"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Default.NewReleases,
            contentDescription = null,
            tint = inkColors.accentRibbon,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "UPDATE AVAILABLE • ${release.tagName}",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = inkColors.accentRibbon
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(
            onClick = onDismiss,
            modifier = Modifier.testTag("update_banner_dismiss_btn")
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Dismiss update notice",
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/**
 * Settings card for checking GitHub Releases on vexar0/Inkwell-, streaming APK downloads in-app,
 * and toggling auto-check on launch.
 */
@Composable
fun GitHubUpdateCard(
    state: UpdateUiState,
    profileLabel: String,
    onCheckNow: () -> Unit,
    onOpenReleaseSheet: () -> Unit,
    onStartDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onToggleAutoCheck: (Boolean) -> Unit
) {
    val inkColors = LocalInkwellColors.current
    val context = LocalContext.current
    val dlState = state.downloadState

    EInkCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.SystemUpdate,
                        contentDescription = null,
                        tint = if (state.availableRelease != null) inkColors.accentRibbon else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "${profileLabel.uppercase()} • GITHUB UPDATES",
                            style = MaterialTheme.typography.labelSmall,
                            color = inkColors.accentRibbon
                        )
                        Text("App Updates", style = MaterialTheme.typography.titleMedium)
                    }
                }
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, inkColors.borderSubtle)
                ) {
                    Text(
                        text = "v${state.currentVersion}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = "Checks GitHub Releases at github.com/${GitHubUpdateRepository.REPO_OWNER}/${GitHubUpdateRepository.REPO_NAME} with in-app APK downloading.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Status panel based on latest check & download progress
            state.lastResult?.let { result ->
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (result is UpdateCheckResult.UpdateAvailable) inkColors.accentRibbon else inkColors.borderSubtle
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        when (result) {
                            is UpdateCheckResult.UpdateAvailable -> {
                                Text(
                                    text = "New release available: ${result.release.tagName}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = inkColors.accentRibbon
                                )
                                Text(
                                    text = result.release.releaseName,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (dlState is ApkDownloadState.Downloading) {
                                    val pct = (dlState.progress * 100).roundToInt().coerceIn(0, 100)
                                    LinearProgressIndicator(
                                        progress = { dlState.progress.coerceIn(0f, 1f) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(5.dp)
                                            .clip(RoundedCornerShape(2.dp)),
                                        color = inkColors.accentRibbon,
                                        trackColor = inkColors.borderSubtle
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Downloading APK… $pct%",
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                        TextButton(onClick = onCancelDownload) {
                                            Text("Cancel", color = inkColors.accentRibbon)
                                        }
                                    }
                                } else if (dlState is ApkDownloadState.ReadyToInstall) {
                                    Text(
                                        text = "APK downloaded (${formatFileSize(dlState.apkFile.length())}) • Ready to install",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = inkColors.accentRibbon
                                    )
                                } else if (dlState is ApkDownloadState.Error) {
                                    Text(
                                        text = dlState.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = inkColors.accentRibbon
                                    )
                                }
                            }
                            is UpdateCheckResult.UpToDate -> {
                                Text(
                                    text = "Up to date (installed v${result.currentVersion}" +
                                        (result.latestTag?.let { " • latest $it" } ?: "") + ")",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            is UpdateCheckResult.NoReleasesPublished -> {
                                Text(
                                    text = "No published GitHub Releases found yet for ${GitHubUpdateRepository.REPO_OWNER}/${GitHubUpdateRepository.REPO_NAME}.",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            is UpdateCheckResult.Error -> {
                                Text(
                                    text = result.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = inkColors.accentRibbon
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Auto-Check GitHub on Launch", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "Notify when a newer release is posted",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = state.autoCheckOnLaunch,
                    onCheckedChange = onToggleAutoCheck,
                    modifier = Modifier.testTag("settings_auto_update_switch")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onCheckNow,
                    enabled = !state.isChecking && dlState !is ApkDownloadState.Downloading,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("settings_check_updates_btn")
                ) {
                    if (state.isChecking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Check Now")
                    }
                }

                val available = state.availableRelease
                if (available != null) {
                    OutlinedButton(
                        onClick = {
                            if (dlState is ApkDownloadState.Idle && available.apkBrowserDownloadUrl != null) {
                                onOpenReleaseSheet()
                                onStartDownload()
                            } else {
                                onOpenReleaseSheet()
                            }
                        },
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.5.dp, inkColors.accentRibbon),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("settings_view_update_btn")
                    ) {
                        Text(
                            text = when (dlState) {
                                is ApkDownloadState.ReadyToInstall -> "Install APK"
                                is ApkDownloadState.Downloading -> "Progress"
                                else -> "Update"
                            },
                            color = inkColors.accentRibbon
                        )
                    }
                } else {
                    OutlinedButton(
                        onClick = { openExternalGitHubUrl(context, GitHubUpdateRepository.RELEASES_WEB_URL) },
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, inkColors.borderStrong),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("settings_open_github_releases_btn")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("GitHub")
                    }
                }
            }
        }
    }
}

/**
 * Editorial release notes modal sheet with in-app streaming APK download, progress bar,
 * Android Package Installer handoff via FileProvider, and unknown-sources permission flow.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GitHubReleaseUpdateSheet(
    currentVersion: String,
    release: GitHubReleaseInfo,
    downloadState: ApkDownloadState,
    onStartDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onSkipVersion: () -> Unit,
    onDismiss: () -> Unit
) {
    val inkColors = LocalInkwellColors.current
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var installError by remember { mutableStateOf<String?>(null) }
    var pendingInstallFile by remember { mutableStateOf<File?>(null) }

    val unknownSourcesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        val file = pendingInstallFile
        pendingInstallFile = null
        if (file != null && GitHubUpdateRepository.canRequestPackageInstalls(context)) {
            GitHubUpdateRepository.launchApkInstaller(context, file)
                .onFailure { installError = it.localizedMessage ?: "Unable to launch package installer." }
        }
    }

    fun requestInstall(apkFile: File) {
        installError = null
        if (GitHubUpdateRepository.canRequestPackageInstalls(context)) {
            GitHubUpdateRepository.launchApkInstaller(context, apkFile)
                .onFailure { installError = it.localizedMessage ?: "Unable to launch package installer." }
        } else {
            pendingInstallFile = apkFile
            unknownSourcesLauncher.launch(GitHubUpdateRepository.createUnknownSourcesSettingsIntent(context))
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (release.isPrerelease) "GITHUB PRE-RELEASE • VEXAR0/INKWELL-" else "NEW GITHUB RELEASE • VEXAR0/INKWELL-",
                style = MaterialTheme.typography.labelSmall,
                color = inkColors.accentRibbon
            )
            Text(
                text = release.releaseName,
                style = MaterialTheme.typography.headlineSmall
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, inkColors.borderStrong)
                ) {
                    Text(
                        text = "v$currentVersion → ${release.tagName}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = inkColors.accentRibbon,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                release.publishedAt?.let { date ->
                    Text(
                        text = "Published $date",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(color = inkColors.borderSubtle)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 200.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = "RELEASE NOTES",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = release.releaseNotes,
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            HorizontalDivider(color = inkColors.borderSubtle)

            // In-app APK download / install section
            if (release.apkBrowserDownloadUrl != null) {
                when (downloadState) {
                    is ApkDownloadState.Downloading -> {
                        val pct = (downloadState.progress * 100).roundToInt().coerceIn(0, 100)
                        val bytesLabel = if (downloadState.totalBytes > 0L) {
                            "${formatFileSize(downloadState.bytesRead)} / ${formatFileSize(downloadState.totalBytes)} • $pct%"
                        } else {
                            "${formatFileSize(downloadState.bytesRead)} downloaded"
                        }
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = release.apkAssetName ?: "Inkwell APK",
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = bytesLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = inkColors.accentRibbon
                                )
                            }
                            if (downloadState.totalBytes > 0L) {
                                LinearProgressIndicator(
                                    progress = { downloadState.progress.coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp)),
                                    color = inkColors.accentRibbon,
                                    trackColor = inkColors.borderSubtle
                                )
                            } else {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp)),
                                    color = inkColors.accentRibbon,
                                    trackColor = inkColors.borderSubtle
                                )
                            }
                            OutlinedButton(
                                onClick = onCancelDownload,
                                shape = MaterialTheme.shapes.small,
                                border = BorderStroke(1.dp, inkColors.borderStrong),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("update_sheet_cancel_download_btn")
                            ) {
                                Text("Cancel Download")
                            }
                        }
                    }

                    is ApkDownloadState.ReadyToInstall -> {
                        val hasInstallPermission = GitHubUpdateRepository.canRequestPackageInstalls(context)
                        Button(
                            onClick = { requestInstall(downloadState.apkFile) },
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("update_sheet_install_apk_btn")
                        ) {
                            Icon(Icons.Default.InstallMobile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (hasInstallPermission) {
                                    "Install ${release.tagName} APK (${formatFileSize(downloadState.apkFile.length())})"
                                } else {
                                    "Allow Unknown Apps & Install APK"
                                }
                            )
                        }
                    }

                    is ApkDownloadState.Error -> {
                        Text(
                            text = downloadState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = inkColors.accentRibbon,
                            fontWeight = FontWeight.Medium
                        )
                        Button(
                            onClick = onStartDownload,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("update_sheet_retry_download_btn")
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Retry In-App APK Download")
                        }
                    }

                    ApkDownloadState.Idle -> {
                        val sizeSuffix = if (release.apkAssetSizeBytes > 0L) {
                            " (${formatFileSize(release.apkAssetSizeBytes)})"
                        } else ""
                        Button(
                            onClick = onStartDownload,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("update_sheet_download_apk_btn")
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Download APK In-App$sizeSuffix")
                        }
                    }
                }
            }

            installError?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall,
                    color = inkColors.accentRibbon
                )
            }

            // Secondary action: inspect GitHub Release in external browser
            OutlinedButton(
                onClick = {
                    openExternalGitHubUrl(context, release.htmlUrl)
                    onDismiss()
                },
                shape = MaterialTheme.shapes.small,
                border = BorderStroke(1.dp, inkColors.borderStrong),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("update_sheet_open_release_btn")
            ) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("View Release on GitHub")
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TextButton(
                    onClick = onSkipVersion,
                    modifier = Modifier.testTag("update_sheet_skip_btn")
                ) {
                    Text("Skip ${release.tagName}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("update_sheet_later_btn")
                ) {
                    Text("Later")
                }
            }
        }
    }
}
