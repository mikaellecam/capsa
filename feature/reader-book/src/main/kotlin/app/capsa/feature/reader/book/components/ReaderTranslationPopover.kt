package app.capsa.feature.reader.book.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.capsa.feature.reader.book.translation.ActiveTranslationPopover
import app.capsa.feature.reader.book.translation.TranslationCatalog
import kotlin.math.roundToInt

private const val ONLINE_CONSENT_TEXT =
    "To translate this, Capsa sends the selected text to online services, including Google Translate. " +
        "If you continue, Capsa won't ask again."

/**
 * Anchored in-app translation popover that renders directly over the EPUB page without
 * leaving Capsa. Supports instant target-language switching, offline cache/dictionary
 * display, copying, and one-tap saving as an inline note.
 */
@Composable
internal fun ReaderTranslationPopover(
    popover: ActiveTranslationPopover,
    containerSize: IntSize,
    palette: ReaderChromePalette,
    onSelectTargetLanguage: (String) -> Unit,
    onRetry: () -> Unit,
    onAllowOnline: () -> Unit,
    onSaveAsNote: (translatedText: String) -> Unit,
    onCopy: (translatedText: String) -> Unit,
    onOpenExternal: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    var cardSize by remember(popover.selection.text) { mutableStateOf(IntSize.Zero) }
    val statusBarTopPx = WindowInsets.statusBars.getTop(density)
    val navBarBottomPx = WindowInsets.navigationBars.getBottom(density)

    val anchorOffset = computeTranslationPopoverOffset(
        popover = popover,
        containerSize = containerSize,
        cardSize = cardSize,
        edgePadPx = with(density) { 14.dp.roundToPx() },
        gapAbovePx = with(density) { 14.dp.roundToPx() },
        gapBelowPx = with(density) { 34.dp.roundToPx() },
        safeTopPx = statusBarTopPx + with(density) { 12.dp.roundToPx() },
        safeBottomPx = navBarBottomPx + with(density) { 16.dp.roundToPx() },
    )

    val cardShape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .fillMaxSize()
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = onDismiss,
            ),
    ) {
        Column(
            modifier = Modifier
                .offset { anchorOffset }
                .onSizeChanged { cardSize = it }
                .alpha(if (cardSize.width > 0) 1f else 0f)
                .widthIn(min = 248.dp, max = 316.dp)
                .shadow(elevation = 16.dp, shape = cardShape)
                .clip(cardShape)
                .background(palette.hudSurface.copy(alpha = 0.98f))
                .border(1.dp, palette.border, cardShape)
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = {},
                )
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            TranslationPopoverHeader(
                popover = popover,
                palette = palette,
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

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(palette.border.copy(alpha = 0.65f)),
            )

            TranslationPopoverBody(
                popover = popover,
                palette = palette,
            )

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
}

