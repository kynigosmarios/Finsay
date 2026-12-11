package com.example.ui.theme

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb

const val DEFAULT_APP_BRAND_COLOR_ARGB: Long = 0L
const val CLASSIC_FINSAY_GREEN_ARGB: Long = 0xFF059669L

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
    val heroPillBorder: Color,
    val heroGradientTop: Color,
    val heroGradientUpperMid: Color,
    val heroGradientLowerMid: Color,
    val heroGradientBottom: Color,
    val heroCardAccent: Color,
    val heroBorderAccent: Color,
    val heroTabTrack: Color,
    val heroTabActive: Color,
    val heroProgressFill: Color,
    val navSelectedIcon: Color,
    val navSelectedText: Color,
    val navIndicator: Color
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
    heroMutedOnSurface = Color(0xFFA7F3D0),
    heroPillSurface = Color.White.copy(alpha = 0.16f),
    heroPillBorder = Color.White.copy(alpha = 0.28f),
    heroGradientTop = Color(0xFF0A5851),
    heroGradientUpperMid = Color(0xFF04684A),
    heroGradientLowerMid = Color(0xFF03533C),
    heroGradientBottom = Color(0xFF023627),
    heroCardAccent = Color(0xFF065F46),
    heroBorderAccent = Color(0xFF10B981),
    heroTabTrack = Color(0xFF023225),
    heroTabActive = Color(0xFF10B981),
    heroProgressFill = Color(0xFF34D399),
    navSelectedIcon = Color(0xFF065F46),
    navSelectedText = Color(0xFF065F46),
    navIndicator = Color(0xFFD1FAE5)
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
    heroPillBorder = Color.White.copy(alpha = 0.24f),
    heroGradientTop = Color(0xFF0A5851),
    heroGradientUpperMid = Color(0xFF04684A),
    heroGradientLowerMid = Color(0xFF03533C),
    heroGradientBottom = Color(0xFF023627),
    heroCardAccent = Color(0xFF065F46),
    heroBorderAccent = Color(0xFF10B981),
    heroTabTrack = Color(0xFF023225),
    heroTabActive = Color(0xFF10B981),
    heroProgressFill = Color(0xFF34D399),
    navSelectedIcon = Color(0xFF10B981),
    navSelectedText = Color(0xFF34D399),
    navIndicator = Color(0xFF064E3B).copy(alpha = 0.65f)
)

private fun hsvColor(hue: Float, sat: Float, value: Float, alpha: Float = 1f): Color {
    val wrappedHue = ((hue % 360f) + 360f) % 360f
    val clampedSat = sat.coerceIn(0f, 1f)
    val clampedVal = value.coerceIn(0f, 1f)
    val argb = AndroidColor.HSVToColor(floatArrayOf(wrappedHue, clampedSat, clampedVal))
    return Color(argb).copy(alpha = alpha)
}

private fun clampMaxLuminance(hue: Float, sat: Float, initialVal: Float, maxLuminance: Float): Color {
    var v = initialVal.coerceIn(0.08f, 1f)
    var candidate = hsvColor(hue, sat, v)
    var steps = 0
    while (candidate.luminance() > maxLuminance && v > 0.10f && steps < 18) {
        v = (v * 0.88f).coerceAtLeast(0.10f)
        candidate = hsvColor(hue, sat, v)
        steps++
    }
    return candidate
}

