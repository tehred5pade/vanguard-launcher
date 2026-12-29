package com.vanguard.launcher.ui.settings

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import com.vanguard.launcher.data.backup.BackupManager
import com.vanguard.launcher.data.backup.RestoreResult
import com.vanguard.launcher.data.model.LauncherSettings
import com.vanguard.launcher.data.model.WorkspaceState
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BackupRestoreScreen(
    settings: LauncherSettings,
    workspace: WorkspaceState,
    onApplyRestore: suspend (LauncherSettings, WorkspaceState) -> Unit,
    onResetDefaults: suspend () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var showResetConfirm by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val res = BackupManager.exportToUri(context, uri, settings, workspace)
                res.onSuccess {
                    statusMessage = "Backup exported with SHA-256 integrity seal. (GitHub tokens are never exported.)"
                    Toast.makeText(context, "Backup saved", Toast.LENGTH_SHORT).show()
                }.onFailure { err ->
                    statusMessage = "Export failed: ${err.message}"
                }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                when (val result = BackupManager.importFromUri(context, uri)) {
                    is RestoreResult.Success -> {
                        onApplyRestore(result.data.settings, result.data.workspace)
                        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                            .format(Date(result.exportedAtEpochMs))
                        statusMessage = "Verified & restored backup from $stamp."
                        Toast.makeText(context, "Backup restored", Toast.LENGTH_SHORT).show()
                    }
                    is RestoreResult.Failure -> {
                        statusMessage = "Restore rejected: ${result.reason}"
                    }
                }
            }
        }
    }

    SettingsScaffold(title = "Backup & restore", onBack = onBack) {
        item { SettingsSectionHeader("Local Backup") }
        item {
            SettingsCardGroup {
                SettingsClickRow(
                    title = "Create backup",
                    subtitle = "Save all settings, home layout, folders, hidden apps, custom tabs, and gestures to a verified file",
                    showChevron = true,
                    onClick = {
                        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
                        exportLauncher.launch("vanguard-backup-$stamp.json")
                    }
                )
                SettingsDivider()
                SettingsClickRow(
                    title = "Restore backup",
                    subtitle = "Verify SHA-256 integrity and restore a previous Vanguard backup",
                    showChevron = true,
                    onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) }
                )
            }
        }

        if (statusMessage != null) {
            item {
                SettingsCardGroup {
                    Text(
                        text = statusMessage!!,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
        }

        item { SettingsSectionHeader("Danger zone") }
        item {
            SettingsCardGroup {
                SettingsClickRow(
                    title = "Reset all settings to defaults",
                    subtitle = "Restores default grid, theme, drawer, folder, and gesture preferences",
                    titleColor = MaterialTheme.colorScheme.error,
                    onClick = { showResetConfirm = true }
                )
            }
        }
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("Reset all settings?") },
            text = { Text("All Vanguard settings will return to factory defaults. Your installed apps are unaffected.") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        onResetDefaults()
                        statusMessage = "Settings reset to defaults."
                    }
                    showResetConfirm = false
                }) {
                    Text("Reset", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text("Cancel") }
            }
        )
    }
}
