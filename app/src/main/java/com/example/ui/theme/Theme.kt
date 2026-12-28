package com.example.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.AppThemePreset

private val GigatakObsidianColorScheme = darkColorScheme(
    primary = GigatakRedBright,
    onPrimary = Color.White,
    primaryContainer = GigatakRedTintDark,
    onPrimaryContainer = GigatakOnRedTintDark,
    secondary = HealthyGreen,
    onSecondary = Obsidian950,
    secondaryContainer = HealthyGreenContainerDark,
    onSecondaryContainer = HealthyGreen,
    tertiary = WarningAmber,
    onTertiary = Obsidian950,
    tertiaryContainer = WarningAmberContainerDark,
    onTertiaryContainer = WarningAmber,
    error = AlertRose,
    onError = Obsidian950,
    errorContainer = AlertRoseContainerDark,
    onErrorContainer = AlertRose,
    background = Obsidian950,
    onBackground = NeutralTextDark,
    surface = Obsidian900,
    onSurface = NeutralTextDark,
    surfaceVariant = Obsidian850,
    onSurfaceVariant = NeutralMutedDark,
    surfaceContainerLow = Obsidian900,
    surfaceContainer = Obsidian850,
    surfaceContainerHigh = Obsidian800,
    outline = Obsidian700,
    outlineVariant = Obsidian800
)

private val GraphiteCrimsonColorScheme = darkColorScheme(
    primary = GraphitePrimary,
    onPrimary = Color.White,
    primaryContainer = GraphitePrimaryContainer,
    onPrimaryContainer = GigatakOnRedTintDark,
    secondary = GraphiteSecondary,
    onSecondary = GraphiteBg,
    secondaryContainer = GraphiteSecondaryContainer,
    onSecondaryContainer = GraphiteSecondary,
    tertiary = GraphiteTertiary,
    onTertiary = GraphiteBg,
    tertiaryContainer = GraphiteTertiaryContainer,
    onTertiaryContainer = GraphiteTertiary,
    error = AlertRose,
    onError = GraphiteBg,
    errorContainer = AlertRoseContainerDark,
    onErrorContainer = AlertRose,
    background = GraphiteBg,
    onBackground = NeutralTextDark,
    surface = GraphiteSurface,
    onSurface = NeutralTextDark,
    surfaceVariant = GraphiteSurfaceVariant,
    onSurfaceVariant = GraphiteMutedText,
    surfaceContainerLow = GraphiteSurface,
    surfaceContainer = GraphiteSurfaceVariant,
    surfaceContainerHigh = GraphiteSurfaceHigh,
    outline = GraphiteOutline,
    outlineVariant = GraphiteSurfaceHigh
)

private val EspressoRedColorScheme = darkColorScheme(
    primary = EspressoPrimary,
    onPrimary = Color.White,
    primaryContainer = EspressoPrimaryContainer,
    onPrimaryContainer = GigatakOnRedTintDark,
    secondary = EspressoSecondary,
    onSecondary = EspressoBg,
    secondaryContainer = EspressoSecondaryContainer,
    onSecondaryContainer = EspressoSecondary,
    tertiary = EspressoTertiary,
    onTertiary = EspressoBg,
    tertiaryContainer = EspressoTertiaryContainer,
    onTertiaryContainer = EspressoTertiary,
    error = AlertRose,
    onError = EspressoBg,
    errorContainer = AlertRoseContainerDark,
    onErrorContainer = AlertRose,
    background = EspressoBg,
    onBackground = NeutralTextDark,
    surface = EspressoSurface,
    onSurface = NeutralTextDark,
    surfaceVariant = EspressoSurfaceVariant,
    onSurfaceVariant = EspressoMutedText,
    surfaceContainerLow = EspressoSurface,
    surfaceContainer = EspressoSurfaceVariant,
    surfaceContainerHigh = EspressoSurfaceHigh,
    outline = EspressoOutline,
    outlineVariant = EspressoSurfaceHigh
)

private val CrispDaylightColorScheme = lightColorScheme(
    primary = GigatakCrimson,
    onPrimary = Color.White,
    primaryContainer = GigatakRedTintLight,
    onPrimaryContainer = GigatakOnRedTintLight,
    secondary = HealthyGreenDark,
    onSecondary = Color.White,
    secondaryContainer = HealthyGreenContainerLight,
    onSecondaryContainer = Color(0xFF0B3D1E),
    tertiary = WarningAmberDark,
    onTertiary = Color.White,
    tertiaryContainer = WarningAmberContainerLight,
    onTertiaryContainer = Color(0xFF4B2804),
    error = AlertRoseDark,
    onError = Color.White,
    errorContainer = AlertRoseContainerLight,
    onErrorContainer = Color(0xFF5D0A22),
    background = DaylightBg,
    onBackground = DaylightText,
    surface = DaylightSurface,
    onSurface = DaylightText,
    surfaceVariant = DaylightSurfaceVariant,
    onSurfaceVariant = DaylightMutedText,
    surfaceContainerLow = DaylightBg,
    surfaceContainer = DaylightSurfaceVariant,
    surfaceContainerHigh = DaylightSurfaceHigh,
    outline = DaylightOutline,
    outlineVariant = DaylightSurfaceVariant
)

