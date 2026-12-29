package com.vanguard.launcher.ui.settings

import android.content.Intent
import android.net.Uri
import android.widget.Toast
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import kotlinx.coroutines.launch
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
    var result by remember { mutableStateOf<UpdateCheckResult?>(null) }
    var showTokenDialog by remember { mutableStateOf(false) }
    var hasToken by remember { mutableStateOf(tokenStore.hasGitHubToken()) }

    val lastCheckedLabel = remember(settings.lastUpdateCheckEpochMs) {
        if (settings.lastUpdateCheckEpochMs <= 0L) "Never checked"
        else "Last checked ${SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(settings.lastUpdateCheckEpochMs))}"
    }

    fun runManualCheck() {
        scope.launch {
            checking = true
            val res = GitHubUpdateChecker.checkForUpdate(context, tokenStore)
            result = res
            onUpdate { it.copy(lastUpdateCheckEpochMs = System.currentTimeMillis()) }
            checking = false
        }
    }

    SettingsScaffold(title = "Updates & About", onBack = onBack) {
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
                    onClick = { if (!checking) runManualCheck() }
                )
                SettingsDivider()
                SettingsClickRow(
                    title = "Private repository token",
                    subtitle = if (hasToken) {
                        "Encrypted in Android Keystore · Used for private release checks"
                    } else {
                        "Optional · Needed only while repository is private"
                    },
                    showChevron = true,
                    onClick = { showTokenDialog = true }
                )
            }
        }

        if (checking || downloading) {
            item {
                SettingsCardGroup {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator()
                        Text(
                            text = if (downloading) "Downloading & verifying update APK..." else "Querying GitHub Releases...",
                            style = MaterialTheme.typography.bodyMedium
                        )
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
                                        text = "Because this repository is private, add a read-only GitHub token above (encrypted in Android Keystore) or make the repo public.",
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
                                            onClick = {
                                                scope.launch {
                                                    downloading = true
                                                    val dl = GitHubUpdateChecker.downloadAndInstallApk(context, r.info, tokenStore)
                                                    downloading = false
                                                    dl.onFailure { err ->
                                                        Toast.makeText(context, err.message ?: "Download failed", Toast.LENGTH_LONG).show()
                                                    }
                                                }
                                            }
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

        item { SettingsSectionHeader("About Vanguard Launcher") }
        item {
            SettingsCardGroup {
                SettingsClickRow(
                    title = "Version",
                    subtitle = "${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})",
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
                        text = "Optional fine-grained read-only token (Contents: Read) for checking releases while your repo is private. Encrypted with Android Keystore AES-256-GCM and never included in backups.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = tokenDraft,
                        onValueChange = { tokenDraft = it },
                        label = { Text("github_pat_...") },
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
                }) { Text("Save") }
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
