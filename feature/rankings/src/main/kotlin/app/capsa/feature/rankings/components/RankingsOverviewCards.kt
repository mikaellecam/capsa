package app.capsa.feature.rankings.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.HorizontalDivider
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
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.model.Work
import app.capsa.feature.rankings.TierBucket
import app.capsa.feature.rankings.formatScore

@Composable
internal fun TierListFavoritesCard(
    buckets: List<TierBucket>,
    useFiveStarScale: Boolean,
    onOpenWork: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    val cardShape = RoundedCornerShape(16.dp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(colors.surface)
            .border(1.dp, colors.border, cardShape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "2026 Favorites",
                    color = colors.onSurface,
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "Personal cross-medium tier list",
                    color = colors.muted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.surfaceHigh)
                    .border(0.75.dp, colors.border, RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Text(
                    text = "TIER LIST",
                    color = colors.muted,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .border(1.dp, colors.border, RoundedCornerShape(12.dp)),
        ) {
            buckets.forEachIndexed { index, bucket ->
                TierBucketRow(
                    bucket = bucket,
                    useFiveStarScale = useFiveStarScale,
                    onOpenWork = onOpenWork,
                )
                if (index < buckets.lastIndex) {
                    HorizontalDivider(color = colors.border, thickness = 1.dp)
                }
            }
        }
    }
}

@Composable
private fun TierBucketRow(
    bucket: TierBucket,
    useFiveStarScale: Boolean,
    onOpenWork: (String) -> Unit,
) {
    val colors = LocalCapsaColors.current
    val tierAccent = when (bucket.label) {
        "S" -> colors.accent
        "A" -> colors.onSurface.copy(alpha = 0.80f)
        else -> colors.muted
    }
    val tierTextOnFill = if (bucket.label == "S") colors.onAccent else colors.background

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surfaceLow)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .width(38.dp)
                .height(66.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(tierAccent),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = bucket.label,
                color = tierTextOnFill,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                ),
            )
        }

        if (bucket.works.isEmpty()) {
            Text(
                text = "No works in ${bucket.label}-tier (${bucket.subtitle})",
                color = colors.muted,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        } else {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                bucket.works.forEach { work ->
                    TierCoverThumbnail(
                        work = work,
                        useFiveStarScale = useFiveStarScale,
                        onClick = { onOpenWork(work.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun TierCoverThumbnail(
    work: Work,
    useFiveStarScale: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .width(46.dp)
            .clickable(onClick = onClick),
    ) {
        CapsaCoverArtwork(
            title = work.title,
            author = work.authors.firstOrNull(),
            coverLocalPath = work.coverLocalPath,
            coverRemoteUrl = work.coverRemoteUrl,
            formatBadge = null,
            modifier = Modifier.fillMaxWidth(),
        )
        work.personalRating?.let { score ->
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(3.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.Black.copy(alpha = 0.85f))
                    .padding(horizontal = 4.dp, vertical = 1.dp),
            ) {
                Text(
                    text = formatScore(score, useFiveStarScale),
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 8.5.sp,
                        lineHeight = 10.sp,
                    ),
                )
            }
        }
    }
}

@Composable
internal fun NextReadsWishlistCard(
    wishlistWorks: List<Work>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    val shape = RoundedCornerShape(16.dp)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surface)
            .border(1.dp, colors.border, shape)
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.surfaceHigh)
                .border(0.75.dp, colors.border, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.BookmarkBorder,
                contentDescription = "Next Reads",
                tint = colors.accent,
                modifier = Modifier.size(22.dp),
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = "Next Reads Wishlist",
                color = colors.onSurface,
                style = MaterialTheme.typography.titleSmall,
            )
            val wishlistSummary = if (wishlistWorks.isEmpty()) {
                "Queue upcoming books, manga & webtoons"
            } else {
                val previewTitles = wishlistWorks.take(2).joinToString(", ") { it.title }
                "${wishlistWorks.size} queued · $previewTitles"
            }
            Text(
                text = wishlistSummary,
                color = colors.muted,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (wishlistWorks.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                wishlistWorks.take(3).forEach { work ->
                    CapsaCoverArtwork(
                        title = work.title,
                        author = work.authors.firstOrNull(),
                        coverLocalPath = work.coverLocalPath,
                        coverRemoteUrl = work.coverRemoteUrl,
                        formatBadge = null,
                        modifier = Modifier.width(26.dp),
                    )
                }
            }
        }

        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = "Open Next Reads",
            tint = colors.muted,
            modifier = Modifier.size(20.dp),
        )
    }
}
