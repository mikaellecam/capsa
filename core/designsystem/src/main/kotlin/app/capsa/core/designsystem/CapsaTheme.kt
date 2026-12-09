package app.capsa.core.designsystem

import android.os.Build
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.capsa.core.designsystem.fonts.CapsaFontManager
import app.capsa.core.model.AccentPreset
import app.capsa.core.model.BaseThemeMode
import app.capsa.core.model.ThemePreferences

fun buildCapsaTypography(
    primaryFontFamily: FontFamily = FontFamily.SansSerif,
): Typography = Typography(
    displayLarge = TextStyle(
        fontFamily = primaryFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 32.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.96).sp,
        fontFeatureSettings = "tnum",
    ),
    headlineLarge = TextStyle(
        fontFamily = primaryFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.6).sp,
        fontFeatureSettings = "tnum",
    ),
    headlineMedium = TextStyle(
        fontFamily = primaryFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.4).sp,
        fontFeatureSettings = "tnum",
    ),
    titleLarge = TextStyle(
        fontFamily = primaryFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.25).sp,
        fontFeatureSettings = "tnum",
    ),
    titleMedium = TextStyle(
        fontFamily = primaryFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.16).sp,
        fontFeatureSettings = "tnum",
    ),
    titleSmall = TextStyle(
        fontFamily = primaryFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.14).sp,
        fontFeatureSettings = "tnum",
    ),
    bodyLarge = TextStyle(
        fontFamily = primaryFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.sp,
        fontFeatureSettings = "tnum",
    ),
    bodyMedium = TextStyle(
        fontFamily = primaryFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp,
        fontFeatureSettings = "tnum",
    ),
    bodySmall = TextStyle(
        fontFamily = primaryFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp,
        letterSpacing = 0.sp,
        fontFeatureSettings = "tnum",
    ),
    labelLarge = TextStyle(
        fontFamily = primaryFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.sp,
        fontFeatureSettings = "tnum",
    ),
    labelMedium = TextStyle(
        fontFamily = primaryFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.88.sp,
        fontFeatureSettings = "tnum",
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.sp,
    ),
)

val CapsaTypography = buildCapsaTypography()

val CapsaShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(20.dp),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CapsaTheme(
    preferences: ThemePreferences = ThemePreferences(),
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val fontManager = remember(context) { CapsaFontManager.getInstance(context) }
    val installedFonts by fontManager.installedFonts.collectAsStateWithLifecycle()
    val appFontFamily = remember(preferences.appFontId, installedFonts) {
        fontManager.resolveComposeFontFamily(preferences.appFontId)
    }
    val typography = remember(appFontFamily) {
        buildCapsaTypography(appFontFamily)
    }

    val isDark = preferences.baseMode != BaseThemeMode.LIGHT
    val dynamicAccent = resolveDynamicAccent(preferences = preferences, isDark = isDark)

    val extendedColors = remember(preferences, dynamicAccent) {
        buildCapsaExtendedColors(
            preferences = preferences,
            dynamicAccent = dynamicAccent,
        )
    }

    val materialColorScheme = remember(extendedColors) {
        extendedColors.toMaterialColorScheme()
    }

    val pressIndication = remember(isDark) {
        CapsaPressIndication(
            tintColor = if (isDark) Color.White else Color.Black,
            pressedAlpha = if (isDark) 0.11f else 0.07f,
        )
    }

    CompositionLocalProvider(LocalCapsaColors provides extendedColors) {
        MaterialTheme(
            colorScheme = materialColorScheme,
            typography = typography,
            shapes = CapsaShapes,
        ) {
            CompositionLocalProvider(
                LocalIndication provides pressIndication,
                LocalRippleConfiguration provides null,
                content = content,
            )
        }
    }
}

@Composable
private fun resolveDynamicAccent(
    preferences: ThemePreferences,
    isDark: Boolean,
): Color? {
    val useDynamic = preferences.useMaterialYou ||
        preferences.accentPreset == AccentPreset.MATERIAL_YOU
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !useDynamic) {
        return null
    }
    val context = LocalContext.current
    return if (isDark) {
        dynamicDarkColorScheme(context).primary
    } else {
        dynamicLightColorScheme(context).primary
    }
}
