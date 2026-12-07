package com.fams.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColorScheme = lightColorScheme(
    primary = DbuBlue,
    onPrimary = OnDbuBlue,
    primaryContainer = Color(0xFFD3EEFC),
    onPrimaryContainer = Color(0xFF00273B),
    secondary = Teal,
    onSecondary = Color.White,
    tertiary = DbuGold,
    onTertiary = Color(0xFF241A00),
    background = BackgroundLight,
    onBackground = OnBackgroundLight,
    surface = SurfaceLight,
    onSurface = OnSurfaceLight,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = Color(0xFF425466),
    outline = Color(0xFFB8CAD8),
    error = ErrorRed,
    onError = Color.White
)

private val DarkColorScheme = darkColorScheme(
    primary = DbuBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF0E3952),
    onPrimaryContainer = Color(0xFFBAE6FD),
    secondary = DbuBlueLight,
    onSecondary = Color(0xFF00273B),
    tertiary = DbuGold,
    onTertiary = Color(0xFF241A00),
    background = BackgroundDark,
    onBackground = OnBackgroundDark,
    surface = SurfaceDark,
    onSurface = OnSurfaceDark,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = Color(0xFF9FB4C7),
    outline = Color(0xFF23415C),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF4C1D24),
    onErrorContainer = Color(0xFFFCA5A5)
)

@Composable
fun FAMSTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
