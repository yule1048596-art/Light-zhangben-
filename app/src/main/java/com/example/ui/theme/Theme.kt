package com.example.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.example.data.local.ThemeMode
import ui.feice.mochi.effect.content.MochiThemeRevealHost
import ui.feice.mochi.effect.content.MochiThemeRevealState
import ui.feice.mochi.effect.content.rememberMochiThemeRevealState
import ui.feice.mochi.effect.overscroll.ProvideMochiOverscroll
import ui.feice.mochi.icons.MochiLucide
import ui.feice.mochi.theme.ColorSchemeMode
import ui.feice.mochi.theme.MochiMaterials
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.ProvideMochiIcons
import ui.feice.mochi.theme.ThemeController
import ui.feice.mochi.theme.animateMochiColorScheme

@Immutable
data class LedgerSemanticColors(
    val isDark: Boolean,
    val expense: Color,
    val income: Color,
    val transfer: Color,
    val warning: Color,
)

private val LightLedgerColors = LedgerSemanticColors(
    isDark = false,
    expense = Color(0xFFC94444),
    income = Color(0xFF1E845C),
    transfer = Color(0xFF366DA8),
    warning = Color(0xFFB5721C),
)

private val DarkLedgerColors = LedgerSemanticColors(
    isDark = true,
    expense = Color(0xFFF27979),
    income = Color(0xFF4CC796),
    transfer = Color(0xFF7FAEE6),
    warning = Color(0xFFE6AC4E),
)

val LocalLedgerColors = staticCompositionLocalOf { LightLedgerColors }
val LocalLedgerThemeReveal = staticCompositionLocalOf<MochiThemeRevealState?> { null }
val LocalLedgerThemeModeSync = staticCompositionLocalOf<(ThemeMode) -> Unit> { {} }

fun ThemeMode.toMochiColorSchemeMode(): ColorSchemeMode = when (this) {
    ThemeMode.SYSTEM -> ColorSchemeMode.MonetSystem
    ThemeMode.LIGHT -> ColorSchemeMode.MonetLight
    ThemeMode.DARK -> ColorSchemeMode.MonetDark
}

@Composable
fun QingLedgerTheme(
    themeMode: ThemeMode,
    pureBlackDark: Boolean,
    content: @Composable () -> Unit,
) {
    val controller = remember {
        ThemeController(
            colorSchemeMode = themeMode.toMochiColorSchemeMode(),
            keyColor = ForestEmerald,
            pureBlackDark = pureBlackDark,
        )
    }
    LaunchedEffect(themeMode) {
        controller.colorSchemeMode = themeMode.toMochiColorSchemeMode()
    }
    LaunchedEffect(pureBlackDark) {
        controller.pureBlackDark = pureBlackDark
    }
    // Synchronous setter lets MochiThemeRevealHost capture the new theme on the very first reveal frame.
    val syncThemeMode = remember(controller) {
        { next: ThemeMode -> controller.colorSchemeMode = next.toMochiColorSchemeMode() }
    }

    val revealState = rememberMochiThemeRevealState()
    val materials = remember { MochiMaterials() }

    MochiThemeRevealHost(state = revealState) {
        val targetScheme = controller.currentColorScheme()
        val animatedScheme = animateMochiColorScheme(
            target = targetScheme,
            animate = !revealState.isRevealing,
        )
        val semanticColors = if (animatedScheme.isDark) DarkLedgerColors else LightLedgerColors

        CompositionLocalProvider(
            LocalLedgerColors provides semanticColors,
            LocalLedgerThemeReveal provides revealState,
            LocalLedgerThemeModeSync provides syncThemeMode,
        ) {
            MochiTheme(
                colors = animatedScheme,
                materials = materials,
                pureBlackDark = pureBlackDark,
            ) {
                ProvideMochiIcons(MochiLucide.Provider) {
                    ProvideMochiOverscroll {
                        content()
                    }
                }
            }
        }
    }
}
