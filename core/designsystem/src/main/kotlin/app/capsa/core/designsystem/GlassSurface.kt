package app.capsa.core.designsystem

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp

private val supportsBackdropBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/** Records this content into [layer] so a glass surface can redraw it. Must sit at the root's origin. */
fun Modifier.glassBackdropSource(layer: GraphicsLayer): Modifier =
    if (!supportsBackdropBlur) {
        this
    } else {
        drawWithContent {
            layer.record { this@drawWithContent.drawContent() }
            drawLayer(layer)
        }
    }

/** Pill-shaped glass: blurred and edge-refracted [backdrop], a theme tint, and a specular rim. */
@Composable
internal fun GlassSurface(backdrop: GraphicsLayer, modifier: Modifier = Modifier) {
    val colors = LocalCapsaColors.current
    val tint = if (colors.isDark) colors.surfaceHigh else colors.surface

    Box(modifier = modifier) {
        if (supportsBackdropBlur) {
            Backdrop(backdrop)
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(tint.copy(alpha = if (supportsBackdropBlur) GLASS_TINT_ALPHA else FALLBACK_TINT_ALPHA))
                .background(
                    Brush.verticalGradient(
                        0f to Color.White.copy(alpha = if (colors.isDark) 0.10f else 0.35f),
                        0.45f to Color.Transparent,
                    ),
                )
                .border(width = 1.dp, brush = specularRim(colors), shape = CircleShape),
        )
    }
}

@RequiresApi(Build.VERSION_CODES.S)
@Composable
private fun Backdrop(backdrop: GraphicsLayer) {
    var origin by remember { mutableStateOf(Offset.Zero) }
    val lens = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) RuntimeShader(LENS_SHADER) else null
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { origin = it.positionInRoot() }
            .graphicsLayer {
                if (size.minDimension <= 0f) return@graphicsLayer
                val radius = BLUR_RADIUS.toPx()
                val blur = RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP)
                val effect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && lens != null) {
                    lensEffect(lens, blur, size, RIM_DEPTH.toPx(), RIM_BEND.toPx())
                } else {
                    blur
                }
                renderEffect = effect.asComposeRenderEffect()
                clip = true
            }
            .drawBehind {
                translate(-origin.x, -origin.y) { drawLayer(backdrop) }
            },
    )
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun lensEffect(
    lens: RuntimeShader,
    blur: RenderEffect,
    size: Size,
    depth: Float,
    bend: Float,
): RenderEffect {
    lens.setFloatUniform("size", size.width, size.height)
    lens.setFloatUniform("depth", depth)
    lens.setFloatUniform("bend", bend)
    return RenderEffect.createChainEffect(RenderEffect.createRuntimeShaderEffect(lens, "content"), blur)
}

/** Light catches the top-left and bottom-right of the rim and falls off in between. */
private fun specularRim(colors: CapsaExtendedColors): Brush {
    val mid = if (colors.isDark) Color.White.copy(alpha = 0.08f) else colors.borderStrong.copy(alpha = 0.35f)
    return Brush.linearGradient(
        0f to Color.White.copy(alpha = if (colors.isDark) 0.45f else 0.95f),
        0.4f to mid,
        0.65f to mid,
        1f to Color.White.copy(alpha = if (colors.isDark) 0.28f else 0.80f),
    )
}

private val BLUR_RADIUS = 7.dp
private val RIM_DEPTH = 18.dp
private val RIM_BEND = 26.dp
private const val GLASS_TINT_ALPHA = 0.45f
private const val FALLBACK_TINT_ALPHA = 0.94f

/** Bends the backdrop inward near the pill's rim, with slight color fringing and a saturation lift. */
private const val LENS_SHADER = """
uniform shader content;
uniform float2 size;
uniform float depth;
uniform float bend;

half4 main(float2 xy) {
    float2 halfSize = size * 0.5;
    float2 p = xy - halfSize;
    float radius = min(halfSize.x, halfSize.y);
    float2 q = sign(p) * max(abs(p) - (halfSize - radius), 0.0);
    float dist = length(q);
    float2 normal = q / max(dist, 0.001);

    float t = clamp(1.0 - (radius - dist) / depth, 0.0, 1.0);
    float2 offset = normal * (1.0 - sqrt(1.0 - t * t)) * bend;

    half4 color = content.eval(xy - offset);
    color.r = content.eval(xy - offset * 0.9).r;
    color.b = content.eval(xy - offset * 1.1).b;

    half luma = dot(color.rgb, half3(0.2126, 0.7152, 0.0722));
    color.rgb = clamp(mix(half3(luma), color.rgb, 1.4), 0.0, 1.0);
    return color;
}
"""