data class ThemeSwatchColors(
    val background: Color,
    val surface: Color,
    val primary: Color,
    val secondary: Color,
    val tertiary: Color
)

fun AppThemePreset.swatchColors(): ThemeSwatchColors = when (this) {
    AppThemePreset.EMERALD_CYBER -> ThemeSwatchColors(Obsidian950, Obsidian900, GigatakRedBright, HealthyGreen, WarningAmber)
    AppThemePreset.AURORA_VIOLET -> ThemeSwatchColors(GraphiteBg, GraphiteSurface, GraphitePrimary, GraphiteSecondary, GraphiteTertiary)
    AppThemePreset.SUNSET_AMBER -> ThemeSwatchColors(EspressoBg, EspressoSurface, EspressoPrimary, EspressoSecondary, EspressoTertiary)
    AppThemePreset.CRISP_DAYLIGHT -> ThemeSwatchColors(DaylightBg, DaylightSurface, GigatakCrimson, HealthyGreenDark, WarningAmberDark)
}

fun AppThemePreset.toColorScheme(): ColorScheme = when (this) {
    AppThemePreset.EMERALD_CYBER -> GigatakObsidianColorScheme
    AppThemePreset.AURORA_VIOLET -> GraphiteCrimsonColorScheme
    AppThemePreset.SUNSET_AMBER -> EspressoRedColorScheme
    AppThemePreset.CRISP_DAYLIGHT -> CrispDaylightColorScheme
}

val AppShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

@Composable
private fun animateThemeColor(target: Color, label: String): Color {
    val color by animateColorAsState(
        targetValue = target,
        animationSpec = tween(durationMillis = 220),
        label = label
    )
    return color
}

@Composable
fun FamilyQuotaTheme(
    themePreset: AppThemePreset = AppThemePreset.CRISP_DAYLIGHT,
    content: @Composable () -> Unit
) {
    val targetScheme = themePreset.toColorScheme()
    val animatedScheme = targetScheme.copy(
        primary = animateThemeColor(targetScheme.primary, "theme_primary"),
        onPrimary = animateThemeColor(targetScheme.onPrimary, "theme_onPrimary"),
        primaryContainer = animateThemeColor(targetScheme.primaryContainer, "theme_primaryContainer"),
        onPrimaryContainer = animateThemeColor(targetScheme.onPrimaryContainer, "theme_onPrimaryContainer"),
        secondary = animateThemeColor(targetScheme.secondary, "theme_secondary"),
        onSecondary = animateThemeColor(targetScheme.onSecondary, "theme_onSecondary"),
        secondaryContainer = animateThemeColor(targetScheme.secondaryContainer, "theme_secondaryContainer"),
        onSecondaryContainer = animateThemeColor(targetScheme.onSecondaryContainer, "theme_onSecondaryContainer"),
        tertiary = animateThemeColor(targetScheme.tertiary, "theme_tertiary"),
        onTertiary = animateThemeColor(targetScheme.onTertiary, "theme_onTertiary"),
        tertiaryContainer = animateThemeColor(targetScheme.tertiaryContainer, "theme_tertiaryContainer"),
        onTertiaryContainer = animateThemeColor(targetScheme.onTertiaryContainer, "theme_onTertiaryContainer"),
        error = animateThemeColor(targetScheme.error, "theme_error"),
        background = animateThemeColor(targetScheme.background, "theme_background"),
        onBackground = animateThemeColor(targetScheme.onBackground, "theme_onBackground"),
        surface = animateThemeColor(targetScheme.surface, "theme_surface"),
        onSurface = animateThemeColor(targetScheme.onSurface, "theme_onSurface"),
        surfaceVariant = animateThemeColor(targetScheme.surfaceVariant, "theme_surfaceVariant"),
        onSurfaceVariant = animateThemeColor(targetScheme.onSurfaceVariant, "theme_onSurfaceVariant"),
        outline = animateThemeColor(targetScheme.outline, "theme_outline"),
        outlineVariant = animateThemeColor(targetScheme.outlineVariant, "theme_outlineVariant")
    )

    MaterialTheme(
        colorScheme = animatedScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
