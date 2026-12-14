package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class LedgerSemanticColors(
    val income: Color,
    val incomeContainer: Color,
    val expense: Color,
    val expenseContainer: Color,
    val warning: Color,
    val goldAccent: Color,
    val goldContainer: Color,
    val transfer: Color,
    val transferContainer: Color,
    val heroStart: Color,
    val heroMid: Color,
    val heroEnd: Color,
    val heroGoldLine: Color,
    val heroGlow: Color,
    val onHero: Color,
    val onHeroMuted: Color,
    val cardBorder: Color,
    val ambientWash: Color,
    val dockBackground: Color,
    val dockBorder: Color,
    val isDark: Boolean,
)

private val LightLedgerColors = LedgerSemanticColors(
    income = Color(0xFF177A57),
    incomeContainer = Color(0xFFD9F1E6),
    expense = TerracottaCoral,
    expenseContainer = TerracottaContainer,
    warning = WarmAmberGold,
    goldAccent = ChampagneGold,
    goldContainer = ChampagneGoldContainer,
    transfer = Color(0xFF27728B),
    transferContainer = Color(0xFFDCEEF4),
    heroStart = ForestEmerald,
    heroMid = ForestEmeraldMid,
    heroEnd = ForestEmeraldDark,
    heroGoldLine = ChampagneGoldLight,
    heroGlow = Color(0xFF2D8A73),
    onHero = Color(0xFFFDFBF7),
    onHeroMuted = Color(0xFFBBDCD0),
    cardBorder = Color(0xFFE7E1D5),
    ambientWash = Color(0xFFE9E2D2),
    dockBackground = Color(0xFFFCFBF8),
    dockBorder = Color(0xFFE2DBCD),
    isDark = false,
)

private val DarkLedgerColors = LedgerSemanticColors(
    income = MintJade,
    incomeContainer = MintJadeContainer,
    expense = SoftCoralDark,
    expenseContainer = SoftCoralContainerDark,
    warning = SoftAmberDark,
    goldAccent = BrassGoldDark,
    goldContainer = BrassGoldContainerDark,
    transfer = Color(0xFF72C6E0),
    transferContainer = Color(0xFF143845),
    heroStart = Color(0xFF13483B),
    heroMid = Color(0xFF0D362C),
    heroEnd = Color(0xFF07211B),
    heroGoldLine = BrassGoldDark,
    heroGlow = Color(0xFF247A65),
    onHero = Color(0xFFF4F8F6),
    onHeroMuted = Color(0xFFA2D0C2),
    cardBorder = Color(0xFF24302C),
    ambientWash = Color(0xFF13221E),
    dockBackground = Color(0xFF171F1D),
    dockBorder = Color(0xFF2A3834),
    isDark = true,
)

val LocalLedgerColors = staticCompositionLocalOf { LightLedgerColors }

private val LightColorScheme = lightColorScheme(
    primary = ForestEmerald,
    onPrimary = Color.White,
    primaryContainer = ForestEmeraldContainer,
    onPrimaryContainer = OnForestEmeraldContainer,
    secondary = TerracottaCoral,
    onSecondary = Color.White,
    secondaryContainer = TerracottaContainer,
    onSecondaryContainer = OnTerracottaContainer,
    tertiary = ChampagneGold,
    onTertiary = Color.White,
    tertiaryContainer = ChampagneGoldContainer,
    onTertiaryContainer = OnChampagneGoldContainer,
    background = AlabasterBg,
    onBackground = InkCharcoal,
    surface = PorcelainSurface,
    onSurface = InkCharcoal,
    surfaceVariant = WarmSandSurface,
    onSurfaceVariant = InkMuted,
    surfaceContainerLowest = PorcelainSurface,
    surfaceContainerLow = WarmPaperLow,
    surfaceContainer = WarmSandSurface,
    surfaceContainerHigh = WarmSandElevated,
    outline = WarmOutline,
    outlineVariant = WarmOutlineVariant,
    error = TerracottaCoral,
    onError = Color.White,
)

private val DarkColorScheme = darkColorScheme(
    primary = MintJade,
    onPrimary = OnMintJade,
    primaryContainer = MintJadeContainer,
    onPrimaryContainer = OnMintJadeContainer,
    secondary = SoftCoralDark,
    onSecondary = Color(0xFF47160C),
    secondaryContainer = SoftCoralContainerDark,
    onSecondaryContainer = Color(0xFFFFDAD2),
    tertiary = BrassGoldDark,
    onTertiary = Color(0xFF3A2602),
    tertiaryContainer = BrassGoldContainerDark,
    onTertiaryContainer = Color(0xFFF7E2B6),
    background = ObsidianBg,
    onBackground = CloudText,
    surface = PineSurface,
    onSurface = CloudText,
    surfaceVariant = PineSurfaceVariant,
    onSurfaceVariant = CloudMuted,
    surfaceContainerLowest = Color(0xFF0A0F0E),
    surfaceContainerLow = PineSurfaceLow,
    surfaceContainer = PineSurfaceVariant,
    surfaceContainerHigh = PineSurfaceHigh,
    outline = PineOutline,
    outlineVariant = PineOutlineVariant,
    error = SoftCoralDark,
    onError = Color(0xFF47160C),
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val semanticColors = if (darkTheme) DarkLedgerColors else LightLedgerColors

    CompositionLocalProvider(LocalLedgerColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content,
        )
    }
}
