package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val LightColorScheme = lightColorScheme(
    primary = FarmGreen,
    onPrimary = OnFarmGreen,
    primaryContainer = FreshMintContainer,
    onPrimaryContainer = OnFreshMintContainer,
    secondary = SageSecondary,
    onSecondary = OnSageSecondary,
    secondaryContainer = SageContainer,
    onSecondaryContainer = OnSageContainer,
    tertiary = HarvestTomato,
    onTertiary = OnHarvestTomato,
    tertiaryContainer = HarvestWarmContainer,
    onTertiaryContainer = OnHarvestWarmContainer,
    background = MarketCreamBackground,
    onBackground = OnMarketInk,
    surface = MarketSurface,
    onSurface = OnMarketInk,
    surfaceVariant = MarketSurfaceHigh,
    onSurfaceVariant = MarketOnSurfaceVariant,
    surfaceContainerLowest = MarketSurfaceLowest,
    surfaceContainerLow = MarketSurfaceLow,
    surfaceContainer = MarketSurface,
    surfaceContainerHigh = MarketSurfaceHigh,
    surfaceContainerHighest = MarketSurfaceHighest,
    outline = MarketOutline,
    outlineVariant = MarketOutlineVariant
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkFarmGreen,
    onPrimary = OnDarkFarmGreen,
    primaryContainer = DarkFreshMintContainer,
    onPrimaryContainer = OnDarkFreshMintContainer,
    secondary = DarkSageSecondary,
    onSecondary = OnDarkSageSecondary,
    secondaryContainer = DarkSageContainer,
    onSecondaryContainer = OnDarkSageContainer,
    tertiary = DarkHarvestTomato,
    onTertiary = OnDarkHarvestTomato,
    tertiaryContainer = DarkHarvestWarmContainer,
    onTertiaryContainer = OnDarkHarvestWarmContainer,
    background = DarkMarketBackground,
    onBackground = OnDarkMarketInk,
    surface = DarkMarketSurface,
    onSurface = OnDarkMarketInk,
    surfaceVariant = DarkMarketSurfaceHigh,
    onSurfaceVariant = DarkMarketOnSurfaceVariant,
    surfaceContainerLowest = DarkMarketSurfaceLowest,
    surfaceContainerLow = DarkMarketSurfaceLow,
    surfaceContainer = DarkMarketSurface,
    surfaceContainerHigh = DarkMarketSurfaceHigh,
    surfaceContainerHighest = DarkMarketSurfaceHighest,
    outline = DarkMarketOutline,
    outlineVariant = DarkMarketOutlineVariant
)

val MarketShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

data class MarketExtendedColors(
    val leafyTint: Color,
    val everydayTint: Color,
    val seasonalTint: Color,
    val liveDot: Color,
    val harvestAmber: Color,
    val whatsAppGreen: Color,
    val heroWash: Color,
    val isDark: Boolean
)

private val LightExtendedColors = MarketExtendedColors(
    leafyTint = LeafyTintLight,
    everydayTint = EverydayTintLight,
    seasonalTint = SeasonalTintLight,
    liveDot = LiveGreenDot,
    harvestAmber = HarvestAmber,
    whatsAppGreen = WhatsAppGreen,
    heroWash = Color(0xFFEDF5EE),
    isDark = false
)

private val DarkExtendedColors = MarketExtendedColors(
    leafyTint = LeafyTintDark,
    everydayTint = EverydayTintDark,
    seasonalTint = SeasonalTintDark,
    liveDot = Color(0xFF5CE08E),
    harvestAmber = Color(0xFFF5B55B),
    whatsAppGreen = Color(0xFF25B869),
    heroWash = Color(0xFF17261A),
    isDark = true
)

val LocalMarketColors = staticCompositionLocalOf { LightExtendedColors }

object MarketTheme {
    val extended: MarketExtendedColors
        @Composable
        @ReadOnlyComposable
        get() = LocalMarketColors.current
}

@Composable
fun NagapattinamFreshTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors
    val view = LocalView.current

    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(LocalMarketColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = MarketShapes,
            content = content
        )
    }
}
