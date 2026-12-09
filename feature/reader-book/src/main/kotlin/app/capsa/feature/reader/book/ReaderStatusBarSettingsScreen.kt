package app.capsa.feature.reader.book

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.capsa.core.database.CapsaRepository
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.model.ReaderStatusBarConfig
import app.capsa.core.model.ReaderStatusBarItem
import app.capsa.core.model.ReaderStatusBarSlot
import app.capsa.feature.reader.book.components.ReaderStatusBarFormatter
import app.capsa.feature.reader.book.components.ReaderStatusBarStrip
import app.capsa.feature.reader.book.components.StatusBarItemDescriptor

/**
 * Interactive configurator for the fullscreen bottom reading status bar:
 * place any combination of page, chapter, progress, clock, and battery metrics
 * on the Left, Center, or Right in any order, with a live page-bottom preview.
 */
@Composable
fun ReaderStatusBarSettingsScreen(
    repository: CapsaRepository,
    onBack: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    val viewModel: ReaderStatusBarSettingsViewModel = viewModel(
        factory = remember(repository) { ReaderStatusBarSettingsViewModel.provideFactory(repository) },
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val config = uiState.config
    val selectedSlot = uiState.selectedSlot
    val slotItems = config.itemsFor(selectedSlot)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        StatusBarSettingsTopBar(
            onBack = onBack,
            onReset = viewModel::resetToDefault,
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "live_preview") {
                StatusBarLivePreviewCard(config = config)
            }

            item(key = "master_toggle") {
                StatusBarMasterToggleCard(
                    enabled = config.enabled,
                    onCheckedChange = viewModel::setEnabled,
                )
            }

            item(key = "presets") {
                StatusBarPresetsRow(
                    activeConfig = config,
                    onApplyPreset = viewModel::applyPreset,
                )
            }

            item(key = "slot_tabs") {
                StatusBarSlotTabs(
                    config = config,
                    selectedSlot = selectedSlot,
                    onSelectSlot = viewModel::selectSlot,
                )
            }

            item(key = "active_slot_items") {
                ActiveSlotItemsCard(
                    slot = selectedSlot,
                    items = slotItems,
                    onMoveWithinSlot = { idx, delta ->
                        viewModel.moveItemWithinSlot(selectedSlot, idx, delta)
                    },
                    onMoveToSlot = { targetSlot, item ->
                        viewModel.moveItemToSlot(selectedSlot, targetSlot, item)
                    },
                    onRemove = { item -> viewModel.removeItem(selectedSlot, item) },
                )
            }

            item(key = "catalog_header") {
                val slotName = ReaderStatusBarFormatter.slotLabel(selectedSlot)
                Text(
                    text = "ADD TO ${slotName.uppercase()} SLOT",
                    color = colors.muted,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(start = 4.dp, top = 2.dp),
                )
            }

            item(key = "catalog_list") {
                StatusBarCatalogCard(
                    config = config,
                    selectedSlot = selectedSlot,
                    onAdd = viewModel::addItemToSelectedSlot,
                )
            }
        }
    }
}

@Composable
private fun StatusBarSettingsTopBar(
    onBack: () -> Unit,
    onReset: () -> Unit,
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
                text = "Reading Status Bar",
                color = colors.onSurface,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "Customize Left, Center & Right items and order",
                color = colors.muted,
                style = MaterialTheme.typography.labelSmall,
            )
        }
        IconButton(onClick = onReset) {
            Icon(
                imageVector = Icons.Rounded.RestartAlt,
                contentDescription = "Reset status bar",
                tint = colors.muted,
            )
        }
    }
}

