package app.capsa.feature.reader.book.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.capsa.feature.reader.book.components.ReaderChromePalette
import app.capsa.feature.reader.book.components.readerTextFieldColors
import app.capsa.feature.reader.book.dictionary.CatalogDictionaryPack
import app.capsa.feature.reader.book.dictionary.DictionaryPackKind
import app.capsa.feature.reader.book.dictionary.StarDictPackCatalog
import kotlin.math.roundToInt

@Composable
internal fun DictionaryCatalogCard(
    installedPackIds: Set<String>,
    downloadingPackId: String?,
    downloadProgress: Float,
    initiallyExpanded: Boolean,
    palette: ReaderChromePalette,
    onDownloadPack: (CatalogDictionaryPack) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember(initiallyExpanded) { mutableStateOf(initiallyExpanded) }
    var filterQuery by remember { mutableStateOf("") }
    var selectedKind by remember { mutableStateOf<DictionaryPackKind?>(null) }

    val filteredPacks = remember(filterQuery, selectedKind) {
        StarDictPackCatalog.filter(filterQuery).filter { pack ->
            selectedKind == null || pack.kind == selectedKind
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.surfaceElevated.copy(alpha = 0.72f))
            .border(1.dp, palette.border, RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "FREE OFFLINE DICTIONARIES",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.muted,
                )
                Text(
                    text = "One-tap StarDict packs (WordNet, GCIDE & WikDict)",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                contentDescription = if (expanded) "Collapse catalog" else "Expand catalog",
                tint = palette.muted,
                modifier = Modifier.size(20.dp),
            )
        }

        if (expanded) {
            OutlinedTextField(
                value = filterQuery,
                onValueChange = { filterQuery = it },
                placeholder = { Text("Filter language (e.g. English, French…)", color = palette.muted) },
                singleLine = true,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = palette.muted,
                        modifier = Modifier.size(18.dp),
                    )
                },
                colors = readerTextFieldColors(palette),
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CatalogKindChip(
                    label = "All",
                    selected = selectedKind == null,
                    palette = palette,
                    onClick = { selectedKind = null },
                )
                DictionaryPackKind.entries.forEach { kind ->
                    CatalogKindChip(
                        label = kind.label,
                        selected = selectedKind == kind,
                        palette = palette,
                        onClick = { selectedKind = kind },
                    )
                }
            }

            if (filteredPacks.isEmpty()) {
                Text(
                    text = "No matching free packs. You can also import any custom StarDict .zip below.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.muted,
                )
            } else {
                filteredPacks.forEach { pack ->
                    val isInstalled = pack.id in installedPackIds
                    val isDownloading = downloadingPackId == pack.id
                    val isBusyOther = downloadingPackId != null && !isDownloading
                    CatalogPackRow(
                        pack = pack,
                        isInstalled = isInstalled,
                        isDownloading = isDownloading,
                        isBusyOther = isBusyOther,
                        downloadProgress = if (isDownloading) downloadProgress else 0f,
                        palette = palette,
                        onDownload = { onDownloadPack(pack) },
                    )
                }
            }
        }
    }
}

@Composable
private fun CatalogKindChip(
    label: String,
    selected: Boolean,
    palette: ReaderChromePalette,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (selected) palette.accent.copy(alpha = 0.18f) else palette.hudSurface)
            .border(
                width = 1.dp,
                color = if (selected) palette.accent else palette.border,
                shape = RoundedCornerShape(999.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(
            text = label,
            color = if (selected) palette.accent else palette.muted,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = FontFamily.SansSerif,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
        )
    }
}

@Composable
private fun CatalogPackRow(
    pack: CatalogDictionaryPack,
    isInstalled: Boolean,
    isDownloading: Boolean,
    isBusyOther: Boolean,
    downloadProgress: Float,
    palette: ReaderChromePalette,
    onDownload: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(palette.hudSurface)
            .border(0.75.dp, palette.border, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = pack.title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = palette.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${pack.approxSizeLabel} · ${pack.licenseLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.muted,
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
                            tint = palette.accent,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Installed",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.accent,
                        )
                    }
                }
                isDownloading -> {
                    val pct = (downloadProgress * 100f).roundToInt().coerceIn(0, 100)
                    Text(
                        text = if (pct > 0) "$pct%" else "Saving…",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = palette.accent,
                    )
                }
                else -> {
                    Row(
                        modifier = Modifier
                            .alpha(if (isBusyOther) 0.45f else 1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.surfaceElevated)
                            .border(0.75.dp, palette.border, RoundedCornerShape(8.dp))
                            .clickable(enabled = !isBusyOther, onClick = onDownload)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = "Download ${pack.title}",
                            tint = palette.onSurface,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = "Download",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.SansSerif,
                            ),
                            color = palette.onSurface,
                        )
                    }
                }
            }
        }

        if (isDownloading) {
            if (downloadProgress > 0f) {
                LinearProgressIndicator(
                    progress = { downloadProgress.coerceIn(0f, 1f) },
                    color = palette.accent,
                    trackColor = palette.border,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                LinearProgressIndicator(
                    color = palette.accent,
                    trackColor = palette.border,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
