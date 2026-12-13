package app.capsa.feature.discover.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.model.CatalogSearchItem
import app.capsa.core.model.Work
import app.capsa.feature.discover.SourceStripCard

@Composable
internal fun DiscoverStickyHeader(
    wishlistCount: Int,
    searchExpanded: Boolean,
    searchQuery: String,
    isSearching: Boolean,
    onToggleSearch: () -> Unit,
    onQueryChange: (String) -> Unit,
    onOpenNextReads: () -> Unit,
    onOpenSources: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.background)
            .statusBarsPadding()
            .height(56.dp)
            .padding(start = 18.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterEnd,
        ) {
            androidx.compose.animation.AnimatedVisibility(
                visible = !searchExpanded,
                enter = fadeIn(animationSpec = tween(durationMillis = 180, delayMillis = 70)),
                exit = fadeOut(animationSpec = tween(durationMillis = 110)),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Discover",
                        color = colors.onBackground,
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.8).sp,
                        ),
                    )
                    IconButton(
                        onClick = onToggleSearch,
                        modifier = Modifier.size(38.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Search catalog",
                            tint = colors.onSurface,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = searchExpanded,
                enter = expandHorizontally(
                    expandFrom = Alignment.End,
                    animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                ) + fadeIn(animationSpec = tween(durationMillis = 180)),
                exit = shrinkHorizontally(
                    shrinkTowards = Alignment.End,
                    animationSpec = tween(durationMillis = 230, easing = FastOutSlowInEasing),
                ) + fadeOut(animationSpec = tween(durationMillis = 190, delayMillis = 40)),
            ) {
                DiscoverSearchBar(
                    query = searchQuery,
                    onQueryChange = onQueryChange,
                    placeholder = "Search catalog or sources…",
                    isLoading = isSearching,
                    autoFocus = true,
                    onClose = onToggleSearch,
                    modifier = Modifier.padding(end = 4.dp),
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box {
                IconButton(
                    onClick = onOpenNextReads,
                    modifier = Modifier.size(38.dp),
                ) {
                    Icon(
                        imageVector = if (wishlistCount > 0) {
                            Icons.Rounded.Bookmarks
                        } else {
                            Icons.Outlined.Bookmarks
                        },
                        contentDescription = "Next Reads",
                        tint = colors.onSurface,
                        modifier = Modifier.size(21.dp),
                    )
                }
                if (wishlistCount > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 4.dp, end = 3.dp)
                            .clip(CircleShape)
                            .background(colors.accent)
                            .padding(horizontal = 4.5.dp, vertical = 1.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = wishlistCount.coerceAtMost(99).toString(),
                            color = colors.onAccent,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.sp,
                                lineHeight = 11.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .padding(start = 2.dp, end = 6.dp)
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(colors.accent)
                    .clickable(onClick = onOpenSources),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Add Source",
                    tint = colors.onAccent,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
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
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp),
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
