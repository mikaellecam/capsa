package app.capsa.feature.reader.image.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.max

private val ObsidianVoid = Color(0xFF06060A)
private val AbyssIndigo = Color(0xFF121024)
private val MonarchViolet = Color(0xFF7C3AED)
private val ArcCyan = Color(0xFF38BDF8)
private val BossCrimson = Color(0xFFEF4444)
private val EmberGold = Color(0xFFF59E0B)
private val RiftCoreWhite = Color(0xFFE0F2FE)
private val SilhouetteInk = Color(0xFF040407)
private val PillarShadow = Color(0xFF0A0A10)
private val SystemPanelFill = Color(0xFF0A1628)
private val CaptionSurface = Color(0xEB0B0B10)
private val CaptionText = Color(0xFFFAFAFA)
private val SystemTitleText = Color(0xFFF8FAFC)
private val SystemSubText = Color(0xFF94A3B8)

/**
 * Rich, gapless dark-fantasy vertical webtoon panels rendered natively when viewing an entry
 * without a linked local CBZ file. Consecutive strips share obsidian edge tones and flowing
 * energy trails so there is zero visible seam between items.
 */
@Composable
internal fun SampleDarkFantasyWebtoonStrip(
    stripIndex: Int,
    totalStrips: Int,
    workTitle: String,
    episodeTitle: String,
    sidePaddingDp: Int,
    modifier: Modifier = Modifier,
) {
    val variant = stripIndex % 4
    val captions = remember {
        listOf(
            "The air inside the Red Gate dropped below freezing.",
            "Every shadow along the stone pillars leaned toward him.",
            "\"Arise.\"",
            "A blue holographic frame fractured the silence.",
            "Steel met dark mana—sparks cascaded down the stairwell.",
            "Beyond the obsidian throne, twin eyes opened in the dark.",
        )
    }
    val caption = captions[stripIndex % captions.size]

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = sidePaddingDp.dp)
            .height(520.dp)
            .background(ObsidianVoid),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawWebtoonBackdrop()
            when (variant) {
                0 -> drawRiftGateScene()
                1 -> drawMonarchSlashScene(stripIndex)
                2 -> drawBossChamberScene()
                else -> drawHolographicGridScene()
            }
        }

        if (variant == 3) {
            SystemNotificationOverlay(
                workTitle = workTitle,
                episodeTitle = episodeTitle,
                stripIndex = stripIndex,
                totalStrips = totalStrips,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 148.dp, start = 48.dp, end = 48.dp),
            )
        }

        WebtoonCaptionBox(
            caption = caption,
            isBossVariant = variant == 2,
            modifier = Modifier
                .align(if (stripIndex % 2 == 0) Alignment.BottomStart else Alignment.TopEnd)
                .padding(horizontal = 20.dp, vertical = 28.dp),
        )
    }
}

