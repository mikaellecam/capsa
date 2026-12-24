package app.capsa.feature.reader.book.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.capsa.feature.reader.book.translation.ActiveTranslationPopover
import app.capsa.feature.reader.book.translation.DictionaryOffer
import app.capsa.feature.reader.book.translation.TranslationCatalog
import app.capsa.feature.reader.book.translation.TranslationLanguage

private const val ONLINE_NOTICE =
    "Online translation sends the selected text to services including Google Translate. " +
        "If you choose it, Capsa won't ask again."

/** Translation of the selected text, with both languages, the offline dictionary offer and the online notice. */
@Composable
internal fun ReaderTranslationPopover(
    popover: ActiveTranslationPopover,
    containerSize: IntSize,
    palette: ReaderChromePalette,
    onSelectSourceLanguage: (String) -> Unit,
    onSelectTargetLanguage: (String) -> Unit,
    onRetry: () -> Unit,
    onAllowOnline: () -> Unit,
    onDownloadDictionary: () -> Unit,
    onSaveAsNote: (translatedText: String) -> Unit,
    onCopy: (translatedText: String) -> Unit,
    onOpenExternal: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnchoredPopover(
        selection = popover.selection,
        containerSize = containerSize,
        palette = palette,
        onDismiss = onDismiss,
        modifier = modifier,
    ) {
        TranslationPopoverHeader(
            popover = popover,
            palette = palette,
            onSelectSourceLanguage = onSelectSourceLanguage,
            onSelectTargetLanguage = onSelectTargetLanguage,
        )

        Text(
            text = "“${popover.selection.text}”",
            color = palette.muted,
            style = MaterialTheme.typography.bodySmall.copy(
                fontStyle = FontStyle.Italic,
                lineHeight = 16.sp,
            ),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )

        PopoverDivider(palette = palette)

        TranslationPopoverBody(popover = popover, palette = palette)

        popover.dictionaryOffer?.let { offer ->
            DictionaryOfferPill(offer = offer, palette = palette, onDownload = onDownloadDictionary)
        }

        if (popover.needsOnlineConsent) {
            OnlineConsentActions(palette = palette, onAllowOnline = onAllowOnline, onCancel = onDismiss)
        } else {
            TranslationPopoverActions(
                popover = popover,
                palette = palette,
                onRetry = onRetry,
                onSaveAsNote = onSaveAsNote,
                onCopy = onCopy,
                onOpenExternal = onOpenExternal,
            )
        }
    }
}

