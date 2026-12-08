package app.capsa.feature.reader.image.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private val PaperWhite = Color(0xFFF3F1EB)
private val InkBlack = Color(0xFF0E0E10)
private val InkMid = Color(0xFF3E3E44)
private val InkWash = Color(0xFFD5D2C9)
private val SkyMist = Color(0xFFBDBAB0)

/**
 * Stylized high-contrast monochrome samurai manga page preview used when a library entry
 * does not yet have a local CBZ file linked. Responds directly to [autoCropMargins].
 */
@Composable
internal fun SampleSamuraiMangaPage(
    pageIndex: Int,
    totalPages: Int,
    workTitle: String,
    chapterTitle: String,
    autoCropMargins: Boolean,
    modifier: Modifier = Modifier,
) {
    val outerMargin = if (autoCropMargins) 0.dp else 14.dp
    val variant = pageIndex % 4
    val dialogueLines = remember {
        listOf(
            "The blade does not strike until the mind is still.",
            "Wind moves through the bamboo. Only the shadow stays.",
            "Ten thousand swings—yet a single breath decides.",
            "He walked the mountain road alone before dawn.",
            "Do you hear it? Rain on steel.",
            "Strength without restraint is only noise.",
        )
    }
    val sfxGlyphs = remember { listOf("ザッ", "スッ", "ゴゴ", "バン") }
    val quote = dialogueLines[pageIndex % dialogueLines.size]
    val sfx = sfxGlyphs[variant]

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .aspectRatio(0.707f, matchHeightConstraintsFirst = false)
                .fillMaxSize()
                .background(PaperWhite)
                .padding(outerMargin),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawSampleMangaLayout(variant = variant, pageIndex = pageIndex)
            }

            Text(
                text = sfx,
                color = InkBlack.copy(alpha = 0.88f),
                style = MaterialTheme.typography.headlineLarge.copy(
                    fontWeight = FontWeight.Black,
                    fontSize = 26.sp,
                    letterSpacing = 2.sp,
                ),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 18.dp, end = 14.dp)
                    .background(PaperWhite.copy(alpha = 0.85f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )

            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 14.dp, end = 48.dp, bottom = 22.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(PaperWhite.copy(alpha = 0.96f))
                    .border(1.5.dp, InkBlack, RoundedCornerShape(18.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Text(
                    text = quote,
                    color = InkBlack,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        letterSpacing = (-0.1).sp,
                    ),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (!autoCropMargins) {
                Text(
                    text = "${pageIndex + 1} / $totalPages · $workTitle · $chapterTitle",
                    color = InkMid.copy(alpha = 0.72f),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 6.dp, bottom = 2.dp),
                )
            }
        }
    }
}

private fun DrawScope.drawSampleMangaLayout(variant: Int, pageIndex: Int) {
    val w = size.width
    val h = size.height
    val gutter = min(w, h) * 0.022f
    val strokeW = max(2.2f, w * 0.006f)

    when (variant) {
        0 -> drawClassicFourPanelPage(w, h, gutter, strokeW, pageIndex)
        1 -> {
            drawPanelFrame(0f, 0f, w, h, strokeW)
            drawSpeedlineSplashInk(0f, 0f, w, h)
        }
        2 -> drawRtlVerticalBladePage(w, h, gutter, strokeW, pageIndex)
        else -> drawThreeTierStripPage(w, h, gutter, strokeW, pageIndex)
    }
}

private fun DrawScope.drawClassicFourPanelPage(
    w: Float,
    h: Float,
    gutter: Float,
    strokeW: Float,
    pageIndex: Int,
) {
    val topH = h * 0.34f
    drawPanelFrame(0f, 0f, w, topH, strokeW)
    drawNightMountainInk(0f, 0f, w, topH, pageIndex)

    val midY = topH + gutter
    val midH = h * 0.34f
    val leftW = w * 0.44f
    drawPanelFrame(0f, midY, leftW, midH, strokeW)
    drawBambooForestInk(0f, midY, leftW, midH)

    val rightX = leftW + gutter
    val rightW = w - rightX
    drawPanelFrame(rightX, midY, rightW, midH, strokeW)
    drawKatanaSlashInk(rightX, midY, rightW, midH)

    val botY = midY + midH + gutter
    drawPanelFrame(0f, botY, w, h - botY, strokeW)
    drawDuelStanceInk(0f, botY, w, h - botY)
}

