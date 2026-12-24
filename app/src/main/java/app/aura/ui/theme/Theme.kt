package app.aura.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val LightColors = lightColorScheme(
    primary = Color(0xFF8F5541),
    onPrimary = Color(0xFFFFF8F4),
    primaryContainer = Color(0xFFF2D2C3),
    onPrimaryContainer = Color(0xFF3D2118),
    secondary = Color(0xFF766153),
    onSecondary = Color(0xFFFFF8F4),
    secondaryContainer = Color(0xFFEADACB),
    onSecondaryContainer = Color(0xFF3D3028),
    tertiary = Color(0xFF706047),
    onTertiary = Color(0xFFFFF8F1),
    tertiaryContainer = Color(0xFFE8DCC2),
    onTertiaryContainer = Color(0xFF382F20),
    background = Color(0xFFF7F0E8),
    onBackground = Color(0xFF2C2521),
    surface = Color(0xFFFFFBF6),
    onSurface = Color(0xFF2C2521),
    surfaceVariant = Color(0xFFECE0D5),
    onSurfaceVariant = Color(0xFF66544A),
    outline = Color(0xFF9A8376),
    outlineVariant = Color(0xFFD8C8BB),
    error = Color(0xFF9B3F35),
    onError = Color(0xFFFFF8F4),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFE5B39E),
    onPrimary = Color(0xFF472216),
    primaryContainer = Color(0xFF6B3D2D),
    onPrimaryContainer = Color(0xFFFFD9C9),
    secondary = Color(0xFFD0BBA8),
    onSecondary = Color(0xFF3B2C22),
    secondaryContainer = Color(0xFF554238),
    onSecondaryContainer = Color(0xFFF0DCC9),
    tertiary = Color(0xFFCDBC9C),
    onTertiary = Color(0xFF372D1D),
    tertiaryContainer = Color(0xFF514530),
    onTertiaryContainer = Color(0xFFEAD9B8),
    background = Color(0xFF171412),
    onBackground = Color(0xFFEDE2DA),
    surface = Color(0xFF211C19),
    onSurface = Color(0xFFEDE2DA),
    surfaceVariant = Color(0xFF51443C),
    onSurfaceVariant = Color(0xFFD6C2B5),
    outline = Color(0xFF9F8A7D),
    outlineVariant = Color(0xFF51443C),
    error = Color(0xFFFFB4A9),
    onError = Color(0xFF5B1710),
)

@Composable
fun AuraAppTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content,
    )
}
