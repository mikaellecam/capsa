package app.capsa.feature.reader.book.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import app.capsa.core.designsystem.LocalNightModeController
import app.capsa.core.model.ReaderNightModeConfig
import kotlinx.coroutines.delay
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

internal val NightModeAmberColor = Color(0xFFE8A952)

private const val GREEN_REDUCTION = 0.14f
private const val BLUE_REDUCTION = 0.44f
private const val MIN_ACTIVE_WARMTH = 0.001f
private const val NIGHT_SCHEDULE_TICK_MS = 30_000L

internal data class ReaderNightModeState(
    val isActive: Boolean,
    val isPreviewingWarmth: Boolean,
    val animatedWarmth: Float,
    val toggle: () -> Unit,
    val previewWarmth: (Float) -> Unit,
    val commitWarmth: (Float) -> Unit,
    val cancelPreview: () -> Unit,
)

@Composable
internal fun rememberReaderNightModeState(
    config: ReaderNightModeConfig,
    isNightSheetOpen: Boolean,
    onUpdateNightMode: ((ReaderNightModeConfig) -> ReaderNightModeConfig) -> Unit,
): ReaderNightModeState {
    val appController = LocalNightModeController.current
    if (appController != null) {
        LaunchedEffect(isNightSheetOpen) {
            if (!isNightSheetOpen) {
                appController.cancelPreview()
            }
        }
        return ReaderNightModeState(
            isActive = appController.isActive,
            isPreviewingWarmth = appController.isPreviewingWarmth && isNightSheetOpen,
            animatedWarmth = appController.animatedWarmth,
            toggle = appController.toggle,
            previewWarmth = appController.previewWarmth,
            commitWarmth = appController.commitWarmth,
            cancelPreview = appController.cancelPreview,
        )
    }

    var nowMinutesOfDay by remember { mutableIntStateOf(currentMinutesOfDay()) }
    var scheduleOverride by remember { mutableStateOf<Pair<Boolean, Boolean>?>(null) }
    var warmthPreview by remember { mutableStateOf<Float?>(null) }

    LaunchedEffect(config.scheduleEnabled) {
        nowMinutesOfDay = currentMinutesOfDay()
        while (config.scheduleEnabled) {
            delay(NIGHT_SCHEDULE_TICK_MS)
            nowMinutesOfDay = currentMinutesOfDay()
        }
    }
    LaunchedEffect(isNightSheetOpen) {
        if (!isNightSheetOpen) {
            warmthPreview = null
        }
    }

    val inSchedule = config.isWithinSchedule(nowMinutesOfDay)
    val activeOverride = scheduleOverride?.takeIf { it.first == inSchedule }?.second
    val isPreviewing = warmthPreview != null && isNightSheetOpen
    val isActive = isPreviewing || config.isActiveAt(nowMinutesOfDay, activeOverride)
    val targetWarmth = when {
        isPreviewing -> warmthPreview ?: config.warmth
        isActive -> config.warmth
        else -> 0f
    }
    val animatedWarmth by animateFloatAsState(
        targetValue = targetWarmth,
        animationSpec = tween(durationMillis = if (isPreviewing) 0 else 220),
        label = "readerNightWarmth",
    )

    return ReaderNightModeState(
        isActive = isActive,
        isPreviewingWarmth = isPreviewing,
        animatedWarmth = animatedWarmth,
        toggle = {
            if (config.scheduleEnabled) {
                scheduleOverride = inSchedule to !isActive
            } else {
                onUpdateNightMode { it.copy(enabled = !it.enabled) }
            }
        },
        previewWarmth = { warmth -> warmthPreview = warmth },
        commitWarmth = { warmth ->
            warmthPreview = null
            if (config.scheduleEnabled && !isActive) {
                scheduleOverride = inSchedule to true
            }
            onUpdateNightMode { current ->
                current.copy(
                    warmth = warmth,
                    enabled = if (current.scheduleEnabled) current.enabled else true,
                )
            }
        },
        cancelPreview = { warmthPreview = null },
    )
}

internal fun applyWarmthToColor(color: Color, warmth: Float): Color {
    val w = warmth.coerceIn(0f, 1f)
    if (w <= MIN_ACTIVE_WARMTH) return color
    return Color(
        red = color.red,
        green = (color.green * (1f - GREEN_REDUCTION * w)).coerceIn(0f, 1f),
        blue = (color.blue * (1f - BLUE_REDUCTION * w)).coerceIn(0f, 1f),
        alpha = color.alpha,
    )
}

internal fun applyWarmthToHex(hex: String, warmth: Float): String {
    val w = warmth.coerceIn(0f, 1f)
    if (w <= MIN_ACTIVE_WARMTH) return hex
    val clean = hex.trim().removePrefix("#")
    if (clean.length != 6) return hex
    val rgb = clean.toIntOrNull(16) ?: return hex
    val r = (rgb shr 16) and 0xFF
    val g = ((rgb shr 8) and 0xFF)
    val b = rgb and 0xFF
    val outG = (g * (1f - GREEN_REDUCTION * w)).roundToInt().coerceIn(0, 255)
    val outB = (b * (1f - BLUE_REDUCTION * w)).roundToInt().coerceIn(0, 255)
    return "#%02X%02X%02X".format(Locale.ROOT, r, outG, outB)
}

internal fun buildNightModeColorFilter(warmth: Float): ColorFilter? {
    val w = warmth.coerceIn(0f, 1f)
    if (w <= MIN_ACTIVE_WARMTH) return null
    val gScale = 1f - GREEN_REDUCTION * w
    val bScale = 1f - BLUE_REDUCTION * w
    return ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                1f, 0f, 0f, 0f, 0f,
                0f, gScale, 0f, 0f, 0f,
                0f, 0f, bScale, 0f, 0f,
                0f, 0f, 0f, 1f, 0f,
            ),
        ),
    )
}

internal fun buildNightModeImageFilterCss(warmth: Float): String {
    val w = warmth.coerceIn(0f, 1f)
    if (w <= MIN_ACTIVE_WARMTH) return "none"
    val sepia = (0.42f * w).coerceIn(0f, 0.6f)
    val brightness = (1f - 0.14f * w).coerceIn(0.75f, 1f)
    return "sepia(%.2f) brightness(%.2f)".format(Locale.ROOT, sepia, brightness)
}

internal fun currentMinutesOfDay(): Int {
    val cal = Calendar.getInstance()
    return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
}

internal fun formatMinutesOfDay(minutesOfDay: Int): String {
    val clamped = ((minutesOfDay % (24 * 60)) + 24 * 60) % (24 * 60)
    val hours = clamped / 60
    val minutes = clamped % 60
    return "%02d:%02d".format(Locale.ROOT, hours, minutes)
}
