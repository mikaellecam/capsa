package app.capsa.feature.library.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.capsa.core.designsystem.CapsaCoverArtwork
import app.capsa.core.designsystem.CoverSlot
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.designsystem.LocalCoverTransitionHolder
import app.capsa.core.designsystem.coverSharedElement
import app.capsa.core.model.ReadingCollection
import app.capsa.core.model.Work
import kotlin.math.roundToInt

@Composable
internal fun LibraryStickyHeader(
    searchExpanded: Boolean,
    searchQuery: String,
    wishlistCount: Int,
    importMenuExpanded: Boolean,
    onToggleSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onOpenNextReads: () -> Unit,
    onImportMenuExpandChange: (Boolean) -> Unit,
    onImportSingleFile: () -> Unit,
    onWatchSafFolder: () -> Unit,
    onCreateCollection: () -> Unit,
    onOpenSecurityGate: () -> Unit,
    modifier: Modifier = Modifier,
    activeCollection: ReadingCollection? = null,
    onNavigateUp: () -> Unit = {},
    onAddBooksToCollection: () -> Unit = {},
    onEditCollection: () -> Unit = {},
    onDeleteCollection: () -> Unit = {},
) {
    val colors = LocalCapsaColors.current
    val inCollection = activeCollection != null

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.background)
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = if (inCollection) 6.dp else 18.dp, end = 10.dp, top = 8.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            if (activeCollection != null) {
                CollectionTitleBlock(
                    collection = activeCollection,
                    onNavigateUp = onNavigateUp,
                    onEdit = onEditCollection,
                    onDelete = onDeleteCollection,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Text(
                    text = "Capsa",
                    color = colors.onBackground,
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.8).sp,
                    ),
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (!inCollection) {
                    IconButton(onClick = onToggleSearch) {
                        Icon(
                            imageVector = if (searchExpanded) Icons.Rounded.Close else Icons.Rounded.Search,
                            contentDescription = if (searchExpanded) "Close search" else "Search library",
                            tint = if (searchExpanded) colors.accent else colors.onSurface,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }

                WishlistBadgeButton(
                    wishlistCount = wishlistCount,
                    onClick = onOpenNextReads,
                )

                LibraryImportMenuButton(
                    expanded = importMenuExpanded,
                    onExpandChange = onImportMenuExpandChange,
                    onImportSingleFile = onImportSingleFile,
                    onWatchSafFolder = onWatchSafFolder,
                    onCreateCollection = onCreateCollection,
                    onOpenSecurityGate = onOpenSecurityGate,
                    inCollection = inCollection,
                    onAddBooksToCollection = onAddBooksToCollection,
                )
            }
        }

        AnimatedVisibility(
            visible = searchExpanded && !inCollection,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            LibrarySearchBar(
                searchQuery = searchQuery,
                onSearchQueryChange = onSearchQueryChange,
            )
        }

        HorizontalDivider(
            thickness = 0.75.dp,
            color = colors.border.copy(alpha = 0.7f),
        )
    }
}

@Composable
private fun CollectionTitleBlock(
    collection: ReadingCollection,
    onNavigateUp: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onNavigateUp) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back",
                tint = colors.onBackground,
                modifier = Modifier.size(24.dp),
            )
        }
        Column(modifier = Modifier.weight(1f, fill = false)) {
            Text(
                text = collection.name,
                color = colors.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.4).sp,
                ),
            )
            collection.description?.takeIf { it.isNotBlank() }?.let { description ->
                Text(
                    text = description,
                    color = colors.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        CollectionOptionsButton(onEdit = onEdit, onDelete = onDelete)
    }
}

@Composable
private fun CollectionOptionsButton(
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        IconButton(onClick = { expanded = true }, modifier = Modifier.size(32.dp)) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = "Collection options",
                tint = colors.muted,
                modifier = Modifier.size(18.dp),
            )
        }
        PopMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            alignEnd = false,
        ) {
            DropdownMenuItem(
                text = { Text(text = "Edit collection", color = colors.onSurface) },
                leadingIcon = {
                    Icon(Icons.Rounded.Edit, contentDescription = null, tint = colors.muted)
                },
                onClick = {
                    expanded = false
                    onEdit()
                },
            )
            DropdownMenuItem(
                text = { Text(text = "Delete collection", color = colors.blocked) },
                leadingIcon = {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = colors.blocked)
                },
                onClick = {
                    expanded = false
                    onDelete()
                },
            )
        }
    }
}

@Composable
private fun WishlistBadgeButton(
    wishlistCount: Int,
    onClick: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    Box {
        IconButton(onClick = onClick) {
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
                    .padding(top = 8.dp, end = 7.dp)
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

@Composable
private fun LibrarySearchBar(
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
) {
    val colors = LocalCapsaColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceHigh)
            .border(1.dp, colors.border, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = null,
            tint = colors.muted,
            modifier = Modifier.size(18.dp),
        )
        Box(modifier = Modifier.weight(1f)) {
            if (searchQuery.isEmpty()) {
                Text(
                    text = "Filter titles, authors, or tags…",
                    color = colors.muted,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            BasicTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = colors.onSurface,
                ),
                cursorBrush = SolidColor(colors.accent),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (searchQuery.isNotEmpty()) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Clear search",
                tint = colors.muted,
                modifier = Modifier
                    .size(18.dp)
                    .clickable { onSearchQueryChange("") },
            )
        }
    }
}

@Composable
internal fun ContinueReadingHeroCard(
    work: Work,
    onResume: () -> Unit,
    onOpenDetails: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    val cardShape = RoundedCornerShape(16.dp)
    val clampedProgress = work.progressPercent.coerceIn(0f, 1f)
    val percentText = "${(clampedProgress * 100f).roundToInt()}%"
    val transitionHolder = LocalCoverTransitionHolder.current

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(colors.surface)
            .border(1.dp, colors.border, cardShape)
            .clickable(onClick = onResume)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .clickable {
                    transitionHolder.claim(work, CoverSlot.HERO)
                    onOpenDetails()
                },
        ) {
            CapsaCoverArtwork(
                title = work.title,
                author = work.authors.firstOrNull(),
                coverLocalPath = work.coverLocalPath,
                coverRemoteUrl = work.coverRemoteUrl,
                formatBadge = null,
                modifier = Modifier
                    .coverSharedElement(work.id, CoverSlot.HERO)
                    .width(62.dp),
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(colors.accent),
                )
                Text(
                    text = "CONTINUE",
                    color = colors.muted,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 10.sp,
                        letterSpacing = 0.9.sp,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Text(
                text = work.title,
                color = colors.onSurface,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = work.currentChapterLabel?.takeIf { it.isNotBlank() }
                        ?: work.authors.firstOrNull().orEmpty().ifBlank { "Ready to read" },
                    color = colors.muted,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = percentText,
                    color = colors.onSurface,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceHighest),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction = clampedProgress.coerceAtLeast(0.03f))
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(colors.accent),
                )
            }
        }

        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(colors.accent)
                .clickable(onClick = onResume),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = "Continue reading ${work.title}",
                tint = colors.onAccent,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}
