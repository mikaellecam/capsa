package app.capsa.feature.library.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.capsa.core.designsystem.CapsaCoverArtwork
import app.capsa.core.designsystem.CoverSlot
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.designsystem.coverSharedElement
import app.capsa.core.model.ReadingStatus
import app.capsa.core.model.Work
import app.capsa.core.model.WorkSource
import app.capsa.feature.library.displayLabel
import app.capsa.feature.library.formatRatingCompact
import app.capsa.feature.library.shortBadge
import kotlin.math.roundToInt

@Composable
internal fun WorkDetailsTopBar(
    work: Work?,
    sources: List<WorkSource>,
    collectionPaths: List<String>,
    onBack: () -> Unit,
    onToggleNextReads: () -> Unit,
    onManageCollections: () -> Unit,
    onImportFile: () -> Unit,
    onInspectSecurity: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    val isWishlisted = work?.status == ReadingStatus.PLAN_TO_READ

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.background)
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = colors.onSurface,
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onToggleNextReads,
                    enabled = work != null,
                ) {
                    Icon(
                        imageVector = if (isWishlisted) {
                            Icons.Rounded.Bookmark
                        } else {
                            Icons.Outlined.BookmarkBorder
                        },
                        contentDescription = if (isWishlisted) {
                            "Remove from Next Reads"
                        } else {
                            "Add to Next Reads"
                        },
                        tint = if (isWishlisted) colors.accent else colors.onSurface,
                    )
                }
                WorkDetailsCollectionsMenuButton(
                    collectionPaths = collectionPaths,
                    enabled = work != null,
                    onManageCollections = onManageCollections,
                )
                WorkDetailsSourceMenuButton(
                    sources = sources,
                    enabled = work != null,
                    onImportFile = onImportFile,
                    onInspectSecurity = onInspectSecurity,
                )
            }
        }
        HorizontalDivider(
            thickness = 0.75.dp,
            color = colors.border.copy(alpha = 0.7f),
        )
    }
}

private val HeroCoverWidth = 122.dp
private val HeroCoverHeight = 183.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WorkDetailsHeroSection(
    work: Work,
    primarySource: WorkSource?,
    hideCoverForZoom: Boolean,
    showFormatBadge: Boolean,
    onCoverBoundsChanged: (Rect) -> Unit,
    onCoverClick: () -> Unit,
    onOpenStatusPicker: () -> Unit,
    onOpenRatingDialog: () -> Unit,
    onOpenProgressDialog: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    val authorLine = work.authors
        .takeIf { it.isNotEmpty() }
        ?.joinToString(", ")
        ?: work.externalSourceLabel
        ?: "Unknown Author"

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.Top,
    ) {
        CapsaCoverArtwork(
            title = work.title,
            author = work.authors.firstOrNull(),
            coverLocalPath = work.coverLocalPath,
            coverRemoteUrl = work.coverRemoteUrl,
            formatBadge = if (showFormatBadge) {
                primarySource?.format?.name ?: work.mediaType.shortBadge()
            } else {
                null
            },
            modifier = Modifier
                .coverSharedElement(work.id, CoverSlot.DETAILS)
                .width(HeroCoverWidth)
                .onGloballyPositioned { coords -> onCoverBoundsChanged(coords.boundsInRoot()) }
                .alpha(if (hideCoverForZoom) 0f else 1f)
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onCoverClick),
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = HeroCoverHeight),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier.padding(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = work.title,
                    color = colors.onBackground,
                    style = MaterialTheme.typography.headlineMedium,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )

                Text(
                    text = authorLine,
                    color = colors.muted,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    MetadataPill(
                        label = work.status.displayLabel(),
                        containerColor = colors.surfaceHigh,
                        contentColor = colors.accent,
                        borderColor = colors.borderStrong,
                        trailingIcon = Icons.Rounded.KeyboardArrowDown,
                        onClick = onOpenStatusPicker,
                    )

                    RatingMetadataPill(
                        personalRating = work.personalRating,
                        onClick = onOpenRatingDialog,
                    )
                }
            }

            WorkHeroProgress(
                work = work,
                onClick = onOpenProgressDialog,
            )
        }
    }
}

@Composable
private fun RatingMetadataPill(
    personalRating: Float?,
    onClick: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    val hasRating = personalRating != null
    MetadataPill(
        label = personalRating?.let { "${formatRatingCompact(it)} / 10" } ?: "Rate",
        containerColor = if (hasRating) colors.accent.copy(alpha = 0.14f) else colors.surfaceHigh,
        contentColor = if (hasRating) colors.accent else colors.muted,
        borderColor = if (hasRating) colors.accent.copy(alpha = 0.40f) else colors.border,
        leadingIcon = if (hasRating) Icons.Rounded.Star else Icons.Outlined.StarOutline,
        onClick = onClick,
    )
}

@Composable
private fun WorkHeroProgress(
    work: Work,
    onClick: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    val progress = work.progressPercent.coerceIn(0f, 1f)
    val isCompleted = work.status == ReadingStatus.COMPLETED || progress >= 0.999f
    val barColor = if (isCompleted) colors.verified else colors.accent

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(colors.surfaceLow)
            .border(
                width = 0.75.dp,
                color = if (isCompleted) colors.verified.copy(alpha = 0.35f) else colors.border,
                shape = RoundedCornerShape(10.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = when {
                    isCompleted -> "Completed"
                    !work.currentChapterLabel.isNullOrBlank() -> work.currentChapterLabel!!
                    progress > 0f -> "In progress"
                    else -> "Not started"
                },
                color = if (isCompleted) colors.verified else colors.muted,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "${(progress * 100f).roundToInt()}%",
                    color = if (isCompleted) colors.verified else colors.onSurface,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                )
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = "Edit progress",
                    tint = colors.muted,
                    modifier = Modifier.size(12.dp),
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(CircleShape)
                .background(colors.surfaceHighest),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction = progress)
                    .height(5.dp)
                    .clip(CircleShape)
                    .background(barColor),
            )
        }
    }
}

@Composable
private fun MetadataPill(
    label: String,
    containerColor: Color,
    contentColor: Color,
    borderColor: Color,
    leadingIcon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    onClick: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(999.dp)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(containerColor)
            .border(0.75.dp, borderColor, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(13.dp),
            )
        }
        Text(
            text = label,
            color = contentColor,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.5.sp,
            ),
            maxLines = 1,
        )
        if (trailingIcon != null) {
            Icon(
                imageVector = trailingIcon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}
