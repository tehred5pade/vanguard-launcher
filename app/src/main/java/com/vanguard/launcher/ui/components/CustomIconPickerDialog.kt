package com.vanguard.launcher.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.vanguard.launcher.data.model.CustomIconOverride
import com.vanguard.launcher.data.model.InstalledApp
import com.vanguard.launcher.domain.apps.IconCache
import com.vanguard.launcher.domain.apps.IconPackManager
import kotlinx.coroutines.launch

@Composable
fun CustomIconPickerDialog(
    app: InstalledApp,
    iconPackManager: IconPackManager,
    iconCache: IconCache,
    hasExistingOverride: Boolean,
    onDismiss: () -> Unit,
    onSelectOverride: (CustomIconOverride) -> Unit,
    onResetOverride: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val installedPacks = remember { iconPackManager.getInstalledIconPacks() }
    var selectedPackPkg by remember { mutableStateOf<String?>(null) }
    var drawables by remember { mutableStateOf<List<String>>(emptyList()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val res = iconCache.importCustomIconImage(uri)
                res.onSuccess { fileName ->
                    onSelectOverride(
                        CustomIconOverride(
                            componentKey = app.componentKey,
                            customImageFileName = fileName
                        )
                    )
                    onDismiss()
                }.onFailure { err ->
                    errorMsg = err.message ?: "Failed to import image"
                }
            }
        }
    }

    LaunchedEffect(selectedPackPkg) {
        val pkg = selectedPackPkg
        drawables = if (pkg != null) iconPackManager.listSampleDrawables(pkg, limit = 100) else emptyList()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Customize icon: ${app.label}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (errorMsg != null) {
                    Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }

                TextButton(
                    onClick = { imagePicker.launch(arrayOf("image/*")) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Pick custom image from storage")
                }

                if (hasExistingOverride) {
                    TextButton(
                        onClick = {
                            onResetOverride()
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Reset this app's icon to default", color = MaterialTheme.colorScheme.error)
                    }
                }

                if (installedPacks.isNotEmpty()) {
                    HorizontalDivider()
                    if (selectedPackPkg == null) {
                        Text("Or choose from an installed icon pack:", style = MaterialTheme.typography.labelLarge)
                        LazyColumn(modifier = Modifier.heightIn(max = 220.dp)) {
                            items(installedPacks, key = { it.packageName }) { pack ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { selectedPackPkg = pack.packageName }
                                        .padding(vertical = 10.dp)
                                ) {
                                    Text(pack.label, style = MaterialTheme.typography.bodyLarge)
                                }
                            }
                        }
                    } else {
                        TextButton(onClick = { selectedPackPkg = null }) {
                            Text("← Back to icon packs")
                        }
                        LazyColumn(modifier = Modifier.heightIn(max = 220.dp)) {
                            items(drawables, key = { it }) { drawableName ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            onSelectOverride(
                                                CustomIconOverride(
                                                    componentKey = app.componentKey,
                                                    iconPackPackage = selectedPackPkg,
                                                    drawableName = drawableName
                                                )
                                            )
                                            iconCache.clear()
                                            onDismiss()
                                        }
                                        .padding(vertical = 8.dp)
                                ) {
                                    Text(drawableName, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Tip: Install any standard Android icon pack to browse pack icons here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
