package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val StudioDarkColorScheme = darkColorScheme(
    primary = StudioBlue,
    onPrimary = CarbonCanvas,
    primaryContainer = StudioBlueDark,
    onPrimaryContainer = StudioBlue,
    secondary = LiveRed,
    onSecondary = TextPrimary,
    secondaryContainer = LiveRedDark,
    onSecondaryContainer = ColorPalette.LiveRedSoft,
    tertiary = BeerAmber,
    onTertiary = CarbonCanvas,
    tertiaryContainer = BeerAmberDark,
    onTertiaryContainer = BeerAmber,
    background = CarbonCanvas,
    onBackground = TextPrimary,
    surface = CarbonCard,
    onSurface = TextPrimary,
    surfaceVariant = CarbonChip,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = CarbonCanvas,
    surfaceContainerLow = ColorPalette.SurfaceLow,
    surfaceContainer = CarbonCard,
    surfaceContainerHigh = CarbonElevated,
    surfaceContainerHighest = CarbonChip,
    outline = CarbonBorder,
    outlineVariant = CarbonOutlineSubtle,
    error = LiveRed,
    onError = TextPrimary,
)

private object ColorPalette {
    val LiveRedSoft = androidx.compose.ui.graphics.Color(0xFFFF8CA0)
    val SurfaceLow = androidx.compose.ui.graphics.Color(0xFF141414)
}

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp),
)

@Composable
fun BbcRadio2Theme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = StudioDarkColorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
