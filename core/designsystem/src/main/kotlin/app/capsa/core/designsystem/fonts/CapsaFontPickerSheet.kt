package app.capsa.core.designsystem.fonts

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.capsa.core.designsystem.LocalCapsaColors
import kotlinx.coroutines.launch

private val FontFilterTabs = listOf("All", "Installed", "Serif", "Sans", "Casual", "Mono")

private val FontImportMimeTypes = arrayOf(
    "font/ttf",
    "font/otf",
    "font/woff2",
    "application/x-font-ttf",
    "application/x-font-otf",
    "application/octet-stream",
    "*/*",
)

private val BuiltInSystemFontOptions = listOf(
    Triple(CapsaFontIds.SYSTEM_SANS, "System Sans", FontFamily.SansSerif),
    Triple(CapsaFontIds.SYSTEM_SERIF, "System Serif", FontFamily.Serif),
    Triple(CapsaFontIds.SYSTEM_MONO, "System Mono", FontFamily.Monospace),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CapsaFontPickerSheet(
    selectedFontId: String,
    mode: FontPickerMode,
    onSelectFont: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val fontManager = remember(context) { CapsaFontManager.getInstance(context) }
    val installedFonts by fontManager.installedFonts.collectAsStateWithLifecycle()
    val previewFonts by fontManager.previewFonts.collectAsStateWithLifecycle()
    val catalogEntries by fontManager.catalogEntries.collectAsStateWithLifecycle()
    val downloadingIds by fontManager.downloadingIds.collectAsStateWithLifecycle()
    val isCatalogLoading by fontManager.isCatalogLoading.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var selectedTab by remember { mutableStateOf("All") }
    var previewingEntry by remember { mutableStateOf<FontCatalogEntry?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        fontManager.ensureFullCatalogLoaded()
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            statusMessage = null
            fontManager.importLocalFont(uri)
                .onSuccess { imported ->
                    if (mode == FontPickerMode.APP_UI && !imported.supportsAppUi) {
                        statusMessage = "Imported ${imported.displayName} (WOFF2 works in Book Reader only)."
                    } else {
                        onSelectFont(imported.id)
                        statusMessage = "Imported ${imported.displayName}"
                    }
                }
                .onFailure { err ->
                    statusMessage = err.message ?: "Failed to import font file."
                }
        }
    }

    val normalizedSelected = remember(selectedFontId) { CapsaFontIds.normalizeId(selectedFontId) }
    val installedById = remember(installedFonts) { installedFonts.associateBy { it.id } }
    val displayRows = remember(catalogEntries, installedFonts, searchQuery, selectedTab, mode) {
        buildPickerRows(
            catalogEntries = catalogEntries,
            installedFonts = installedFonts,
            query = searchQuery,
            tab = selectedTab,
            mode = mode,
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surface,
        contentColor = colors.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.86f)
                .padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FontPickerHeader(
                mode = mode,
                totalCount = catalogEntries.size,
                isCatalogLoading = isCatalogLoading,
                onImportCustom = { importLauncher.launch(FontImportMimeTypes) },
            )

            FontPickerPreviewHost(
                previewingEntry = previewingEntry,
                normalizedSelected = normalizedSelected,
                installedById = installedById,
                previewFonts = previewFonts,
                downloadingIds = downloadingIds,
                fontManager = fontManager,
                mode = mode,
                onDownloadAndApply = { entry ->
                    scope.launch {
                        statusMessage = null
                        fontManager.downloadFont(entry)
                            .onSuccess { downloaded ->
                                onSelectFont(downloaded.id)
                                previewingEntry = null
                                statusMessage = "Downloaded ${downloaded.displayName}"
                            }
                            .onFailure { err ->
                                statusMessage = err.message ?: "Could not download ${entry.displayName}."
                            }
                    }
                },
            )

            FontSearchField(
                query = searchQuery,
                totalCount = catalogEntries.size,
                onQueryChange = { searchQuery = it },
            )

            FontFilterTabRow(
                selectedTab = selectedTab,
                onSelectTab = { selectedTab = it },
            )

            statusMessage?.let { msg ->
                Text(
                    text = msg,
                    color = colors.accent,
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            FontCatalogList(
                displayRows = displayRows,
                showSystemFonts = searchQuery.isBlank() &&
                    (selectedTab == "All" || selectedTab == "Installed"),
                normalizedSelected = normalizedSelected,
                previewingId = previewingEntry?.id,
                installedById = installedById,
                previewFonts = previewFonts,
                downloadingIds = downloadingIds,
                fontManager = fontManager,
                mode = mode,
                onSelectFont = { id ->
                    previewingEntry = null
                    onSelectFont(id)
                    statusMessage = null
                },
                onPreviewEntry = { entry ->
                    previewingEntry = entry
                    statusMessage = null
                    scope.launch { fontManager.requestFontPreview(entry) }
                },
                onDownloadEntry = { entry ->
                    scope.launch {
                        statusMessage = null
                        fontManager.downloadFont(entry)
                            .onSuccess { downloaded ->
                                onSelectFont(downloaded.id)
                                previewingEntry = null
                                statusMessage = "Downloaded ${downloaded.displayName}"
                            }
                            .onFailure { err ->
                                statusMessage = err.message
                                    ?: "Could not download ${entry.displayName}. Check internet connection."
                            }
                    }
                },
                onDeleteEntry = { entryId, wasSelected ->
                    scope.launch {
                        if (wasSelected) {
                            val fallback = if (mode == FontPickerMode.BOOK_READER) {
                                CapsaFontIds.SYSTEM_SERIF
                            } else {
                                CapsaFontIds.SYSTEM_SANS
                            }
                            onSelectFont(fallback)
                        }
                        fontManager.deleteFont(entryId)
                    }
                },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun FontPickerPreviewHost(
    previewingEntry: FontCatalogEntry?,
    normalizedSelected: String,
    installedById: Map<String, InstalledFont>,
    previewFonts: Map<String, FontFamily>,
    downloadingIds: Set<String>,
    fontManager: CapsaFontManager,
    mode: FontPickerMode,
    onDownloadAndApply: (FontCatalogEntry) -> Unit,
) {
    val previewId = previewingEntry?.id ?: normalizedSelected
    val previewInstalled = installedById[previewId]
    val previewIsSystem = CapsaFontIds.isSystemFont(previewId)
    val previewName = previewingEntry?.displayName ?: fontManager.resolveDisplayName(previewId)
    val previewSampleFamily = when {
        previewIsSystem -> fontManager.resolveComposeFontFamily(previewId)
        previewInstalled != null && previewInstalled.supportsAppUi ->
            fontManager.resolveComposeFontFamily(previewInstalled.id)
        else -> previewFonts[previewId] ?: fallbackFamilyFor(previewingEntry?.category)
    }
    FontSamplePreviewCard(
        fontName = previewName,
        fontFamily = previewSampleFamily,
        mode = mode,
        isInstalledOrSystem = previewInstalled != null || previewIsSystem,
        isActive = normalizedSelected == previewId && (previewInstalled != null || previewIsSystem),
        isDownloading = previewId in downloadingIds,
        onDownloadAndApply = { previewingEntry?.let(onDownloadAndApply) },
    )
}

@Composable
private fun FontSearchField(
    query: String,
    totalCount: Int,
    onQueryChange: (String) -> Unit,
) {
    val colors = LocalCapsaColors.current
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = {
            Text(
                text = "Search $totalCount+ open-source fonts…",
                color = colors.muted,
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        leadingIcon = {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = colors.muted,
                modifier = Modifier.size(18.dp),
            )
        },
        singleLine = true,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = colors.accent,
            unfocusedBorderColor = colors.border,
            focusedTextColor = colors.onSurface,
            unfocusedTextColor = colors.onSurface,
            cursorColor = colors.accent,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun FontCatalogList(
    displayRows: List<FontCatalogEntry>,
    showSystemFonts: Boolean,
    normalizedSelected: String,
    previewingId: String?,
    installedById: Map<String, InstalledFont>,
    previewFonts: Map<String, FontFamily>,
    downloadingIds: Set<String>,
    fontManager: CapsaFontManager,
    mode: FontPickerMode,
    onSelectFont: (String) -> Unit,
    onPreviewEntry: (FontCatalogEntry) -> Unit,
    onDownloadEntry: (FontCatalogEntry) -> Unit,
    onDeleteEntry: (String, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (showSystemFonts) {
            item(key = "system_fonts_row") {
                BuiltInSystemFontsRow(
                    selectedFontId = normalizedSelected,
                    onSelectFont = onSelectFont,
                )
            }
        }

        items(
            items = displayRows,
            key = { it.id },
        ) { row ->
            val installed = installedById[row.id]
            val isSelected = normalizedSelected == row.id
            if (installed == null) {
                LaunchedEffect(row.id) {
                    fontManager.requestFontPreview(row)
                }
            }
            val previewFamily = when {
                installed != null && installed.supportsAppUi ->
                    remember(installed.id) { fontManager.resolveComposeFontFamily(installed.id) }
                else -> previewFonts[row.id] ?: fallbackFamilyFor(row.category)
            }
            FontCatalogRowItem(
                row = row,
                installed = installed,
                previewFamily = previewFamily,
                isSelected = isSelected,
                isPreviewing = previewingId == row.id,
                isDownloading = row.id in downloadingIds,
                canUseInMode = installed == null || mode == FontPickerMode.BOOK_READER ||
                    installed.supportsAppUi,
                onSelect = { onSelectFont(row.id) },
                onPreview = { onPreviewEntry(row) },
                onDownload = { onDownloadEntry(row) },
                onDelete = { onDeleteEntry(row.id, isSelected) },
            )
        }
    }
}

@Composable
private fun FontPickerHeader(
    mode: FontPickerMode,
    totalCount: Int,
    isCatalogLoading: Boolean,
    onImportCustom: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = if (mode == FontPickerMode.BOOK_READER) "Book Fonts" else "App Font",
                color = colors.onSurface,
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = if (isCatalogLoading) {
                    "Syncing open-source font catalog…"
                } else {
                    "$totalCount downloadable · or import any .ttf / .otf"
                },
                color = colors.muted,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(colors.surfaceHigh)
                .border(0.75.dp, colors.borderStrong, CircleShape)
                .clickable(onClick = onImportCustom)
                .padding(horizontal = 11.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.UploadFile,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = "Import",
                color = colors.onSurface,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            )
        }
    }
}

@Composable
private fun FontFilterTabRow(
    selectedTab: String,
    onSelectTab: (String) -> Unit,
) {
    val colors = LocalCapsaColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        FontFilterTabs.forEach { tab ->
            val selected = tab == selectedTab
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (selected) colors.accent else colors.surfaceHigh)
                    .border(
                        width = 0.75.dp,
                        color = if (selected) colors.accent else colors.border,
                        shape = CircleShape,
                    )
                    .clickable { onSelectTab(tab) }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(
                    text = tab,
                    color = if (selected) colors.onAccent else colors.onSurface,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                )
            }
        }
    }
}

@Composable
private fun BuiltInSystemFontsRow(
    selectedFontId: String,
    onSelectFont: (String) -> Unit,
) {
    val colors = LocalCapsaColors.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "SYSTEM BUILT-IN",
            color = colors.muted,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.sp),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BuiltInSystemFontOptions.forEach { (id, label, family) ->
                val selected = selectedFontId == id
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) colors.accent else colors.surfaceLow)
                        .border(
                            width = 1.dp,
                            color = if (selected) colors.accent else colors.border,
                            shape = RoundedCornerShape(12.dp),
                        )
                        .clickable { onSelectFont(id) }
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "Aa",
                        color = if (selected) colors.onAccent else colors.onSurface,
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = family),
                    )
                    Text(
                        text = label.removePrefix("System "),
                        color = if (selected) colors.onAccent else colors.muted,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun FontCatalogRowItem(
    row: FontCatalogEntry,
    installed: InstalledFont?,
    previewFamily: FontFamily?,
    isSelected: Boolean,
    isPreviewing: Boolean,
    isDownloading: Boolean,
    canUseInMode: Boolean,
    onSelect: () -> Unit,
    onPreview: () -> Unit,
    onDownload: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    val shape = RoundedCornerShape(12.dp)
    val highlighted = isSelected || isPreviewing
    val subtitle = when {
        installed != null -> buildString {
            append(if (installed.isCustomImport) "Imported" else "Downloaded")
            if (installed.sizeBytes > 0) append(" · ${formatFontSize(installed.sizeBytes)}")
            if (!canUseInMode) append(" · Book Reader only")
        }
        row.tagline.isNotBlank() -> "${row.category.label} · ${row.tagline}"
        else -> row.category.label
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (highlighted) colors.surfaceHighest else colors.surfaceLow)
            .border(
                width = if (highlighted) 1.25.dp else 0.75.dp,
                color = if (highlighted) colors.accent else colors.border,
                shape = shape,
            )
            .clickable(enabled = !isDownloading && canUseInMode) {
                if (installed != null) onSelect() else onPreview()
            }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = row.displayName,
                color = colors.onSurface,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontFamily = previewFamily ?: MaterialTheme.typography.bodyLarge.fontFamily,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                color = colors.muted,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = previewFamily ?: MaterialTheme.typography.bodySmall.fontFamily,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        FontRowActionTrailing(
            installed = installed,
            isSelected = isSelected,
            isDownloading = isDownloading,
            canUseInMode = canUseInMode,
            onDownload = onDownload,
            onDelete = onDelete,
        )
    }
}