@Composable
private fun StatusBarLivePreviewCard(config: ReaderStatusBarConfig) {
    val colors = LocalCapsaColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.readerCanvas)
            .border(1.dp, colors.border, RoundedCornerShape(16.dp))
            .padding(top = 14.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "LIVE PAGE PREVIEW",
                color = colors.muted.copy(alpha = 0.6f),
                style = MaterialTheme.typography.labelSmall,
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(colors.onSurface.copy(alpha = 0.14f)),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.76f)
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(colors.onSurface.copy(alpha = 0.11f)),
            )
        }
        HorizontalDivider(
            modifier = Modifier.padding(top = 4.dp),
            color = colors.border.copy(alpha = 0.45f),
            thickness = 0.75.dp,
        )
        if (!config.enabled || config.allItems.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Status bar hidden while reading",
                    color = colors.muted.copy(alpha = 0.65f),
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        } else {
            ReaderStatusBarStrip(
                config = config,
                data = ReaderStatusBarFormatter.sampleData,
                backgroundColor = colors.readerCanvas,
                textColor = colors.onSurface.copy(alpha = 0.78f),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun StatusBarMasterToggleCard(
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = LocalCapsaColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surface)
            .border(1.dp, colors.border, RoundedCornerShape(14.dp))
            .clickable { onCheckedChange(!enabled) }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "Show bottom status bar",
                color = colors.onSurface,
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = "Displayed cleanly along the bottom margin while reading",
                color = colors.muted,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Switch(
            checked = enabled,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.onAccent,
                checkedTrackColor = colors.accent,
                uncheckedThumbColor = colors.muted,
                uncheckedTrackColor = colors.surfaceHigh,
                uncheckedBorderColor = colors.borderStrong,
            ),
        )
    }
}

@Composable
private fun StatusBarPresetsRow(
    activeConfig: ReaderStatusBarConfig,
    onApplyPreset: (ReaderStatusBarConfig) -> Unit,
) {
    val colors = LocalCapsaColors.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "QUICK PRESETS",
            color = colors.muted,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(start = 4.dp),
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(ReaderStatusBarFormatter.presets, key = { it.id }) { preset ->
                val isSelected = activeConfig == preset.config
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSelected) colors.accent else colors.surface)
                        .border(
                            width = 1.dp,
                            color = if (isSelected) colors.accent else colors.border,
                            shape = RoundedCornerShape(10.dp),
                        )
                        .clickable { onApplyPreset(preset.config) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = preset.label,
                        color = if (isSelected) colors.onAccent else colors.onSurface,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusBarSlotTabs(
    config: ReaderStatusBarConfig,
    selectedSlot: ReaderStatusBarSlot,
    onSelectSlot: (ReaderStatusBarSlot) -> Unit,
) {
    val colors = LocalCapsaColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surface)
            .border(1.dp, colors.border, RoundedCornerShape(12.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        ReaderStatusBarSlot.entries.forEach { slot ->
            val isSelected = slot == selectedSlot
            val count = config.itemsFor(slot).size
            val label = "${ReaderStatusBarFormatter.slotLabel(slot)} ($count)"
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (isSelected) colors.accent else colors.surface)
                    .clickable { onSelectSlot(slot) }
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    color = if (isSelected) colors.onAccent else colors.onSurface,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    ),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun ActiveSlotItemsCard(
    slot: ReaderStatusBarSlot,
    items: List<ReaderStatusBarItem>,
    onMoveWithinSlot: (index: Int, delta: Int) -> Unit,
    onMoveToSlot: (targetSlot: ReaderStatusBarSlot, item: ReaderStatusBarItem) -> Unit,
    onRemove: (ReaderStatusBarItem) -> Unit,
) {
    val colors = LocalCapsaColors.current
    val slotName = ReaderStatusBarFormatter.slotLabel(slot)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surface)
            .border(1.dp, colors.border, RoundedCornerShape(14.dp)),
    ) {
        if (items.isEmpty()) {
            Text(
                text = "No elements in $slotName slot — tap any item below to add it here.",
                color = colors.muted,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
            )
        } else {
            items.forEachIndexed { idx, item ->
                val descriptor = ReaderStatusBarFormatter.descriptorFor(item)
                val sample = ReaderStatusBarFormatter.formatItem(item, ReaderStatusBarFormatter.sampleData)
                ActiveSlotItemRow(
                    descriptor = descriptor,
                    sampleValue = sample,
                    currentSlot = slot,
                    canMoveUp = idx > 0,
                    canMoveDown = idx < items.lastIndex,
                    onMoveUp = { onMoveWithinSlot(idx, -1) },
                    onMoveDown = { onMoveWithinSlot(idx, 1) },
                    onMoveToSlot = { target -> onMoveToSlot(target, item) },
                    onRemove = { onRemove(item) },
                )
                if (idx < items.lastIndex) {
                    HorizontalDivider(color = colors.border, thickness = 0.75.dp)
                }
            }
        }
    }
}

