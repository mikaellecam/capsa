package app.capsa.feature.reader.book

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.feature.reader.book.dictionary.CatalogDictionaryPack
import app.capsa.feature.reader.book.dictionary.DictionaryPackKind
import app.capsa.feature.reader.book.dictionary.InstalledDictionaryPack
import app.capsa.feature.reader.book.dictionary.StarDictPackCatalog
import kotlin.math.roundToInt

/**
 * Full-screen Settings page for managing offline StarDict dictionaries (downloading free
 * FOSS packs on demand or importing custom `.zip` / `.ifo` + `.idx` + `.dict.dz` archives).
 */
@Composable
fun OfflineDictionariesSettingsScreen(
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val colors = LocalCapsaColors.current
    val viewModel: OfflineDictionariesViewModel = viewModel(
        factory = remember(context) { OfflineDictionariesViewModel.provideFactory(context) },
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val dictionaryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.importUris(uris)
    }

    val installedIds = remember(uiState.installedPacks) {
        uiState.installedPacks.mapTo(HashSet()) { it.id }
    }
    val filteredCatalog = remember(uiState.filterQuery, uiState.selectedKind) {
        StarDictPackCatalog.filter(uiState.filterQuery).filter { pack ->
            uiState.selectedKind == null || pack.kind == uiState.selectedKind
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            DictionariesSettingsTopBar(
                onBack = onBack,
                onImport = { dictionaryPicker.launch(arrayOf("*/*")) },
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "installed_header") {
                    Text(
                        text = "INSTALLED (${uiState.installedPacks.size})",
                        color = colors.muted,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                    )
                }

                if (uiState.installedPacks.isEmpty()) {
                    item(key = "installed_empty") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.surface)
                                .border(1.dp, colors.border, RoundedCornerShape(14.dp))
                                .padding(14.dp),
                        ) {
                            Text(
                                text = "No offline dictionaries installed yet. Download a free StarDict " +
                                    "pack below or tap Import to load your own .zip / .ifo files.",
                                color = colors.muted,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                } else {
                    items(uiState.installedPacks, key = { "installed_${it.id}" }) { pack ->
                        InstalledPackSettingsRow(
                            pack = pack,
                            onDelete = { viewModel.deletePack(pack.id) },
                        )
                    }
                }

                item(key = "catalog_header") {
                    Column(
                        modifier = Modifier.padding(start = 4.dp, top = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "FREE OFFLINE STARDICT CATALOG",
                            color = colors.muted,
                            style = MaterialTheme.typography.labelMedium,
                        )
                        Text(
                            text = "Define works offline with any of these. Translate checks bilingual packs " +
                                "first for single words, and uses online services for everything else.",
                            color = colors.muted,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }

                item(key = "catalog_search_and_filters") {
                    CatalogSearchAndKindBar(
                        filterQuery = uiState.filterQuery,
                        selectedKind = uiState.selectedKind,
                        onQueryChange = viewModel::setFilterQuery,
                        onSelectKind = viewModel::setSelectedKind,
                    )
                }

                if (filteredCatalog.isEmpty()) {
                    item(key = "catalog_empty") {
                        Text(
                            text = "No matching free packs. You can import any custom StarDict pack above.",
                            color = colors.muted,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                } else {
                    items(filteredCatalog, key = { "catalog_${it.id}" }) { pack ->
                        val isInstalled = pack.id in installedIds
                        val isDownloading = uiState.downloadingPackId == pack.id
                        val isBusyOther = uiState.downloadingPackId != null && !isDownloading
                        CatalogPackSettingsRow(
                            pack = pack,
                            isInstalled = isInstalled,
                            isDownloading = isDownloading,
                            isBusyOther = isBusyOther,
                            downloadProgress = if (isDownloading) uiState.downloadProgress else 0f,
                            onDownload = { viewModel.downloadCatalogPack(pack) },
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = uiState.feedbackMessage != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 20.dp, start = 20.dp, end = 20.dp),
        ) {
            uiState.feedbackMessage?.let { message ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(colors.surfaceHigh)
                        .border(1.dp, colors.border, RoundedCornerShape(999.dp))
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                ) {
                    Text(
                        text = message,
                        color = colors.onSurface,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun DictionariesSettingsTopBar(
    onBack: () -> Unit,
    onImport: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        IconButton(onClick = onBack) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back",
                tint = colors.onSurface,
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Offline Dictionaries",
                color = colors.onSurface,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "StarDict packs · 100% offline",
                color = colors.muted,
                style = MaterialTheme.typography.labelSmall,
            )
        }
        Row(
            modifier = Modifier
                .padding(end = 8.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.surfaceHigh)
                .border(1.dp, colors.border, RoundedCornerShape(10.dp))
                .clickable(onClick = onImport)
                .padding(horizontal = 11.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.FileUpload,
                contentDescription = "Import StarDict pack",
                tint = colors.onSurface,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = "Import",
                color = colors.onSurface,
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}

@Composable
private fun InstalledPackSettingsRow(
    pack: InstalledDictionaryPack,
    onDelete: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surface)
            .border(1.dp, colors.border, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = pack.name,
                color = colors.onSurface,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${pack.wordCount} entries · Saved locally",
                color = colors.muted,
                style = MaterialTheme.typography.labelSmall,
            )
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
            Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = "Remove dictionary",
                tint = colors.muted,
                modifier = Modifier.size(19.dp),
            )
        }
    }
}

@Composable
private fun CatalogSearchAndKindBar(
    filterQuery: String,
    selectedKind: DictionaryPackKind?,
    onQueryChange: (String) -> Unit,
    onSelectKind: (DictionaryPackKind?) -> Unit,
) {
    val colors = LocalCapsaColors.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = filterQuery,
            onValueChange = onQueryChange,
            placeholder = { Text("Filter language (e.g. English, French…)", color = colors.muted) },
            singleLine = true,
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = colors.muted,
                    modifier = Modifier.size(18.dp),
                )
            },
            trailingIcon = if (filterQuery.isNotEmpty()) {
                {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear filter",
                            tint = colors.muted,
                        )
                    }
                }
            } else {
                null
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = colors.onSurface,
                unfocusedTextColor = colors.onSurface,
                focusedBorderColor = colors.accent,
                unfocusedBorderColor = colors.border,
                cursorColor = colors.accent,
                focusedContainerColor = colors.surface,
                unfocusedContainerColor = colors.surface,
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SettingsKindPill(
                label = "All",
                selected = selectedKind == null,
                onClick = { onSelectKind(null) },
            )
            DictionaryPackKind.entries.forEach { kind ->
                SettingsKindPill(
                    label = kind.label,
                    selected = selectedKind == kind,
                    onClick = { onSelectKind(kind) },
                )
            }
        }
    }
}

@Composable
private fun SettingsKindPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (selected) colors.accent.copy(alpha = 0.18f) else colors.surface)
            .border(
                width = 1.dp,
                color = if (selected) colors.accent else colors.border,
                shape = RoundedCornerShape(999.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            text = label,
            color = if (selected) colors.accent else colors.muted,
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = FontFamily.SansSerif,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
        )
    }
}

