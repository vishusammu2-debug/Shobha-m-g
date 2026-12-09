package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val RoyalDarkColorScheme = darkColorScheme(
    primary = LuminousSapphire,
    onPrimary = Color.White,
    primaryContainer = DeepSapphireContainer,
    onPrimaryContainer = ElectricAzure,
    secondary = ChampagneGold,
    onSecondary = RoyalMidnight,
    secondaryContainer = ChampagneGoldContainer,
    onSecondaryContainer = ChampagneGoldBright,
    tertiary = VerifiedEmerald,
    onTertiary = RoyalMidnight,
    background = RoyalMidnight,
    onBackground = IvoryText,
    surface = RoyalAbyss,
    onSurface = IvoryText,
    surfaceVariant = RoyalSapphireSurface,
    onSurfaceVariant = PeriwinkleMuted,
    surfaceContainerHigh = RoyalSapphireElevated,
    outline = RoyalSapphireBorder,
    error = ErrorCrimson,
    onError = Color.White,
)

private val RoyalLightColorScheme = lightColorScheme(
    primary = LightRoyalPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD9E5FF),
    onPrimaryContainer = Color(0xFF051B4D),
    secondary = LightRoyalSecondary,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF9ECC8),
    onSecondaryContainer = Color(0xFF2E2000),
    background = LightRoyalBackground,
    onBackground = Color(0xFF0A142D),
    surface = LightRoyalSurface,
    onSurface = Color(0xFF0A142D),
    surfaceVariant = Color(0xFFE5ECFA),
    onSurfaceVariant = Color(0xFF3E4E75),
    outline = Color(0xFFB3C3E6),
    error = Color(0xFFBA1A2D),
    onError = Color.White,
)

private val AetheronShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun AetheronTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) RoyalDarkColorScheme else RoyalLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = AetheronTypography,
        shapes = AetheronShapes,
        content = content,
    )
}