@Composable
private fun TranslationPopoverHeader(
    popover: ActiveTranslationPopover,
    palette: ReaderChromePalette,
    onSelectSourceLanguage: (String) -> Unit,
    onSelectTargetLanguage: (String) -> Unit,
) {
    val isAutoSource = popover.sourceLanguage == TranslationCatalog.AUTO_DETECT
    val shownSource = popover.result?.detectedSourceLanguage?.takeIf { isAutoSource } ?: popover.sourceLanguage
    val sourceOptions = remember {
        listOf(TranslationLanguage(TranslationCatalog.AUTO_DETECT, "Auto")) + TranslationCatalog.supportedLanguages
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        LanguagePicker(
            label = TranslationCatalog.labelForCode(shownSource),
            description = "Choose the language of the text",
            options = sourceOptions,
            selectedCode = popover.sourceLanguage,
            palette = palette,
            onSelect = onSelectSourceLanguage,
        )
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
            contentDescription = "to",
            tint = palette.muted,
            modifier = Modifier.size(13.dp),
        )
        LanguagePicker(
            label = TranslationCatalog.labelForCode(popover.targetLanguage),
            description = "Choose target language",
            options = TranslationCatalog.supportedLanguages,
            selectedCode = popover.targetLanguage,
            palette = palette,
            onSelect = onSelectTargetLanguage,
        )

        popover.result?.let { res ->
            Text(
                text = res.source.badgeLabel,
                color = palette.muted,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 10.sp,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun LanguagePicker(
    label: String,
    description: String,
    options: List<TranslationLanguage>,
    selectedCode: String,
    palette: ReaderChromePalette,
    onSelect: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(palette.surfaceElevated)
                .border(0.75.dp, palette.border, RoundedCornerShape(8.dp))
                .clickable(onClickLabel = description) { expanded = true }
                .padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = label,
                color = palette.onSurface,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
            )
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = description,
                tint = palette.muted,
                modifier = Modifier.size(15.dp),
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier
                .background(palette.hudSurface)
                .heightIn(max = 280.dp),
        ) {
            options.forEach { lang ->
                val isSelected = lang.code == selectedCode
                DropdownMenuItem(
                    text = {
                        Text(
                            text = lang.label,
                            color = if (isSelected) palette.accent else palette.onSurface,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                    trailingIcon = if (isSelected) {
                        {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    } else {
                        null
                    },
                    onClick = {
                        expanded = false
                        onSelect(lang.code)
                    },
                )
            }
        }
    }
}

@Composable
private fun TranslationPopoverBody(
    popover: ActiveTranslationPopover,
    palette: ReaderChromePalette,
) {
    when {
        popover.isLoading -> PopoverLoadingRow(text = "Translating…", palette = palette)
        popover.result != null -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 180.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = popover.result.translatedText,
                    color = palette.onSurface,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                    ),
                )
            }
        }
        popover.needsOnlineConsent -> {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (popover.dictionaryOffer != null) {
                    PopoverMessage(
                        text = "Download a free dictionary to translate words on this device, or translate online.",
                        palette = palette,
                    )
                }
                PopoverMessage(text = ONLINE_NOTICE, palette = palette)
            }
        }
        else -> PopoverMessage(text = popover.errorMessage ?: "Could not translate selection.", palette = palette)
    }
}

@Composable
private fun DictionaryOfferPill(
    offer: DictionaryOffer,
    palette: ReaderChromePalette,
    onDownload: () -> Unit,
) {
    val name = "${offer.pack.title} (${offer.pack.approxSizeLabel})"
    PopoverActionPill(
        icon = Icons.Rounded.Download,
        label = when {
            offer.downloadPercent != null -> "Downloading… ${offer.downloadPercent}%"
            offer.downloadFailed -> "Download failed. Try again"
            else -> "Download $name"
        },
        palette = palette,
        onClick = onDownload,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun OnlineConsentActions(
    palette: ReaderChromePalette,
    onAllowOnline: () -> Unit,
    onCancel: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PopoverActionPill(
            icon = Icons.Rounded.Close,
            label = "Cancel",
            palette = palette,
            onClick = onCancel,
            modifier = Modifier.weight(1f),
        )
        PopoverActionPill(
            icon = Icons.Rounded.CloudQueue,
            label = "Translate online",
            palette = palette,
            onClick = onAllowOnline,
            modifier = Modifier.weight(1.4f),
        )
    }
}

@Composable
private fun TranslationPopoverActions(
    popover: ActiveTranslationPopover,
    palette: ReaderChromePalette,
    onRetry: () -> Unit,
    onSaveAsNote: (String) -> Unit,
    onCopy: (String) -> Unit,
    onOpenExternal: () -> Unit,
) {
    val translated = popover.result?.translatedText
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (translated != null) {
            PopoverActionPill(
                icon = Icons.Rounded.EditNote,
                label = "Save Note",
                palette = palette,
                onClick = { onSaveAsNote(translated) },
                modifier = Modifier.weight(1f),
            )
            PopoverActionPill(
                icon = Icons.Rounded.ContentCopy,
                label = "Copy",
                palette = palette,
                onClick = { onCopy(translated) },
                modifier = Modifier.weight(1f),
            )
        } else if (!popover.isLoading) {
            PopoverActionPill(
                icon = Icons.Rounded.Refresh,
                label = "Retry",
                palette = palette,
                onClick = onRetry,
                modifier = Modifier.weight(1f),
            )
        }
        PopoverExternalAppButton(
            contentDescription = "Open in external translator",
            palette = palette,
            onClick = onOpenExternal,
        )
    }
}
