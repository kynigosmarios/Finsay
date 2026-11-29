package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

val DarkColorScheme = darkColorScheme(
    primary = FinsayGreenDark,
    onPrimary = Color(0xFF042F1E),
    primaryContainer = FinsayGreenSoftDark,
    onPrimaryContainer = Color(0xFFA7F3D0),
    secondary = AppInkPrimaryDark,
    onSecondary = AppBackgroundDark,
    secondaryContainer = AppSurfaceSubtleDark,
    onSecondaryContainer = AppInkPrimaryDark,
    tertiary = FinsayGreenDark,
    onTertiary = Color(0xFF042F1E),
    tertiaryContainer = FinsayGreenSoftDark,
    onTertiaryContainer = Color(0xFFA7F3D0),
    background = AppBackgroundDark,
    onBackground = AppInkPrimaryDark,
    surface = AppSurfaceDark,
    onSurface = AppInkPrimaryDark,
    surfaceVariant = AppSurfaceSubtleDark,
    onSurfaceVariant = AppInkSecondaryDark,
    outline = Color(0xFF374151),
    outlineVariant = AppDividerDark,
    error = CrimsonErrorDark,
    errorContainer = CrimsonContainerDark,
    onError = Color(0xFF450A0A),
    onErrorContainer = Color(0xFFFECACA)
)

val LightColorScheme = lightColorScheme(
    primary = FinsayGreen,
    onPrimary = Color.White,
    primaryContainer = FinsayGreenSoftLight,
    onPrimaryContainer = Emerald900,
    secondary = AppInkPrimaryLight,
    onSecondary = Color.White,
    secondaryContainer = AppSurfaceSubtleLight,
    onSecondaryContainer = AppInkPrimaryLight,
    tertiary = FinsayGreen,
    onTertiary = Color.White,
    tertiaryContainer = FinsayGreenSoftLight,
    onTertiaryContainer = Emerald900,
    background = AppBackgroundLight,
    onBackground = AppInkPrimaryLight,
    surface = AppSurfaceLight,
    onSurface = AppInkPrimaryLight,
    surfaceVariant = AppSurfaceSubtleLight,
    onSurfaceVariant = AppInkSecondaryLight,
    outline = Color(0xFFD1D5DB),
    outlineVariant = AppDividerLight,
    error = CrimsonError,
    errorContainer = CrimsonContainer,
    onError = Color.White,
    onErrorContainer = Color(0xFF7F1D1D)
)

@Immutable
data class FinsayExtendedColors(
    val isDark: Boolean,
    val brand: Color,
    val brandSoft: Color,
    val canvas: Color,
    val cardSurface: Color,
    val subtleSurface: Color,
    val elevatedSurface: Color,
    val hairlineBorder: Color,
    val divider: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val income: Color,
    val incomeSoft: Color,
    val expense: Color,
    val expenseSoft: Color,
    val warning: Color,
    val warningSoft: Color,
    val info: Color,
    val infoSoft: Color,
    val heroStart: Color,
    val heroMid: Color,
    val heroOnSurface: Color,
    val heroMutedOnSurface: Color,
    val heroPillSurface: Color,
    val heroPillBorder: Color
)

private val LightFinsayColors = FinsayExtendedColors(
    isDark = false,
    brand = FinsayGreen,
    brandSoft = FinsayGreenSoftLight,
    canvas = AppBackgroundLight,
    cardSurface = AppSurfaceLight,
    subtleSurface = AppSurfaceSubtleLight,
    elevatedSurface = Color(0xFFF3F4F6),
    hairlineBorder = AppDividerLight,
    divider = AppDividerLight,
    textPrimary = AppInkPrimaryLight,
    textSecondary = AppInkSecondaryLight,
    textTertiary = Color(0xFF9CA3AF),
    income = FinsayGreen,
    incomeSoft = Color(0xFFECFDF5),
    expense = CrimsonError,
    expenseSoft = Color(0xFFFEF2F2),
    warning = WarningOrange,
    warningSoft = WarningContainer,
    info = Color(0xFF0284C7),
    infoSoft = Color(0xFFE0F2FE),
    heroStart = Emerald800,
    heroMid = Emerald600,
    heroOnSurface = Color.White,
    heroMutedOnSurface = Color(0xFFD1FAE5),
    heroPillSurface = Color.White.copy(alpha = 0.16f),
    heroPillBorder = Color.White.copy(alpha = 0.28f)
)

private val DarkFinsayColors = FinsayExtendedColors(
    isDark = true,
    brand = FinsayGreenDark,
    brandSoft = FinsayGreenSoftDark,
    canvas = AppBackgroundDark,
    cardSurface = AppSurfaceDark,
    subtleSurface = AppSurfaceSubtleDark,
    elevatedSurface = Color(0xFF242A34),
    hairlineBorder = AppDividerDark,
    divider = AppDividerDark,
    textPrimary = AppInkPrimaryDark,
    textSecondary = AppInkSecondaryDark,
    textTertiary = Color(0xFF6B7280),
    income = FinsayGreenDark,
    incomeSoft = Color(0xFF0F2D22),
    expense = CrimsonErrorDark,
    expenseSoft = CrimsonContainerDark,
    warning = Color(0xFFFBBF24),
    warningSoft = Color(0xFF3A280C),
    info = Color(0xFF38BDF8),
    infoSoft = Color(0xFF0C2A3B),
    heroStart = Emerald900,
    heroMid = Emerald800,
    heroOnSurface = Color.White,
    heroMutedOnSurface = Color(0xFFA7F3D0),
    heroPillSurface = Color.White.copy(alpha = 0.14f),
    heroPillBorder = Color.White.copy(alpha = 0.24f)
)

val LocalFinsayColors = staticCompositionLocalOf { LightFinsayColors }

val MaterialTheme.finsayColors: FinsayExtendedColors
    @Composable
    @ReadOnlyComposable
    get() = LocalFinsayColors.current

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extendedColors = if (darkTheme) DarkFinsayColors else LightFinsayColors
    CompositionLocalProvider(LocalFinsayColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ClassicTypography,
            content = content
        )
    }
}

@Composable
fun OikoNomosTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    MyApplicationTheme(darkTheme = darkTheme, dynamicColor = dynamicColor, content = content)
}
