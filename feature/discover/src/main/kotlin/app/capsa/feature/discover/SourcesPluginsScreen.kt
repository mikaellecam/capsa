package app.capsa.feature.discover

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.capsa.core.database.CapsaRepository
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.feature.discover.components.MediumSwitch
import app.capsa.feature.discover.components.SearchSitesContent
import app.capsa.feature.discover.components.SourceConnections
import app.capsa.feature.discover.components.SourceTypeRow

private enum class SourceStep {
    PICKER,
    SEARCH_SITES,
}

@Composable
fun SourcesPluginsScreen(
    repository: CapsaRepository,
    onBack: () -> Unit,
    onOpenServers: () -> Unit,
    onOpenCapsaServer: () -> Unit,
    startOnSearchSites: Boolean = false,
) {
    val firstStep = if (startOnSearchSites) SourceStep.SEARCH_SITES else SourceStep.PICKER
    val viewModel: SourcesPluginsViewModel = viewModel(
        factory = SourcesPluginsViewModel.factory(repository),
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = LocalCapsaColors.current
    var step by rememberSaveable { mutableStateOf(firstStep) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        SourcesPluginsTopHeader(
            title = when (step) {
                SourceStep.PICKER -> "Sources"
                SourceStep.SEARCH_SITES -> if (uiState.showComics == true) "Manga sites" else "Book sites"
            },
            onBack = {
                if (step == firstStep) {
                    onBack()
                } else {
                    step = SourceStep.PICKER
                }
            },
        )

        HorizontalDivider(thickness = 0.75.dp, color = colors.border.copy(alpha = 0.7f))

        val showComics = uiState.showComics ?: false
        when (step) {
            SourceStep.PICKER -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MediumSwitch(showComics = showComics, onSelect = viewModel::selectMedium)
                SourceConnections(
                    showComics = showComics,
                    viewModel = viewModel,
                    onOpenSearchSites = { step = SourceStep.SEARCH_SITES },
                    onOpenServers = onOpenServers,
                    onOpenCapsaServer = onOpenCapsaServer,
                )
                SourceTypeRow(
                    icon = Icons.Rounded.Extension,
                    title = "JS Plugins",
                    subtitle = "Sandboxed extensions for more sources",
                    onClick = null,
                )
            }
            SourceStep.SEARCH_SITES -> SearchSitesContent(
                showComics = showComics,
                sites = uiState.searchSites,
                onSetDefault = viewModel::setDefaultSearchSite,
                onAdd = viewModel::addSearchSite,
                onRemove = viewModel::removeSearchSite,
            )
        }
    }
}

@Composable
internal fun SourcesPluginsTopHeader(
    title: String,
    onBack: () -> Unit,
    actions: @Composable () -> Unit = {},
) {
    val colors = LocalCapsaColors.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.background)
            .statusBarsPadding()
            .height(56.dp)
            .padding(start = 6.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        IconButton(onClick = onBack) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back",
                tint = colors.onSurface,
            )
        }

        Text(
            text = title,
            color = colors.onBackground,
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.4).sp,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        actions()
    }
}
