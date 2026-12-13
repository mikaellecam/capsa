package app.capsa.feature.rankings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.capsa.core.database.CapsaRepository
import app.capsa.core.designsystem.CapsaFilterChipRow
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.feature.rankings.components.CustomListsSection
import app.capsa.feature.rankings.components.RankedWorkRowCard
import app.capsa.feature.rankings.components.RankingsTopHeader
import app.capsa.feature.rankings.components.TierListFavoritesCard
import app.capsa.feature.rankings.dialogs.CollectionDetailDialog
import app.capsa.feature.rankings.dialogs.NewListDialog
import app.capsa.feature.rankings.dialogs.QuickRatingDialog

@Composable
fun RankingsScreen(
    repository: CapsaRepository,
    onOpenWork: (String) -> Unit,
    @Suppress("UNUSED_PARAMETER") onOpenNextReads: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    val viewModel: RankingsViewModel = viewModel(
        factory = remember(repository) { RankingsViewModel.factory(repository) },
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        RankingsTopHeader(
            useFiveStarScale = uiState.useFiveStarScale,
            onToggleScale = viewModel::toggleScoreScale,
            onNewList = viewModel::openNewListDialog,
        )

        HorizontalDivider(thickness = 0.75.dp, color = colors.border.copy(alpha = 0.7f))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            item(key = "format_chips") {
                CapsaFilterChipRow(
                    options = RankingsFormatFilters,
                    selected = uiState.selectedFormat,
                    onSelect = viewModel::selectFormat,
                )
            }

            item(key = "tier_card") {
                TierListFavoritesCard(
                    buckets = uiState.tierBuckets,
                    useFiveStarScale = uiState.useFiveStarScale,
                    onOpenWork = onOpenWork,
                )
            }

            item(key = "top_ranked_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Top Ranked Works",
                        color = colors.onBackground,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "${uiState.rankedVisibleWorks.size} works",
                        color = colors.muted,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }

            if (uiState.rankedVisibleWorks.isEmpty()) {
                item(key = "ranked_empty") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.surface)
                            .border(1.dp, colors.border, RoundedCornerShape(16.dp))
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "No works match this filter yet.",
                            color = colors.muted,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            } else {
                itemsIndexed(
                    items = uiState.rankedVisibleWorks,
                    key = { _, work -> work.id },
                ) { index, work ->
                    RankedWorkRowCard(
                        rank = index + 1,
                        work = work,
                        useFiveStarScale = uiState.useFiveStarScale,
                        canMoveUp = index > 0,
                        canMoveDown = index < uiState.rankedVisibleWorks.lastIndex,
                        onOpenWork = { onOpenWork(work.id) },
                        onEditRating = { viewModel.openRatingEditor(work) },
                        onMoveUp = { viewModel.moveVisibleWork(index, -1) },
                        onMoveDown = { viewModel.moveVisibleWork(index, +1) },
                    )
                }
            }

            item(key = "custom_lists_section") {
                CustomListsSection(
                    collections = uiState.collections,
                    onSelectCollection = viewModel::openCollection,
                    onNewList = viewModel::openNewListDialog,
                )
            }
        }
    }

    RankingsDialogsHost(
        uiState = uiState,
        viewModel = viewModel,
        onOpenWork = onOpenWork,
    )
}

@Composable
private fun RankingsDialogsHost(
    uiState: RankingsUiState,
    viewModel: RankingsViewModel,
    onOpenWork: (String) -> Unit,
) {
    if (uiState.showNewListDialog) {
        NewListDialog(
            onDismiss = viewModel::dismissNewListDialog,
            onCreate = viewModel::createCollection,
        )
    }

    uiState.editingRatingWork?.let { work ->
        QuickRatingDialog(
            work = work,
            useFiveStarScale = uiState.useFiveStarScale,
            onDismiss = viewModel::dismissRatingEditor,
            onSave = { rating -> viewModel.saveWorkRating(work.id, rating) },
        )
    }

    uiState.activeCollection?.let { collection ->
        CollectionDetailDialog(
            collection = collection,
            entries = uiState.activeCollectionEntries,
            allWorks = uiState.libraryWorks,
            onOpenWork = { workId ->
                viewModel.dismissCollection()
                onOpenWork(workId)
            },
            onAddWork = viewModel::addWorkToActiveCollection,
            onRemoveWork = viewModel::removeWorkFromActiveCollection,
            onDismiss = viewModel::dismissCollection,
        )
    }
}
