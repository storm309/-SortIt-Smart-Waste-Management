package com.sortit.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.sortit.app.data.PreferencesDataStore

private val SortItLightColors = lightColorScheme(
    primary = SortItPrimary,
    onPrimary = Color.White,
    primaryContainer = SortItSurfaceVariant,
    onPrimaryContainer = SortItPrimaryDark,
    secondary = SortItSecondary,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE8DCD5),
    onSecondaryContainer = SortItPrimaryDark,
    tertiary = SortItAccent,
    background = SortItBackground,
    onBackground = Color(0xFF2E1C14),
    surface = SortItSurface,
    onSurface = Color(0xFF2E1C14),
    surfaceVariant = SortItSurfaceVariant,
    onSurfaceVariant = Color(0xFF5D4037),
    error = SortItError,
    onError = Color.White
)

private val SortItDarkColors = darkColorScheme(
    primary = SortItDarkPrimary,
    onPrimary = Color(0xFF2E1C14),
    primaryContainer = Color(0xFF382B26),
    onPrimaryContainer = Color(0xFFD7CCC8),
    secondary = Color(0xFFBCAAA4),
    onSecondary = Color(0xFF261D1A),
    secondaryContainer = Color(0xFF4E342E),
    onSecondaryContainer = Color(0xFFEFEBE9),
    tertiary = Color(0xFFF59E0B),
    background = SortItDarkBackground,
    onBackground = SortItDarkOnBackground,
    surface = SortItDarkSurface,
    onSurface = SortItDarkOnBackground,
    surfaceVariant = SortItDarkSurfaceVariant,
    onSurfaceVariant = Color(0xFFD7CCC8),
    error = Color(0xFFEF5350),
    onError = Color.Black
)

@Composable
fun SortItTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { PreferencesDataStore(context) }
    val isAppDarkMode by prefs.isDarkMode.collectAsState(initial = darkTheme)

    MaterialTheme(
        colorScheme = if (isAppDarkMode) SortItDarkColors else SortItLightColors,
        shapes = Shapes,
        typography = Typography,
        content = content
    )
}