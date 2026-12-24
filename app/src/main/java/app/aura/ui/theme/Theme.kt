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

enum class AuraThemeMode(val label: String) {
    System("跟随系统"),
    Light("浅色"),
    Dark("深色"),
}

enum class AuraThemePreset(val label: String, val swatch: Long) {
    Paper("暖纸", 0xFF8F5541),
    Rose("蔷薇", 0xFF99465F),
    Matcha("抹茶", 0xFF5C7446),
    Mist("雾蓝", 0xFF486A8A),
    Custom("自定义", 0xFF8F5541),
}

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
    preset: AuraThemePreset = AuraThemePreset.Paper,
    themeMode: AuraThemeMode = AuraThemeMode.System,
    dynamicColor: Boolean = false,
    customPrimaryColor: Long = 0xFF8F5541,
    customLightOverrides: Map<String, Long> = emptyMap(),
    customDarkOverrides: Map<String, Long> = emptyMap(),
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val darkTheme = when (themeMode) {
        AuraThemeMode.System -> systemDark
        AuraThemeMode.Light -> false
        AuraThemeMode.Dark -> true
    }
    val context = LocalContext.current
    val baseScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }
    val colorScheme = if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        baseScheme
    } else {
        applyPreset(baseScheme, preset, darkTheme, customPrimaryColor, customLightOverrides, customDarkOverrides)
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content,
    )
}

private fun applyPreset(
    base: androidx.compose.material3.ColorScheme,
    preset: AuraThemePreset,
    darkTheme: Boolean,
    customPrimaryColor: Long,
    customLightOverrides: Map<String, Long>,
    customDarkOverrides: Map<String, Long>,
): androidx.compose.material3.ColorScheme {
    return when (preset) {
        AuraThemePreset.Paper -> base
        AuraThemePreset.Rose -> if (darkTheme) {
            base.copy(
                primary = Color(0xFFF0A9BE),
                onPrimary = Color(0xFF4C1729),
                primaryContainer = Color(0xFF733248),
                onPrimaryContainer = Color(0xFFFFD2DE),
                secondary = Color(0xFFE2B7C1),
                secondaryContainer = Color(0xFF5A3F46),
                onSecondaryContainer = Color(0xFFF5D8DE),
                tertiary = Color(0xFFE2BFA8),
                tertiaryContainer = Color(0xFF574133),
                onTertiaryContainer = Color(0xFFF6DAC8),
                background = Color(0xFF1A1416),
                surface = Color(0xFF241C1F),
                surfaceVariant = Color(0xFF584048),
                onSurfaceVariant = Color(0xFFE0C3CB),
                outline = Color(0xFFA98992),
                outlineVariant = Color(0xFF584048),
            )
        } else {
            base.copy(
                primary = Color(0xFF99465F),
                primaryContainer = Color(0xFFF6CBD6),
                onPrimaryContainer = Color(0xFF411525),
                secondary = Color(0xFF7D5B64),
                secondaryContainer = Color(0xFFF0D7DC),
                onSecondaryContainer = Color(0xFF422A31),
                tertiary = Color(0xFF8A6552),
                tertiaryContainer = Color(0xFFF0D9CA),
                onTertiaryContainer = Color(0xFF452E22),
                background = Color(0xFFF8EFEF),
                surface = Color(0xFFFFFBFA),
                surfaceVariant = Color(0xFFF0DDE0),
                onSurfaceVariant = Color(0xFF6E565C),
                outline = Color(0xFFA3878D),
                outlineVariant = Color(0xFFE0CBD0),
            )
        }
        AuraThemePreset.Matcha -> if (darkTheme) {
            base.copy(
                primary = Color(0xFFBED195),
                onPrimary = Color(0xFF253315),
                primaryContainer = Color(0xFF41532A),
                onPrimaryContainer = Color(0xFFE2F0BC),
                secondary = Color(0xFFC5C9A9),
                secondaryContainer = Color(0xFF494D38),
                onSecondaryContainer = Color(0xFFE4E7CD),
                tertiary = Color(0xFFD2C39D),
                tertiaryContainer = Color(0xFF504832),
                onTertiaryContainer = Color(0xFFEFE1BE),
                background = Color(0xFF151812),
                surface = Color(0xFF1E221A),
                surfaceVariant = Color(0xFF484D3D),
                onSurfaceVariant = Color(0xFFCBD1BA),
                outline = Color(0xFF92987F),
                outlineVariant = Color(0xFF484D3D),
            )
        } else {
            base.copy(
                primary = Color(0xFF5C7446),
                primaryContainer = Color(0xFFDCE7C8),
                onPrimaryContainer = Color(0xFF263419),
                secondary = Color(0xFF68735A),
                secondaryContainer = Color(0xFFE1E5D2),
                onSecondaryContainer = Color(0xFF343B2A),
                tertiary = Color(0xFF7A6B4F),
                tertiaryContainer = Color(0xFFE8DEC8),
                onTertiaryContainer = Color(0xFF3E3524),
                background = Color(0xFFF1F2E9),
                surface = Color(0xFFFBFBF5),
                surfaceVariant = Color(0xFFE3E5D6),
                onSurfaceVariant = Color(0xFF596050),
                outline = Color(0xFF8B907E),
                outlineVariant = Color(0xFFD3D7C5),
            )
        }
        AuraThemePreset.Mist -> if (darkTheme) {
            base.copy(
                primary = Color(0xFFAAC6E4),
                onPrimary = Color(0xFF17324A),
                primaryContainer = Color(0xFF2E4A66),
                onPrimaryContainer = Color(0xFFD2E4FA),
                secondary = Color(0xFFBDCBDA),
                secondaryContainer = Color(0xFF3E4C5A),
                onSecondaryContainer = Color(0xFFD9E4EF),
                tertiary = Color(0xFFC6BFDF),
                tertiaryContainer = Color(0xFF463F5F),
                onTertiaryContainer = Color(0xFFE3DEF5),
                background = Color(0xFF12171B),
                surface = Color(0xFF1A2025),
                surfaceVariant = Color(0xFF414B55),
                onSurfaceVariant = Color(0xFFC4CFDB),
                outline = Color(0xFF8B98A5),
                outlineVariant = Color(0xFF414B55),
            )
        } else {
            base.copy(
                primary = Color(0xFF486A8A),
                primaryContainer = Color(0xFFCFDFF2),
                onPrimaryContainer = Color(0xFF193149),
                secondary = Color(0xFF5D6E80),
                secondaryContainer = Color(0xFFDCE5EE),
                onSecondaryContainer = Color(0xFF2D3945),
                tertiary = Color(0xFF6C668A),
                tertiaryContainer = Color(0xFFE0DCF2),
                onTertiaryContainer = Color(0xFF37334E),
                background = Color(0xFFEFF3F6),
                surface = Color(0xFFFBFCFE),
                surfaceVariant = Color(0xFFDEE5EB),
                onSurfaceVariant = Color(0xFF535F6A),
                outline = Color(0xFF84909B),
                outlineVariant = Color(0xFFCFD8DF),
            )
        }
        AuraThemePreset.Custom -> customScheme(base, Color(customPrimaryColor), darkTheme)
            .withOverrides(if (darkTheme) customDarkOverrides else customLightOverrides)
    }
}