fun deriveFinsayExtendedColors(
    brandColorArgb: Long?,
    darkTheme: Boolean
): FinsayExtendedColors {
    val base = if (darkTheme) DarkFinsayColors else LightFinsayColors
    if (brandColorArgb == null || brandColorArgb == DEFAULT_APP_BRAND_COLOR_ARGB) {
        return base
    }
    val hsv = FloatArray(3)
    AndroidColor.colorToHSV(brandColorArgb.toInt(), hsv)
    val h = hsv[0]
    val s = hsv[1]
    val v = hsv[2]

    // Hero 4-stop vertical gradient matching the luxury depth & fade of the classic emerald card
    val heroSat = if (s < 0.08f) s else (s * 0.94f).coerceIn(0.35f, 0.92f)
    val heroTop = clampMaxLuminance(h + 10f, (heroSat * 0.92f).coerceIn(0f, 0.90f), (v * 0.62f).coerceIn(0.26f, 0.44f), 0.18f)
    val heroUpperMid = clampMaxLuminance(h, heroSat, (v * 0.72f).coerceIn(0.30f, 0.50f), 0.21f)
    val heroLowerMid = clampMaxLuminance(h, heroSat, (v * 0.54f).coerceIn(0.22f, 0.38f), 0.14f)
    val heroBottom = clampMaxLuminance(h, heroSat, (v * 0.35f).coerceIn(0.14f, 0.25f), 0.08f)
    val heroAccent = clampMaxLuminance(h, heroSat, (v * 0.60f).coerceIn(0.24f, 0.42f), 0.17f)
    val heroTrack = clampMaxLuminance(h, heroSat, (v * 0.30f).coerceIn(0.12f, 0.22f), 0.06f)
    val heroTabActive = clampMaxLuminance(h, (s * 0.92f).coerceIn(0f, 0.92f), v.coerceIn(0.46f, 0.76f), 0.34f)
    val heroMuted = hsvColor(h, (s * 0.32f).coerceIn(0f, 0.36f), 0.96f)
    val heroBorder = hsvColor(h, (s * 0.85f).coerceIn(0f, 0.88f), v.coerceIn(0.55f, 0.82f))
    val heroProgress = hsvColor(h, (s * 0.70f).coerceIn(0f, 0.74f), 0.86f)

    // Primary UI brand & navigation selection tokens
    val brandLight = clampMaxLuminance(h, s.coerceIn(0f, 0.96f), v.coerceIn(0.30f, 0.64f), 0.32f)
    val brandDark = clampMaxLuminance(h, (s * 0.76f).coerceIn(0f, 0.80f), v.coerceIn(0.68f, 0.88f), 0.32f)
    val brandSoftLight = hsvColor(h, (s * 0.18f).coerceIn(0f, 0.22f), 0.96f)
    val brandSoftDark = hsvColor(h, (s * 0.68f).coerceIn(0f, 0.72f), 0.24f)

    val navSelLight = clampMaxLuminance(h, s.coerceIn(0f, 0.95f), (v * 0.74f).coerceIn(0.24f, 0.46f), 0.20f)
    val navIndLight = hsvColor(h, (s * 0.24f).coerceIn(0f, 0.28f), 0.95f)
    val navSelIconDark = hsvColor(h, (s * 0.82f).coerceIn(0f, 0.86f), 0.78f)
    val navSelTextDark = hsvColor(h, (s * 0.68f).coerceIn(0f, 0.74f), 0.86f)
    val navIndDark = hsvColor(h, (s * 0.76f).coerceIn(0f, 0.82f), 0.32f, alpha = 0.65f)

    return base.copy(
        brand = if (darkTheme) brandDark else brandLight,
        brandSoft = if (darkTheme) brandSoftDark else brandSoftLight,
        heroStart = heroUpperMid,
        heroMid = heroTabActive,
        heroMutedOnSurface = heroMuted,
        heroGradientTop = heroTop,
        heroGradientUpperMid = heroUpperMid,
        heroGradientLowerMid = heroLowerMid,
        heroGradientBottom = heroBottom,
        heroCardAccent = heroAccent,
        heroBorderAccent = heroBorder,
        heroTabTrack = heroTrack,
        heroTabActive = heroTabActive,
        heroProgressFill = heroProgress,
        navSelectedIcon = if (darkTheme) navSelIconDark else navSelLight,
        navSelectedText = if (darkTheme) navSelTextDark else navSelLight,
        navIndicator = if (darkTheme) navIndDark else navIndLight
    )
}

private fun deriveColorScheme(
    brandColorArgb: Long?,
    darkTheme: Boolean,
    extended: FinsayExtendedColors
): ColorScheme {
    val base = if (darkTheme) DarkColorScheme else LightColorScheme
    if (brandColorArgb == null || brandColorArgb == DEFAULT_APP_BRAND_COLOR_ARGB) {
        return base
    }
    return if (darkTheme) {
        val onPrimaryDark = if (extended.brand.luminance() > 0.42f) Color(0xFF0A1014) else Color.White
        base.copy(
            primary = extended.brand,
            onPrimary = onPrimaryDark,
            primaryContainer = extended.brandSoft,
            onPrimaryContainer = extended.heroMutedOnSurface,
            tertiary = extended.brand,
            onTertiary = onPrimaryDark,
            tertiaryContainer = extended.brandSoft,
            onTertiaryContainer = extended.heroMutedOnSurface
        )
    } else {
        base.copy(
            primary = extended.brand,
            onPrimary = Color.White,
            primaryContainer = extended.brandSoft,
            onPrimaryContainer = extended.heroGradientBottom,
            tertiary = extended.brand,
            onTertiary = Color.White,
            tertiaryContainer = extended.brandSoft,
            onTertiaryContainer = extended.heroGradientBottom
        )
    }
}

val LocalFinsayColors = staticCompositionLocalOf { LightFinsayColors }

val MaterialTheme.finsayColors: FinsayExtendedColors
    @Composable
    @ReadOnlyComposable
    get() = LocalFinsayColors.current

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    brandColorArgb: Long = DEFAULT_APP_BRAND_COLOR_ARGB,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val extendedColors = remember(brandColorArgb, darkTheme) {
        deriveFinsayExtendedColors(brandColorArgb, darkTheme)
    }
    val colorScheme = remember(brandColorArgb, darkTheme, extendedColors) {
        deriveColorScheme(brandColorArgb, darkTheme, extendedColors)
    }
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
    brandColorArgb: Long = DEFAULT_APP_BRAND_COLOR_ARGB,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    MyApplicationTheme(
        darkTheme = darkTheme,
        brandColorArgb = brandColorArgb,
        dynamicColor = dynamicColor,
        content = content
    )
}
