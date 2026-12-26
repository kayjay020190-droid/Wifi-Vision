package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class RfSemanticColors(
    val nominal: Color,
    val nominalContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val alert: Color,
    val alertContainer: Color,
    val gridLine: Color,
    val radarSweep: Color
)

val LocalRfColors = staticCompositionLocalOf {
    RfSemanticColors(
        nominal = NominalEmerald,
        nominalContainer = NominalEmeraldDim,
        warning = PerturbAmber,
        warningContainer = PerturbAmberDim,
        alert = ObstructionCoral,
        alertContainer = ObstructionCoralDim,
        gridLine = SlateOutlineSubtle,
        radarSweep = SignalCyan
    )
}

private val DarkRfColors = RfSemanticColors(
    nominal = NominalEmerald,
    nominalContainer = NominalEmeraldDim,
    warning = PerturbAmber,
    warningContainer = PerturbAmberDim,
    alert = ObstructionCoral,
    alertContainer = ObstructionCoralDim,
    gridLine = SlateOutlineSubtle,
    radarSweep = SignalCyan
)

private val LightRfColors = RfSemanticColors(
    nominal = PaperEmerald,
    nominalContainer = PaperEmeraldDim,
    warning = PaperAmber,
    warningContainer = PaperAmberDim,
    alert = PaperCoral,
    alertContainer = PaperCoralDim,
    gridLine = PaperSurfaceHigh,
    radarSweep = PaperCyan
)

private val WaveSightDarkColorScheme = darkColorScheme(
    primary = SignalCyan,
    onPrimary = InkDark,
    primaryContainer = SignalCyanDim,
    onPrimaryContainer = SignalCyanSoft,
    secondary = NominalEmerald,
    onSecondary = InkDark,
    secondaryContainer = NominalEmeraldDim,
    onSecondaryContainer = NominalEmerald,
    tertiary = PerturbAmber,
    onTertiary = InkDark,
    tertiaryContainer = PerturbAmberDim,
    onTertiaryContainer = PerturbAmber,
    error = ObstructionCoral,
    onError = InkDark,
    errorContainer = ObstructionCoralDim,
    onErrorContainer = ObstructionCoral,
    background = ObsidianBg,
    onBackground = InkLight,
    surface = SlateSurface,
    onSurface = InkLight,
    surfaceVariant = SlateSurfaceElevated,
    onSurfaceVariant = InkMuted,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = SlateSurface,
    surfaceContainer = SlateSurfaceElevated,
    surfaceContainerHigh = SlateSurfaceHigh,
    surfaceContainerHighest = SlateOutline,
    outline = SlateOutline,
    outlineVariant = SlateOutlineSubtle
)

private val WaveSightLightColorScheme = lightColorScheme(
    primary = PaperCyan,
    onPrimary = Color.White,
    primaryContainer = PaperCyanDim,
    onPrimaryContainer = PaperCyan,
    secondary = PaperEmerald,
    onSecondary = Color.White,
    secondaryContainer = PaperEmeraldDim,
    onSecondaryContainer = PaperEmerald,
    tertiary = PaperAmber,
    onTertiary = Color.White,
    tertiaryContainer = PaperAmberDim,
    onTertiaryContainer = PaperAmber,
    error = PaperCoral,
    onError = Color.White,
    errorContainer = PaperCoralDim,
    onErrorContainer = PaperCoral,
    background = PaperBg,
    onBackground = PaperInk,
    surface = PaperSurface,
    onSurface = PaperInk,
    surfaceVariant = PaperSurfaceElevated,
    onSurfaceVariant = PaperInkMuted,
    surfaceContainerLowest = PaperSurface,
    surfaceContainerLow = PaperBg,
    surfaceContainer = PaperSurfaceElevated,
    surfaceContainerHigh = PaperSurfaceHigh,
    surfaceContainerHighest = PaperOutline,
    outline = PaperOutline,
    outlineVariant = PaperSurfaceHigh
)

private val WaveSightShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun WaveSightTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) WaveSightDarkColorScheme else WaveSightLightColorScheme
    val rfColors = if (darkTheme) DarkRfColors else LightRfColors

    CompositionLocalProvider(LocalRfColors provides rfColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = WaveSightTypography,
            shapes = WaveSightShapes,
            content = content
        )
    }
}