private fun DrawScope.drawRtlVerticalBladePage(
    w: Float,
    h: Float,
    gutter: Float,
    strokeW: Float,
    pageIndex: Int,
) {
    val leftW = w * 0.50f
    val rightX = leftW + gutter
    val p1H = h * 0.47f
    drawPanelFrame(0f, 0f, leftW, p1H, strokeW)
    drawBambooForestInk(0f, 0f, leftW, p1H)

    val p2Y = p1H + gutter
    drawPanelFrame(0f, p2Y, leftW, h - p2Y, strokeW)
    drawNightMountainInk(0f, p2Y, leftW, h - p2Y, pageIndex + 3)

    drawPanelFrame(rightX, 0f, w - rightX, h, strokeW)
    drawKatanaSlashInk(rightX, 0f, w - rightX, h)
}

private fun DrawScope.drawThreeTierStripPage(
    w: Float,
    h: Float,
    gutter: Float,
    strokeW: Float,
    pageIndex: Int,
) {
    val tierH = (h - gutter * 2f) / 3f
    drawPanelFrame(0f, 0f, w, tierH, strokeW)
    drawNightMountainInk(0f, 0f, w, tierH, pageIndex + 1)

    val y2 = tierH + gutter
    drawPanelFrame(0f, y2, w, tierH, strokeW)
    drawKatanaSlashInk(0f, y2, w, tierH)

    val y3 = y2 + tierH + gutter
    drawPanelFrame(0f, y3, w, tierH, strokeW)
    drawDuelStanceInk(0f, y3, w, tierH)
}

private fun DrawScope.drawPanelFrame(x: Float, y: Float, w: Float, h: Float, strokeWidth: Float) {
    drawRect(InkBlack, Offset(x, y), Size(w, h), style = Stroke(width = strokeWidth))
}

private fun DrawScope.drawNightMountainInk(x: Float, y: Float, w: Float, h: Float, seed: Int) {
    drawRect(
        brush = Brush.verticalGradient(listOf(InkBlack, InkMid, SkyMist), y, y + h),
        topLeft = Offset(x, y),
        size = Size(w, h),
    )
    val moonX = x + w * (0.22f + (seed % 3) * 0.25f)
    drawCircle(PaperWhite, min(w, h) * 0.14f, Offset(moonX, y + h * 0.30f))

    drawMountainRidge(
        x = x,
        y = y,
        w = w,
        h = h,
        peaks = listOf(0f to 0.62f, 0.28f to 0.44f, 0.56f to 0.66f, 0.82f to 0.38f, 1f to 0.56f),
        color = InkBlack.copy(alpha = 0.82f),
    )
    drawMountainRidge(
        x = x,
        y = y,
        w = w,
        h = h,
        peaks = listOf(0f to 0.78f, 0.38f to 0.62f, 0.72f to 0.76f, 1f to 0.64f),
        color = InkBlack,
    )
}

private fun DrawScope.drawMountainRidge(
    x: Float,
    y: Float,
    w: Float,
    h: Float,
    peaks: List<Pair<Float, Float>>,
    color: Color,
) {
    val path = Path().apply {
        moveTo(x, y + h)
        peaks.forEach { (px, py) -> lineTo(x + w * px, y + h * py) }
        lineTo(x + w, y + h)
        close()
    }
    drawPath(path, color = color)
}

private fun DrawScope.drawBambooForestInk(x: Float, y: Float, w: Float, h: Float) {
    drawRect(InkWash, Offset(x, y), Size(w, h))

    val step = max(10f, w / 16f)
    var py = y + step * 0.5f
    while (py < y + h) {
        var px = x + step * 0.5f
        while (px < x + w) {
            drawCircle(InkBlack.copy(alpha = 0.12f), 1.3f, Offset(px, py))
            px += step
        }
        py += step
    }

    val stalks = listOf(0.18f to 0.032f, 0.42f to 0.048f, 0.70f to 0.026f, 0.86f to 0.040f)
    stalks.forEachIndexed { idx, (ratioX, widthRatio) ->
        val sx = x + w * ratioX
        val sw = w * widthRatio
        val tilt = if (idx % 2 == 0) w * 0.04f else -w * 0.03f
        drawLine(
            color = InkBlack.copy(alpha = if (idx % 2 == 0) 0.92f else 0.58f),
            start = Offset(sx, y + h),
            end = Offset(sx + tilt, y),
            strokeWidth = sw,
        )
        for (node in 1..3) {
            val ny = y + h * (node * 0.25f)
            val nx = sx + tilt * (1f - node * 0.25f)
            drawLine(InkWash, Offset(nx - sw * 0.6f, ny), Offset(nx + sw * 0.6f, ny), 2f)
        }
    }
}

