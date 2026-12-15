package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val PureAmoledMonochromeScheme = darkColorScheme(
    primary = PureWhite,
    onPrimary = AmoledBlack,
    primaryContainer = SurfaceHighest,
    onPrimaryContainer = PureWhite,
    secondary = OffWhite,
    onSecondary = AmoledBlack,
    secondaryContainer = SurfaceHigh,
    onSecondaryContainer = PureWhite,
    tertiary = InkSecondary,
    onTertiary = AmoledBlack,
    tertiaryContainer = SurfaceBase,
    onTertiaryContainer = OffWhite,
    background = AmoledBlack,
    onBackground = PureWhite,
    surface = AmoledBlack,
    onSurface = PureWhite,
    surfaceVariant = SurfaceBase,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = SurfaceLowest,
    surfaceContainerLow = SurfaceLow,
    surfaceContainer = SurfaceBase,
    surfaceContainerHigh = SurfaceHigh,
    surfaceContainerHighest = SurfaceHighest,
    outline = StrongBorder,
    outlineVariant = HairlineBorder,
    inverseSurface = PureWhite,
    inverseOnSurface = AmoledBlack,
    inversePrimary = AmoledBlack,
    error = PureWhite,
    onError = AmoledBlack,
    errorContainer = SurfaceHighest,
    onErrorContainer = PureWhite,
    scrim = AmoledBlack
)

val VdmShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun VdmTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = PureAmoledMonochromeScheme,
        typography = VdmTypography,
        shapes = VdmShapes,
        content = content
    )
}
