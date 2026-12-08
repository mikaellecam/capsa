package app.capsa.feature.rankings.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.capsa.core.designsystem.LocalCapsaColors
import kotlin.math.roundToInt

private val HueSpectrumColors = listOf(
    Color(0xFFE06C62),
    Color(0xFFD4AF6A),
    Color(0xFF7FA68E),
    Color(0xFF5FB3C8),
    Color(0xFF818CF8),
    Color(0xFFC084FC),
    Color(0xFFE06C62),
)

@Composable
internal fun CustomHueCard(
    isCustomSelected: Boolean,
    customHue: Float,
    customHueArgb: Long,
    customHueHex: String,
    onHueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surface)
            .border(
                width = 1.dp,
                color = if (isCustomSelected) colors.accent.copy(alpha = 0.55f) else colors.border,
                shape = RoundedCornerShape(16.dp),
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Custom Accent Hue",
                    color = colors.onSurface,
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = "Drag to dial in any calibrated accent color",
                    color = colors.muted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(Color(customHueArgb))
                        .border(0.75.dp, colors.borderStrong, CircleShape),
                )
                Text(
                    text = customHueHex,
                    color = colors.muted,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(brush = Brush.horizontalGradient(colors = HueSpectrumColors)),
        )

        Slider(
            value = customHue,
            onValueChange = onHueChange,
            valueRange = 0f..360f,
            colors = SliderDefaults.colors(
                thumbColor = colors.accent,
                activeTrackColor = colors.accent,
                inactiveTrackColor = colors.surfaceHighest,
            ),
        )
    }
}

@Composable
internal fun SurfaceTintCard(
    tintStrength: Float,
    isMono: Boolean,
    onTintChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    val tintPercent = (tintStrength * 100f).roundToInt()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surface)
            .border(1.dp, colors.border, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Subtle Surface Tint",
                    color = colors.onSurface,
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = if (isMono) {
                        "Pick a chromatic accent to wash surfaces gently"
                    } else {
                        "Infuse neutral cards with a whisper of your accent"
                    },
                    color = colors.muted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Text(
                text = "$tintPercent%",
                color = colors.accent,
                style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace),
            )
        }

        Slider(
            value = tintStrength,
            onValueChange = onTintChange,
            valueRange = 0f..0.15f,
            colors = SliderDefaults.colors(
                thumbColor = colors.accent,
                activeTrackColor = colors.accent,
                inactiveTrackColor = colors.surfaceHighest,
            ),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "0% · Pure Neutral",
                color = colors.muted,
                style = MaterialTheme.typography.labelSmall,
            )
            Text(
                text = "15% · Subtle Wash",
                color = colors.muted,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

@Composable
internal fun ThemeStudioBottomBar(
    isOnboarding: Boolean,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    Column(modifier = modifier.fillMaxWidth()) {
        HorizontalDivider(color = colors.border.copy(alpha = 0.7f), thickness = 1.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.background)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.accent)
                    .clickable(onClick = onSave),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (isOnboarding) "Continue to Library" else "Save Theme",
                    color = colors.onAccent,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                )
            }
        }
    }
}
