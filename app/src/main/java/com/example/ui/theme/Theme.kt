package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val CinemaDarkColorScheme = darkColorScheme(
    primary = AlexaCyan,
    onPrimary = OnAlexaCyan,
    primaryContainer = AlexaCyanContainer,
    onPrimaryContainer = AlexaCyan,
    secondary = TclCoral,
    onSecondary = OnTclCoral,
    secondaryContainer = TclCoralContainer,
    onSecondaryContainer = OnTclCoral,
    tertiary = SignalEmerald,
    onTertiary = ObsidianBackground,
    tertiaryContainer = SignalEmeraldContainer,
    onTertiaryContainer = SignalEmerald,
    background = ObsidianBackground,
    onBackground = TextPrimary,
    surface = MidnightSurface,
    onSurface = TextPrimary,
    surfaceVariant = SlateSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianBackground,
    surfaceContainerLow = MidnightSurface,
    surfaceContainer = SlateSurfaceElevated,
    surfaceContainerHigh = SlateSurfaceHighest,
    surfaceContainerHighest = SlateBorder,
    outline = SlateBorder,
    outlineVariant = ColorTokens.SubtleDivider,
    error = TclCoral,
    onError = OnTclCoral,
    errorContainer = TclCoralContainer,
    onErrorContainer = OnTclCoral
)

private object ColorTokens {
    val SubtleDivider = androidx.compose.ui.graphics.Color(0xFF1F2B40)
}

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun TclVoiceBridgeTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = CinemaDarkColorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
