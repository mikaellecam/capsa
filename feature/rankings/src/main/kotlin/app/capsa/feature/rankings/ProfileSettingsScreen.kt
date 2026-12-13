package app.capsa.feature.rankings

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.capsa.core.database.CapsaRepository
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.feature.rankings.components.AboutCapsaDialog
import app.capsa.feature.rankings.components.ProfileMetricCell
import app.capsa.feature.rankings.components.SettingsNavRow
import app.capsa.feature.rankings.components.SettingsRowDivider
import app.capsa.feature.rankings.components.WeeklyActivitySummaryCard

@Composable
fun ProfileSettingsScreen(
    repository: CapsaRepository,
    onOpenStats: () -> Unit,
    onOpenThemeStudio: () -> Unit,
    onOpenEbookReadingSettings: () -> Unit,
    onOpenSecurityGate: () -> Unit,
    onOpenSources: () -> Unit,
    onOpenDataBackup: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    val viewModel: ProfileViewModel = viewModel(
        factory = remember(repository) { ProfileViewModel.factory(repository) },
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.background)
                .statusBarsPadding()
                .height(56.dp)
                .padding(start = 18.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Profile",
                color = colors.onBackground,
                style = MaterialTheme.typography.headlineLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.8).sp,
                ),
            )
            IconButton(
                onClick = onOpenDataBackup,
                modifier = Modifier
                    .padding(end = 4.dp)
                    .size(38.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Archive,
                    contentDescription = "Data, trackers and backup",
                    tint = colors.onSurface,
                    modifier = Modifier.size(21.dp),
                )
            }
        }

        HorizontalDivider(thickness = 0.75.dp, color = colors.border.copy(alpha = 0.7f))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "stats_metric_row") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.surface)
                        .border(1.dp, colors.border, RoundedCornerShape(16.dp))
                        .clickable(onClick = onOpenStats)
                        .padding(vertical = 14.dp, horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ProfileMetricCell(
                        value = "${uiState.metrics.currentStreakDays}d",
                        label = "Current Streak",
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(34.dp)
                            .background(colors.border),
                    )
                    ProfileMetricCell(
                        value = formatDurationMinutes(uiState.metrics.readTodayMinutes),
                        label = "Read Today",
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(34.dp)
                            .background(colors.border),
                    )
                    ProfileMetricCell(
                        value = "${uiState.metrics.completedWorks}",
                        label = "Finished",
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            item(key = "weekly_activity_card") {
                WeeklyActivitySummaryCard(
                    last7Days = uiState.metrics.last7Days,
                    formatSplits = uiState.metrics.formatSplits,
                    onClick = onOpenStats,
                )
            }

            item(key = "settings_header") {
                Text(
                    text = "SETTINGS",
                    color = colors.muted,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                )
            }

            item(key = "settings_group") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.surface)
                        .border(1.dp, colors.border, RoundedCornerShape(16.dp)),
                ) {
                    SettingsNavRow(
                        icon = Icons.Rounded.Palette,
                        title = "Appearance & Theme",
                        subtitle = uiState.themeSubtitle,
                        onClick = onOpenThemeStudio,
                    )
                    SettingsRowDivider()
                    SettingsNavRow(
                        icon = Icons.AutoMirrored.Rounded.MenuBook,
                        title = "Ebook Reading",
                        subtitle = "Dictionaries, translation, volume keys & page turn",
                        onClick = onOpenEbookReadingSettings,
                    )
                    SettingsRowDivider()
                    SettingsNavRow(
                        icon = Icons.Rounded.Shield,
                        title = "Pre-Import Security Gate",
                        subtitle = "Magic-byte, Zip Bomb & EPUB sanitizer active",
                        trailingDotColor = colors.verified,
                        onClick = onOpenSecurityGate,
                    )
                    SettingsRowDivider()
                    SettingsNavRow(
                        icon = Icons.Rounded.Extension,
                        title = "Sources, OPDS & JS Plugins",
                        subtitle = "Local storage, Kavita, Komga & custom feeds",
                        onClick = onOpenSources,
                    )
                    SettingsRowDivider()
                    SettingsNavRow(
                        icon = Icons.Rounded.Backup,
                        title = "Data, Trackers & Backup",
                        subtitle = ".capsa.zip backup, WebDAV sync & CSV import",
                        onClick = onOpenDataBackup,
                    )
                    SettingsRowDivider()
                    SettingsNavRow(
                        icon = Icons.Rounded.Info,
                        title = "About Capsa",
                        subtitle = "v0.1 · 100% FOSS · Reproducible Build",
                        onClick = viewModel::openAboutDialog,
                    )
                }
            }
        }
    }

    if (uiState.showAboutDialog) {
        AboutCapsaDialog(onDismiss = viewModel::dismissAboutDialog)
    }
}