private fun DrawScope.drawKatanaSlashInk(x: Float, y: Float, w: Float, h: Float) {
    drawRect(InkBlack, Offset(x, y), Size(w, h))

    for (i in 0..14) {
        val t = i / 14f
        drawLine(
            color = PaperWhite.copy(alpha = if (i % 3 == 0) 0.42f else 0.16f),
            start = Offset(x + w * (t * 0.6f), y + h),
            end = Offset(x + w, y + h * (1f - t * 0.85f)),
            strokeWidth = if (i % 3 == 0) 2.5f else 1.2f,
        )
    }

    val bladeArc = Path().apply {
        moveTo(x + w * 0.08f, y + h * 0.82f)
        quadraticTo(x + w * 0.48f, y + h * 0.34f, x + w * 0.92f, y + h * 0.14f)
        quadraticTo(x + w * 0.56f, y + h * 0.44f, x + w * 0.16f, y + h * 0.88f)
        close()
    }
    drawPath(bladeArc, color = PaperWhite)
    drawLine(InkMid, Offset(x + w * 0.12f, y + h * 0.84f), Offset(x + w * 0.88f, y + h * 0.18f), 1.6f)
}

private fun DrawScope.drawDuelStanceInk(x: Float, y: Float, w: Float, h: Float) {
    drawRect(
        brush = Brush.verticalGradient(listOf(PaperWhite, InkWash), y, y + h),
        topLeft = Offset(x, y),
        size = Size(w, h),
    )
    val horizonY = y + h * 0.72f
    drawRect(InkBlack, Offset(x, horizonY), Size(w, h - (horizonY - y)))

    val cx = x + w * 0.62f
    val headY = horizonY - h * 0.36f
    val kasa = Path().apply {
        moveTo(cx - w * 0.13f, headY + h * 0.04f)
        lineTo(cx, headY - h * 0.08f)
        lineTo(cx + w * 0.13f, headY + h * 0.04f)
        close()
    }
    drawPath(kasa, color = InkBlack)

    val cloak = Path().apply {
        moveTo(cx - w * 0.06f, headY + h * 0.04f)
        lineTo(cx + w * 0.05f, headY + h * 0.04f)
        lineTo(cx + w * 0.10f, horizonY + 2f)
        lineTo(cx - w * 0.12f, horizonY + 2f)
        close()
    }
    drawPath(cloak, color = InkBlack)

    drawLine(
        color = InkBlack,
        start = Offset(cx - w * 0.22f, horizonY - h * 0.12f),
        end = Offset(cx + w * 0.14f, horizonY - h * 0.20f),
        strokeWidth = max(3f, h * 0.025f),
        cap = StrokeCap.Round,
    )
}

private fun DrawScope.drawSpeedlineSplashInk(x: Float, y: Float, w: Float, h: Float) {
    drawRect(PaperWhite, Offset(x, y), Size(w, h))
    val center = Offset(x + w * 0.52f, y + h * 0.44f)
    val outerR = max(w, h) * 0.95f
    val innerR = min(w, h) * 0.24f

    for (deg in 0 until 360 step 5) {
        val rad = Math.toRadians(deg.toDouble())
        val cosA = cos(rad).toFloat()
        val sinA = sin(rad).toFloat()
        val rStart = innerR * (0.85f + ((deg * 7) % 5) * 0.09f)
        drawLine(
            color = if (deg % 15 == 0) InkBlack else InkMid.copy(alpha = 0.55f),
            start = Offset(center.x + cosA * rStart, center.y + sinA * rStart),
            end = Offset(center.x + cosA * outerR, center.y + sinA * outerR),
            strokeWidth = if (deg % 15 == 0) 2.6f else 1.2f,
        )
    }

    drawCircle(InkBlack, innerR * 0.72f, center, style = Stroke(width = max(4f, w * 0.015f)))
    drawLine(
        color = InkBlack,
        start = Offset(center.x - innerR * 1.15f, center.y + innerR * 0.75f),
        end = Offset(center.x + innerR * 1.15f, center.y - innerR * 0.75f),
        strokeWidth = max(6f, w * 0.024f),
        cap = StrokeCap.Round,
    )
}
