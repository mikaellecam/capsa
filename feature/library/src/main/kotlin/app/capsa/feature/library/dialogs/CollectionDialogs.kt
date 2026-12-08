package app.capsa.feature.library.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.SubdirectoryArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.model.ReadingCollection
import app.capsa.core.model.Work
import app.capsa.feature.library.FlattenedCollectionOption

@Composable
internal fun CreateOrEditCollectionDialog(
    editingCollection: ReadingCollection?,
    initialParentId: String?,
    parentOptions: List<FlattenedCollectionOption>,
    onSave: (name: String, description: String?, parentId: String?) -> Unit,
    onDismiss: () -> Unit,
    subtitle: String? = null,
) {
    val colors = LocalCapsaColors.current
    var name by remember(editingCollection?.id) { mutableStateOf(editingCollection?.name.orEmpty()) }
    var description by remember(editingCollection?.id) {
        mutableStateOf(editingCollection?.description.orEmpty())
    }
    var selectedParentId by remember(editingCollection?.id, initialParentId) {
        mutableStateOf(editingCollection?.parentCollectionId ?: initialParentId)
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = colors.accent,
        unfocusedBorderColor = colors.border,
        focusedTextColor = colors.onSurface,
        unfocusedTextColor = colors.onSurface,
        cursorColor = colors.accent,
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (editingCollection == null) "New Collection" else "Edit Collection",
                    color = colors.onSurface,
                    style = MaterialTheme.typography.titleLarge,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        color = colors.accent,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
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
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    placeholder = { Text("e.g. Sci-Fi, Red Rising, Dune…", color = colors.muted) },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    placeholder = { Text("Optional description…", color = colors.muted) },
                    minLines = 1,
                    maxLines = 2,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )

                Text(
                    text = "PARENT COLLECTION",
                    color = colors.muted,
                    style = MaterialTheme.typography.labelSmall,
                )

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 190.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    item(key = "parent_none") {
                        ParentOptionRow(
                            label = "Top-level (None)",
                            depth = 0,
                            selected = selectedParentId == null,
                            onClick = { selectedParentId = null },
                        )
                    }
                    items(parentOptions, key = { it.collection.id }) { option ->
                        ParentOptionRow(
                            label = option.collection.name,
                            depth = option.depth + 1,
                            selected = selectedParentId == option.collection.id,
                            onClick = { selectedParentId = option.collection.id },
                        )
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = colors.muted)
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.trim().isNotEmpty(),
                onClick = {
                    onSave(
                        name.trim(),
                        description.trim().takeIf { it.isNotEmpty() },
                        selectedParentId,
                    )
                },
            ) {
                Text("Save", color = colors.accent, fontWeight = FontWeight.SemiBold)
            }
        },
    )
}

@Composable
private fun ParentOptionRow(
    label: String,
    depth: Int,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    val shape = RoundedCornerShape(10.dp)
    val startPad = (depth.coerceAtMost(4) * 14).dp
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = startPad)
            .clip(shape)
            .background(if (selected) colors.surfaceHighest else colors.surfaceLow)
            .border(
                width = 0.75.dp,
                color = if (selected) colors.accent else colors.border,
                shape = shape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = if (depth > 0) Icons.Rounded.SubdirectoryArrowRight else Icons.Rounded.Folder,
            contentDescription = null,
            tint = if (selected) colors.accent else colors.muted,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = label,
            color = if (selected) colors.onSurface else colors.muted,
            style = MaterialTheme.typography.bodySmall.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = "Selected",
                tint = colors.accent,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
internal fun ManageWorkCollectionsDialog(
    workTitle: String,
    flattenedCollections: List<FlattenedCollectionOption>,
    memberCollectionIds: Set<String>,
    onToggleMembership: (collectionId: String, isMember: Boolean) -> Unit,
    onCreateNewCollection: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Collections",
                    color = colors.onSurface,
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    text = workTitle,
                    color = colors.muted,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        text = {
            if (flattenedCollections.isEmpty()) {
                Text(
                    text = "No collections yet. Create a collection like \"Sci-Fi\" or " +
                        "\"Red Rising\" to group your books.",
                    color = colors.muted,
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(flattenedCollections, key = { it.collection.id }) { option ->
                        val isMember = option.collection.id in memberCollectionIds
                        val startPad = (option.depth.coerceAtMost(4) * 14).dp
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = startPad)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isMember) colors.surfaceHigh else colors.surfaceLow)
                                .border(
                                    width = 0.75.dp,
                                    color = if (isMember) colors.accent.copy(alpha = 0.5f) else colors.border,
                                    shape = RoundedCornerShape(10.dp),
                                )
                                .clickable { onToggleMembership(option.collection.id, !isMember) }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = isMember,
                                onCheckedChange = { checked ->
                                    onToggleMembership(option.collection.id, checked)
                                },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = colors.accent,
                                    checkmarkColor = colors.onAccent,
                                    uncheckedColor = colors.muted,
                                ),
                            )
                            Text(
                                text = option.collection.name,
                                color = colors.onSurface,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = if (isMember) FontWeight.SemiBold else FontWeight.Normal,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onCreateNewCollection) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(16.dp),
                    )
                    Text("New Collection", color = colors.accent)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done", color = colors.onSurface, fontWeight = FontWeight.SemiBold)
            }
        },
    )
}

@Composable
internal fun AddWorksToCollectionDialog(
    collectionName: String,
    allLibraryWorks: List<Work>,
    memberWorkIds: Set<String>,
    onToggleWork: (workId: String, include: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Add Books",
                    color = colors.onSurface,
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    text = collectionName,
                    color = colors.muted,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        text = {
            if (allLibraryWorks.isEmpty()) {
                Text(
                    text = "Import books into your Library first to add them to this collection.",
                    color = colors.muted,
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(allLibraryWorks, key = { it.id }) { work ->
                        val isMember = work.id in memberWorkIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isMember) colors.surfaceHigh else colors.surfaceLow)
                                .border(
                                    width = 0.75.dp,
                                    color = if (isMember) colors.accent.copy(alpha = 0.5f) else colors.border,
                                    shape = RoundedCornerShape(10.dp),
                                )
                                .clickable { onToggleWork(work.id, !isMember) }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = isMember,
                                onCheckedChange = { checked -> onToggleWork(work.id, checked) },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = colors.accent,
                                    checkmarkColor = colors.onAccent,
                                    uncheckedColor = colors.muted,
                                ),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = work.title,
                                    color = colors.onSurface,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                work.authors.firstOrNull()?.let { author ->
                                    Text(
                                        text = author,
                                        color = colors.muted,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done", color = colors.accent, fontWeight = FontWeight.SemiBold)
            }
        },
    )
}
