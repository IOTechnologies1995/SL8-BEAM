package com.example.ui.theme

import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.BeamAccentPreset
import com.example.model.BeamCustomizationConfig
import com.example.model.BeamShapeStyle

val LocalBeamCustomization = staticCompositionLocalOf { BeamCustomizationConfig() }

fun BeamShapeStyle.cardShape(corner: Dp = 10.dp): Shape = when (this) {
    BeamShapeStyle.SHARP_CUT -> CutCornerShape(topStart = corner, bottomEnd = corner)
    BeamShapeStyle.ROUNDED_ORBIT -> RoundedCornerShape(corner + 2.dp)
    BeamShapeStyle.BRUTAL_SQUARE -> RoundedCornerShape(2.dp)
}

fun BeamShapeStyle.chipShape(corner: Dp = 6.dp): Shape = when (this) {
    BeamShapeStyle.SHARP_CUT -> CutCornerShape(corner)
    BeamShapeStyle.ROUNDED_ORBIT -> RoundedCornerShape(corner + 4.dp)
    BeamShapeStyle.BRUTAL_SQUARE -> RoundedCornerShape(2.dp)
}

@Composable
fun BeamTheme(
    customization: BeamCustomizationConfig = BeamCustomizationConfig(),
    content: @Composable () -> Unit
) {
    val theme = customization.colorTheme
    val rawAccent = Color(customization.accentPreset.primaryHex)
    val rawAccentSoft = Color(customization.accentPreset.secondaryHex)
    val rawAccentContainer = Color(customization.accentPreset.deepContainerHex)

    val bg = Color(theme.backgroundHex)
    val surf = Color(theme.surfaceHex)
    val card = Color(theme.cardHex)
    val elevated = Color(theme.elevatedHex)
    val outline = Color(theme.outlineHex)
    val grid = Color(theme.gridLineHex)
    val onSurf = Color(theme.onSurfaceHex)
    val onSurfMuted = Color(theme.onSurfaceMutedHex)

    val dynamicScheme = if (theme.isLight) {
        // Ensure accent colors stay crisp and high-contrast on light laboratory surfaces
        val lightPrimary = if (customization.accentPreset == BeamAccentPreset.STEALTH_WHITE) {
            Color(0xFF102030)
        } else {
            lerp(rawAccent, Color(0xFF061626), 0.34f)
        }
        val lightPrimaryContainer = lerp(lightPrimary, PureWhite, 0.80f)
        val lightOnPrimaryContainer = lerp(lightPrimary, Color(0xFF04101C), 0.45f)
        lightColorScheme(
            primary = lightPrimary,
            onPrimary = PureWhite,
            primaryContainer = lightPrimaryContainer,
            onPrimaryContainer = lightOnPrimaryContainer,
            secondary = Color(0xFF007A5A),
            onSecondary = PureWhite,
            secondaryContainer = elevated,
            onSecondaryContainer = onSurf,
            tertiary = onSurf,
            onTertiary = PureWhite,
            tertiaryContainer = card,
            onTertiaryContainer = onSurf,
            background = bg,
            onBackground = onSurf,
            surface = surf,
            onSurface = onSurf,
            surfaceVariant = card,
            onSurfaceVariant = onSurfMuted,
            surfaceContainerLowest = surf,
            surfaceContainerLow = bg,
            surfaceContainer = card,
            surfaceContainerHigh = elevated,
            surfaceContainerHighest = outline,
            outline = outline,
            outlineVariant = grid,
            error = Color(0xFFC81E45),
            onError = PureWhite,
            errorContainer = Color(0xFFFFDCE4),
            onErrorContainer = Color(0xFF8C0F2C)
        )
    } else {
        darkColorScheme(
            primary = rawAccent,
            onPrimary = VoidBlack,
            primaryContainer = rawAccentContainer,
            onPrimaryContainer = rawAccentSoft,
            secondary = TealSignal,
            onSecondary = VoidBlack,
            secondaryContainer = elevated,
            onSecondaryContainer = onSurf,
            tertiary = onSurf,
            onTertiary = bg,
            tertiaryContainer = card,
            onTertiaryContainer = onSurf,
            background = bg,
            onBackground = onSurf,
            surface = surf,
            onSurface = onSurf,
            surfaceVariant = card,
            onSurfaceVariant = onSurfMuted,
            surfaceContainerLowest = bg,
            surfaceContainerLow = surf,
            surfaceContainer = card,
            surfaceContainerHigh = elevated,
            surfaceContainerHighest = outline,
            outline = outline,
            outlineVariant = grid,
            error = ErrorCrimson,
            onError = PureWhite,
            errorContainer = ErrorContainerDark,
            onErrorContainer = ErrorCrimson
        )
    }

    val dynamicShapes = when (customization.shapeStyle) {
        BeamShapeStyle.SHARP_CUT -> Shapes(
            extraSmall = RoundedCornerShape(2.dp),
            small = CutCornerShape(topStart = 6.dp, bottomEnd = 6.dp),
            medium = CutCornerShape(topEnd = 10.dp, bottomStart = 10.dp),
            large = CutCornerShape(topStart = 12.dp, bottomEnd = 12.dp),
            extraLarge = CutCornerShape(14.dp)
        )
        BeamShapeStyle.ROUNDED_ORBIT -> Shapes(
            extraSmall = RoundedCornerShape(6.dp),
            small = RoundedCornerShape(10.dp),
            medium = RoundedCornerShape(14.dp),
            large = RoundedCornerShape(18.dp),
            extraLarge = RoundedCornerShape(22.dp)
        )
        BeamShapeStyle.BRUTAL_SQUARE -> Shapes(
            extraSmall = RoundedCornerShape(0.dp),
            small = RoundedCornerShape(2.dp),
            medium = RoundedCornerShape(2.dp),
            large = RoundedCornerShape(3.dp),
            extraLarge = RoundedCornerShape(4.dp)
        )
    }

    CompositionLocalProvider(LocalBeamCustomization provides customization) {
        MaterialTheme(
            colorScheme = dynamicScheme,
            typography = BeamTypography,
            shapes = dynamicShapes,
            content = content
        )
    }
}
