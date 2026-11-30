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

private val TaraDarkColorScheme = darkColorScheme(
    primary = RoseStarlight,
    onPrimary = Color(0xFF3E0A1D),
    primaryContainer = RoseContainer,
    onPrimaryContainer = RoseTextOnDark,
    secondary = WarmPeach,
    onSecondary = Color(0xFF3B1D04),
    secondaryContainer = WarmAmberDeep,
    onSecondaryContainer = Color(0xFFFFE1C4),
    tertiary = LavenderMist,
    onTertiary = Color(0xFF211647),
    tertiaryContainer = LavenderDeep,
    onTertiaryContainer = Color(0xFFE9E2FF),
    background = TwilightAbyss,
    onBackground = StarlightIvory,
    surface = TwilightSurface,
    onSurface = StarlightIvory,
    surfaceVariant = TwilightElevated,
    onSurfaceVariant = SoftLilacGrey,
    surfaceContainerLow = TwilightSurface,
    surfaceContainer = TwilightElevated,
    surfaceContainerHigh = TwilightCard,
    outline = TwilightOutline,
    outlineVariant = Color(0xFF2F244A),
    error = Color(0xFFFF8A8A),
    onError = Color(0xFF49000A)
)

private val TaraLightColorScheme = lightColorScheme(
    primary = DawnPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFD9E2),
    onPrimaryContainer = Color(0xFF3E001D),
    secondary = DawnSecondary,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE2CF),
    onSecondaryContainer = Color(0xFF3B1900),
    tertiary = DawnTertiary,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE9DDFF),
    onTertiaryContainer = Color(0xFF22005D),
    background = DawnCream,
    onBackground = DawnOnSurface,
    surface = DawnSurface,
    onSurface = DawnOnSurface,
    surfaceVariant = Color(0xFFF6E7EE),
    onSurfaceVariant = Color(0xFF56424D),
    surfaceContainer = DawnCard,
    surfaceContainerHigh = Color(0xFFFDF2F6),
    outline = DawnOutline
)

val TaraShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun TaraAiTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) TaraDarkColorScheme else TaraLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = TaraTypography,
        shapes = TaraShapes,
        content = content
    )
}
