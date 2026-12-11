package app.capsa.core.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import java.io.File
import kotlin.math.abs

private data class CoverJacketPalette(
    val topColor: Color,
    val midColor: Color,
    val bottomColor: Color,
    val accentShapeColor: Color,
    val inkColor: Color,
)

private val VibrantCoverPalettes = listOf(
    CoverJacketPalette(Color(0xFFE63946), Color(0xFFD62839), Color(0xFF8C1D40), Color(0xFFFFD166), Color(0xFFFFFBF5)),
    CoverJacketPalette(Color(0xFF1D4ED8), Color(0xFF2563EB), Color(0xFF0F2C7A), Color(0xFF60EFFF), Color(0xFFFFFFFF)),
    CoverJacketPalette(Color(0xFFF59E0B), Color(0xFFEA580C), Color(0xFF9A3412), Color(0xFFFEF08A), Color(0xFFFFFFFF)),
    CoverJacketPalette(Color(0xFF059669), Color(0xFF0D9488), Color(0xFF064E3B), Color(0xFF99F6E4), Color(0xFFFFFFFF)),
    CoverJacketPalette(Color(0xFF7C3AED), Color(0xFF9333EA), Color(0xFF4C1D95), Color(0xFFF0ABFC), Color(0xFFFFFFFF)),
    CoverJacketPalette(Color(0xFF0284C7), Color(0xFF0891B2), Color(0xFF164E63), Color(0xFFBAE6FD), Color(0xFFFFFFFF)),
    CoverJacketPalette(Color(0xFFDB2777), Color(0xFFE11D48), Color(0xFF881337), Color(0xFFFBCFE8), Color(0xFFFFFFFF)),
    CoverJacketPalette(Color(0xFF4F46E5), Color(0xFF6366F1), Color(0xFF1E1B4B), Color(0xFFA5B4FC), Color(0xFFFFFFFF)),
    CoverJacketPalette(Color(0xFFD97706), Color(0xFFB45309), Color(0xFF78350F), Color(0xFFFDE68A), Color(0xFFFFFBEB)),
    CoverJacketPalette(Color(0xFF16A34A), Color(0xFF15803D), Color(0xFF14532D), Color(0xFFBBF7D0), Color(0xFFFFFFFF)),
    CoverJacketPalette(Color(0xFFEF4444), Color(0xFFF97316), Color(0xFFC2410C), Color(0xFFFED7AA), Color(0xFFFFFFFF)),
    CoverJacketPalette(Color(0xFF0EA5E9), Color(0xFF3B82F6), Color(0xFF1D4ED8), Color(0xFFE0F2FE), Color(0xFFFFFFFF)),
)

private fun deterministicCoverPalette(seed: String): CoverJacketPalette {
    var hash = 2166136261L
    for (ch in seed) {
        hash = (hash xor ch.code.toLong()) * 16777619L
    }
    val index = (abs(hash) % VibrantCoverPalettes.size).toInt()
    return VibrantCoverPalettes[index]
}

private fun isDirectCoverUri(path: String): Boolean =
    path.startsWith("content://") ||
        path.startsWith("file://") ||
        path.startsWith("android.resource://")

private fun resolveCoverImageModel(
    coverLocalPath: String?,
    coverRemoteUrl: String?,
): Any? {
    val remoteFallback = coverRemoteUrl?.takeIf { it.isNotBlank() }
    if (coverLocalPath.isNullOrBlank()) {
        return remoteFallback
    }
    if (isDirectCoverUri(coverLocalPath)) {
        return coverLocalPath
    }
    return File(coverLocalPath).takeIf { it.exists() } ?: remoteFallback
}

@Composable
fun CapsaFullCoverImage(
    title: String,
    author: String?,
    coverLocalPath: String?,
    coverRemoteUrl: String?,
    modifier: Modifier = Modifier,
) {
    val imageModel = remember(coverLocalPath, coverRemoteUrl) {
        resolveCoverImageModel(coverLocalPath, coverRemoteUrl)
    }
    var imageFailed by remember(imageModel) { mutableStateOf(false) }

    if (imageModel != null && !imageFailed) {
        AsyncImage(
            model = imageModel,
            contentDescription = title,
            contentScale = ContentScale.Fit,
            onError = { imageFailed = true },
            modifier = modifier,
        )
    } else {
        CapsaCoverArtwork(
            title = title,
            author = author,
            coverLocalPath = null,
            coverRemoteUrl = null,
            formatBadge = null,
            modifier = modifier,
        )
    }
}

