package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private fun buildDarkScheme(
    primary: Color,
    onPrimary: Color,
    primaryContainer: Color,
    onPrimaryContainer: Color,
    secondary: Color,
    onSecondary: Color,
    secondaryContainer: Color,
    onSecondaryContainer: Color,
    tertiary: Color
): ColorScheme = darkColorScheme(
    primary = primary,
    onPrimary = onPrimary,
    primaryContainer = primaryContainer,
    onPrimaryContainer = onPrimaryContainer,
    secondary = secondary,
    onSecondary = onSecondary,
    secondaryContainer = secondaryContainer,
    onSecondaryContainer = onSecondaryContainer,
    tertiary = tertiary,
    onTertiary = Color.White,
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLow = DarkSurfaceContainerLow,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceContainerHigh,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = ErrorRedDark,
    errorContainer = ErrorContainerDark
)

private fun buildLightScheme(
    primary: Color,
    primaryContainer: Color,
    onPrimaryContainer: Color,
    secondary: Color,
    secondaryContainer: Color,
    onSecondaryContainer: Color,
    tertiary: Color
): ColorScheme = lightColorScheme(
    primary = primary,
    onPrimary = Color.White,
    primaryContainer = primaryContainer,
    onPrimaryContainer = onPrimaryContainer,
    secondary = secondary,
    onSecondary = Color.White,
    secondaryContainer = secondaryContainer,
    onSecondaryContainer = onSecondaryContainer,
    tertiary = tertiary,
    onTertiary = Color.White,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerLow = LightSurfaceContainerLow,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceContainerHigh,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    error = ErrorRedLight,
    errorContainer = ErrorContainerLight
)

private val EmeraldGoldDark = buildDarkScheme(
    primary = EmeraldDarkPrimary,
    onPrimary = Color(0xFF04261B),
    primaryContainer = EmeraldDarkContainer,
    onPrimaryContainer = EmeraldDarkOnContainer,
    secondary = GoldAccentLight,
    onSecondary = Color(0xFF2E2105),
    secondaryContainer = GoldContainerDark,
    onSecondaryContainer = GoldOnContainerDark,
    tertiary = EmeraldBright
)

private val EmeraldGoldLight = buildLightScheme(
    primary = EmeraldPrimary,
    primaryContainer = EmeraldContainerLight,
    onPrimaryContainer = EmeraldOnContainerLight,
    secondary = GoldAccent,
    secondaryContainer = GoldContainerLight,
    onSecondaryContainer = GoldOnContainerLight,
    tertiary = EmeraldPrimaryLight
)

private val RoyalNavyDark = buildDarkScheme(
    primary = Color(0xFF8AB4F8),
    onPrimary = Color(0xFF092247),
    primaryContainer = Color(0xFF173664),
    onPrimaryContainer = Color(0xFFD6E4FF),
    secondary = Color(0xFFE0BE6E),
    onSecondary = Color(0xFF2E2105),
    secondaryContainer = Color(0xFF3A2D10),
    onSecondaryContainer = Color(0xFFF2DDA0),
    tertiary = Color(0xFF5C91E0)
)

private val RoyalNavyLight = buildLightScheme(
    primary = Color(0xFF1A3A6E),
    primaryContainer = Color(0xFFDCE7FB),
    onPrimaryContainer = Color(0xFF0B1F40),
    secondary = Color(0xFFB89038),
    secondaryContainer = Color(0xFFF5EBD0),
    onSecondaryContainer = Color(0xFF3E2D06),
    tertiary = Color(0xFF2E5699)
)

private val DesertAmberDark = buildDarkScheme(
    primary = Color(0xFFE8B46B),
    onPrimary = Color(0xFF3A2204),
    primaryContainer = Color(0xFF4B300E),
    onPrimaryContainer = Color(0xFFFDE5C2),
    secondary = Color(0xFF8CC5B1),
    onSecondary = Color(0xFF0A2E23),
    secondaryContainer = Color(0xFF173D31),
    onSecondaryContainer = Color(0xFFCDEEE2),
    tertiary = Color(0xFFD09446)
)

private val DesertAmberLight = buildLightScheme(
    primary = Color(0xFF7C4D12),
    primaryContainer = Color(0xFFF6E2C4),
    onPrimaryContainer = Color(0xFF361F03),
    secondary = Color(0xFF1C6B57),
    secondaryContainer = Color(0xFFD6EFE7),
    onSecondaryContainer = Color(0xFF072E24),
    tertiary = Color(0xFFA66B22)
)

private val SlateTealDark = buildDarkScheme(
    primary = Color(0xFF6AD0D6),
    onPrimary = Color(0xFF052E31),
    primaryContainer = Color(0xFF124145),
    onPrimaryContainer = Color(0xFFCFF6F8),
    secondary = Color(0xFFC6B68A),
    onSecondary = Color(0xFF2F2815),
    secondaryContainer = Color(0xFF3F3620),
    onSecondaryContainer = Color(0xFFEEE4C7),
    tertiary = Color(0xFF3BAAB2)
)

private val SlateTealLight = buildLightScheme(
    primary = Color(0xFF115E63),
    primaryContainer = Color(0xFFD3EEF0),
    onPrimaryContainer = Color(0xFF042B2E),
    secondary = Color(0xFF8C7440),
    secondaryContainer = Color(0xFFF3EBD8),
    onSecondaryContainer = Color(0xFF362A0F),
    tertiary = Color(0xFF1D7E85)
)

private val BurgundyGoldDark = buildDarkScheme(
    primary = Color(0xFFE59AA6),
    onPrimary = Color(0xFF3D0E18),
    primaryContainer = Color(0xFF571C28),
    onPrimaryContainer = Color(0xFFFCD9DF),
    secondary = Color(0xFFE2BE6E),
    onSecondary = Color(0xFF2E2105),
    secondaryContainer = Color(0xFF3C2D0F),
    onSecondaryContainer = Color(0xFFF4DFA2),
    tertiary = Color(0xFFC96879)
)

private val BurgundyGoldLight = buildLightScheme(
    primary = Color(0xFF6E2030),
    primaryContainer = Color(0xFFF6D9DF),
    onPrimaryContainer = Color(0xFF350912),
    secondary = Color(0xFFBC923B),
    secondaryContainer = Color(0xFFF6EBD1),
    onSecondaryContainer = Color(0xFF3E2D06),
    tertiary = Color(0xFF943347)
)

fun themePreviewColor(preset: String): Color = when (preset) {
    "royal_navy" -> Color(0xFF1A3A6E)
    "desert_amber" -> Color(0xFF7C4D12)
    "slate_teal" -> Color(0xFF115E63)
    "burgundy_gold" -> Color(0xFF6E2030)
    else -> EmeraldPrimary
}

val AiIslamShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun AiIslamTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    themePreset: String = "emerald_gold",
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> when (themePreset) {
            "royal_navy" -> RoyalNavyDark
            "desert_amber" -> DesertAmberDark
            "slate_teal" -> SlateTealDark
            "burgundy_gold" -> BurgundyGoldDark
            else -> EmeraldGoldDark
        }
        else -> when (themePreset) {
            "royal_navy" -> RoyalNavyLight
            "desert_amber" -> DesertAmberLight
            "slate_teal" -> SlateTealLight
            "burgundy_gold" -> BurgundyGoldLight
            else -> EmeraldGoldLight
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = AiIslamShapes,
        content = content
    )
}
