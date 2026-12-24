package app.capsa.feature.library.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.capsa.core.designsystem.CapsaCoverArtwork
import app.capsa.core.designsystem.CoverSlot
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.designsystem.LocalCoverTransitionHolder
import app.capsa.core.designsystem.coverSharedElement
import app.capsa.core.model.ReadingStatus
import app.capsa.core.model.SecurityReport
import app.capsa.core.model.SecurityStatus
import app.capsa.core.model.Work
import app.capsa.feature.library.formatRatingCompact
import app.capsa.source.local.blockedFilesLabel

@Composable
internal fun LibraryCoverGridCard(
    work: Work,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    volumeLabel: String? = null,
) {
    val colors = LocalCapsaColors.current
    val progress = work.progressPercent.coerceIn(0f, 1f)
    val transitionHolder = LocalCoverTransitionHolder.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable {
                transitionHolder.claim(work, CoverSlot.GRID)
                onClick()
            },
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            CapsaCoverArtwork(
                title = work.title,
                author = work.authors.firstOrNull(),
                coverLocalPath = work.coverLocalPath,
                coverRemoteUrl = work.coverRemoteUrl,
                formatBadge = volumeLabel,
                modifier = Modifier
                    .coverSharedElement(work.id, CoverSlot.GRID)
                    .fillMaxWidth(),
            )

            val isCompleted = work.status == ReadingStatus.COMPLETED || progress >= 0.999f
            if (progress > 0f || isCompleted) {
                CoverProgressStrip(
                    progress = if (isCompleted) 1f else progress,
                    isCompleted = isCompleted,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = work.title,
                color = colors.onSurface,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 12.5.sp,
                    lineHeight = 16.sp,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )

            work.personalRating?.let { rating ->
                CompactRatingBadge(rating = rating)
            }
        }
    }
}

@Composable
private fun CoverProgressStrip(
    progress: Float,
    isCompleted: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    Box(
        modifier = modifier
            .height(3.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.55f)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction = progress.coerceAtLeast(0.06f))
                .height(3.dp)
                .clip(CircleShape)
                .background(if (isCompleted) colors.verified else colors.accent),
        )
    }
}

@Composable
private fun CompactRatingBadge(
    rating: Float,
) {
    val colors = LocalCapsaColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.Star,
            contentDescription = null,
            tint = colors.accent,
            modifier = Modifier.size(11.dp),
        )
        Text(
            text = formatRatingCompact(rating),
            color = colors.onSurface,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.5.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.SemiBold,
            ),
        )
    }
}

@Composable
internal fun LibraryEmptyStateCard(
    hasSearchQuery: Boolean,
    onClearSearch: () -> Unit,
    onImportFile: () -> Unit,
    onImportFolder: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    val cardShape = RoundedCornerShape(16.dp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 24.dp)
            .clip(cardShape)
            .background(colors.surface)
            .border(1.dp, colors.border, cardShape)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(colors.surfaceHigh)
                .border(1.dp, colors.border, RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoStories,
                contentDescription = null,
                tint = colors.muted,
                modifier = Modifier.size(24.dp),
            )
        }

        Text(
            text = if (hasSearchQuery) "No matching works" else "Your Capsa is empty",
            color = colors.onSurface,
            style = MaterialTheme.typography.titleMedium,
        )

        Text(
            text = if (hasSearchQuery) {
                "Try a different title, author, or tag."
            } else {
                "Import a local EPUB, PDF, or comic — or scan a folder. " +
                    "Every file is verified offline by Capsa's Security Gate."
            },
            color = colors.muted,
            style = MaterialTheme.typography.bodySmall,
        )

        Spacer(modifier = Modifier.height(6.dp))

        EmptyStateActions(
            hasSearchQuery = hasSearchQuery,
            onClearSearch = onClearSearch,
            onImportFile = onImportFile,
            onImportFolder = onImportFolder,
        )
    }
}

@Composable
private fun EmptyStateActions(
    hasSearchQuery: Boolean,
    onClearSearch: () -> Unit,
    onImportFile: () -> Unit,
    onImportFolder: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    if (hasSearchQuery) {
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(colors.accent)
                .clickable(onClick = onClearSearch)
                .padding(horizontal = 18.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Clear Search",
                color = colors.onAccent,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    } else {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.accent)
                    .clickable(onClick = onImportFile)
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Import File",
                    color = colors.onAccent,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.surfaceHigh)
                    .border(1.dp, colors.border, CircleShape)
                    .clickable(onClick = onImportFolder)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Watch Folder",
                    color = colors.onSurface,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

internal fun aggregateFolderReports(
    folderName: String,
    reports: List<SecurityReport>,
    durationMs: Long,
): SecurityReport {
    if (reports.isEmpty()) {
        return SecurityReport(
            fileName = folderName,
            detectedFormat = null,
            status = SecurityStatus.UNVERIFIED,
            headline = "No supported files found",
            summary = "No EPUB, PDF, or comic files were found inside $folderName.",
            durationMs = durationMs,
        )
    }

    val duplicateCount = reports.count { it.isDuplicate }
    val newReports = reports.filterNot { it.isDuplicate }
    val verifiedCount = newReports.count { it.status == SecurityStatus.VERIFIED }
    val sanitizedCount = newReports.count { it.status == SecurityStatus.SANITIZED }
    val rejectedCount = reports.count { it.status == SecurityStatus.REJECTED }
    val importedCount = verifiedCount + sanitizedCount

    val overallStatus = when {
        rejectedCount == reports.size -> SecurityStatus.REJECTED
        sanitizedCount > 0 || rejectedCount > 0 -> SecurityStatus.SANITIZED
        else -> SecurityStatus.VERIFIED
    }

    val headline = when {
        duplicateCount > 0 && importedCount == 0 && rejectedCount == 0 -> "Already in your library"
        overallStatus == SecurityStatus.VERIFIED -> "Imported $verifiedCount clean file(s)"
        overallStatus == SecurityStatus.SANITIZED -> "Imported $importedCount file(s) · $sanitizedCount sanitized"
        else -> "Quarantined $rejectedCount file(s)"
    }

    val summary = buildString {
        append("$verifiedCount verified")
        if (sanitizedCount > 0) append(" · $sanitizedCount sanitized")
        if (duplicateCount > 0) append(" · $duplicateCount already in library")
        if (rejectedCount > 0) append(" · $rejectedCount quarantined")
        append(" from $folderName.")
        blockedFilesLabel(reports)?.let { append(" $it") }
    }

    return SecurityReport(
        fileName = folderName,
        detectedFormat = reports.firstNotNullOfOrNull { it.detectedFormat },
        status = overallStatus,
        headline = headline,
        summary = summary,
        findings = reports.flatMap { it.findings }.take(12),
        durationMs = durationMs,
    )
}