private fun customScheme(
    base: androidx.compose.material3.ColorScheme,
    seed: Color,
    darkTheme: Boolean,
): androidx.compose.material3.ColorScheme {
    return if (darkTheme) {
        base.copy(
            primary = blend(seed, Color.White, 0.48f),
            onPrimary = blend(seed, Color.Black, 0.68f),
            primaryContainer = blend(seed, Color.Black, 0.34f),
            onPrimaryContainer = blend(seed, Color.White, 0.82f),
            secondary = blend(seed, Color(0xFFC8C0BA), 0.42f),
            secondaryContainer = blend(seed, Color.Black, 0.55f),
            onSecondaryContainer = blend(seed, Color.White, 0.82f),
            tertiary = blend(seed, Color(0xFFD6C5A5), 0.38f),
            tertiaryContainer = blend(seed, Color(0xFF4B3D2C), 0.52f),
            onTertiaryContainer = blend(seed, Color.White, 0.78f),
            background = blend(seed, Color(0xFF111111), 0.10f),
            surface = blend(seed, Color(0xFF1B1B1B), 0.10f),
            surfaceVariant = blend(seed, Color(0xFF4A4440), 0.28f),
            onSurfaceVariant = blend(seed, Color.White, 0.72f),
            outline = blend(seed, Color(0xFF958980), 0.30f),
            outlineVariant = blend(seed, Color(0xFF4A4440), 0.28f),
        )
    } else {
        base.copy(
            primary = seed,
            onPrimary = Color(0xFFFFFAF7),
            primaryContainer = blend(seed, Color.White, 0.24f),
            onPrimaryContainer = blend(seed, Color.Black, 0.52f),
            secondary = blend(seed, Color(0xFF74665D), 0.48f),
            secondaryContainer = blend(seed, Color.White, 0.28f),
            onSecondaryContainer = blend(seed, Color.Black, 0.55f),
            tertiary = blend(seed, Color(0xFF75644B), 0.42f),
            tertiaryContainer = blend(seed, Color(0xFFF1E3C9), 0.30f),
            onTertiaryContainer = blend(seed, Color.Black, 0.56f),
            background = blend(seed, Color(0xFFFFFCF8), 0.08f),
            surface = blend(seed, Color.White, 0.05f),
            surfaceVariant = blend(seed, Color.White, 0.20f),
            onSurfaceVariant = blend(seed, Color(0xFF5D514B), 0.38f),
            outline = blend(seed, Color(0xFF948177), 0.35f),
            outlineVariant = blend(seed, Color.White, 0.34f),
        )
    }
}

private fun androidx.compose.material3.ColorScheme.withOverrides(
    overrides: Map<String, Long>,
): androidx.compose.material3.ColorScheme {
    if (overrides.isEmpty()) {
        return this
    }
    fun color(role: String, fallback: Color): Color {
        return overrides[role]?.let(::Color) ?: fallback
    }
    return copy(
        primary = color("primary", primary),
        onPrimary = color("onPrimary", onPrimary),
        primaryContainer = color("primaryContainer", primaryContainer),
        onPrimaryContainer = color("onPrimaryContainer", onPrimaryContainer),
        secondary = color("secondary", secondary),
        secondaryContainer = color("secondaryContainer", secondaryContainer),
        tertiary = color("tertiary", tertiary),
        tertiaryContainer = color("tertiaryContainer", tertiaryContainer),
        background = color("background", background),
        surface = color("surface", surface),
        surfaceVariant = color("surfaceVariant", surfaceVariant),
        outline = color("outline", outline),
    )
}

private fun blend(color: Color, toward: Color, colorFraction: Float): Color {
    val fraction = colorFraction.coerceIn(0f, 1f)
    return Color(
        red = color.red * fraction + toward.red * (1f - fraction),
        green = color.green * fraction + toward.green * (1f - fraction),
        blue = color.blue * fraction + toward.blue * (1f - fraction),
        alpha = 1f,
    )
}
