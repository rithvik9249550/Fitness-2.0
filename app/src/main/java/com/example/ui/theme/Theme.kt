package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val LightColorScheme = lightColorScheme(
    primary = ForestSage,
    onPrimary = CreamOnPrimary,
    primaryContainer = MintMist,
    onPrimaryContainer = DeepPineInk,
    secondary = Terracotta,
    onSecondary = CreamOnPrimary,
    secondaryContainer = TerracottaLight,
    onSecondaryContainer = TerracottaInk,
    tertiary = SlateTeal,
    onTertiary = CreamOnPrimary,
    tertiaryContainer = SlateTealContainer,
    onTertiaryContainer = SlateTealInk,
    background = AlabasterBg,
    onBackground = CharcoalInk,
    surface = SoftPaper,
    onSurface = CharcoalInk,
    surfaceVariant = WarmSurfaceMid,
    onSurfaceVariant = MutedMossInk,
    surfaceContainerLowest = SoftPaper,
    surfaceContainerLow = WarmSurfaceLow,
    surfaceContainer = WarmSurfaceMid,
    surfaceContainerHigh = WarmSurfaceHigh,
    surfaceContainerHighest = WarmSurfaceHighest,
    outline = HairlineWarm,
    outlineVariant = HairlineSoft,
    error = ErrorBrick,
    onError = CreamOnPrimary,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight,
)

private val DarkColorScheme = darkColorScheme(
    primary = SageGlowDark,
    onPrimary = DeepForestOnDark,
    primaryContainer = ForestContainerDark,
    onPrimaryContainer = MintOnContainerDark,
    secondary = TerracottaGlowDark,
    onSecondary = TerracottaOnDark,
    secondaryContainer = TerracottaContainerDark,
    onSecondaryContainer = PeachOnContainerDark,
    tertiary = SlateGlowDark,
    onTertiary = SlateOnDark,
    tertiaryContainer = SlateContainerDark,
    onTertiaryContainer = SlateOnContainerDark,
    background = NightPineBg,
    onBackground = CreamInkDark,
    surface = NightPineSurface,
    onSurface = CreamInkDark,
    surfaceVariant = NightPineHigh,
    onSurfaceVariant = MutedSageDark,
    surfaceContainerLowest = NightPineBg,
    surfaceContainerLow = NightPineLow,
    surfaceContainer = NightPineMid,
    surfaceContainerHigh = NightPineHigh,
    surfaceContainerHighest = NightPineHighest,
    outline = PineOutlineDark,
    outlineVariant = PineOutlineSoftDark,
    error = ErrorDark,
    onError = OnErrorDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark,
)

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun BetterEverydayTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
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

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