@Composable
private fun FontRowActionTrailing(
    installed: InstalledFont?,
    isSelected: Boolean,
    isDownloading: Boolean,
    canUseInMode: Boolean,
    onDownload: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    when {
        isDownloading -> CircularProgressIndicator(
            color = colors.accent,
            strokeWidth = 2.dp,
            modifier = Modifier.size(20.dp),
        )
        installed != null -> Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (isSelected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Active font",
                    tint = colors.accent,
                    modifier = Modifier.size(18.dp),
                )
            } else if (canUseInMode) {
                Text(
                    text = "Use",
                    color = colors.accent,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                )
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Remove font",
                    tint = colors.muted,
                    modifier = Modifier.size(17.dp),
                )
            }
        }
        else -> Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(colors.surfaceHigh)
                .border(0.75.dp, colors.borderStrong, CircleShape)
                .clickable(onClick = onDownload)
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Download,
                contentDescription = "Download font",
                tint = colors.accent,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = "Get",
                color = colors.onSurface,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            )
        }
    }
}

private fun buildPickerRows(
    catalogEntries: List<FontCatalogEntry>,
    installedFonts: List<InstalledFont>,
    query: String,
    tab: String,
    mode: FontPickerMode,
): List<FontCatalogEntry> {
    val installedIds = installedFonts.mapTo(HashSet()) { it.id }
    val customImportedEntries = installedFonts
        .filter { it.isCustomImport }
        .map {
            FontCatalogEntry(
                id = it.id,
                displayName = it.displayName,
                category = it.category,
                tagline = "Custom imported font",
            )
        }
    val allEntries = customImportedEntries + catalogEntries
    val cleanQuery = query.trim()

    val filtered = allEntries.filter { entry ->
        val matchesTab = when (tab) {
            "Installed" -> entry.id in installedIds
            "Serif" -> entry.category == FontCategory.SERIF
            "Sans" -> entry.category == FontCategory.SANS
            "Casual" -> entry.category == FontCategory.CASUAL
            "Mono" -> entry.category == FontCategory.MONO
            else -> true
        }
        val matchesQuery = cleanQuery.isEmpty() ||
            entry.displayName.contains(cleanQuery, ignoreCase = true) ||
            entry.tagline.contains(cleanQuery, ignoreCase = true) ||
            entry.category.label.contains(cleanQuery, ignoreCase = true)
        matchesTab && matchesQuery
    }

    val sorted = filtered.sortedWith(
        compareByDescending<FontCatalogEntry> { it.id in installedIds }
            .thenByDescending {
                if (mode == FontPickerMode.BOOK_READER) it.featuredForBooks else it.featuredForUi
            }
            .thenByDescending { it.featuredForBooks || it.featuredForUi },
    )
    return if (cleanQuery.isEmpty() && tab != "Installed") sorted.take(60) else sorted.take(120)
}

private fun fallbackFamilyFor(category: FontCategory?): FontFamily = when (category) {
    FontCategory.SERIF -> FontFamily.Serif
    FontCategory.MONO -> FontFamily.Monospace
    FontCategory.SANS, FontCategory.CASUAL, null -> FontFamily.SansSerif
}

private fun formatFontSize(bytes: Long): String = when {
    bytes >= 1024 * 1024 -> "%.1f MB".format(bytes / (1024f * 1024f))
    bytes >= 1024 -> "${bytes / 1024} KB"
    else -> "$bytes B"
}
