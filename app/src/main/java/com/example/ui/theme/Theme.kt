package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val GyanMukutColorScheme = lightColorScheme(
    primary = MaroonPrimary,
    onPrimary = SurfaceWhite,
    primaryContainer = MaroonContainer,
    onPrimaryContainer = OnMaroonContainer,
    secondary = GoldAccent,
    onSecondary = OnGoldContainer,
    secondaryContainer = GoldContainer,
    onSecondaryContainer = OnGoldContainer,
    tertiary = PaidGreen,
    onTertiary = SurfaceWhite,
    tertiaryContainer = PaidGreenContainer,
    onTertiaryContainer = PaidGreen,
    error = DueRed,
    onError = SurfaceWhite,
    errorContainer = DueRedContainer,
    onErrorContainer = DueRed,
    background = SurfaceWhite,
    onBackground = InkPrimary,
    surface = SurfaceWhite,
    onSurface = InkPrimary,
    surfaceVariant = SurfaceVariantSoft,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = SurfaceWhite,
    surfaceContainerLow = SurfaceSoft,
    surfaceContainer = SurfaceSoft,
    surfaceContainerHigh = SurfaceVariantSoft,
    surfaceContainerHighest = SurfaceVariantSoft,
    outline = OutlineStrong,
    outlineVariant = OutlineSoft,
)

private val GyanMukutShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun GyanMukutTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = GyanMukutColorScheme,
        typography = Typography,
        shapes = GyanMukutShapes,
        content = content
    )
}