@Composable
private fun ActiveSlotItemRow(
    descriptor: StatusBarItemDescriptor,
    sampleValue: String,
    currentSlot: ReaderStatusBarSlot,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onMoveToSlot: (ReaderStatusBarSlot) -> Unit,
    onRemove: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = descriptor.title,
                    color = colors.onSurface,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = sampleValue,
                    color = colors.accent,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                )
            }
            IconButton(
                onClick = onMoveUp,
                enabled = canMoveUp,
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.ArrowUpward,
                    contentDescription = "Move earlier",
                    tint = if (canMoveUp) colors.onSurface else colors.muted.copy(alpha = 0.35f),
                    modifier = Modifier.size(16.dp),
                )
            }
            IconButton(
                onClick = onMoveDown,
                enabled = canMoveDown,
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.ArrowDownward,
                    contentDescription = "Move later",
                    tint = if (canMoveDown) colors.onSurface else colors.muted.copy(alpha = 0.35f),
                    modifier = Modifier.size(16.dp),
                )
            }
            IconButton(
                onClick = onRemove,
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Remove item",
                    tint = colors.muted,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Align:",
                color = colors.muted,
                style = MaterialTheme.typography.labelSmall,
            )
            ReaderStatusBarSlot.entries.forEach { target ->
                val isHere = target == currentSlot
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (isHere) colors.accent else colors.surfaceHigh)
                        .clickable(enabled = !isHere) { onMoveToSlot(target) }
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = ReaderStatusBarFormatter.slotLabel(target),
                        color = if (isHere) colors.onAccent else colors.muted,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusBarCatalogCard(
    config: ReaderStatusBarConfig,
    selectedSlot: ReaderStatusBarSlot,
    onAdd: (ReaderStatusBarItem) -> Unit,
) {
    val colors = LocalCapsaColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surface)
            .border(1.dp, colors.border, RoundedCornerShape(14.dp)),
    ) {
        ReaderStatusBarFormatter.descriptors.forEachIndexed { idx, descriptor ->
            val currentSlot = ReaderStatusBarSlot.entries.firstOrNull { slot ->
                descriptor.item in config.itemsFor(slot)
            }
            val inSelectedSlot = currentSlot == selectedSlot
            val sample = ReaderStatusBarFormatter.formatItem(
                descriptor.item,
                ReaderStatusBarFormatter.sampleData,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !inSelectedSlot) { onAdd(descriptor.item) }
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = descriptor.title,
                        color = colors.onSurface,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "$sample  ·  ${descriptor.description}",
                        color = colors.muted,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (currentSlot != null) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (inSelectedSlot) colors.accent else colors.surfaceHigh)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (inSelectedSlot) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = colors.onAccent,
                                modifier = Modifier.size(13.dp),
                            )
                        }
                        Text(
                            text = ReaderStatusBarFormatter.slotLabel(currentSlot),
                            color = if (inSelectedSlot) colors.onAccent else colors.muted,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Add",
                        tint = colors.accent,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
            if (idx < ReaderStatusBarFormatter.descriptors.lastIndex) {
                HorizontalDivider(
                    modifier = Modifier.padding(start = 14.dp),
                    color = colors.border,
                    thickness = 0.75.dp,
                )
            }
        }
    }
}
