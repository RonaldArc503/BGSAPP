package com.ronaldcolocho.guerrerobarbershop.presentation.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = BronzeAccent,
    onPrimary = DeepPetrol,
    primaryContainer = SteelPetrol,
    onPrimaryContainer = PureWhite,
    inversePrimary = SteelPetrol,
    secondary = BronzeAccent,
    onSecondary = DeepPetrol,
    secondaryContainer = SteelPetrol,
    onSecondaryContainer = PureWhite,
    tertiary = BronzeAccent,
    onTertiary = DeepPetrol,
    tertiaryContainer = SteelPetrol,
    onTertiaryContainer = PureWhite,
    background = DeepPetrol,
    onBackground = PureWhite,
    surface = MidnightGraphite,
    onSurface = PureWhite,
    surfaceVariant = MidnightGraphite,
    onSurfaceVariant = TextSecondaryDark,
    surfaceTint = BronzeAccent,
    surfaceDim = DeepPetrol,
    surfaceBright = SteelPetrol,
    surfaceContainerLowest = DeepPetrol,
    surfaceContainerLow = MidnightGraphite,
    surfaceContainer = MidnightGraphite,
    surfaceContainerHigh = BarberDivider,
    surfaceContainerHighest = SteelPetrol,
    inverseSurface = PureWhite,
    inverseOnSurface = DeepPetrol,
    outline = SteelPetrol,
    outlineVariant = BarberDivider
)

private val HighContrastColorScheme = DarkColorScheme.copy(
    onSurfaceVariant = Color(0xFFC4CDD5),
    outline = Color(0xFF697984),
    outlineVariant = Color(0xFF475561)
)

private val BarberShapes = Shapes(
    extraSmall = RoundedCornerShape(0.dp),
    small = RoundedCornerShape(4.dp),
    medium = RoundedCornerShape(4.dp),
    large = RoundedCornerShape(4.dp),
    extraLarge = RoundedCornerShape(4.dp)
)

@Composable
fun GuerreroBarberShopTheme(highContrast: Boolean = false, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (highContrast) HighContrastColorScheme else DarkColorScheme,
        typography = Typography,
        shapes = BarberShapes,
        content = content
    )
}
