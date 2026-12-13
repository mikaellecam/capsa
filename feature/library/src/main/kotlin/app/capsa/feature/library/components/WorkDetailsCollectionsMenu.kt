package app.capsa.feature.library.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.capsa.core.designsystem.LocalCapsaColors

@Composable
internal fun WorkDetailsCollectionsMenuButton(
    collectionPaths: List<String>,
    enabled: Boolean,
    onManageCollections: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    var expanded by remember { mutableStateOf(false) }
    val hasCollections = collectionPaths.isNotEmpty()

    Box(modifier = modifier) {
        IconButton(
            onClick = { expanded = true },
            enabled = enabled,
        ) {
            Icon(
                imageVector = Icons.Rounded.CollectionsBookmark,
                contentDescription = if (hasCollections) {
                    "Collections (${collectionPaths.size})"
                } else {
                    "Add to collections"
                },
                tint = if (hasCollections) colors.accent else colors.onSurface,
            )
        }

        PopMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.widthIn(min = 240.dp, max = 300.dp),
        ) {
            if (collectionPaths.isEmpty()) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "No collections",
                        color = colors.onSurface,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                    Text(
                        text = "Group this work into a saga or genre collection.",
                        color = colors.muted,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            } else {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "COLLECTIONS",
                        color = colors.muted,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                    collectionPaths.forEach { path ->
                        Text(
                            text = path,
                            color = colors.onSurface,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.Medium,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            HorizontalDivider(color = colors.border)

            DropdownMenuItem(
                text = {
                    Text(
                        text = if (hasCollections) "Manage Collections" else "Add to Collection",
                        color = colors.onSurface,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.CollectionsBookmark,
                        contentDescription = null,
                        tint = colors.accent,
                    )
                },
                onClick = {
                    expanded = false
                    onManageCollections()
                },
            )
        }
    }
}
