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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.rounded.Bookmarks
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

@Composable
internal fun DiscoverHeader(
    wishlistCount: Int,
    showComics: Boolean?,
    searchQuery: String,
    isSearching: Boolean,
    onSelectMedium: (comics: Boolean) -> Unit,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onOpenNextReads: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.background)
            .statusBarsPadding()
            .padding(bottom = 12.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(start = 18.dp, end = 10.dp),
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
        }

        MediumSwitch(
            showComics = showComics,
            onSelect = onSelectMedium,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
        )

        DiscoverSearchBar(
            query = searchQuery,
            onQueryChange = onQueryChange,
            placeholder = if (showComics == true) "Search manga and webtoons…" else "Search books…",
            isLoading = isSearching,
            onSearch = onSearch,
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .height(50.dp),
        )
    }
}

@Composable
internal fun CatalogSectionHeader(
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
            text = "CATALOG RESULTS ($resultCount)",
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
    findLabel: String,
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
            text = "No matching titles found",
            color = colors.onSurface,
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = "Try another title, or search the web for it.",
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
                text = findLabel,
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
