package com.vanguard.launcher.ui.drawer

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
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.vanguard.launcher.data.model.CustomDrawerTab
import com.vanguard.launcher.data.model.InstalledApp

@Composable
fun CustomTabEditorDialog(
    initialTab: CustomDrawerTab?,
    allApps: List<InstalledApp>,
    onDismiss: () -> Unit,
    onSave: (CustomDrawerTab) -> Unit,
    onDelete: ((String) -> Unit)? = null
) {
    var name by remember(initialTab) { mutableStateOf(initialTab?.name ?: "") }
    var selected by remember(initialTab) {
        mutableStateOf(initialTab?.componentKeys?.toSet() ?: emptySet())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialTab == null) "New Drawer Tab" else "Edit Drawer Tab") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Tab name") },
                    placeholder = { Text("e.g. Games, Finance, Social") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Apps in this tab (${selected.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                    items(allApps, key = { it.componentKey }) { app ->
                        val checked = selected.contains(app.componentKey)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selected = if (checked) selected - app.componentKey else selected + app.componentKey
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    selected = if (it) selected + app.componentKey else selected - app.componentKey
                                }
                            )
                            Text(
                                text = app.label,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(start = 6.dp)
                            )
                        }
                    }
                }
                if (initialTab != null && onDelete != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    TextButton(onClick = {
                        onDelete(initialTab.id)
                        onDismiss()
                    }) {
                        Text("Delete tab", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = {
                    val tab = (initialTab ?: CustomDrawerTab(name = name.trim())).copy(
                        name = name.trim(),
                        componentKeys = selected.toList()
                    )
                    onSave(tab)
                    onDismiss()
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