@Composable
private fun TranslationPopoverHeader(
    popover: ActiveTranslationPopover,
    palette: ReaderChromePalette,
    onSelectTargetLanguage: (String) -> Unit,
) {
    var langMenuExpanded by remember { mutableStateOf(false) }
    val sourceLabel = TranslationCatalog.labelForCode(popover.result?.detectedSourceLanguage)
    val targetLabel = TranslationCatalog.labelForCode(popover.targetLanguage)

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Box {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.surfaceElevated)
                    .border(0.75.dp, palette.border, RoundedCornerShape(8.dp))
                    .clickable { langMenuExpanded = true }
                    .padding(horizontal = 9.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "$sourceLabel → $targetLabel",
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
                    contentDescription = "Choose target language",
                    tint = palette.muted,
                    modifier = Modifier.size(15.dp),
                )
            }

            DropdownMenu(
                expanded = langMenuExpanded,
                onDismissRequest = { langMenuExpanded = false },
                modifier = Modifier
                    .background(palette.hudSurface)
                    .heightIn(max = 280.dp),
            ) {
                TranslationCatalog.supportedLanguages.forEach { lang ->
                    val isSelected = lang.code == popover.targetLanguage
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
                            langMenuExpanded = false
                            onSelectTargetLanguage(lang.code)
                        },
                    )
                }
            }
        }

        popover.result?.let { res ->
            Text(
                text = res.source.badgeLabel,
                color = palette.muted,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 10.sp,
                ),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun TranslationPopoverBody(
    popover: ActiveTranslationPopover,
    palette: ReaderChromePalette,
) {
    when {
        popover.isLoading -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CircularProgressIndicator(
                    color = palette.accent,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "Translating…",
                    color = palette.muted,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.SansSerif,
                    ),
                )
            }
        }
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
        else -> {
            Text(
                text = if (popover.needsOnlineConsent) {
                    ONLINE_CONSENT_TEXT
                } else {
                    popover.errorMessage ?: "Could not translate selection."
                },
                color = if (popover.needsOnlineConsent) palette.onSurface else palette.muted,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = FontFamily.SansSerif,
                    lineHeight = 18.sp,
                ),
            )
        }
    }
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
        TranslationActionPill(
            icon = Icons.Rounded.Close,
            label = "Cancel",
            palette = palette,
            onClick = onCancel,
            modifier = Modifier.weight(1f),
        )
        TranslationActionPill(
            icon = Icons.Rounded.Check,
            label = "Continue",
            palette = palette,
            onClick = onAllowOnline,
            modifier = Modifier.weight(1f),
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
            TranslationActionPill(
                icon = Icons.Rounded.EditNote,
                label = "Save Note",
                palette = palette,
                onClick = { onSaveAsNote(translated) },
                modifier = Modifier.weight(1f),
            )
            TranslationActionPill(
                icon = Icons.Rounded.ContentCopy,
                label = "Copy",
                palette = palette,
                onClick = { onCopy(translated) },
                modifier = Modifier.weight(1f),
            )
        } else if (!popover.isLoading) {
            TranslationActionPill(
                icon = Icons.Rounded.Refresh,
                label = "Retry",
                palette = palette,
                onClick = onRetry,
                modifier = Modifier.weight(1f),
            )
        }

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(palette.surfaceElevated)
                .border(0.75.dp, palette.border, RoundedCornerShape(10.dp))
                .clickable(onClick = onOpenExternal)
                .padding(horizontal = 9.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = "Open in external translator",
                tint = palette.muted,
                modifier = Modifier.size(15.dp),
            )
        }
    }
}

@Composable
private fun TranslationActionPill(
    icon: ImageVector,
    label: String,
    palette: ReaderChromePalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(palette.surfaceElevated)
            .border(0.75.dp, palette.border, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 7.dp, horizontal = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = palette.onSurface,
            modifier = Modifier.size(15.dp),
        )
        Text(
            text = label,
            color = palette.onSurface,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = FontFamily.SansSerif,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
            modifier = Modifier.padding(start = 5.dp),
        )
    }
}

private fun computeTranslationPopoverOffset(
    popover: ActiveTranslationPopover,
    containerSize: IntSize,
    cardSize: IntSize,
    edgePadPx: Int,
    gapAbovePx: Int,
    gapBelowPx: Int,
    safeTopPx: Int,
    safeBottomPx: Int,
): IntOffset {
    if (containerSize.width <= 0 || containerSize.height <= 0) return IntOffset.Zero
    val sel = popover.selection
    val centerX = (sel.centerXRatio * containerSize.width).roundToInt()
    val maxX = (containerSize.width - cardSize.width - edgePadPx).coerceAtLeast(edgePadPx)
    val clampedX = (centerX - cardSize.width / 2).coerceIn(edgePadPx, maxX)

    val selTopY = (sel.topRatio * containerSize.height).roundToInt()
    val selBottomY = (sel.bottomRatio * containerSize.height).roundToInt()
    val maxY = (containerSize.height - safeBottomPx - cardSize.height).coerceAtLeast(safeTopPx)
    val belowY = selBottomY + gapBelowPx
    val aboveY = selTopY - gapAbovePx - cardSize.height
    val chosenY = when {
        belowY <= maxY -> belowY.coerceAtLeast(safeTopPx)
        aboveY >= safeTopPx -> aboveY
        else -> belowY.coerceIn(safeTopPx, maxY)
    }
    return IntOffset(x = clampedX, y = chosenY)
}
