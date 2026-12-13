package app.capsa.feature.library.components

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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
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
        if (activeCollection != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(start = 6.dp, end = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                CollectionTitleBlock(
                    collection = activeCollection,
                    onNavigateUp = onNavigateUp,
                    onEdit = onEditCollection,
                    onDelete = onDeleteCollection,
                    modifier = Modifier.weight(1f),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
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
                        inCollection = true,
                        onAddBooksToCollection = onAddBooksToCollection,
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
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
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Capsa",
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
                                    contentDescription = "Search library",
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
                        LibraryInlineSearchBar(
                            searchQuery = searchQuery,
                            onSearchQueryChange = onSearchQueryChange,
                            onClose = onToggleSearch,
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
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
                        inCollection = false,
                        onAddBooksToCollection = onAddBooksToCollection,
                    )
                }
            }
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
        IconButton(
            onClick = onClick,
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

@Composable
private fun LibraryInlineSearchBar(
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onClose: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp)
            .padding(end = 2.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceHigh)
            .border(1.dp, colors.border, RoundedCornerShape(12.dp))
            .padding(start = 12.dp, end = 4.dp),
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
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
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
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
            )
        }
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .clickable {
                    keyboardController?.hide()
                    onClose()
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Close search",
                tint = colors.onSurface.copy(alpha = 0.8f),
                modifier = Modifier.size(18.dp),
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
