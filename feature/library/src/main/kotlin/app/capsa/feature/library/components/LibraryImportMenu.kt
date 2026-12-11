package app.capsa.feature.library.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.capsa.core.designsystem.LocalCapsaColors

@Composable
internal fun LibraryImportMenuButton(
    expanded: Boolean,
    onExpandChange: (Boolean) -> Unit,
    onImportSingleFile: () -> Unit,
    onWatchSafFolder: () -> Unit,
    onCreateCollection: () -> Unit,
    onOpenSecurityGate: () -> Unit,
    modifier: Modifier = Modifier,
    inCollection: Boolean = false,
    onAddBooksToCollection: () -> Unit = {},
    onEditCollection: () -> Unit = {},
    onDeleteCollection: () -> Unit = {},
) {
    val colors = LocalCapsaColors.current
    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .padding(start = 4.dp, end = 6.dp)
                .size(36.dp)
                .clip(CircleShape)
                .background(colors.accent)
                .clickable { onExpandChange(true) },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = "Import books or watch folder",
                tint = colors.onAccent,
                modifier = Modifier.size(20.dp),
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { onExpandChange(false) },
            containerColor = colors.surface,
        ) {
            if (inCollection) {
                CollectionMenuItems(
                    onAddBooks = onAddBooksToCollection,
                    onCreateSubCollection = onCreateCollection,
                    onEdit = onEditCollection,
                    onDelete = onDeleteCollection,
                )
                HorizontalDivider(color = colors.border)
            }
            DropdownMenuItem(
                text = {
                    Column {
                        Text(
                            text = "Import File",
                            color = colors.onSurface,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                            ),
                        )
                        Text(
                            text = "EPUB, CBZ, or PDF via Security Gate",
                            color = colors.muted,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.UploadFile,
                        contentDescription = null,
                        tint = colors.accent,
                    )
                },
                onClick = onImportSingleFile,
            )
            DropdownMenuItem(
                text = {
                    Column {
                        Text(
                            text = "Watch Local Folder",
                            color = colors.onSurface,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                            ),
                        )
                        Text(
                            text = "Import all supported files via SAF",
                            color = colors.muted,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.CreateNewFolder,
                        contentDescription = null,
                        tint = colors.accent,
                    )
                },
                onClick = onWatchSafFolder,
            )
            if (!inCollection) {
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(
                                text = "New Collection",
                                color = colors.onSurface,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                ),
                            )
                            Text(
                                text = "Group sagas, genres & nested collections",
                                color = colors.muted,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.CollectionsBookmark,
                            contentDescription = null,
                            tint = colors.accent,
                        )
                    },
                    onClick = onCreateCollection,
                )
            }
            HorizontalDivider(color = colors.border)
            DropdownMenuItem(
                text = {
                    Text(
                        text = "Pre-Import Security Gate",
                        color = colors.onSurface,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = colors.verified,
                    )
                },
                onClick = onOpenSecurityGate,
            )
        }
    }
}

@Composable
private fun CollectionMenuItems(
    onAddBooks: () -> Unit,
    onCreateSubCollection: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    CollectionMenuItem(Icons.Rounded.LibraryAdd, "Add Books", colors.accent, colors.onSurface, onAddBooks)
    CollectionMenuItem(
        Icons.Rounded.CreateNewFolder,
        "New Sub-collection",
        colors.accent,
        colors.onSurface,
        onCreateSubCollection,
    )
    CollectionMenuItem(Icons.Rounded.Edit, "Edit Collection", colors.muted, colors.onSurface, onEdit)
    CollectionMenuItem(Icons.Rounded.DeleteOutline, "Delete Collection", colors.blocked, colors.blocked, onDelete)
}

@Composable
private fun CollectionMenuItem(
    icon: ImageVector,
    label: String,
    iconTint: Color,
    textColor: Color,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = {
            Text(
                text = label,
                color = textColor,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            )
        },
        leadingIcon = { Icon(imageVector = icon, contentDescription = null, tint = iconTint) },
        onClick = onClick,
    )
}
