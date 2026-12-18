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

private val LightColorScheme = lightColorScheme(
    primary = HydroBlue,
    onPrimary = Color.White,
    primaryContainer = HydroContainerLight,
    onPrimaryContainer = HydroBlueDark,
    secondary = AqueductTeal,
    onSecondary = Color.White,
    secondaryContainer = AqueductContainerLight,
    onSecondaryContainer = Color(0xFF064E46),
    tertiary = BaleAmber,
    onTertiary = Color.White,
    tertiaryContainer = BaleAmberContainerLight,
    onTertiaryContainer = Color(0xFF78350F),
    background = MistBackground,
    onBackground = InkPrimary,
    surface = PureSurface,
    onSurface = InkPrimary,
    surfaceVariant = SoftSurfaceVariant,
    onSurfaceVariant = InkSecondary,
    outline = OutlineHairline,
    error = AlertRed,
    onError = Color.White,
    errorContainer = AlertRedContainer,
    onErrorContainer = Color(0xFF7F1D1D),
)

private val DarkColorScheme = darkColorScheme(
    primary = HydroBlueLight,
    onPrimary = HydroBlueDark,
    primaryContainer = HydroContainerDark,
    onPrimaryContainer = HydroContainerLight,
    secondary = AqueductTealLight,
    onSecondary = Color(0xFF042F2E),
    secondaryContainer = AqueductContainerDark,
    onSecondaryContainer = AqueductContainerLight,
    tertiary = BaleAmberLight,
    onTertiary = Color(0xFF451A03),
    tertiaryContainer = BaleAmberContainerDark,
    onTertiaryContainer = BaleAmberContainerLight,
    background = AbyssBackground,
    onBackground = InkLight,
    surface = AbyssSurface,
    onSurface = InkLight,
    surfaceVariant = AbyssSurfaceVariant,
    onSurfaceVariant = InkLightSecondary,
    outline = AbyssOutline,
    error = AlertRedDark,
    onError = Color(0xFF450A0A),
    errorContainer = AlertRedContainerDark,
    onErrorContainer = AlertRedContainer,
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun RobeWaterTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = AppShapes,
        content = content,
    )
}
