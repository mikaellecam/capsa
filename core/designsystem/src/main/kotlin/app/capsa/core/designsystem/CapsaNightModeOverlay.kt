package app.capsa.core.designsystem

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import app.capsa.core.model.ReaderNightModeConfig
import kotlinx.coroutines.delay
import java.util.Calendar

private const val SCHEDULE_TICK_MS = 30_000L
private const val WARM_AMBER_BASE_ALPHA = 0.04f
private const val WARM_AMBER_MAX_DELTA = 0.24f
private const val WARM_DIM_MAX_ALPHA = 0.12f
private val WarmOverlayAmber = Color(0xFFFF8A1A)
private val WarmOverlayDim = Color(0xFF140900)

data class NightModeOverlayController(
    val isActive: Boolean,
    val isPreviewingWarmth: Boolean,
    val animatedWarmth: Float,
    val toggle: () -> Unit,
    val previewWarmth: (Float) -> Unit,
    val commitWarmth: (Float) -> Unit,
    val cancelPreview: () -> Unit,
)

val LocalNightModeController = compositionLocalOf<NightModeOverlayController?> { null }

@Composable
fun rememberNightModeOverlayController(
    config: ReaderNightModeConfig,
    onUpdateConfig: ((ReaderNightModeConfig) -> ReaderNightModeConfig) -> Unit,
): NightModeOverlayController {
    var nowMinutesOfDay by remember { mutableIntStateOf(currentLocalMinutesOfDay()) }
    var scheduleOverride by remember { mutableStateOf<Pair<Boolean, Boolean>?>(null) }
    var warmthPreview by remember { mutableStateOf<Float?>(null) }

    LaunchedEffect(config.scheduleEnabled) {
        nowMinutesOfDay = currentLocalMinutesOfDay()
        while (config.scheduleEnabled) {
            delay(SCHEDULE_TICK_MS)
            nowMinutesOfDay = currentLocalMinutesOfDay()
        }
    }

    val inSchedule = config.isWithinSchedule(nowMinutesOfDay)
    val activeOverride = scheduleOverride?.takeIf { it.first == inSchedule }?.second
    val isPreviewing = warmthPreview != null
    val isActive = isPreviewing || config.isActiveAt(nowMinutesOfDay, activeOverride)
    val targetWarmth = when {
        isPreviewing -> warmthPreview ?: config.warmth
        isActive -> config.warmth
        else -> 0f
    }
    val animatedWarmth by animateFloatAsState(
        targetValue = targetWarmth,
        animationSpec = tween(durationMillis = if (isPreviewing) 0 else 220),
        label = "capsaNightModeOverlayWarmth",
    )

    return NightModeOverlayController(
        isActive = isActive,
        isPreviewingWarmth = isPreviewing,
        animatedWarmth = animatedWarmth,
        toggle = {
            if (config.scheduleEnabled) {
                scheduleOverride = inSchedule to !isActive
            } else {
                onUpdateConfig { it.copy(enabled = !it.enabled) }
            }
        },
        previewWarmth = { warmth -> warmthPreview = warmth },
        commitWarmth = { warmth ->
            warmthPreview = null
            if (config.scheduleEnabled && !isActive) {
                scheduleOverride = inSchedule to true
            }
            onUpdateConfig { current ->
                current.copy(
                    warmth = warmth,
                    enabled = if (current.scheduleEnabled) current.enabled else true,
                )
            }
        },
        cancelPreview = { warmthPreview = null },
    )
}

/**
 * Full-window touch-passthrough warm amber blue-light filter overlay rendered inside the app.
 */
@Composable
fun CapsaNightModeScreenOverlay(
    warmth: Float,
    modifier: Modifier = Modifier,
) {
    val clamped = warmth.coerceIn(0f, 1f)
    if (clamped <= 0.001f) return
    val amberAlpha = (WARM_AMBER_BASE_ALPHA + clamped * WARM_AMBER_MAX_DELTA).coerceIn(0f, 0.34f)
    val dimAlpha = (clamped * WARM_DIM_MAX_ALPHA).coerceIn(0f, 0.16f)
    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(color = WarmOverlayDim.copy(alpha = dimAlpha))
        drawRect(color = WarmOverlayAmber.copy(alpha = amberAlpha))
    }
}

private fun currentLocalMinutesOfDay(): Int {
    val cal = Calendar.getInstance()
    return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
}