@Composable
fun CapsaCoverArtwork(
    title: String,
    author: String?,
    coverLocalPath: String?,
    coverRemoteUrl: String?,
    formatBadge: String?,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    val coverShape = RoundedCornerShape(12.dp)
    val imageModel = remember(coverLocalPath, coverRemoteUrl) {
        resolveCoverImageModel(coverLocalPath, coverRemoteUrl)
    }

    var imageLoaded by remember(imageModel) { mutableStateOf(false) }
    var imageFailed by remember(imageModel) { mutableStateOf(false) }

    val palette = remember(title, author) {
        deterministicCoverPalette("$title|${author.orEmpty()}")
    }

    Box(
        modifier = modifier
            .aspectRatio(2f / 3f, matchHeightConstraintsFirst = false)
            .clip(coverShape)
            .border(
                width = 0.75.dp,
                color = colors.border.copy(alpha = 0.85f),
                shape = coverShape,
            ),
    ) {
        if (!imageLoaded || imageModel == null || imageFailed) {
            EditorialFallbackCover(
                title = title,
                author = author,
                palette = palette,
                modifier = Modifier.fillMaxSize(),
            )
        }

        if (imageModel != null && !imageFailed) {
            val context = LocalContext.current
            // Same key for every size, so a cover already decoded elsewhere (e.g. the library grid)
            // shows instantly as a placeholder while the details-size version loads.
            val request = remember(imageModel, context) {
                val cacheKey = "capsa-cover:$imageModel"
                ImageRequest.Builder(context)
                    .data(imageModel)
                    .memoryCacheKey(cacheKey)
                    .placeholderMemoryCacheKey(cacheKey)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                onSuccess = { imageLoaded = true },
                onError = { imageFailed = true },
                modifier = Modifier.fillMaxSize(),
            )
        }

        if (!formatBadge.isNullOrBlank()) {
            CoverFormatBadge(
                formatBadge = formatBadge,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp),
            )
        }
    }
}

@Composable
private fun CoverFormatBadge(
    formatBadge: String,
    modifier: Modifier = Modifier,
) {
    val badgeShape = RoundedCornerShape(6.dp)
    Box(
        modifier = modifier
            .clip(badgeShape)
            .background(Color(0xCC09090B))
            .border(
                width = 0.5.dp,
                color = Color.White.copy(alpha = 0.20f),
                shape = badgeShape,
            )
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text = formatBadge.uppercase(),
            color = Color(0xFFFAFAFA),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 9.5.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace,
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun EditorialFallbackCover(
    title: String,
    author: String?,
    palette: CoverJacketPalette,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.background(
            brush = Brush.linearGradient(
                colors = listOf(
                    palette.topColor,
                    palette.midColor,
                    palette.bottomColor,
                ),
            ),
        ),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Subtle book-spine crease highlight along the left edge
            drawRect(
                brush = Brush.horizontalGradient(
                    0.0f to Color.Black.copy(alpha = 0.20f),
                    0.06f to Color.White.copy(alpha = 0.22f),
                    0.12f to Color.Transparent,
                ),
                size = size,
            )

            // Crisp editorial geometric halo in top-right quadrant
            drawCircle(
                color = palette.accentShapeColor.copy(alpha = 0.24f),
                radius = w * 0.44f,
                center = Offset(x = w * 0.82f, y = h * 0.22f),
            )
            drawCircle(
                color = palette.accentShapeColor.copy(alpha = 0.14f),
                radius = w * 0.28f,
                center = Offset(x = w * 0.22f, y = h * 0.86f),
            )

            // Fine horizontal editorial rule near the bottom
            val ruleY = h * 0.72f
            drawLine(
                color = palette.inkColor.copy(alpha = 0.35f),
                start = Offset(x = w * 0.12f, y = ruleY),
                end = Offset(x = w * 0.88f, y = ruleY),
                strokeWidth = 1.5f,
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 12.dp, end = 10.dp, top = 14.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top editorial edition mark
            Box(
                modifier = Modifier
                    .width(22.dp)
                    .height(3.dp)
                    .clip(CircleShape)
                    .background(palette.accentShapeColor.copy(alpha = 0.90f)),
            )

            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = title.ifBlank { "Untitled" },
                    color = palette.inkColor,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp,
                        lineHeight = 17.sp,
                        letterSpacing = (-0.2).sp,
                        shadow = Shadow(
                            color = Color.Black.copy(alpha = 0.32f),
                            offset = Offset(0f, 1.5f),
                            blurRadius = 4f,
                        ),
                    ),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!author.isNullOrBlank()) {
                    Text(
                        text = author,
                        color = palette.inkColor.copy(alpha = 0.86f),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 10.sp,
                            lineHeight = 13.sp,
                            letterSpacing = 0.3.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
