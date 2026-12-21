package com.example.ui.theme

import android.app.Activity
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

private val VerseBarDarkColorScheme = darkColorScheme(
    primary = CoralPrimary,
    onPrimary = InkOnAccent,
    primaryContainer = CoralPrimaryContainer,
    onPrimaryContainer = ChampagneSecondary,
    secondary = ChampagneSecondary,
    onSecondary = InkOnAccent,
    secondaryContainer = ChampagneContainer,
    onSecondaryContainer = ChampagneSecondary,
    tertiary = IndigoTertiary,
    background = ObsidianBg,
    onBackground = IvoryOnBg,
    surface = ObsidianBg,
    onSurface = IvoryOnBg,
    surfaceVariant = ObsidianSurface,
    onSurfaceVariant = IvoryMuted,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceHigh,
    surfaceContainerHigh = ObsidianSurfaceHighest,
    surfaceContainerHighest = ObsidianOutline,
    outline = ObsidianOutline,
    outlineVariant = ObsidianSurfaceHigh,
)

private val VerseBarLightColorScheme = lightColorScheme(
    primary = CoralLightPrimary,
    onPrimary = PaperBg,
    secondary = PaperInk,
    background = PaperBg,
    onBackground = PaperInk,
    surface = PaperBg,
    onSurface = PaperInk,
    surfaceVariant = PaperSurface,
    onSurfaceVariant = PaperMuted,
    surfaceContainerLow = PaperSurface,
    surfaceContainer = PaperSurfaceHigh,
)

val VerseBarShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun VerseBarTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    // VerseBar embraces a moody obsidian vinyl-stage aesthetic by default for crisp lyric contrast.
    val colorScheme = if (darkTheme) VerseBarDarkColorScheme else VerseBarLightColorScheme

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
        typography = Typography,
        shapes = VerseBarShapes,
        content = content,
    )
}
