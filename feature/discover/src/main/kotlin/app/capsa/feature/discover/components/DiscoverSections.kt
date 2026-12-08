package app.capsa.feature.discover.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.model.CatalogSearchItem
import app.capsa.core.model.Work
import app.capsa.feature.discover.SourceStripCard

@Composable
internal fun DiscoverStickyHeader(
    wishlistCount: Int,
    searchQuery: String,
    isSearching: Boolean,
    onQueryChange: (String) -> Unit,
    onOpenNextReads: () -> Unit,
    onOpenSources: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.background)
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Discover",
                color = colors.onBackground,
                style = MaterialTheme.typography.displayLarge,
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.surfaceHigh)
                        .border(1.dp, colors.border, CircleShape)
                        .clickable(onClick = onOpenNextReads)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bookmarks,
                        contentDescription = "Next Reads",
                        tint = colors.onSurface,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = "$wishlistCount",
                        color = colors.onSurface,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }

                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.accent)
                        .clickable(onClick = onOpenSources)
                        .padding(horizontal = 13.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = colors.onAccent,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "Add Source",
                        color = colors.onAccent,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }

        DiscoverSearchBar(
            query = searchQuery,
            onQueryChange = onQueryChange,
            placeholder = "Search Open Library, AniList, or sources…",
            isLoading = isSearching,
        )
    }
}

@Composable
internal fun YourSourcesSection(
    sources: List<SourceStripCard>,
    onOpenSources: () -> Unit,
    onOpenSmartBrowser: (String?) -> Unit,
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
                text = "YOUR SOURCES",
                color = colors.muted,
                style = MaterialTheme.typography.labelMedium,
            )
            Text(
                text = "Manage",
                color = colors.accent,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onOpenSources)
                    .padding(horizontal = 4.dp, vertical = 2.dp),
            )
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(sources, key = { it.id }) { source ->
                SourceStripCardItem(
                    source = source,
                    onClick = {
                        if (source.opensSources) {
                            onOpenSources()
                        } else {
                            onOpenSmartBrowser(source.browserUrl)
                        }
                    },
                )
            }
        }
    }
}

@Composable
internal fun CatalogSectionHeader(
    isSearchActive: Boolean,
    resultCount: Int,
    statusNote: String?,
    onOpenNextReads: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (isSearchActive) {
                    "CATALOG RESULTS ($resultCount)"
                } else {
                    "FROM YOUR SOURCES & CATALOG"
                },
                color = colors.muted,
                style = MaterialTheme.typography.labelMedium,
            )
            Text(
                text = "Next Reads →",
                color = colors.accent,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onOpenNextReads)
                    .padding(horizontal = 4.dp, vertical = 2.dp),
            )
        }
        if (statusNote != null) {
            Text(
                text = statusNote,
                color = colors.sanitized,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

@Composable
internal fun EmptyCatalogCard(
    isSearchActive: Boolean,
    onSearchInBrowser: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surface)
            .border(1.dp, colors.border, RoundedCornerShape(16.dp))
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = if (isSearchActive) "No matching titles found" else "Search Open Library & AniList",
            color = colors.onSurface,
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = if (isSearchActive) {
                "Try another title or search directly in the Hardened Smart Browser."
            } else {
                "Type any book, manga, or webtoon above to search open metadata catalogs, " +
                    "or open your configured sources."
            },
            color = colors.muted,
            style = MaterialTheme.typography.bodySmall,
        )
        Box(
            modifier = Modifier
                .padding(top = 4.dp)
                .clip(CircleShape)
                .background(colors.accent)
                .clickable(onClick = onSearchInBrowser)
                .padding(horizontal = 16.dp, vertical = 9.dp),
        ) {
            Text(
                text = if (isSearchActive) "Search in Smart Browser" else "Open Smart Browser",
                color = colors.onAccent,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
internal fun CatalogGridRow(
    rowItems: List<CatalogSearchItem>,
    findExistingWork: (CatalogSearchItem) -> Work?,
    onSelectCatalogItem: (CatalogSearchItem) -> Unit,
    onOpenWork: (String) -> Unit,
    onAddToWishlist: (CatalogSearchItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        rowItems.forEach { item ->
            val existingWork = findExistingWork(item)
            CatalogGridCard(
                item = item,
                isSaved = existingWork != null,
                onCardClick = { onSelectCatalogItem(item) },
                onToggleWishlist = {
                    if (existingWork != null) {
                        onOpenWork(existingWork.id)
                    } else {
                        onAddToWishlist(item)
                    }
                },
                modifier = Modifier.weight(1f),
            )
        }
        repeat(3 - rowItems.size) {
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}
