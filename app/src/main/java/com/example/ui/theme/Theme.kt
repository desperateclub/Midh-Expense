package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val JarvisColorScheme = darkColorScheme(
    primary = JarvisCyan,
    onPrimary = Color(0xFF061926),
    primaryContainer = Color(0xFF132A42),
    onPrimaryContainer = JarvisCyan,
    secondary = JarvisMint,
    onSecondary = Color(0xFF05241A),
    secondaryContainer = Color(0xFF112E28),
    onSecondaryContainer = JarvisMint,
    tertiary = JarvisAmber,
    onTertiary = Color(0xFF261900),
    tertiaryContainer = Color(0xFF33250C),
    onTertiaryContainer = JarvisAmber,
    error = JarvisCoral,
    onError = Color(0xFF2B080A),
    errorContainer = Color(0xFF3B1419),
    onErrorContainer = Color(0xFFFECDD3),
    background = JarvisBgDeep,
    onBackground = JarvisTextPrimary,
    surface = JarvisBgSurface,
    onSurface = JarvisTextPrimary,
    surfaceVariant = JarvisCardSurface,
    onSurfaceVariant = JarvisTextSecondary,
    outline = JarvisBorder
)

@Composable
fun MyApplicationTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = JarvisColorScheme,
        typography = Typography,
        content = content
    )
}