@Composable
private fun CatalogPackSettingsRow(
    pack: CatalogDictionaryPack,
    isInstalled: Boolean,
    isDownloading: Boolean,
    isBusyOther: Boolean,
    downloadProgress: Float,
    onDownload: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surface)
            .border(1.dp, colors.border, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = pack.title,
                    color = colors.onSurface,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${pack.subtitle} · ${pack.approxSizeLabel} · ${pack.licenseLabel}",
                    color = colors.muted,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            when {
                isInstalled -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Installed",
                            tint = colors.accent,
                            modifier = Modifier.size(17.dp),
                        )
                        Text(
                            text = "Installed",
                            color = colors.accent,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
                isDownloading -> {
                    val pct = (downloadProgress * 100f).roundToInt().coerceIn(0, 100)
                    Text(
                        text = if (pct > 0) "$pct%" else "Saving…",
                        color = colors.accent,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    )
                }
                else -> {
                    Row(
                        modifier = Modifier
                            .alpha(if (isBusyOther) 0.45f else 1f)
                            .clip(RoundedCornerShape(9.dp))
                            .background(colors.surfaceHigh)
                            .border(1.dp, colors.border, RoundedCornerShape(9.dp))
                            .clickable(enabled = !isBusyOther, onClick = onDownload)
                            .padding(horizontal = 11.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = "Download ${pack.title}",
                            tint = colors.onSurface,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = "Download",
                            color = colors.onSurface,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }
        }

        if (isDownloading) {
            if (downloadProgress > 0f) {
                LinearProgressIndicator(
                    progress = { downloadProgress.coerceIn(0f, 1f) },
                    color = colors.accent,
                    trackColor = colors.border,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                LinearProgressIndicator(
                    color = colors.accent,
                    trackColor = colors.border,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
