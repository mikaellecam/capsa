package app.capsa.feature.rankings.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.model.CollectionEntry
import app.capsa.core.model.CollectionKind
import app.capsa.core.model.ReadingCollection
import app.capsa.core.model.Work
import app.capsa.feature.rankings.formatScore
import kotlin.math.roundToInt

@Composable
internal fun QuickRatingDialog(
    work: Work,
    useFiveStarScale: Boolean,
    onDismiss: () -> Unit,
    onSave: (Float?) -> Unit,
) {
    val colors = LocalCapsaColors.current
    var sliderValue by remember(work.id) { mutableFloatStateOf(work.personalRating ?: 8.5f) }
    val presets = listOf(10.0f, 9.5f, 9.0f, 8.5f, 8.0f, 7.0f)
    val scaleMaxLabel = if (useFiveStarScale) "5.0" else "10"
    val formattedScore = formatScore(sliderValue, useFiveStarScale)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        titleContentColor = colors.onSurface,
        textContentColor = colors.onSurface,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(text = "Rate Work", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = work.title,
                    color = colors.muted,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (useFiveStarScale) "5-Star Equivalent" else "10-Point Score",
                        color = colors.muted,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        text = "$formattedScore / $scaleMaxLabel",
                        color = colors.accent,
                        style = MaterialTheme.typography.headlineMedium,
                    )
                }

                Slider(
                    value = sliderValue,
                    onValueChange = { raw ->
                        sliderValue = ((raw * 2f).roundToInt() / 2f).coerceIn(0f, 10f)
                    },
                    valueRange = 0f..10f,
                    steps = 19,
                    colors = SliderDefaults.colors(
                        thumbColor = colors.accent,
                        activeTrackColor = colors.accent,
                        inactiveTrackColor = colors.surfaceHighest,
                    ),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    presets.forEach { preset ->
                        val selected = sliderValue == preset
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (selected) colors.accent else colors.surfaceHigh)
                                .border(
                                    width = 1.dp,
                                    color = if (selected) colors.accent else colors.border,
                                    shape = RoundedCornerShape(999.dp),
                                )
                                .clickable { sliderValue = preset }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = formatScore(preset, useFiveStarScale),
                                color = if (selected) colors.onAccent else colors.onSurface,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                ),
                            )
                        }
                    }
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (work.personalRating != null) {
                    TextButton(onClick = { onSave(null) }) {
                        Text("Clear", color = colors.blocked)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel", color = colors.muted)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(sliderValue) }) {
                Text("Save", color = colors.accent, fontWeight = FontWeight.SemiBold)
            }
        },
    )
}

@Composable
internal fun NewListDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String, description: String, kind: CollectionKind) -> Unit,
) {
    val colors = LocalCapsaColors.current
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var selectedKind by remember { mutableStateOf(CollectionKind.RANKED_LIST) }

    val kinds = listOf(
        CollectionKind.RANKED_LIST to "Ranked",
        CollectionKind.TIER_LIST to "Tier List",
        CollectionKind.SHELF to "Shelf",
    )
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = colors.accent,
        unfocusedBorderColor = colors.borderStrong,
        focusedLabelColor = colors.accent,
        unfocusedLabelColor = colors.muted,
        focusedTextColor = colors.onSurface,
        unfocusedTextColor = colors.onSurface,
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        titleContentColor = colors.onSurface,
        textContentColor = colors.onSurface,
        title = {
            Text("Create Custom List", style = MaterialTheme.typography.titleLarge)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("List name") },
                    placeholder = { Text("e.g., Sci-Fi Essentials") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description (optional)") },
                    placeholder = { Text("Short note about this collection") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "List Style",
                        color = colors.muted,
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        kinds.forEach { (kind, label) ->
                            val selected = selectedKind == kind
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) colors.accent else colors.surfaceHigh)
                                    .border(
                                        width = 1.dp,
                                        color = if (selected) colors.accent else colors.border,
                                        shape = RoundedCornerShape(10.dp),
                                    )
                                    .clickable { selectedKind = kind }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = label,
                                    color = if (selected) colors.onAccent else colors.onSurface,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = colors.muted)
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (name.isNotBlank()) {
                        onCreate(name, description, selectedKind)
                    }
                },
                enabled = name.isNotBlank(),
            ) {
                Text(
                    text = "Create",
                    color = if (name.isNotBlank()) colors.accent else colors.muted,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
    )
}

@Composable
internal fun CollectionDetailDialog(
    collection: ReadingCollection,
    entries: List<CollectionEntry>,
    allWorks: List<Work>,
    onOpenWork: (String) -> Unit,
    onAddWork: (String) -> Unit,
    onRemoveWork: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    val entryWorkIds = remember(entries) { entries.map { it.workId }.toSet() }
    val worksById = remember(allWorks) { allWorks.associateBy { it.id } }
    val availableToAdd = remember(allWorks, entryWorkIds) {
        allWorks.filter { it.id !in entryWorkIds }.take(4)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        titleContentColor = colors.onSurface,
        textContentColor = colors.onSurface,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(collection.name, style = MaterialTheme.typography.titleLarge)
                collection.description?.let {
                    Text(it, color = colors.muted, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (entries.isEmpty()) {
                    Text(
                        text = "No works in this list yet. Tap a work below to add it.",
                        color = colors.muted,
                        style = MaterialTheme.typography.bodySmall,
                    )
                } else {
                    entries.sortedBy { it.rankPosition }.take(6).forEachIndexed { idx, entry ->
                        val work = worksById[entry.workId]
                        if (work != null) {
                            CollectionEntryRow(
                                prefix = entry.tierLabel ?: "#${idx + 1}",
                                title = work.title,
                                onOpen = { onOpenWork(work.id) },
                                onRemove = { onRemoveWork(work.id) },
                            )
                        }
                    }
                }

                if (availableToAdd.isNotEmpty()) {
                    HorizontalDivider(color = colors.border, thickness = 1.dp)
                    Text(
                        text = "Quick add",
                        color = colors.muted,
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        availableToAdd.forEach { work ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(colors.surfaceHigh)
                                    .border(0.75.dp, colors.border, RoundedCornerShape(999.dp))
                                    .clickable { onAddWork(work.id) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    text = "+ ${work.title}",
                                    color = colors.onSurface,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done", color = colors.accent, fontWeight = FontWeight.SemiBold)
            }
        },
    )
}

@Composable
private fun CollectionEntryRow(
    prefix: String,
    title: String,
    onOpen: () -> Unit,
    onRemove: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(colors.surfaceHigh)
            .clickable(onClick = onOpen)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = "$prefix · $title",
            color = colors.onSurface,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onRemove) {
            Text("Remove", color = colors.muted, fontSize = 11.sp)
        }
    }
}
