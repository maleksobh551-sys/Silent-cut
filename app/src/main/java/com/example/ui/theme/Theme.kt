package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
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
import com.example.data.ThemeMode

@Immutable
data class SilentCutColors(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceRaised: Color,
    val peachTint: Color,
    val primaryAction: Color,
    val warmAmber: Color,
    val burntOrange: Color,
    val deepBrown: Color,
    val primaryText: Color,
    val mutedText: Color,
    val divider: Color,
    val darkCardBg: Color,
    val darkCardText: Color,
    val darkCardSubtext: Color,
    val waveformCutBg: Color,
    val waveformCutLabel: Color,
    val navDockBg: Color
)

val LightSilentCutColors = SilentCutColors(
    isDark = false,
    background = Cream,
    surface = PureWhite,
    surfaceRaised = PeachTint,
    peachTint = PeachTint,
    primaryAction = SunsetOrange,
    warmAmber = WarmAmber,
    burntOrange = BurntOrange,
    deepBrown = DeepBrown,
    primaryText = DeepBrown,
    mutedText = MutedBrown,
    divider = SoftDivider,
    darkCardBg = DeepBrown,
    darkCardText = PureWhite,
    darkCardSubtext = Color(0xFFD9C3B4),
    waveformCutBg = WaveformCutBgLight,
    waveformCutLabel = WaveformCutTintLight,
    navDockBg = PureWhite
)

val DarkSilentCutColors = SilentCutColors(
    isDark = true,
    background = DarkBackground,
    surface = DarkSurface,
    surfaceRaised = DarkRaised,
    peachTint = DarkRaised,
    primaryAction = SunsetOrange,
    warmAmber = WarmAmber,
    burntOrange = BurntOrange,
    deepBrown = DeepBrown,
    primaryText = LightText,
    mutedText = MutedDarkText,
    divider = DarkDivider,
    darkCardBg = DarkRaised,
    darkCardText = LightText,
    darkCardSubtext = MutedDarkText,
    waveformCutBg = WaveformCutBgDark,
    waveformCutLabel = WaveformCutTintDark,
    navDockBg = DarkSurface
)

val LocalSilentCutColors = staticCompositionLocalOf { LightSilentCutColors }

private val SunsetLightColorScheme = lightColorScheme(
    primary = SunsetOrange,
    onPrimary = PureWhite,
    primaryContainer = PeachTint,
    onPrimaryContainer = DeepBrown,
    secondary = BurntOrange,
    onSecondary = PureWhite,
    secondaryContainer = PeachTint,
    onSecondaryContainer = DeepBrown,
    tertiary = WarmAmber,
    onTertiary = DeepBrown,
    background = Cream,
    onBackground = DeepBrown,
    surface = PureWhite,
    onSurface = DeepBrown,
    surfaceVariant = PeachTint,
    onSurfaceVariant = MutedBrown,
    outline = SoftDivider,
    outlineVariant = SoftDivider,
    error = StatusError,
    onError = PureWhite
)

private val SunsetDarkColorScheme = darkColorScheme(
    primary = SunsetOrange,
    onPrimary = DarkBackground,
    primaryContainer = DarkRaised,
    onPrimaryContainer = LightText,
    secondary = WarmAmber,
    onSecondary = DarkBackground,
    secondaryContainer = DarkRaised,
    onSecondaryContainer = LightText,
    tertiary = BurntOrange,
    onTertiary = LightText,
    background = DarkBackground,
    onBackground = LightText,
    surface = DarkSurface,
    onSurface = LightText,
    surfaceVariant = DarkRaised,
    onSurfaceVariant = MutedDarkText,
    outline = DarkDivider,
    outlineVariant = DarkDivider,
    error = StatusErrorDark,
    onError = DarkBackground
)

private val SilentCutShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun SilentCutTheme(
    themeMode: ThemeMode = ThemeMode.LIGHT,
    isArabic: Boolean = false,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val colorScheme = if (darkTheme) SunsetDarkColorScheme else SunsetLightColorScheme
    val extendedColors = if (darkTheme) DarkSilentCutColors else LightSilentCutColors
    val typography = buildSilentCutTypography(isArabic = isArabic)

    CompositionLocalProvider(LocalSilentCutColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = SilentCutShapes,
            content = content
        )
    }
}

object SilentCutThemeTokens {
    val colors: SilentCutColors
        @Composable
        get() = LocalSilentCutColors.current
}
