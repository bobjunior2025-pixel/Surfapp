package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val PaperSurfDarkColorScheme = darkColorScheme(
    primary = SurfEmeraldBright,
    onPrimary = Color(0xFF00210A),
    primaryContainer = SurfEmeraldSoftDark,
    onPrimaryContainer = SurfEmeraldBright,
    secondary = Color(0xFF9AC5A8),
    onSecondary = Color(0xFF0C2615),
    secondaryContainer = ObsidianElevated,
    onSecondaryContainer = ObsidianInk,
    tertiary = PrivateAccent,
    onTertiary = Color(0xFF1A0F3B),
    background = ObsidianCanvas,
    onBackground = ObsidianInk,
    surface = ObsidianSurface,
    onSurface = ObsidianInk,
    surfaceVariant = ObsidianElevated,
    onSurfaceVariant = ObsidianInkMuted,
    surfaceContainerLowest = ObsidianChrome,
    surfaceContainerLow = ObsidianCanvas,
    surfaceContainer = ObsidianSurface,
    surfaceContainerHigh = ObsidianElevated,
    surfaceContainerHighest = Color(0xFF1F2A23),
    outline = ObsidianOutline,
    outlineVariant = Color(0xFF1C2620),
    error = ShieldDanger,
    onError = Color.White,
)

private val PaperSurfLightColorScheme = lightColorScheme(
    primary = SurfEmeraldDeep,
    onPrimary = Color.White,
    primaryContainer = SurfEmeraldSoftLight,
    onPrimaryContainer = Color(0xFF003812),
    secondary = Color(0xFF3E614B),
    onSecondary = Color.White,
    secondaryContainer = PaperChrome,
    onSecondaryContainer = PaperInk,
    tertiary = Color(0xFF6B47DC),
    onTertiary = Color.White,
    background = PaperCanvas,
    onBackground = PaperInk,
    surface = PaperSurface,
    onSurface = PaperInk,
    surfaceVariant = PaperChrome,
    onSurfaceVariant = PaperInkMuted,
    surfaceContainerLowest = PaperSurface,
    surfaceContainerLow = PaperCanvas,
    surfaceContainer = PaperChrome,
    surfaceContainerHigh = PaperChromeMuted,
    surfaceContainerHighest = Color(0xFFD2D8D1),
    outline = PaperOutline,
    outlineVariant = Color(0xFFE0E5DF),
    error = ShieldDanger,
    onError = Color.White,
)

val PaperSurfShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun PaperSurfTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) PaperSurfDarkColorScheme else PaperSurfLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = PaperSurfTypography,
        shapes = PaperSurfShapes,
        content = content,
    )
}