@Composable
private fun SystemNotificationOverlay(
    workTitle: String,
    episodeTitle: String,
    stripIndex: Int,
    totalStrips: Int,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = "[ SYSTEM NOTIFICATION ]",
            color = ArcCyan,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.4.sp,
            ),
        )
        Text(
            text = "$workTitle · $episodeTitle",
            color = SystemTitleText,
            style = MaterialTheme.typography.titleSmall,
            textAlign = TextAlign.Center,
        )
        Text(
            text = "Panel ${stripIndex + 1} of $totalStrips · Quest objective updated.",
            color = SystemSubText,
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun WebtoonCaptionBox(
    caption: String,
    isBossVariant: Boolean,
    modifier: Modifier = Modifier,
) {
    val borderColor = if (isBossVariant) BossCrimson.copy(alpha = 0.55f) else ArcCyan.copy(alpha = 0.45f)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(CaptionSurface)
            .border(width = 1.dp, color = borderColor, shape = RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text(
            text = caption,
            color = CaptionText,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = if (caption.startsWith("\"")) FontWeight.Bold else FontWeight.Normal,
            ),
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun DrawScope.drawWebtoonBackdrop() {
    drawRect(
        brush = Brush.verticalGradient(
            0.0f to ObsidianVoid,
            0.22f to AbyssIndigo,
            0.78f to AbyssIndigo,
            1.0f to ObsidianVoid,
        ),
        size = size,
    )
    val threadX = size.width * 0.50f
    drawLine(
        brush = Brush.verticalGradient(
            colors = listOf(
                MonarchViolet.copy(alpha = 0.25f),
                ArcCyan.copy(alpha = 0.55f),
                MonarchViolet.copy(alpha = 0.25f),
            ),
        ),
        start = Offset(threadX, 0f),
        end = Offset(threadX, size.height),
        strokeWidth = 2.5f,
    )
}

private fun DrawScope.drawRiftGateScene() {
    val w = size.width
    val h = size.height
    val gateCenter = Offset(w * 0.5f, h * 0.46f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                ArcCyan.copy(alpha = 0.65f),
                MonarchViolet.copy(alpha = 0.35f),
                Color.Transparent,
            ),
            center = gateCenter,
            radius = w * 0.46f,
        ),
        radius = w * 0.46f,
        center = gateCenter,
    )
    drawOval(
        brush = Brush.verticalGradient(colors = listOf(RiftCoreWhite, ArcCyan, MonarchViolet)),
        topLeft = Offset(gateCenter.x - w * 0.16f, gateCenter.y - h * 0.22f),
        size = Size(w * 0.32f, h * 0.44f),
    )
    drawOval(
        color = ObsidianVoid.copy(alpha = 0.72f),
        topLeft = Offset(gateCenter.x - w * 0.10f, gateCenter.y - h * 0.16f),
        size = Size(w * 0.20f, h * 0.32f),
    )

    val hunterBaseY = h * 0.86f
    val cloak = Path().apply {
        moveTo(w * 0.50f, hunterBaseY - h * 0.18f)
        lineTo(w * 0.59f, hunterBaseY)
        lineTo(w * 0.41f, hunterBaseY)
        close()
    }
    drawPath(cloak, color = SilhouetteInk)
    drawCircle(
        color = SilhouetteInk,
        radius = w * 0.036f,
        center = Offset(w * 0.50f, hunterBaseY - h * 0.21f),
    )
}

private fun DrawScope.drawMonarchSlashScene(stripIndex: Int) {
    val w = size.width
    val h = size.height
    for (i in 0..8) {
        val yPos = h * (0.12f + i * 0.09f)
        drawLine(
            color = MonarchViolet.copy(alpha = if (i % 2 == 0) 0.45f else 0.18f),
            start = Offset(0f, yPos + h * 0.12f),
            end = Offset(w, yPos - h * 0.06f),
            strokeWidth = if (i % 2 == 0) 3.5f else 1.5f,
        )
    }

    val slashPath = Path().apply {
        moveTo(w * 0.08f, h * 0.76f)
        quadraticTo(w * 0.52f, h * 0.42f, w * 0.94f, h * 0.20f)
        quadraticTo(w * 0.58f, h * 0.52f, w * 0.14f, h * 0.82f)
        close()
    }
    drawPath(
        path = slashPath,
        brush = Brush.linearGradient(colors = listOf(MonarchViolet, ArcCyan, Color.White)),
    )

    for (i in 0..14) {
        val ex = w * ((i * 29 + stripIndex * 13) % 90 + 5) / 100f
        val ey = h * ((i * 41 + 17) % 86 + 7) / 100f
        val emberColor = if (i % 2 == 0) ArcCyan else MonarchViolet
        drawCircle(
            color = emberColor.copy(alpha = 0.75f),
            radius = (2 + (i % 4)).toFloat(),
            center = Offset(ex, ey),
        )
    }
}

private fun DrawScope.drawBossChamberScene() {
    val w = size.width
    val h = size.height
    drawRect(PillarShadow, topLeft = Offset(w * 0.06f, 0f), size = Size(w * 0.14f, h))
    drawRect(PillarShadow, topLeft = Offset(w * 0.80f, 0f), size = Size(w * 0.14f, h))

    listOf(Offset(w * 0.37f, h * 0.42f), Offset(w * 0.63f, h * 0.42f)).forEach { eye ->
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(BossCrimson.copy(alpha = 0.55f), Color.Transparent),
                center = eye,
                radius = w * 0.18f,
            ),
            radius = w * 0.18f,
            center = eye,
        )
        drawOval(
            color = EmberGold,
            topLeft = Offset(eye.x - w * 0.07f, eye.y - h * 0.016f),
            size = Size(w * 0.14f, h * 0.032f),
        )
        drawOval(
            color = Color.White,
            topLeft = Offset(eye.x - w * 0.03f, eye.y - h * 0.008f),
            size = Size(w * 0.06f, h * 0.016f),
        )
    }
}

private fun DrawScope.drawHolographicGridScene() {
    val w = size.width
    val h = size.height
    val gridStep = max(28f, w / 10f)
    var gx = 0f
    while (gx <= w) {
        drawLine(
            color = ArcCyan.copy(alpha = 0.08f),
            start = Offset(gx, h * 0.12f),
            end = Offset(gx, h * 0.88f),
            strokeWidth = 1f,
        )
        gx += gridStep
    }
    var gy = h * 0.12f
    while (gy <= h * 0.88f) {
        drawLine(
            color = ArcCyan.copy(alpha = 0.08f),
            start = Offset(0f, gy),
            end = Offset(w, gy),
            strokeWidth = 1f,
        )
        gy += gridStep
    }

    drawRoundRect(
        color = ArcCyan.copy(alpha = 0.42f),
        topLeft = Offset(w * 0.12f, h * 0.24f),
        size = Size(w * 0.76f, h * 0.34f),
        cornerRadius = CornerRadius(18f, 18f),
        style = Stroke(width = 2.4f),
    )
    drawRoundRect(
        color = SystemPanelFill.copy(alpha = 0.78f),
        topLeft = Offset(w * 0.12f, h * 0.24f),
        size = Size(w * 0.76f, h * 0.34f),
        cornerRadius = CornerRadius(18f, 18f),
    )
}
