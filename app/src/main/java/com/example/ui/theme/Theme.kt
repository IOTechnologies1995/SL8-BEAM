package com.example.ui.theme

import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val BeamDarkColorScheme = darkColorScheme(
    primary = CyanPulse,
    onPrimary = VoidBlack,
    primaryContainer = CyanDeepContainer,
    onPrimaryContainer = CyanLaser,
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

val BeamShapes = Shapes(
    extraSmall = RoundedCornerShape(2.dp),
    small = CutCornerShape(topStart = 6.dp, bottomEnd = 6.dp),
    medium = CutCornerShape(topEnd = 10.dp, bottomStart = 10.dp),
    large = CutCornerShape(topStart = 12.dp, bottomEnd = 12.dp),
    extraLarge = CutCornerShape(14.dp)
)

@Composable
fun BeamTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = BeamDarkColorScheme,
        typography = BeamTypography,
        shapes = BeamShapes,
        content = content
    )
}
