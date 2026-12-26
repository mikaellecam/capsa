package app.capsa.feature.discover

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.capsa.core.database.CapsaRepository
import app.capsa.core.designsystem.CapsaCoverArtwork
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.model.Work
import app.capsa.feature.discover.components.DiscoverSearchBar

/** Saves the web chapter being read as a series in the library, once the user has said which one it is. */
@Composable
fun FollowSeriesScreen(
    onlineWorkId: String,
    repository: CapsaRepository,
    onBack: () -> Unit,
    onFollowed: (Work) -> Unit,
) {
    val viewModel: FollowSeriesViewModel = viewModel(
        factory = FollowSeriesViewModel.factory(LocalContext.current, onlineWorkId, repository),
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = LocalCapsaColors.current

    val focusManager = LocalFocusManager.current
    val listState = rememberLazyListState()

    // The row for keeping the title as it is stays in place otherwise, and hides the first results.
    LaunchedEffect(uiState.results) { listState.scrollToItem(0) }
    LaunchedEffect(uiState.followed) {
        uiState.followed?.let(onFollowed)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding(),
    ) {
        FollowSeriesTopBar(chapterLabel = uiState.chapterLabel, onBack = onBack)
        DiscoverSearchBar(
            query = uiState.title,
            onQueryChange = viewModel::onTitleChange,
            placeholder = "Series title",
            isLoading = uiState.isSearching,
            onSearch = {
                focusManager.clearFocus()
                viewModel.search()
            },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            uiState.message?.let { message ->
                item(key = "message") {
                    Text(message, color = colors.muted, style = MaterialTheme.typography.bodyMedium)
                }
            }
            items(uiState.results, key = { it.externalId }) { item ->
                SeriesChoiceRow(
                    title = item.title,
                    details = listOfNotNull(
                        item.authors.firstOrNull(),
                        item.mediaType.shortBadge(),
                        item.year?.toString(),
                    ).joinToString(" · "),
                    coverTitle = item.title,
                    coverLocalPath = null,
                    coverRemoteUrl = item.coverUrl,
                    onClick = { viewModel.follow(item) },
                )
            }
            if (uiState.title.isNotBlank() && !uiState.isSearching) {
                item(key = "as_is") {
                    SeriesChoiceRow(
                        title = if (uiState.results.isEmpty()) "Follow it anyway" else "None of these",
                        details = "Saved as “${uiState.title.trim()}”, with a picture from the site",
                        coverTitle = uiState.title,
                        coverLocalPath = uiState.siteCover,
                        coverRemoteUrl = null,
                        onClick = { viewModel.follow(null) },
                    )
                }
            }
            item(key = "bottom") { Spacer(Modifier.navigationBarsPadding()) }
        }
    }
}

@Composable
private fun FollowSeriesTopBar(chapterLabel: String, onBack: () -> Unit) {
    val colors = LocalCapsaColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(start = 6.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = colors.onSurface)
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = "Which series is this?",
                color = colors.onBackground,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            )
            if (chapterLabel.isNotBlank()) {
                Text(
                    text = "You are at $chapterLabel",
                    color = colors.muted,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun SeriesChoiceRow(
    title: String,
    details: String,
    coverTitle: String,
    coverLocalPath: String?,
    coverRemoteUrl: String?,
    onClick: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surface)
            .border(1.dp, colors.border, shape)
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CapsaCoverArtwork(
            title = coverTitle,
            author = null,
            coverLocalPath = coverLocalPath,
            coverRemoteUrl = coverRemoteUrl,
            formatBadge = null,
            modifier = Modifier.width(52.dp),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = title,
                color = colors.onSurface,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = details,
                color = colors.muted,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
