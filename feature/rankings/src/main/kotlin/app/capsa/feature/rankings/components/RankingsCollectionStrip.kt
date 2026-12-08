package app.capsa.feature.rankings.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Leaderboard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.model.CollectionKind
import app.capsa.core.model.ReadingCollection
import java.util.Locale

@Composable
internal fun CustomListsSection(
    collections: List<ReadingCollection>,
    onSelectCollection: (ReadingCollection) -> Unit,
    onNewList: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Custom Lists",
                color = colors.onBackground,
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = "${collections.size} lists",
                color = colors.muted,
                style = MaterialTheme.typography.labelSmall,
            )
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(items = collections, key = { it.id }) { collection ->
                CustomCollectionChipCard(
                    collection = collection,
                    onClick = { onSelectCollection(collection) },
                )
            }
            item(key = "add_collection_card") {
                NewCollectionPlaceholderCard(onClick = onNewList)
            }
        }
    }
}

@Composable
private fun CustomCollectionChipCard(
    collection: ReadingCollection,
    onClick: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    val kindIcon = when (collection.kind) {
        CollectionKind.TIER_LIST -> Icons.Rounded.GridView
        CollectionKind.RANKED_LIST -> Icons.Rounded.Leaderboard
        CollectionKind.SHELF -> Icons.Rounded.Layers
    }
    val kindLabel = when (collection.kind) {
        CollectionKind.TIER_LIST -> "Tier List"
        CollectionKind.RANKED_LIST -> "Ranked"
        CollectionKind.SHELF -> "Shelf"
    }

    Column(
        modifier = Modifier
            .width(176.dp)
            .height(92.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surface)
            .border(1.dp, colors.border, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = kindIcon,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = kindLabel.uppercase(Locale.ROOT),
                color = colors.muted,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = collection.name,
                color = colors.onSurface,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = collection.description ?: "Custom reading list",
                color = colors.muted,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun NewCollectionPlaceholderCard(
    onClick: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    Box(
        modifier = Modifier
            .width(148.dp)
            .height(92.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surfaceLow)
            .border(1.dp, colors.borderStrong, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = "Create list",
                tint = colors.accent,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = "New Custom List",
                color = colors.onSurface,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}
