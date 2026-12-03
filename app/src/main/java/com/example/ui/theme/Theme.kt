package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val MonochromeLightColorScheme = lightColorScheme(
    primary = Obsidian,
    onPrimary = PureWhite,
    primaryContainer = Charcoal,
    onPrimaryContainer = PureWhite,
    secondary = Graphite,
    onSecondary = PureWhite,
    secondaryContainer = GalleryPaper,
    onSecondaryContainer = Obsidian,
    tertiary = Charcoal,
    onTertiary = PureWhite,
    background = GalleryPaper,
    onBackground = Obsidian,
    surface = PureWhite,
    onSurface = Obsidian,
    surfaceVariant = SoftWhite,
    onSurfaceVariant = Graphite,
    outline = SilverBorder,
    outlineVariant = SilverBorder,
    error = MutedErrorLight,
    onError = PureWhite,
    surfaceContainerLowest = PureWhite,
    surfaceContainerLow = SoftWhite,
    surfaceContainer = GalleryPaper,
    surfaceContainerHigh = ColorTokens.LightCardElevated,
    surfaceContainerHighest = SilverBorder
)

private val MonochromeDarkColorScheme = darkColorScheme(
    primary = PureWhite,
    onPrimary = PureBlack,
    primaryContainer = Charcoal,
    onPrimaryContainer = PureWhite,
    secondary = SlateGray,
    onSecondary = PureBlack,
    secondaryContainer = Carbon,
    onSecondaryContainer = PureWhite,
    tertiary = PureWhite,
    onTertiary = PureBlack,
    background = PureBlack,
    onBackground = PureWhite,
    surface = Carbon,
    onSurface = PureWhite,
    surfaceVariant = Charcoal,
    onSurfaceVariant = ColorTokens.DarkSecondaryText,
    outline = DarkHairline,
    outlineVariant = DarkHairline,
    error = MutedErrorDark,
    onError = PureBlack,
    surfaceContainerLowest = PureBlack,
    surfaceContainerLow = Obsidian,
    surfaceContainer = Carbon,
    surfaceContainerHigh = Charcoal,
    surfaceContainerHighest = DarkHairline
)

private object ColorTokens {
    val LightCardElevated = androidx.compose.ui.graphics.Color(0xFFECECEC)
    val DarkSecondaryText = androidx.compose.ui.graphics.Color(0xFFA3A3A3)
}

val CountdownShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun CountdownTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) MonochromeDarkColorScheme else MonochromeLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = CountdownTypography,
        shapes = CountdownShapes,
        content = content
    )
}
