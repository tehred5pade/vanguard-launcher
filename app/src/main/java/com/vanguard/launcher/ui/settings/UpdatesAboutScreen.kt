package com.vanguard.launcher.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.vanguard.launcher.BuildConfig
import com.vanguard.launcher.data.model.LauncherSettings
import com.vanguard.launcher.data.security.SecureTokenStore
import com.vanguard.launcher.domain.updater.GitHubUpdateChecker
import com.vanguard.launcher.domain.updater.UpdateCheckResult
import com.vanguard.launcher.domain.updater.UpdateInfo
import com.vanguard.launcher.domain.updater.UpdateInstallResult
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun UpdatesAboutScreen(
    settings: LauncherSettings,
    tokenStore: SecureTokenStore,
    onUpdate: ((LauncherSettings) -> LauncherSettings) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var checking by remember { mutableStateOf(false) }
    var downloading by remember { mutableStateOf(false) }
    var downloadedBytes by remember { mutableLongStateOf(0L) }
    var totalBytes by remember { mutableLongStateOf(0L) }
    var installStatusError by remember { mutableStateOf<String?>(null) }
    var pendingApkFile by remember { mutableStateOf<File?>(null) }
    var result by remember { mutableStateOf<UpdateCheckResult?>(null) }
    var showTokenDialog by remember { mutableStateOf(false) }
    var hasToken by remember { mutableStateOf(tokenStore.hasGitHubToken()) }

    val canInstallApks = remember(downloading, pendingApkFile) {
        runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(false)
    }

    val lastCheckedLabel = remember(settings.lastUpdateCheckEpochMs) {
        if (settings.lastUpdateCheckEpochMs <= 0L) "Never checked"
        else "Last checked ${SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(settings.lastUpdateCheckEpochMs))}"
    }

    fun runManualCheck() {
        scope.launch {
            checking = true
            installStatusError = null
            val res = GitHubUpdateChecker.checkForUpdate(context, tokenStore)
            result = res
            onUpdate { it.copy(lastUpdateCheckEpochMs = System.currentTimeMillis()) }
            checking = false
        }
    }

    fun startDownloadAndInstall(info: UpdateInfo) {
        scope.launch {
            downloading = true
            downloadedBytes = 0L
            totalBytes = info.apkSizeBytes
            installStatusError = null
            pendingApkFile = null

            val installRes = GitHubUpdateChecker.downloadAndInstallApk(
                context = context,
                info = info,
                tokenStore = tokenStore,
                onProgress = { dl, total ->
                    downloadedBytes = dl
                    if (total > 0L) totalBytes = total
                }
            )
            downloading = false
            when (installRes) {
                is UpdateInstallResult.LaunchedInstaller -> {
                    pendingApkFile = installRes.apkFile
                    installStatusError = null
                }
                is UpdateInstallResult.NeedsInstallPermission -> {
                    pendingApkFile = installRes.apkFile
                    installStatusError = "Allow 'Install unknown apps' for Vanguard Launcher, then tap 'Install downloaded APK' below."
                }
                is UpdateInstallResult.Failed -> {
                    installStatusError = installRes.message
                }
            }
        }
    }

    SettingsScaffold(title = "Updates & About", onBack = onBack) {
        if (BuildConfig.ENABLE_SELF_UPDATE) {
            item { SettingsSectionHeader("GitHub Auto-Update") }
            item {
                SettingsCardGroup {
                    SettingsSwitchRow(
                        title = "Automatically check for updates",
                        subtitle = "Checks GitHub Releases for ${BuildConfig.GITHUB_OWNER}/${BuildConfig.GITHUB_REPO}",
                        checked = settings.autoCheckUpdates,
                        onCheckedChange = { v -> onUpdate { it.copy(autoCheckUpdates = v) } }
                    )
                    if (settings.autoCheckUpdates) {
                        SettingsDivider()
                        SettingsSliderRow(
                            title = "Check frequency",
                            value = settings.updateCheckIntervalHours,
                            range = 6..168,
                            valueLabel = { "Every ${it}h" },
                            onValueChange = { v -> onUpdate { it.copy(updateCheckIntervalHours = v) } }
                        )
                    }
                    SettingsDivider()
                    SettingsClickRow(
                        title = if (checking) "Checking GitHub..." else "Check for updates now",
                        subtitle = lastCheckedLabel,
                        onClick = { if (!checking && !downloading) runManualCheck() }
                    )
                    SettingsDivider()
                    SettingsClickRow(
                        title = "Private repository token",
                        subtitle = if (hasToken) {
                            "Encrypted in Android Keystore · Used for private release checks"
                        } else {
                            "Required while repository is private (Fine-grained PAT with Contents: Read)"
                        },
                        showChevron = true,
                        onClick = { showTokenDialog = true }
                    )
                    SettingsDivider()
                    SettingsClickRow(
                        title = "Install unknown apps permission",
                        subtitle = if (canInstallApks) {
                            "Granted · Vanguard can launch APK updates directly"
                        } else {
                            "Not granted · Tap to allow Vanguard Launcher to install updates"
                        },
                        showChevron = true,
                        onClick = { GitHubUpdateChecker.openUnknownSourcesSettings(context) }
                    )
                }
            }

            if (checking || downloading) {
                item {
                    SettingsCardGroup {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                CircularProgressIndicator()
                                val label = if (downloading) {
                                    val mb = downloadedBytes / (1024f * 1024f)
                                    if (totalBytes > 0L) {
                                        val totalMb = totalBytes / (1024f * 1024f)
                                        String.format(Locale.US, "Downloading APK: %.1f MB / %.1f MB", mb, totalMb)
                                    } else {
                                        String.format(Locale.US, "Downloading APK: %.1f MB", mb)
                                    }
                                } else {
                                    "Querying GitHub Releases..."
                                }
                                Text(text = label, style = MaterialTheme.typography.bodyMedium)
                            }
                            if (downloading && totalBytes > 0L) {
                                LinearProgressIndicator(
                                    progress = { (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }

            if (installStatusError != null || pendingApkFile != null) {
                item {
                    SettingsCardGroup {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (installStatusError != null) {
                                Text(
                                    text = installStatusError!!,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            val cachedFile = pendingApkFile
                            if (cachedFile != null && cachedFile.exists()) {
                                Button(onClick = {
                                    scope.launch {
                                        val res = GitHubUpdateChecker.installDownloadedApk(context, cachedFile)
                                        if (res is UpdateInstallResult.Failed) {
                                            installStatusError = res.message
                                        } else if (res is UpdateInstallResult.LaunchedInstaller) {
                                            installStatusError = null
                                        }
                                    }
                                }) {
                                    Text("Install downloaded APK")
                                }
                            }
                        }
                    }
                }
            }

            val r = result
            if (r != null) {
                item {
                    SettingsCardGroup {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            when (r) {
                                is UpdateCheckResult.UpToDate -> {
                                    Text(
                                        text = "Up to date (v${r.currentVersion})",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "Latest GitHub release: v${r.latestVersion}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                is UpdateCheckResult.Error -> {
                                    Text(
                                        text = r.message,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                    if (r.needsAuthHint) {
                                        Text(
                                            text = "While ${BuildConfig.GITHUB_OWNER}/${BuildConfig.GITHUB_REPO} is private, create a GitHub fine-grained token with Contents: Read access and save it under Private repository token above.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                is UpdateCheckResult.Available -> {
                                    Text(
                                        text = "Update available: ${r.info.releaseName}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = r.info.releaseNotes,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        if (r.info.apkDownloadUrl != null || r.info.apkAssetApiUrl != null) {
                                            Button(
                                                enabled = !downloading,
                                                onClick = { startDownloadAndInstall(r.info) }
                                            ) {
                                                Text("Download & Install")
                                            }
                                        }
                                        if (r.info.htmlUrl.startsWith("https://")) {
                                            OutlinedButton(onClick = {
                                                runCatching {
                                                    context.startActivity(
                                                        Intent(Intent.ACTION_VIEW, Uri.parse(r.info.htmlUrl))
                                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                    )
                                                }
                                            }) {
                                                Text("View on GitHub")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            item { SettingsSectionHeader("Updates") }
            item {
                SettingsCardGroup {
                    SettingsClickRow(
                        title = "Updates are managed by F-Droid",
                        subtitle = "This F-Droid build has in-app APK self-updating removed for F-Droid compliance.",
                        onClick = {}
                    )
                }
            }
        }

        item { SettingsSectionHeader("About Vanguard Launcher") }
        item {
            SettingsCardGroup {
                SettingsClickRow(
                    title = "Version",
                    subtitle = "${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE}) · ${if (BuildConfig.ENABLE_SELF_UPDATE) "GitHub" else "F-Droid"}",
                    onClick = {}
                )
                SettingsDivider()
                SettingsClickRow(
                    title = "GitHub repository",
                    subtitle = "github.com/${BuildConfig.GITHUB_OWNER}/${BuildConfig.GITHUB_REPO}",
                    showChevron = true,
                    onClick = {
                        val url = "https://github.com/${BuildConfig.GITHUB_OWNER}/${BuildConfig.GITHUB_REPO}"
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    }
                )
            }
        }
    }

    if (showTokenDialog) {
        var tokenDraft by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showTokenDialog = false },
            title = { Text("GitHub Personal Access Token") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Optional fine-grained read-only token (Contents: Read) for checking & downloading releases while your repo is private. Encrypted with Android Keystore AES-256-GCM and never included in backups.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = tokenDraft,
                        onValueChange = { tokenDraft = it },
                        label = { Text("github_pat_... or ghp_...") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    tokenStore.saveGitHubToken(tokenDraft)
                    hasToken = tokenStore.hasGitHubToken()
                    showTokenDialog = false
                    if (hasToken) runManualCheck()
                }) { Text("Save & Check") }
            },
            dismissButton = {
                Row {
                    if (hasToken) {
                        TextButton(onClick = {
                            tokenStore.clearGitHubToken()
                            hasToken = false
                            showTokenDialog = false
                        }) {
                            Text("Clear", color = MaterialTheme.colorScheme.error)
                        }
                    }
                    TextButton(onClick = { showTokenDialog = false }) { Text("Cancel") }
                }
            }
        )
    }
}
