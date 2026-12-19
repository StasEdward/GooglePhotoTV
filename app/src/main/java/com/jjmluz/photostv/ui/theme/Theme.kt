package com.jjmluz.photostv.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Shapes
import androidx.tv.material3.darkColorScheme

/** Where the remote's focus is: a frame of this colour, and nothing else uses it but the current month. */
val FocusMint = Color(0xFF9EF0D0)

/** The selected section and other marks of "this one". */
val Accent = Color(0xFF6F5BD6)

// A fixed dark scheme: deep navy with a violet accent. Google TV has no wallpaper-based dynamic
// color, so there is nothing to follow.
private val Colors = darkColorScheme(
    primary = Color(0xFFB9A8FF),
    onPrimary = Color(0xFF1B1446),
    primaryContainer = Accent,
    onPrimaryContainer = Color.White,
    secondary = Color(0xFFC7C9EA),
    onSecondary = Color(0xFF1D2047),
    secondaryContainer = Color(0xFF2A2E5C),
    onSecondaryContainer = Color.White,
    tertiary = Color(0xFF9EF0D0),
    onTertiary = Color(0xFF0D1028),
    tertiaryContainer = Color(0xFF1F4A45),
    onTertiaryContainer = Color(0xFFD3FBEA),
    background = Color(0xFF0D1028),
    onBackground = Color.White,
    surface = Color(0xFF0D1028),
    onSurface = Color.White,
    surfaceVariant = Color(0xFF171A3A),
    onSurfaceVariant = Color(0xB3FFFFFF),
    inverseSurface = Color.White,
    inverseOnSurface = Color(0xFF10122B),
    border = Color(0xFF8A8DB5),
    borderVariant = Color(0xFF2A2E5C),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
)

// Tiles and cards use medium/large, pills use full rounding.
private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun PhotosTvTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors, shapes = AppShapes, content = content)
}
