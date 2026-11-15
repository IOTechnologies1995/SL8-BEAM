package com.example.ui.theme

import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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
    val accent = Color(customization.accentPreset.primaryHex)
    val accentSoft = Color(customization.accentPreset.secondaryHex)
    val accentContainer = Color(customization.accentPreset.deepContainerHex)

    val dynamicScheme = darkColorScheme(
        primary = accent,
        onPrimary = VoidBlack,
        primaryContainer = accentContainer,
        onPrimaryContainer = accentSoft,
        secondary = TealSignal,
        onSecondary = VoidBlack,
        secondaryContainer = SlateSurface,
        onSecondaryContainer = TitaniumWhite,
        tertiary = PureWhite,
        onTertiary = VoidBlack,
        tertiaryContainer = GunmetalCard,
        onTertiaryContainer = PureWhite,
        background = VoidBlack,
        onBackground = PureWhite,
        surface = ObsidianSurface,
        onSurface = PureWhite,
        surfaceVariant = GunmetalCard,
        onSurfaceVariant = CoolGrey,
        surfaceContainerLowest = VoidBlack,
        surfaceContainerLow = ObsidianSurface,
        surfaceContainer = GunmetalCard,
        surfaceContainerHigh = SlateSurface,
        surfaceContainerHighest = SteelHairline,
        outline = SteelHairline,
        outlineVariant = GridCarbon,
        error = ErrorCrimson,
        onError = PureWhite,
        errorContainer = ErrorContainerDark,
        onErrorContainer = ErrorCrimson
    )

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
