package com.localvault.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.dp
import com.localvault.app.data.local.db.SavedCollectionEntity
import com.localvault.app.ui.theme.VaultBorder
import com.localvault.app.ui.theme.VaultPrimary
import com.localvault.app.ui.theme.VaultSurface
import com.localvault.app.ui.theme.VaultTextSecondary

@Composable
fun CollectionPickerDialog(
    collections: List<SavedCollectionEntity>,
    initialSelectedIds: Set<Long>,
    onCreateCollection: (name: String, onCreated: (Long?) -> Unit) -> Unit,
    onSave: (Set<Long>) -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedIds by remember(initialSelectedIds) { mutableStateOf(initialSelectedIds) }
    var newName by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(initialSelectedIds) {
        selectedIds = initialSelectedIds
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = VaultSurface,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.CollectionsBookmark, contentDescription = null, tint = VaultPrimary)
                Text("Add to Collection", style = MaterialTheme.typography.titleMedium)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = {
                            newName = it
                            errorMessage = null
                        },
                        placeholder = { Text("New collection name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        enabled = newName.isNotBlank(),
                        onClick = {
                            val trimmed = newName.trim()
                            onCreateCollection(trimmed) { createdId ->
                                if (createdId != null) {
                                    selectedIds = selectedIds + createdId
                                    newName = ""
                                    errorMessage = null
                                } else {
                                    errorMessage = "Collection already exists."
                                }
                            }
                        },
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Create collection", modifier = Modifier.size(18.dp))
                    }
                }
                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                HorizontalDivider(color = VaultBorder)

                if (collections.isEmpty()) {
                    Text(
                        text = "No collections yet. Create one above to organize saved posts like Instagram folders.",
                        style = MaterialTheme.typography.bodySmall,
                        color = VaultTextSecondary,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                } else {
                    collections.forEach { collection ->
                        val checked = collection.id in selectedIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    selectedIds = if (checked) selectedIds - collection.id else selectedIds + collection.id
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    selectedIds = if (checked) selectedIds - collection.id else selectedIds + collection.id
                                },
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = collection.name,
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
            }
        },
        confirmButton = {
            Button(onClick = { onSave(selectedIds) }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
